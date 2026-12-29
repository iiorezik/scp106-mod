package ru.scp106.client;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import ru.scp106.Scp106Entity;
import ru.scp106.Scp106Mod;

public class Scp106Renderer extends EntityRenderer<Scp106Entity, Scp106RenderState> {
    private static final Identifier SKIN = Scp106Mod.id("textures/entity/scp106.png");
    private static final Identifier EYES = Scp106Mod.id("textures/entity/scp106_eyes.png");
    private static final Identifier PORTAL = Scp106Mod.id("textures/entity/portal.png");
    private static final int FULL_BRIGHT = 0xF000F0;

    private float[] posed;

    public Scp106Renderer(EntityRendererFactory.Context context) {
        super(context);
    }

    @Override
    public Scp106RenderState createRenderState() {
        return new Scp106RenderState();
    }

    @Override
    public void updateRenderState(Scp106Entity entity, Scp106RenderState state, float tickDelta) {
        super.updateRenderState(entity, state, tickDelta);
        state.state = entity.getState();
        state.stateAge = entity.age - entity.stateStart + tickDelta;
        state.yaw = MathHelper.lerpAngleDegrees(tickDelta, entity.prevBodyYaw, entity.bodyYaw);
        double dx = entity.getX() - entity.prevX;
        double dz = entity.getZ() - entity.prevZ;
        state.moving = dx * dx + dz * dz > 0.0004;
    }

    @Override
    public void render(Scp106RenderState state, MatrixStack matrices, VertexConsumerProvider consumers, int light) {
        Mesh mesh = Mesh.get();
        if (posed == null) {
            posed = new float[mesh.vertexCount * 6];
        }
        int anim;
        float frame;
        float portal = 0.0F;
        if (state.state == Scp106Entity.EMERGING) {
            float progress = Math.min(1.0F, state.stateAge / Scp106Entity.EMERGE_TICKS);
            anim = Mesh.RISE;
            frame = progress * (mesh.anims[anim].length - 1);
            portal = Math.min(1.0F, Math.min(progress * 6.0F, (1.0F - progress) * 6.0F));
        } else if (state.state == Scp106Entity.SINKING) {
            float progress = Math.min(1.0F, state.stateAge / Scp106Entity.SINK_TICKS);
            anim = Mesh.RISE;
            frame = (1.0F - progress) * (mesh.anims[anim].length - 1);
            portal = Math.min(1.0F, progress * 6.0F);
        } else {
            anim = state.moving ? Mesh.WALK : Mesh.IDLE;
            frame = (state.age * (state.moving ? 0.85F : 1.0F)) % (mesh.anims[anim].length - 1);
        }
        mesh.pose(anim, frame, posed);

        matrices.push();
        if (portal > 0.0F) {
            drawPortal(matrices, consumers.getBuffer(RenderLayer.getEntityCutoutNoCull(PORTAL)), 1.4F * portal, light);
        }
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-state.yaw));
        drawMesh(mesh, matrices, consumers.getBuffer(RenderLayer.getEntityCutoutNoCull(SKIN)), light);
        drawMesh(mesh, matrices, consumers.getBuffer(RenderLayer.getEyes(EYES)), FULL_BRIGHT);
        matrices.pop();
        super.render(state, matrices, consumers, light);
    }

    private void drawMesh(Mesh mesh, MatrixStack matrices, VertexConsumer buffer, int light) {
        MatrixStack.Entry entry = matrices.peek();
        int[] tri = mesh.triangles;
        for (int i = 0; i < tri.length; i += 3) {
            // слои сущностей рисуют четырёхугольники, поэтому третья вершина повторяется
            emit(mesh, buffer, entry, tri[i], light);
            emit(mesh, buffer, entry, tri[i + 1], light);
            emit(mesh, buffer, entry, tri[i + 2], light);
            emit(mesh, buffer, entry, tri[i + 2], light);
        }
    }

    private void emit(Mesh mesh, VertexConsumer buffer, MatrixStack.Entry entry, int v, int light) {
        int p = v * 6;
        int d = v * 8;
        buffer.vertex(entry, posed[p], posed[p + 1], posed[p + 2])
                .color(0xFFFFFFFF)
                .texture(mesh.data[d + 6], mesh.data[d + 7])
                .overlay(OverlayTexture.DEFAULT_UV)
                .light(light)
                .normal(entry, posed[p + 3], posed[p + 4], posed[p + 5]);
    }

    private static void drawPortal(MatrixStack matrices, VertexConsumer buffer, float r, int light) {
        MatrixStack.Entry entry = matrices.peek();
        float[][] corners = {{-r, -r, 0, 0}, {-r, r, 0, 1}, {r, r, 1, 1}, {r, -r, 1, 0}};
        for (float[] c : corners) {
            buffer.vertex(entry, c[0], 0.03F, c[1])
                    .color(0xFFFFFFFF)
                    .texture(c[2], c[3])
                    .overlay(OverlayTexture.DEFAULT_UV)
                    .light(light)
                    .normal(entry, 0.0F, 1.0F, 0.0F);
        }
    }
}
