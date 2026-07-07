package com.example.examplemod.holy.client;

import com.example.examplemod.ExampleMod;
import com.example.examplemod.ghost.ModDataComponents;
import com.example.examplemod.holy.HolyThreadItem;
import com.example.examplemod.holy.HolyZone;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.List;

/**
 * Draws the Holy Thread lines:
 * <ul>
 *     <li>Active zones — the permanent white perimeter, corner 1→2→3→4→1.</li>
 *     <li>A live preview while the local player holds the Holy Thread mid-marking: the segments
 *         between corners already set, plus temporary line(s) tethered to the player's position that
 *         update every frame (after corner 3, also the closing line back to corner 1).</li>
 * </ul>
 *
 * The in-progress corners are read straight off the held stack's (network-synced) {@code HOLY_CORNERS}
 * component, so the preview needs no extra packets. Everything is floated at {@code Y+0.1}.
 */
@EventBusSubscriber(modid = ExampleMod.MODID, value = Dist.CLIENT)
public final class HolyThreadRenderer {
    private HolyThreadRenderer() {}

    private static final float LINE_Y_OFFSET = 0.1F;
    /** Where the tethered end attaches on the player — roughly hand/chest height. */
    private static final double HAND_HEIGHT = 1.0D;

    private static final float[] SOLID_WHITE = {1.0F, 1.0F, 1.0F, 1.0F};
    private static final float[] PREVIEW_CYAN = {0.75F, 1.0F, 1.0F, 1.0F};

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }

        LocalPlayer player = Minecraft.getInstance().player;
        List<HolyZone> zones = HolyZoneClient.zones();
        List<BlockPos> preview = heldCorners(player);
        if (zones.isEmpty() && preview == null) {
            return;
        }

        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z); // draw in absolute world coords

        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(RenderType.lines());
        Matrix4f matrix = pose.last().pose();

        for (HolyZone zone : zones) {
            List<BlockPos> c = zone.corners();
            for (int i = 0; i < c.size(); i++) {
                corner(vc, matrix, c.get(i), c.get((i + 1) % c.size()), SOLID_WHITE);
            }
        }

        if (preview != null) {
            drawPreview(vc, matrix, preview, player, event.getPartialTick().getGameTimeDeltaPartialTick(false));
        }

        buffers.endBatch(RenderType.lines());
        pose.popPose();
    }

    /** The 1–3 corners marked on the held Holy Thread, or null if not mid-marking. */
    @Nullable
    private static List<BlockPos> heldCorners(@Nullable LocalPlayer player) {
        if (player == null) {
            return null;
        }
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (stack.getItem() instanceof HolyThreadItem) {
                List<BlockPos> marks = stack.get(ModDataComponents.HOLY_CORNERS.get());
                if (marks != null && !marks.isEmpty() && marks.size() < HolyThreadItem.CORNERS) {
                    return marks;
                }
            }
        }
        return null;
    }

    private static void drawPreview(VertexConsumer vc, Matrix4f matrix, List<BlockPos> marks,
                                    LocalPlayer player, float partialTick) {
        int n = marks.size();

        // Solid segments between the corners already set.
        for (int i = 0; i < n - 1; i++) {
            corner(vc, matrix, marks.get(i), marks.get(i + 1), SOLID_WHITE);
        }

        // Tethered preview: last corner -> player, updating every frame.
        Vec3 hand = new Vec3(
                Mth.lerp(partialTick, player.xo, player.getX()),
                Mth.lerp(partialTick, player.yo, player.getY()) + HAND_HEIGHT,
                Mth.lerp(partialTick, player.zo, player.getZ()));
        line(vc, matrix, center(marks.get(n - 1)), hand, PREVIEW_CYAN);

        // After corner 3, also preview the closing edge player -> corner 1.
        if (n == HolyThreadItem.CORNERS - 1) {
            line(vc, matrix, hand, center(marks.get(0)), PREVIEW_CYAN);
        }
    }

    // ---- primitives --------------------------------------------------------

    private static Vec3 center(BlockPos pos) {
        return new Vec3(pos.getX() + 0.5D, pos.getY() + LINE_Y_OFFSET, pos.getZ() + 0.5D);
    }

    private static void corner(VertexConsumer vc, Matrix4f matrix, BlockPos a, BlockPos b, float[] color) {
        line(vc, matrix, center(a), center(b), color);
    }

    private static void line(VertexConsumer vc, Matrix4f matrix, Vec3 a, Vec3 b, float[] color) {
        float nx = (float) (b.x - a.x), ny = (float) (b.y - a.y), nz = (float) (b.z - a.z);
        float len = Mth.sqrt(nx * nx + ny * ny + nz * nz);
        if (len > 1.0E-4F) {
            nx /= len; ny /= len; nz /= len;
        }
        vc.addVertex(matrix, (float) a.x, (float) a.y, (float) a.z)
                .setColor(color[0], color[1], color[2], color[3]).setNormal(nx, ny, nz);
        vc.addVertex(matrix, (float) b.x, (float) b.y, (float) b.z)
                .setColor(color[0], color[1], color[2], color[3]).setNormal(nx, ny, nz);
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        HolyZoneClient.clear();
    }
}
