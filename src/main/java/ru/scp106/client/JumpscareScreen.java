package ru.scp106.client;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

public class JumpscareScreen extends Screen {
    private final int duration;
    private int age;

    public JumpscareScreen(int duration) {
        super(Text.literal("SCP-106"));
        this.duration = duration;
    }

    @Override
    public void tick() {
        if (++age >= duration && client != null) {
            client.setScreen(null);
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        float time = age + delta;
        float scale = 0.9F + Math.min(time / 6.0F, 1.0F) * 0.7F + time * 0.006F;
        int shakeX = (int) (Math.sin(time * 9.1) * 7);
        int shakeY = (int) (Math.cos(time * 7.3) * 6);
        Scp106Client.drawFace(context, scale, shakeX, shakeY);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
