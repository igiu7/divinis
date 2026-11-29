package com.divinis.net;

import com.divinis.Divinis;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** The flame wings (skill.Wings): the key, and whose wings are out. */
public final class WingsPayloads {
    private WingsPayloads() {}

    /** Client -> server: the wings key was pressed. */
    public record Toggle() implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<Toggle> TYPE =
                new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Divinis.MODID, "wings_toggle"));
        public static final StreamCodec<ByteBuf, Toggle> CODEC = StreamCodec.unit(new Toggle());

        @Override
        public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Server -> the player and everyone who sees them: their wings are out, or put away (client.WingsClient); instant
     * when they were out already (the player just came into view).
     */
    public record State(int entity, boolean out, boolean instant) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<State> TYPE =
                new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Divinis.MODID, "wings_state"));
        public static final StreamCodec<ByteBuf, State> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, State::entity,
                ByteBufCodecs.BOOL, State::out,
                ByteBufCodecs.BOOL, State::instant,
                State::new);

        @Override
        public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
