package com.sparbot;

import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.text.Text;

/** SparBot control panel (key J): level tabs, live sliders, target + server, start/stop. */
public class BotScreen extends Screen {
    private static final int BG = 0xE6101018;
    private static final int PANEL = 0xF0181826;
    private static final int ACCENT = 0xFF7C5CFF;
    private static final int ACCENT2 = 0xFF22D3EE;

    private record Def(String field, String label, double min, double max) {}

    private static final List<Def> DEFS = List.of(
            new Def("reactionMs", "Reaction (ms)", 0, 800),
            new Def("cps", "Max CPS", 1, 16),
            new Def("cooldownDiscipline", "Cooldown discipline", 0, 1),
            new Def("aimAccuracy", "Aim accuracy", 0, 1),
            new Def("aimJitterDeg", "Aim jitter (deg)", 0, 15),
            new Def("turnSpeedDeg", "Turn speed", 5, 120),
            new Def("reach", "Reach", 2, 3.5),
            new Def("strafeChance", "Strafe chance", 0, 1),
            new Def("jumpCritChance", "Crit chance", 0, 1),
            new Def("wTapChance", "W-tap chance", 0, 1));

    private static String selected = "pro";

    private TextFieldWidget targetField;
    private TextFieldWidget hostField;
    private ButtonWidget toggleBtn;
    private ButtonWidget toggleKeyBtn;
    private ButtonWidget menuKeyBtn;
    private int listening = 0; // 0 none, 1 toggle key, 2 menu key
    private int px, py, pw = 330, ph = 320;

    public BotScreen() {
        super(Text.literal("SparBot Control"));
    }

    private class FieldSlider extends SliderWidget {
        private final Def def;

        FieldSlider(int x, int y, int w, Def def) {
            super(x, y, w, 16, Text.empty(), norm(def));
            this.def = def;
            updateMessage();
        }

        private static double norm(Def d) {
            try {
                double v = ((Number) BotProfile.class.getField(d.field()).get(ConfigManager.get(selected))).doubleValue();
                return Math.max(0, Math.min(1, (v - d.min()) / (d.max() - d.min())));
            } catch (Exception e) {
                return 0.5;
            }
        }

        private double real() {
            return def.min() + value * (def.max() - def.min());
        }

        @Override
        protected void updateMessage() {
            setMessage(Text.literal(def.label() + ": " + String.format("%.2f", real())));
        }

        @Override
        protected void applyValue() {
            ConfigManager.setField(selected, def.field(), Double.toString(real()));
        }
    }

