package net.krona.politicsmod.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.krona.politicsmod.Politicsmod;
import net.krona.politicsmod.block.entity.PrintingPressEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;

import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The moving parts of the printing press: the platen with its screw goes down onto the sheet and back while the bar
 * turns, as long as the press is paid for. The parts and their texture layout are read from the item model, which
 * holds the whole press; the block model holds only the frame.
 */
public class PrintingPressRenderer implements BlockEntityRenderer<PrintingPressEntity> {

    private static final ResourceLocation MODEL = ResourceLocation.fromNamespaceAndPath(Politicsmod.MODID, "models/item/printing_press.json");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(Politicsmod.MODID, "block/printing_press");
    private static final Set<String> MOVING = Set.of("platen", "screw", "bar");
    /** One stroke, ticks; how far the platen goes down, model pixels; how far the bar turns, degrees. */
    private static final float CYCLE = 60f, STROKE = 2.5f, TURN = 180f;

    private record Face(String dir, float u1, float v1, float u2, float v2) {
    }

    private record Part(String name, float[] from, float[] to, List<Face> faces) {
    }

    private static List<Part> parts;

    public PrintingPressRenderer(BlockEntityRendererProvider.Context context) {
    }

    private static List<Part> parts() {
        if (parts != null) return parts;
        List<Part> list = new ArrayList<>();
        try (Reader reader = Minecraft.getInstance().getResourceManager().openAsReader(MODEL)) {
            JsonObject model = JsonParser.parseReader(reader).getAsJsonObject();
            for (JsonElement el : model.getAsJsonArray("elements")) {
                JsonObject e = el.getAsJsonObject();
                if (!e.has("name") || !MOVING.contains(e.get("name").getAsString())) continue;
                List<Face> faces = new ArrayList<>();
                for (var f : e.getAsJsonObject("faces").entrySet()) {
                    JsonArray uv = f.getValue().getAsJsonObject().getAsJsonArray("uv");
                    faces.add(new Face(f.getKey(), uv.get(0).getAsFloat(), uv.get(1).getAsFloat(), uv.get(2).getAsFloat(), uv.get(3).getAsFloat()));
                }
                list.add(new Part(e.get("name").getAsString(), vec(e.getAsJsonArray("from")), vec(e.getAsJsonArray("to")), faces));
            }
        } catch (Exception ex) {
            Politicsmod.LOGGER.warn("Printing press parts not loaded: {}", ex.getMessage());
        }
        parts = list;
        return list;
    }

    private static float[] vec(JsonArray a) {
        return new float[]{a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat()};
    }

    /** 0 at rest, 1 pressed: down quickly, hold, up slowly, rest. */
    private static float stroke(float t) {
        float p = (t % CYCLE) / CYCLE;
        if (p < 0.25f) return ease(p / 0.25f);
        if (p < 0.4f) return 1f;
        if (p < 0.75f) return 1f - ease((p - 0.4f) / 0.35f);
        return 0f;
    }

    private static float ease(float x) {
        return x * x * (3 - 2 * x);
    }

    @Override
    public void render(PrintingPressEntity press, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        float f = 0;
        if (press.active() && press.getLevel() != null) {
            // Presses side by side do not move in step
            f = stroke(press.getLevel().getGameTime() + partialTick + (press.getBlockPos().asLong() & 31));
        }
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(TEXTURE);
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutout(TextureAtlas.LOCATION_BLOCKS));
        for (Part part : parts()) {
            pose.pushPose();
            if (part.name.equals("bar")) {
                pose.translate(0.5, 0, 0.5);
                pose.mulPose(Axis.YP.rotationDegrees(f * TURN));
                pose.translate(-0.5, 0, -0.5);
            } else {
                pose.translate(0, -f * STROKE / 16f, 0);
            }
            cube(pose.last(), out, sprite, part, light);
            pose.popPose();
        }
    }

    private static void cube(PoseStack.Pose pose, VertexConsumer out, TextureAtlasSprite sprite, Part p, int light) {
        float x1 = p.from[0] / 16f, y1 = p.from[1] / 16f, z1 = p.from[2] / 16f;
        float x2 = p.to[0] / 16f, y2 = p.to[1] / 16f, z2 = p.to[2] / 16f;
        for (Face f : p.faces) {
            // Corners top-left, bottom-left, bottom-right, top-right as seen from outside (as in block models)
            float[][] c = switch (f.dir) {
                case "north" -> new float[][]{{x2, y2, z1}, {x2, y1, z1}, {x1, y1, z1}, {x1, y2, z1}};
                case "south" -> new float[][]{{x1, y2, z2}, {x1, y1, z2}, {x2, y1, z2}, {x2, y2, z2}};
                case "west" -> new float[][]{{x1, y2, z1}, {x1, y1, z1}, {x1, y1, z2}, {x1, y2, z2}};
                case "east" -> new float[][]{{x2, y2, z2}, {x2, y1, z2}, {x2, y1, z1}, {x2, y2, z1}};
                case "up" -> new float[][]{{x1, y2, z1}, {x1, y2, z2}, {x2, y2, z2}, {x2, y2, z1}};
                default -> new float[][]{{x1, y1, z2}, {x1, y1, z1}, {x2, y1, z1}, {x2, y1, z2}};
            };
            float[] n = switch (f.dir) {
                case "north" -> new float[]{0, 0, -1};
                case "south" -> new float[]{0, 0, 1};
                case "west" -> new float[]{-1, 0, 0};
                case "east" -> new float[]{1, 0, 0};
                case "up" -> new float[]{0, 1, 0};
                default -> new float[]{0, -1, 0};
            };
            float u1 = sprite.getU(f.u1 / 16f), u2 = sprite.getU(f.u2 / 16f);
            float v1 = sprite.getV(f.v1 / 16f), v2 = sprite.getV(f.v2 / 16f);
            float[][] uv = {{u1, v1}, {u1, v2}, {u2, v2}, {u2, v1}};
            for (int i = 0; i < 4; i++) {
                out.addVertex(pose, c[i][0], c[i][1], c[i][2]).setColor(255, 255, 255, 255).setUv(uv[i][0], uv[i][1])
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, n[0], n[1], n[2]);
            }
        }
    }
}
