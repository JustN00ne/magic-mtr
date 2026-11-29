package org.justnoone.jme.block;

import org.justnoone.jme.Jme;
import org.justnoone.jme.item.ModItemGroups;
import org.justnoone.jme.rail.CarStopMarkerRegistry;

import org.mtr.mapping.holder.Block;
import org.mtr.mapping.holder.Identifier;
import org.mtr.mapping.mapper.BlockHelper;
import org.mtr.mapping.registry.BlockEntityTypeRegistryObject;
import org.mtr.mapping.registry.BlockRegistryObject;
import org.mtr.mapping.registry.Registry;
import org.mtr.mod.block.BlockPlatform;
import org.mtr.mod.block.BlockPlatformSlab;

public class ModBlocks {

    public static BlockRegistryObject TRAIN_DETECTOR;
    public static BlockEntityTypeRegistryObject<BlockTrainDetector.BlockEntity> TRAIN_DETECTOR_BLOCK_ENTITY;

    public static BlockRegistryObject WMTA_ON_BLOCK;
    public static BlockRegistryObject WMTA_ON_SLAB_BLOCK;
    public static BlockEntityTypeRegistryObject<WmtaBlockEntity> WMTA_ON_BLOCK_ENTITY;

    public static BlockRegistryObject AXLE_COUNTER_BLOCK;
    public static BlockEntityTypeRegistryObject<BlockAxleCounter.BlockEntity> AXLE_COUNTER_BLOCK_ENTITY;

    public static BlockRegistryObject CROSSING_CONTROLLER_BLOCK;
    public static BlockEntityTypeRegistryObject<BlockCrossingController.BlockEntity> CROSSING_CONTROLLER_BLOCK_ENTITY;

    public static BlockRegistryObject CROSSING_LIGHTS_BLOCK;
    public static BlockEntityTypeRegistryObject<BlockCrossingLights.BlockEntity> CROSSING_LIGHTS_BLOCK_ENTITY;

    public static BlockRegistryObject RAILROAD_CROSSING_CONTROLLER_BLOCK;
    public static BlockEntityTypeRegistryObject<BlockRailroadCrossingController.BlockEntity> RAILROAD_CROSSING_CONTROLLER_BLOCK_ENTITY;

    public static BlockRegistryObject CROSSING_GATE_LEFT_BLOCK;
    public static BlockRegistryObject CROSSING_GATE_RIGHT_BLOCK;
    public static BlockEntityTypeRegistryObject<BlockCrossingGate.BlockEntity> CROSSING_GATE_BLOCK_ENTITY;

    public static final java.util.EnumMap<BlockMagicSignal.Type, BlockRegistryObject> MAGIC_SIGNAL_BLOCKS = new java.util.EnumMap<>(BlockMagicSignal.Type.class);
    public static BlockEntityTypeRegistryObject<BlockMagicSignal.BlockEntity> MAGIC_SIGNAL_BLOCK_ENTITY;
    public static BlockRegistryObject MAGIC_SIGNAL_POLE_DE_BLOCK;
    public static BlockEntityTypeRegistryObject<BlockMagicSignalPole.BlockEntity> MAGIC_SIGNAL_POLE_BLOCK_ENTITY;

    public static BlockRegistryObject CAR_STOP_MARKER_BLOCK;
    public static BlockRegistryObject CAR_STOP_MARKER_NL_IC_BLOCK;
    public static BlockRegistryObject CAR_STOP_MARKER_NL_SPRINTER_BLOCK;
    public static BlockRegistryObject CAR_STOP_MARKER_FR_BLOCK;
    public static BlockRegistryObject CAR_STOP_MARKER_DE_BLOCK;
    public static BlockRegistryObject CAR_STOP_MARKER_DE_WHITE_BLOCK;
    public static BlockEntityTypeRegistryObject<BlockCarStopMarker.BlockEntity> CAR_STOP_MARKER_BLOCK_ENTITY;

