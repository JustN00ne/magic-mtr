/*
 * MAGIC Bridge Creator. Licence notices: THIRD_PARTY_NOTICES (in the jar).
 */
package org.justnoone.jme.bridge;

import net.minecraft.nbt.NbtCompound;
import org.justnoone.jme.compat.McCompat;
import org.mtr.core.data.Rail;
import org.mtr.core.tool.Vector;
import org.mtr.mapping.holder.ActionResult;
import org.mtr.mapping.holder.BlockPos;
import org.mtr.mapping.holder.CompoundTag;
import org.mtr.mapping.holder.Hand;
import org.mtr.mapping.holder.ItemSettings;
import org.mtr.mapping.holder.ItemStack;
import org.mtr.mapping.holder.ItemUsageContext;
import org.mtr.mapping.holder.MutableText;
import org.mtr.mapping.holder.PlayerEntity;
import org.mtr.mapping.holder.ServerPlayerEntity;
import org.mtr.mapping.holder.TextFormatting;
import org.mtr.mapping.holder.TooltipContext;
import org.mtr.mapping.holder.World;
import org.mtr.mapping.mapper.TextHelper;
import org.mtr.mod.item.ItemNodeModifierSelectableBlockBase;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Consumer;

/**
 * The MAGIC Bridge Creator: right-clicking anywhere opens the editor of its design (see {@link BridgeDesign}), clicking
 * the two nodes of a rail builds the design along it.
 */
public class BridgeCreatorItem extends ItemNodeModifierSelectableBlockBase {

    private static final String KEY_FIRST_NODE = "jme_bridge_first_node";
    /**
     * Opens the editor for the item in a hand (true: the off hand); set by the client.
     */
    private static Consumer<Boolean> screenOpener = offHand -> {
    };

    public BridgeCreatorItem() {
        super(false, 0, 1, new ItemSettings().maxCount(1));
    }

    public static void setScreenOpener(Consumer<Boolean> opener) {
        screenOpener = opener;
    }

    @Override
    public void useWithoutResult(World world, PlayerEntity user, Hand hand) {
        if (world.isClient()) {
            screenOpener.accept(hand == Hand.getOffHandMapped());
        }
    }

    @Override
    public ActionResult useOnBlock2(ItemUsageContext context) {
        if (clickCondition(context)) {
            return super.useOnBlock2(context);
        }
        if (context.getWorld().isClient()) {
            screenOpener.accept(context.getHand() == Hand.getOffHandMapped());
        }
        return ActionResult.SUCCESS;
    }

    @Override
    protected void onEndClick(ItemUsageContext context, BlockPos posEnd, CompoundTag compoundTag) {
        // Before MTR looks up the rail: distances count from the node clicked first, which is posEnd here.
        compoundTag.putLong(KEY_FIRST_NODE, posEnd.asLong());
        super.onEndClick(context, posEnd, compoundTag);
    }

    @Override
    protected void onConnect(Rail rail, ServerPlayerEntity player, ItemStack itemStack, int radius, int height) {
        final NbtCompound tag = McCompat.getNbt((net.minecraft.item.ItemStack) itemStack.data);
        final BridgeDesign design = BridgeDesign.fromNbt(tag);
        if (design.sections.stream().allMatch(BridgeSection::isBlank)) {
            BridgePackets.message((net.minecraft.server.network.ServerPlayerEntity) player.data, "Nothing to build yet: right-click away from a node to design the bridge");
            return;
        }
        final net.minecraft.util.math.BlockPos first = net.minecraft.util.math.BlockPos.fromLong(tag.getLong(KEY_FIRST_NODE));
        final boolean reversed = distance(rail.railMath.getPosition(rail.railMath.getLength(), false), first) < distance(rail.railMath.getPosition(0, false), first);
        BridgeBuildAction.queue(player.getServerWorld(), player, rail, design, reversed);
    }

    private static double distance(Vector point, net.minecraft.util.math.BlockPos pos) {
        final double dx = point.x - pos.getX() - 0.5;
        final double dy = point.y - pos.getY();
        final double dz = point.z - pos.getZ() - 0.5;
        return dx * dx + dy * dy + dz * dz;
    }

    @Override
    public void addTooltips(ItemStack stack, @Nullable World world, List<MutableText> tooltip, TooltipContext options) {
        tooltip.add(TextHelper.translatable("tooltip.jme.bridge_creator").formatted(TextFormatting.GRAY));
        tooltip.add(TextHelper.translatable("tooltip.jme.bridge_creator_build").formatted(TextFormatting.GRAY));
    }
}
