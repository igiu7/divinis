package com.divinis.net;

import com.divinis.Divinis;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Enchanting at the Arcane Enchanting Table (enchanting.Enchanting, client.gui.EnchantingScreen). */
public final class EnchantPayloads {
    private EnchantPayloads() {}

    /** Server -> client: the player used the table at pos, open its screen. */
    public record Open(BlockPos pos) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<Open> TYPE =
                new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Divinis.MODID, "enchant_open"));
        public static final StreamCodec<ByteBuf, Open> CODEC = BlockPos.STREAM_CODEC.map(Open::new, Open::pos);

        @Override
        public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client -> server: enchant the item in this inventory slot with the stone in that one, at the table at pos. */
    public record Enchant(BlockPos pos, int itemSlot, int stoneSlot) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<Enchant> TYPE =
                new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Divinis.MODID, "enchant_try"));
        public static final StreamCodec<ByteBuf, Enchant> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Enchant::pos,
                ByteBufCodecs.VAR_INT, Enchant::itemSlot,
                ByteBufCodecs.VAR_INT, Enchant::stoneSlot,
                Enchant::new);

        @Override
        public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Server -> client: how the try went - the item (in that slot) went from one level to another. */
    public record Result(boolean success, int from, int to, int itemSlot) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<Result> TYPE =
                new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Divinis.MODID, "enchant_result"));
        public static final StreamCodec<ByteBuf, Result> CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, Result::success,
                ByteBufCodecs.VAR_INT, Result::from,
                ByteBufCodecs.VAR_INT, Result::to,
                ByteBufCodecs.VAR_INT, Result::itemSlot,
                Result::new);

        @Override
        public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
