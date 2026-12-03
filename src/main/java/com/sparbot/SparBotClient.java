package com.sparbot;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.entity.ZombieEntityRenderer;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

public class SparBotClient implements ClientModInitializer {
    public static KeyBinding OPEN_MENU;
    public static KeyBinding TOGGLE_COACH;

    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(SparBotMod.BOT_TYPE, ZombieEntityRenderer::new);
        ConfigManager.load();
        ControlServer.start();

        OPEN_MENU = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.sparbot.open", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_J, "category.sparbot"));
        TOGGLE_COACH = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.sparbot.toggle", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_K, "category.sparbot"));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (OPEN_MENU.wasPressed()) {
                if (client.currentScreen == null) client.setScreen(new BotScreen());
            }
            while (TOGGLE_COACH.wasPressed()) {
                if (CoachBrain.isRunningOrPending()) CoachBrain.stop();
                else CoachBrain.start(CoachBrain.targetName, CoachBrain.level);
            }
            CoachBrain.tick(client);
        });

        HudRenderCallback.EVENT.register((g, tickCounter) -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.player == null) return;
            int w = g.getScaledWindowWidth();
            String key = TOGGLE_COACH.getBoundKeyLocalizedText().getString();
            if (CoachBrain.countdown > 0) {
                int cy = g.getScaledWindowHeight() / 3;
                g.fill(w / 2 - 170, cy - 8, w / 2 + 170, cy + 46, 0xDD000000);
                g.fill(w / 2 - 170, cy - 8, w / 2 + 170, cy - 6, 0xFFFFC107);
                g.drawCenteredTextWithShadow(mc.textRenderer,
                        "WARNING: your player will move BY ITSELF in " + CoachBrain.secondsLeft(),
                        w / 2, cy, 0xFFFFC107);
                g.drawCenteredTextWithShadow(mc.textRenderer,
                        "You will NOT be in control until you press the stop key [" + key + "]",
                        w / 2, cy + 14, 0xFFFFFFFF);
                g.drawCenteredTextWithShadow(mc.textRenderer,
                        "Press [" + key + "] now to cancel",
                        w / 2, cy + 28, 0xFF9CA3AF);
            } else if (CoachBrain.active) {
                String t = "SparBot ACTIVE - press [" + key + "] to STOP";
                int tw = mc.textRenderer.getWidth(t);
                g.fill(w / 2 - tw / 2 - 6, 4, w / 2 + tw / 2 + 6, 20, 0xCC8B0000);
                g.drawCenteredTextWithShadow(mc.textRenderer, t, w / 2, 8, 0xFFFFFFFF);
            }
        });
    }
}
