package org.justnoone.jme.rail.universal;

import org.justnoone.jme.mixin.RailSchemaAccessor;
import org.justnoone.jme.rail.MagicRailConstants;
import org.mtr.core.data.Rail;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.mapping.holder.ItemStack;


/**
 * MAGIC connectors on universal (multi-direction) rail nodes.
 *
 * Universal nodes connect their rails themselves ({@link org.justnoone.jme.universal.NodeConnector#createAndSendRail}),
 * not through MTR's {@code ItemRailModifier.onConnect}, where MAGIC applies the connector's settings. {@link #apply}
 * rebuilds such a rail with the connector's speed and style, keeping its shape and node pose (pitch, roll, offsets).
 *
 * Tilt and rotation are left to the node, as it sets the rail's orientation itself.
 */
public final class UniversalRails {

    private UniversalRails() {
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
            // Turn-back, platform and siding rails: Rail.newRail always makes a plain rail (it sets canTurnBack to false),
            // so trains could no longer turn back there. Keep the rail as it is (flags and MTR's fixed speeds) and only
            // take the connector's style.
            if (rail.canTurnBack() || rail.isPlatform() || rail.isSiding()) {
                final Rail copied = Rail.copy(rail, styles);
                if (copied == null) {
                    return rail;
                }
                copied.copySignalColors(rail);
                copyPose(rail, copied);
                return copied.isValid() ? copied : rail;
            }
            // Keep one-way rails one way: a direction closed (speed 0) stays closed.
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

    /** The node pose (pitch, roll, offsets) from one rail to another, and its curve recomputed with it. */
    private static void copyPose(Rail from, Rail to) {
        RailPoseHolder.apply(to, RailPoseHolder.peek(from));
    }
}
