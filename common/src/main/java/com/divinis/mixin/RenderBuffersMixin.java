package com.divinis.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.divinis.client.Glints;

import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.RenderType;

/**
 * The coloured glints (client.Glints) get fixed buffers as Minecraft's glints do: a glint is written together with the
 * item under it, which only works when neither shares the one common buffer.
 */
@Mixin(RenderBuffers.class)
public abstract class RenderBuffersMixin {
    @Inject(method = "put", at = @At("TAIL"))
    private static void divinis$glints(Object2ObjectLinkedOpenHashMap<RenderType, ByteBufferBuilder> map, RenderType type, CallbackInfo ci) {
        Glints.vanilla = true;
        try {
            if (type != RenderType.glint()) return;
        } finally {
            Glints.vanilla = false;
        }
        for (RenderType ours : Glints.all()) map.putIfAbsent(ours, new ByteBufferBuilder(ours.bufferSize()));
    }
}
