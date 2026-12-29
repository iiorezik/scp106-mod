package ru.scp106.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.util.Identifier;
import ru.scp106.ScarePayload;
import ru.scp106.Scp106Mod;

public class Scp106Client implements ClientModInitializer {
    private static final Identifier FACE = Scp106Mod.id("textures/gui/jumpscare.png");
    private static int flash;

    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(Scp106Mod.SCP106, Scp106Renderer::new);
        BlockRenderLayerMap.INSTANCE.putBlock(Scp106Mod.PORTAL, RenderLayer.getCutout());

        ClientPlayNetworking.registerGlobalReceiver(ScarePayload.ID, (payload, context) -> {
            if (payload.type() == 1) {
                context.client().setScreen(new JumpscareScreen(payload.ticks()));
            } else {
                flash = payload.ticks();
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (flash > 0) {
                flash--;
            }
        });
        HudRenderCallback.EVENT.register((context, tickCounter) -> {
            if (flash > 0) {
                drawFace(context, 1.0F, 0, 0);
            }
        });
    }

    static void drawFace(DrawContext context, float scale, int shakeX, int shakeY) {
        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();
        context.fill(0, 0, width, height, 0xFF000000);
        int size = (int) (height * scale);
        context.drawTexture(RenderLayer::getGuiTextured, FACE,
                (width - size) / 2 + shakeX, (height - size) / 2 + shakeY,
                0.0F, 0.0F, size, size, size, size);
    }
}