    @Override
    protected void init() {
        px = (this.width - pw) / 2;
        py = (this.height - ph) / 2;
        this.clearChildren();

        List<String> names = ConfigManager.names();
        int tabW = Math.min(76, (pw - 20) / Math.max(1, names.size()));
        for (int i = 0; i < names.size(); i++) {
            final String n = names.get(i);
            String shown = n.equals(selected) ? "> " + n.toUpperCase() : n;
            this.addDrawableChild(ButtonWidget.builder(Text.literal(shown), b -> {
                selected = n;
                init();
            }).dimensions(px + 10 + i * tabW, py + 28, tabW - 2, 18).build());
        }

        for (int i = 0; i < DEFS.size(); i++) {
            int col = i % 2, row = i / 2;
            this.addDrawableChild(new FieldSlider(px + 10 + col * 160, py + 54 + row * 20, 154, DEFS.get(i)));
        }

        targetField = new TextFieldWidget(this.textRenderer, px + 10, py + 166, 154, 18, Text.literal("Target"));
        targetField.setPlaceholder(Text.literal("Target player name"));
        targetField.setText(CoachBrain.targetName);
        targetField.setMaxLength(16);
        this.addDrawableChild(targetField);

        hostField = new TextFieldWidget(this.textRenderer, px + 170, py + 166, 150, 18, Text.literal("Server"));
        hostField.setPlaceholder(Text.literal("server:25565"));
        hostField.setMaxLength(100);
        this.addDrawableChild(hostField);

        toggleBtn = ButtonWidget.builder(label(), b -> {
            if (CoachBrain.isRunningOrPending()) {
                CoachBrain.stop();
                b.setMessage(label());
            } else {
                CoachBrain.start(targetField.getText(), selected);
                this.close(); // close the menu so the 3-second warning is visible
            }
        }).dimensions(px + 10, py + 192, 154, 20).build();
        this.addDrawableChild(toggleBtn);

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Join server"), b -> {
            String h = hostField.getText().trim();
            if (!ServerAddress.isValid(h)) return;
            MinecraftClient mc = MinecraftClient.getInstance();
            CoachBrain.start(targetField.getText(), selected);
            ConnectScreen.connect(new TitleScreen(), mc, ServerAddress.parse(h),
                    new ServerInfo("SparBot", h, ServerInfo.ServerType.OTHER), false, null);
        }).dimensions(px + 170, py + 192, 150, 20).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Spawn practice dummy"),
                b -> run("sparbot spawn " + selected)).dimensions(px + 10, py + 218, 154, 20).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Remove dummies"),
                b -> run("sparbot remove")).dimensions(px + 170, py + 218, 150, 20).build());

        toggleKeyBtn = ButtonWidget.builder(keyLabel("Start/Stop key", 1), b -> {
            listening = 1;
            b.setMessage(Text.literal("Press a key... (Esc = cancel)"));
        }).dimensions(px + 10, py + 244, 154, 20).build();
        this.addDrawableChild(toggleKeyBtn);

        menuKeyBtn = ButtonWidget.builder(keyLabel("Menu key", 2), b -> {
            listening = 2;
            b.setMessage(Text.literal("Press a key... (Esc = cancel)"));
        }).dimensions(px + 170, py + 244, 150, 20).build();
        this.addDrawableChild(menuKeyBtn);

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Reload config"), b -> {
            ConfigManager.load();
            init();
        }).dimensions(px + 10, py + 270, 154, 20).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Done"), b -> this.close())
                .dimensions(px + 170, py + 270, 150, 20).build());
    }

    private Text keyLabel(String name, int which) {
        net.minecraft.client.option.KeyBinding kb = which == 1 ? SparBotClient.TOGGLE_COACH : SparBotClient.OPEN_MENU;
        return Text.literal(name + ": " + kb.getBoundKeyLocalizedText().getString());
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (listening != 0) {
            if (keyCode != org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) {
                net.minecraft.client.option.KeyBinding kb =
                        listening == 1 ? SparBotClient.TOGGLE_COACH : SparBotClient.OPEN_MENU;
                kb.setBoundKey(net.minecraft.client.util.InputUtil.fromKeyCode(keyCode, scanCode));
                net.minecraft.client.option.KeyBinding.updateKeysByCode();
                if (this.client != null) this.client.options.write();
            }
            listening = 0;
            toggleKeyBtn.setMessage(keyLabel("Start/Stop key", 1));
            menuKeyBtn.setMessage(keyLabel("Menu key", 2));
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private Text label() {
        return Text.literal(CoachBrain.isRunningOrPending() ? "Stop coaching" : "Start coaching (3s warning)");
    }

    private void run(String command) {
        if (this.client == null) return;
        ClientPlayNetworkHandler h = this.client.getNetworkHandler();
        if (h != null) h.sendChatCommand(command);
    }

    @Override
    public void render(DrawContext g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, this.width, this.height, BG);
        g.fillGradient(px - 2, py - 2, px + pw + 2, py + ph + 2, ACCENT, ACCENT2);
        g.fill(px, py, px + pw, py + ph, PANEL);
        g.fill(px, py, px + pw, py + 22, 0xFF22223A);
        g.drawTextWithShadow(this.textRenderer, "SparBot  |  Training Control", px + 10, py + 7, 0xFFFFFFFF);
        String state = CoachBrain.active ? "ACTIVE -> " + CoachBrain.targetName : "idle";
        g.drawTextWithShadow(this.textRenderer, state,
                px + pw - 10 - this.textRenderer.getWidth(state), py + 7,
                CoachBrain.active ? 0xFF4ADE80 : 0xFF9CA3AF);
        g.drawTextWithShadow(this.textRenderer, "Target player", px + 10, py + 154, 0xFFB4B4C8);
        g.drawTextWithShadow(this.textRenderer, "Server (for Join)", px + 170, py + 154, 0xFFB4B4C8);
        g.drawTextWithShadow(this.textRenderer, "Level: " + selected.toUpperCase()
                + "   (changes save instantly)", px + 10, py + 298, 0xFF8B8BA7);
        super.render(g, mouseX, mouseY, delta);
    }

    @Override
    public void close() {
        ConfigManager.save();
        super.close();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