    public static void registerModBlocks(Registry registry) {
        registerPlatform(registry, "platform_german", false);
        registerPlatform(registry, "platform_polish", false);
        registerPlatform(registry, "platform_portuguese", false);
        registerPlatform(registry, "platform_blue_american", false);
        registerPlatform(registry, "platform_swedish", false);
        registerPlatform(registry, "platform_german_slab", true);
        registerPlatform(registry, "platform_polish_slab", true);
        registerPlatform(registry, "platform_portuguese_slab", true);
        registerPlatform(registry, "platform_blue_american_slab", true);
        registerPlatform(registry, "platform_swedish_slab", true);
        registerPlatform(registry, "platform_czech", false);
        registerPlatform(registry, "platform_czech_slab", true);
        registerPlatform(registry, "platform_dutch", false);
        registerPlatform(registry, "platform_dutch_slab", true);
        registerPlatform(registry, "platform_tactile_b1", false);
        registerPlatform(registry, "platform_tactile_b1_slab", true);
        registerPlatform(registry, "platform_tactile_b2", false);
        registerPlatform(registry, "platform_tactile_b2_slab", true);
        registerPlatform(registry, "platform_tactile_w1", false);
        registerPlatform(registry, "platform_tactile_w1_slab", true);
        registerPlatform(registry, "platform_tactile_w2", false);
        registerPlatform(registry, "platform_tactile_w2_slab", true);
        registerPlatform(registry, "platform_tactile_y1", false);
        registerPlatform(registry, "platform_tactile_y1_slab", true);
        registerPlatform(registry, "platform_tactile_y2", false);
        registerPlatform(registry, "platform_tactile_y2_slab", true);

        registerPlatform(registry, "platform_japanese_metro", false);
        registerPlatform(registry, "platform_japanese_metro_slab", true);
        registerPlatform(registry, "platform_metro_generic", false);
        registerPlatform(registry, "platform_metro_generic_slab", true);

        registerPlatform(registry, "platform_wmta", false);
        registerPlatform(registry, "platform_wmta_slab", true);
        registerPlatform(registry, "platform_wmta_off", false);
        registerPlatform(registry, "platform_wmta_off_slab", true);

        WMTA_ON_BLOCK = registry.registerBlockWithBlockItem(
                new Identifier(Jme.MOD_ID, "platform_wmta_on"),
                () -> new Block(new BlockWmtaOn(BlockHelper.createBlockSettings(true, true).nonOpaque())),
                ModItemGroups.JME_TAB
        );
        WMTA_ON_SLAB_BLOCK = registry.registerBlockWithBlockItem(
                new Identifier(Jme.MOD_ID, "platform_wmta_on_slab"),
                () -> new Block(new BlockWmtaSlabOn(BlockHelper.createBlockSettings(true, true).nonOpaque())),
                ModItemGroups.JME_TAB
        );
        WMTA_ON_BLOCK_ENTITY = registry.registerBlockEntityType(
                new Identifier(Jme.MOD_ID, "wmta_on"),
                WmtaBlockEntity::new,
                WMTA_ON_BLOCK::get,
                WMTA_ON_SLAB_BLOCK::get
        );

        TRAIN_DETECTOR = registry.registerBlockWithBlockItem(
                new Identifier(Jme.MOD_ID, "train_detector"),
                () -> new Block(new BlockTrainDetector()),
                ModItemGroups.JME_TAB
        );
        TRAIN_DETECTOR_BLOCK_ENTITY = registry.registerBlockEntityType(
                new Identifier(Jme.MOD_ID, "train_detector"),
                BlockTrainDetector.BlockEntity::new,
                TRAIN_DETECTOR::get
        );

        // Legacy: axle counters are attached to MTR rails now (AxleCounterEntity, placed with the "jme:axle_counter"
        // item). The block stays registered, without an item, so counters in existing worlds keep working.
        AXLE_COUNTER_BLOCK = registry.registerBlock(
                new Identifier(Jme.MOD_ID, "axle_counter"),
                () -> new Block(new BlockAxleCounter())
        );
        AXLE_COUNTER_BLOCK_ENTITY = registry.registerBlockEntityType(
                new Identifier(Jme.MOD_ID, "axle_counter"),
                BlockAxleCounter.BlockEntity::new,
                AXLE_COUNTER_BLOCK::get
        );

        // Legacy: every level crossing can take the axle counters itself now, so the controller is no longer in the
        // creative tab (it looked like a second level crossing). It stays registered, with its item, so controllers in
        // existing worlds and inventories keep working.
        CROSSING_CONTROLLER_BLOCK = registry.registerBlockWithBlockItem(
                new Identifier(Jme.MOD_ID, "crossing_controller"),
                () -> new Block(new BlockCrossingController())
        );
        CROSSING_CONTROLLER_BLOCK_ENTITY = registry.registerBlockEntityType(
                new Identifier(Jme.MOD_ID, "crossing_controller"),
                BlockCrossingController.BlockEntity::new,
                CROSSING_CONTROLLER_BLOCK::get
        );

        CROSSING_LIGHTS_BLOCK = registry.registerBlockWithBlockItem(
                new Identifier(Jme.MOD_ID, "crossing_lights"),
                () -> new Block(new BlockCrossingLights()),
                ModItemGroups.JME_TAB
        );
        CROSSING_LIGHTS_BLOCK_ENTITY = registry.registerBlockEntityType(
                new Identifier(Jme.MOD_ID, "crossing_lights"),
                BlockCrossingLights.BlockEntity::new,
                CROSSING_LIGHTS_BLOCK::get
        );

        RAILROAD_CROSSING_CONTROLLER_BLOCK = registry.registerBlockWithBlockItem(
                new Identifier(Jme.MOD_ID, "railroad_crossing_controller"),
                () -> new Block(new BlockRailroadCrossingController()),
                ModItemGroups.JME_TAB
        );
        RAILROAD_CROSSING_CONTROLLER_BLOCK_ENTITY = registry.registerBlockEntityType(
                new Identifier(Jme.MOD_ID, "railroad_crossing_controller"),
                BlockRailroadCrossingController.BlockEntity::new,
                RAILROAD_CROSSING_CONTROLLER_BLOCK::get
        );

        // The arm of a left gate swings to the left of the road in front of it, a right gate's to the right.
        CROSSING_GATE_LEFT_BLOCK = registry.registerBlockWithBlockItem(
                new Identifier(Jme.MOD_ID, "crossing_gate_left"),
                () -> new Block(new BlockCrossingGate(false)),
                ModItemGroups.JME_TAB
        );
        CROSSING_GATE_RIGHT_BLOCK = registry.registerBlockWithBlockItem(
                new Identifier(Jme.MOD_ID, "crossing_gate_right"),
                () -> new Block(new BlockCrossingGate(true)),
                ModItemGroups.JME_TAB
        );
        CROSSING_GATE_BLOCK_ENTITY = registry.registerBlockEntityType(
                new Identifier(Jme.MOD_ID, "crossing_gate"),
                BlockCrossingGate.BlockEntity::new,
                CROSSING_GATE_LEFT_BLOCK::get,
                CROSSING_GATE_RIGHT_BLOCK::get
        );

        // Train light signals: they show the state of MTR's signal blocks ahead of them (see BlockMagicSignal).
        for (final BlockMagicSignal.Type type : BlockMagicSignal.Type.values()) {
            MAGIC_SIGNAL_BLOCKS.put(type, registry.registerBlockWithBlockItem(
                    new Identifier(Jme.MOD_ID, type.id),
                    () -> new Block(new BlockMagicSignal(type)),
                    ModItemGroups.JME_TAB
            ));
        }
        MAGIC_SIGNAL_BLOCK_ENTITY = registry.registerBlockEntityType(
                new Identifier(Jme.MOD_ID, "magic_signal"),
                BlockMagicSignal.BlockEntity::new,
                MAGIC_SIGNAL_BLOCKS.get(BlockMagicSignal.Type.PT4)::get,
                MAGIC_SIGNAL_BLOCKS.get(BlockMagicSignal.Type.PT4_HEAD)::get,
                MAGIC_SIGNAL_BLOCKS.get(BlockMagicSignal.Type.DE_MAIN)::get,
                MAGIC_SIGNAL_BLOCKS.get(BlockMagicSignal.Type.DE_BLOCK)::get,
                MAGIC_SIGNAL_BLOCKS.get(BlockMagicSignal.Type.DE_DISTANT)::get
        );
        // The German signals' mast, stacked block by block under a German signal head (see BlockMagicSignalPole).
        MAGIC_SIGNAL_POLE_DE_BLOCK = registry.registerBlockWithBlockItem(
                new Identifier(Jme.MOD_ID, "signal_de_pole"),
                () -> new Block(new BlockMagicSignalPole()),
                ModItemGroups.JME_TAB
        );
        MAGIC_SIGNAL_POLE_BLOCK_ENTITY = registry.registerBlockEntityType(
                new Identifier(Jme.MOD_ID, "magic_signal_pole"),
                BlockMagicSignalPole.BlockEntity::new,
                MAGIC_SIGNAL_POLE_DE_BLOCK::get
        );

        // Car stop markers: where trains of a given length stop at a platform (see BlockCarStopMarker). The British board,
        // the Dutch Intercity and Sprinter diamonds, the French stopping board (TT, car counts, TGV) and the German Ne 5 H.
        CAR_STOP_MARKER_BLOCK = registry.registerBlockWithBlockItem(
                new Identifier(Jme.MOD_ID, "car_stop_marker"),
                () -> new Block(new BlockCarStopMarker(CarStopMarkerRegistry.Style.UK)),
                ModItemGroups.JME_TAB
        );
        CAR_STOP_MARKER_NL_IC_BLOCK = registry.registerBlockWithBlockItem(
                new Identifier(Jme.MOD_ID, "car_stop_marker_nl_ic"),
                () -> new Block(new BlockCarStopMarker(CarStopMarkerRegistry.Style.NL_INTERCITY)),
                ModItemGroups.JME_TAB
        );
        CAR_STOP_MARKER_NL_SPRINTER_BLOCK = registry.registerBlockWithBlockItem(
                new Identifier(Jme.MOD_ID, "car_stop_marker_nl_sprinter"),
                () -> new Block(new BlockCarStopMarker(CarStopMarkerRegistry.Style.NL_SPRINTER)),
                ModItemGroups.JME_TAB
        );
        CAR_STOP_MARKER_FR_BLOCK = registry.registerBlockWithBlockItem(
                new Identifier(Jme.MOD_ID, "car_stop_marker_fr"),
                () -> new Block(new BlockCarStopMarker(CarStopMarkerRegistry.Style.FR)),
                ModItemGroups.JME_TAB
        );
        CAR_STOP_MARKER_DE_BLOCK = registry.registerBlockWithBlockItem(
                new Identifier(Jme.MOD_ID, "car_stop_marker_de"),
                () -> new Block(new BlockCarStopMarkerGerman()),
                ModItemGroups.JME_TAB
        );
        // The other Ne 5 board: a black H on white with a black border.
        CAR_STOP_MARKER_DE_WHITE_BLOCK = registry.registerBlockWithBlockItem(
                new Identifier(Jme.MOD_ID, "car_stop_marker_de_white"),
                () -> new Block(new BlockCarStopMarkerGerman()),
                ModItemGroups.JME_TAB
        );
        CAR_STOP_MARKER_BLOCK_ENTITY = registry.registerBlockEntityType(
                new Identifier(Jme.MOD_ID, "car_stop_marker"),
                BlockCarStopMarker.BlockEntity::new,
                CAR_STOP_MARKER_BLOCK::get,
                CAR_STOP_MARKER_NL_IC_BLOCK::get,
                CAR_STOP_MARKER_NL_SPRINTER_BLOCK::get,
                CAR_STOP_MARKER_FR_BLOCK::get,
                CAR_STOP_MARKER_DE_BLOCK::get,
                CAR_STOP_MARKER_DE_WHITE_BLOCK::get
        );
    }

    private static void registerPlatform(Registry registry, String id, boolean slab) {
        registry.registerBlockWithBlockItem(
                new Identifier(Jme.MOD_ID, id),
                slab
                        ? () -> new Block(new BlockPlatformSlab(BlockHelper.createBlockSettings(true, true).nonOpaque()))
                        : () -> new Block(new BlockPlatform(BlockHelper.createBlockSettings(true, true).nonOpaque(), false)),
                ModItemGroups.JME_TAB
        );
    }
}
