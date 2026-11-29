package com.divinis.registry;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import com.divinis.platform.registry.DeferredBlock;
import com.divinis.platform.registry.DeferredItem;

/**
 * The Arcane Enchanting Table: medieval fantasy, black stone with violet - a plinth of black bricks, a carved body
 * with glowing runes, four pillars crowned with violet crystals, a magic circle on top and an open book on a rest
 * (model from Blender: tools/models/build_enchanting_table.py). Placed with the book towards the one placing it. Used,
 * it opens the enchanting screen (enchanting.Enchanting).
 */
public class ArcaneEnchantingTable extends HorizontalDirectionalBlock {
    public static final MapCodec<ArcaneEnchantingTable> CODEC = simpleCodec(ArcaneEnchantingTable::new);
    // the plinth, the body and the slab (the pillars, crystals and book stand a little above)
    private static final VoxelShape SHAPE = Shapes.or(Block.box(0, 0, 0, 16, 3, 16), Block.box(1, 3, 1, 15, 12, 15),
            Block.box(5, 12, 5, 11, 14, 11));

    public static final DeferredBlock<ArcaneEnchantingTable> BLOCK = ModBlocks.BLOCKS.register("arcane_enchanting_table",
            () -> new ArcaneEnchantingTable(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLACK)
                    .strength(5.0F, 1200.0F)
                    .requiresCorrectToolForDrops()
                    .sound(SoundType.DEEPSLATE_BRICKS)
                    .lightLevel(s -> 7)
                    .noOcclusion()));
    public static final DeferredItem<BlockItem> ITEM = ModBlocks.ITEMS.register("arcane_enchanting_table",
            () -> new BlockItem(BLOCK.get(), new Item.Properties().rarity(Rarity.EPIC)));

    public ArcaneEnchantingTable(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, net.minecraft.core.Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    /** The book faces the one placing it. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    /** Used: its screen opens (enchanting.Enchanting, client.gui.EnchantingScreen). */
    @Override
    protected net.minecraft.world.InteractionResult useWithoutItem(BlockState state, net.minecraft.world.level.Level level, BlockPos pos,
            net.minecraft.world.entity.player.Player player, net.minecraft.world.phys.BlockHitResult hit) {
        if (player instanceof net.minecraft.server.level.ServerPlayer sp) {
            com.divinis.platform.net.PacketDistributor.sendToPlayer(sp, new com.divinis.net.EnchantPayloads.Open(pos));
        }
        return net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Loads the class, so the table is in the registers before they are registered. */
    public static void init() {}
}
