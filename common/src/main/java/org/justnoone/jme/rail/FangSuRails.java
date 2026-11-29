package org.justnoone.jme.rail;

import org.justnoone.jme.mixin.RailSchemaAccessor;
import org.mtr.core.data.Rail;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.mapping.holder.ItemStack;

import java.lang.reflect.Method;

/**
 * MAGIC connectors on FangSu's multi-direction rail nodes.
 *
 * FangSu (MTR addon, nodes that can face any direction) connects rails to its nodes itself, in
 * {@code com.fangsu.util.NodeConnector.createAndSendRail}, instead of MTR's {@code ItemRailModifier.onConnect}, where
 * MAGIC applies the connector's settings. Those rails took the connector item's base rail type (300 km/h) whatever the
 * connector was set to. {@code FangSuNodeConnectorMixin} hands the finished rail to {@link #apply} just before FangSu
 * sends it, and this rebuilds it with the connector's speed and style, keeping FangSu's shape and node pose (pitch and
 * roll), which FangSu stores on the rail through its {@code RailPoseExtraHolder} interface.
 *
 * Tilt and rotation are left to FangSu on its nodes, as it sets the rail's orientation itself.
 */
public final class FangSuRails {

    private static final String POSE_HOLDER = "com.fangsu.mtr.rail.RailPoseExtraHolder";
    private static volatile Method getPose;
    private static volatile Method setPose;
    private static volatile Method rebuildMath;
    private static volatile boolean poseUnavailable;

    private FangSuRails() {
    }

    /** The rail with the MAGIC connector's speed and style, or the rail unchanged if it cannot be rebuilt. */
    public static Rail apply(Rail rail, ItemStack stack) {
        if (rail == null || stack == null || !MagicRailConstants.isUniversalConnector(stack)) {
            return rail;
        }
        try {
            final int speed = MagicRailConstants.getSpeedFromStack(stack);
            final String style = MagicRailConstants.getStyleFromStack(stack);
            final RailSchemaAccessor accessor = (RailSchemaAccessor) (Object) rail;
            final ObjectArrayList<String> styles = new ObjectArrayList<>(accessor.jme$getStyles());
            if (style != null && !style.isEmpty() && !MagicRailConstants.DEFAULT_STYLE.equals(style)) {
                styles.clear();
                styles.add(MagicRailConstants.toPlacedStyleId(style));
            }
            // Keep one-way rails one way: a direction FangSu closed (speed 0) stays closed.
            final long speedA = accessor.jme$getSpeedLimit1() <= 0 ? 0 : speed;
            final long speedB = accessor.jme$getSpeedLimit2() <= 0 ? 0 : speed;
            final Rail rebuilt = Rail.newRail(
                    accessor.jme$getPosition1(), accessor.jme$getAngle1(),
                    accessor.jme$getPosition2(), accessor.jme$getAngle2(),
                    accessor.jme$getShape(), accessor.jme$getVerticalRadius(),
                    styles, speedA, speedB,
                    rail.isPlatform(), rail.isSiding(), rail.canAccelerate(), rail.canConnectRemotely(), accessor.jme$getCanHaveSignal(), accessor.jme$getTransportMode()
            );
            if (rebuilt == null) {
                return rail;
            }
            rebuilt.copySignalColors(rail);
            copyPose(rail, rebuilt);
            return rebuilt.isValid() ? rebuilt : rail;
        } catch (Throwable throwable) {
            return rail;
        }
    }

    /** FangSu's node pose (pitch, roll, offsets) from one rail to another, and its curve recomputed with it. */
    private static void copyPose(Rail from, Rail to) {
        if (poseUnavailable) {
            return;
        }
        try {
            if (getPose == null) {
                final Class<?> holder = Class.forName(POSE_HOLDER);
                Method get = null, set = null, rebuild = null;
                for (final Method method : holder.getMethods()) {
                    if ("getFangSuPose".equals(method.getName()) && method.getParameterCount() == 0) get = method;
                    if ("setFangSuPose".equals(method.getName()) && method.getParameterCount() == 1) set = method;
                    if ("rebuildRailMath".equals(method.getName()) && method.getParameterCount() == 0) rebuild = method;
                }
                if (get == null || set == null) {
                    poseUnavailable = true;
                    return;
                }
                setPose = set;
                rebuildMath = rebuild;
                getPose = get;
            }
            if (!getPose.getDeclaringClass().isInstance(from) || !getPose.getDeclaringClass().isInstance(to)) {
                return;
            }
            final Object pose = getPose.invoke(from);
            if (pose != null) {
                setPose.invoke(to, pose);
                if (rebuildMath != null) {
                    rebuildMath.invoke(to);
                }
            }
        } catch (ClassNotFoundException e) {
            poseUnavailable = true;
        } catch (Throwable ignored) {
        }
    }
}
