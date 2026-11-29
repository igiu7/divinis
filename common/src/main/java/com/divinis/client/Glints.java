package com.divinis.client;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.divinis.Divinis;
import com.divinis.enchanting.Enchanting;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/**
 * The glint of an item enchanted high at the Arcane Enchanting Table (enchanting.Enchanting): blue from +6, gold from
 * +8, red at +10 (textures/misc/glint_<colour>_*.png, from tools/build_glints.py). Each is a copy of Minecraft's own
 * glint render types with its own texture. Which one a glint is drawn with is decided when it is asked for: the item
 * whose glint is drawn has just been asked whether it shines (mixin.ItemStackMixin keeps its level), and
 * Minecraft's glint types give ours instead (mixin.RenderTypeMixin); ours have buffers of their own as the glints do
 * (mixin.RenderBuffersMixin).
 */
public final class Glints extends RenderType {
    public static final int GLINT = 0, GLINT_TRANSLUCENT = 1, ENTITY = 2, ENTITY_DIRECT = 3, ARMOR = 4;
    private static final String[] COLOURS = {"blue", "gold", "red"};
    private static final RenderType[][] TYPES = new RenderType[COLOURS.length][5];
    /** set while Minecraft's own glint types are being asked for (not ours) */
    public static boolean vanilla;

    static {
        for (int c = 0; c < COLOURS.length; c++) {
            ResourceLocation item = tex(COLOURS[c], "item"), entity = tex(COLOURS[c], "entity");
            String n = "divinis_glint_" + COLOURS[c];
            TYPES[c][GLINT] = create(n, DefaultVertexFormat.POSITION_TEX, VertexFormat.Mode.QUADS, 1536, CompositeState.builder()
                    .setShaderState(RENDERTYPE_GLINT_SHADER).setTextureState(new TextureStateShard(item, true, false))
                    .setWriteMaskState(COLOR_WRITE).setCullState(NO_CULL).setDepthTestState(EQUAL_DEPTH_TEST)
                    .setTransparencyState(GLINT_TRANSPARENCY).setTexturingState(GLINT_TEXTURING).createCompositeState(false));
            TYPES[c][GLINT_TRANSLUCENT] = create(n + "_translucent", DefaultVertexFormat.POSITION_TEX, VertexFormat.Mode.QUADS, 1536,
                    CompositeState.builder().setShaderState(RENDERTYPE_GLINT_TRANSLUCENT_SHADER).setTextureState(new TextureStateShard(item, true, false))
                            .setWriteMaskState(COLOR_WRITE).setCullState(NO_CULL).setDepthTestState(EQUAL_DEPTH_TEST)
                            .setTransparencyState(GLINT_TRANSPARENCY).setTexturingState(GLINT_TEXTURING).setOutputState(ITEM_ENTITY_TARGET)
                            .createCompositeState(false));
            TYPES[c][ENTITY] = create(n + "_entity", DefaultVertexFormat.POSITION_TEX, VertexFormat.Mode.QUADS, 1536, CompositeState.builder()
                    .setShaderState(RENDERTYPE_ENTITY_GLINT_SHADER).setTextureState(new TextureStateShard(entity, true, false))
                    .setWriteMaskState(COLOR_WRITE).setCullState(NO_CULL).setDepthTestState(EQUAL_DEPTH_TEST)
                    .setTransparencyState(GLINT_TRANSPARENCY).setOutputState(ITEM_ENTITY_TARGET).setTexturingState(ENTITY_GLINT_TEXTURING)
                    .createCompositeState(false));
            TYPES[c][ENTITY_DIRECT] = create(n + "_entity_direct", DefaultVertexFormat.POSITION_TEX, VertexFormat.Mode.QUADS, 1536,
                    CompositeState.builder().setShaderState(RENDERTYPE_ENTITY_GLINT_DIRECT_SHADER).setTextureState(new TextureStateShard(entity, true, false))
                            .setWriteMaskState(COLOR_WRITE).setCullState(NO_CULL).setDepthTestState(EQUAL_DEPTH_TEST)
                            .setTransparencyState(GLINT_TRANSPARENCY).setTexturingState(ENTITY_GLINT_TEXTURING).createCompositeState(false));
            TYPES[c][ARMOR] = create(n + "_armor", DefaultVertexFormat.POSITION_TEX, VertexFormat.Mode.QUADS, 1536, CompositeState.builder()
                    .setShaderState(RENDERTYPE_ARMOR_ENTITY_GLINT_SHADER).setTextureState(new TextureStateShard(entity, true, false))
                    .setWriteMaskState(COLOR_WRITE).setCullState(NO_CULL).setDepthTestState(EQUAL_DEPTH_TEST)
                    .setTransparencyState(GLINT_TRANSPARENCY).setTexturingState(ENTITY_GLINT_TEXTURING).setLayeringState(VIEW_OFFSET_Z_LAYERING)
                    .createCompositeState(false));
        }
    }

    private Glints() {
        super("divinis_glints", DefaultVertexFormat.POSITION, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
    }

    private static ResourceLocation tex(String colour, String kind) {
        return ResourceLocation.fromNamespaceAndPath(Divinis.MODID, "textures/misc/glint_" + colour + "_" + kind + ".png");
    }

    /** The glint type of this kind for the item whose glint is being drawn, or null for Minecraft's own. */
    public static RenderType pick(int kind) {
        if (vanilla) return null;
        int level = Enchanting.FOIL_LEVEL.get()[0];
        int c = level >= 10 ? 2 : level >= 8 ? 1 : level >= Enchanting.GLINT_FROM ? 0 : -1;
        return c < 0 ? null : TYPES[c][kind];
    }

    /** All of them (they get fixed buffers). */
    public static List<RenderType> all() {
        List<RenderType> out = new ArrayList<>();
        for (RenderType[] colour : TYPES) out.addAll(List.of(colour));
        return out;
    }
}
