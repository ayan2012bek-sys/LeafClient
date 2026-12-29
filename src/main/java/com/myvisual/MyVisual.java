package com.myvisual;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

public class MyVisual implements ClientModInitializer {
    static final String[] TABS = {"Визуал", "HUD", "PvP", "FPS"};
    static final String[] COLOR_NAMES = {"Зелёный", "Голубой", "Красный", "Жёлтый", "Розовый", "Белый"};
    static final int[] COLORS = {0xFF55FF66, 0xFF33FFFF, 0xFFFF3333, 0xFFFFDD33, 0xFFFF66CC, 0xFFFFFFFF};
    static final List<Module> MODULES = new ArrayList<>();

    static class Setting {
        final String id, name;
        final String[] options;
        int value;

        Setting(String id, String name, int def, String... options) {
            this.id = id;
            this.name = name;
            this.value = def;
            this.options = options;
        }
    }

    static class Module {
        final String id, name;
        final int tab;
        final Setting[] settings;
        boolean on;
        // x, y = -1: место по умолчанию; w = 0: сейчас не нарисован
        int x = -1, y = -1, w, h;

        Module(String id, String name, int tab, boolean on, Setting... settings) {
            this.id = id;
            this.name = name;
            this.tab = tab;
            this.on = on;
            this.settings = settings;
            MODULES.add(this);
        }
    }

    static Setting color(int def) {
        return new Setting("color", "Цвет", def, COLOR_NAMES);
    }

    static final Module MARKER = new Module("marker", "Маркер цели", 0, true, color(0),
            new Setting("size", "Размер", 1, "Малый", "Средний", "Большой"),
            new Setting("speed", "Вращение", 1, "Нет", "Медленно", "Быстро"),
            new Setting("shape", "Форма", 0, "Уголки", "Квадрат", "Ромб", "Череп"),
            new Setting("info", "Ник и здоровье", 0, "Да", "Нет"),
            new Setting("dist", "Расстояние", 0, "Да", "Нет"),
            new Setting("pulse", "Пульс при ударе", 0, "Да", "Нет"));
    static final Module SOUND = new Module("sound", "Звук удара", 0, true,
            new Setting("tone", "Тон", 1, "Низкий", "Средний", "Высокий"));
    static final Module WEATHER = new Module("weather", "Своя погода", 0, false,
            new Setting("type", "Погода", 0, "Ясно", "Дождь", "Гроза", "Снег", "Листья"));
    static final Module CROSS = new Module("cross", "Прицел", 1, true, color(1),
            new Setting("length", "Длина", 1, "Короткий", "Средний", "Длинный"),
            new Setting("width", "Толщина", 0, "1", "2", "3"));
    static final Module KEYS = new Module("keys", "Keystrokes", 1, true, color(5));
    static final Module FPS = new Module("fps", "FPS", 3, true, color(0));
    static final Module COORDS = new Module("coords", "Координаты", 1, true, color(5));
    static final Module ARMOR = new Module("armor", "Броня", 1, true);
    static final Module EFFECTS = new Module("effects", "Эффекты", 1, true, color(5));
    static final Module TOTEMS = new Module("totems", "Тотемы", 2, true, color(3));
    static final Module DEATH = new Module("death", "Место смерти", 2, true, color(2));
    static final Module SAFE = new Module("safe", "PvP-сейв", 2, true,
            new Setting("time", "Таймер боя", 1, "15 сек", "30 сек", "60 сек"));
    static final Module COMBO = new Module("combo", "Комбо-счётчик", 2, true, color(3));
    static final Module WARN = new Module("warn", "Предупреждения", 2, true,
            new Setting("hp", "Мало здоровья", 1, "4 сердца", "3 сердца", "2 сердца"));
    static final Module INV = new Module("inv", "Инвентарь", 1, false);

    static int combo, lastHurt;
    static long lastHit, nextThunder, flashUntil;

    static String deathText = "";
    static long lastCombat;
    static Module dragged;
    static int dragX, dragY;
    static boolean weatherApplied;
    static float oldRain, oldThunder;
    private static final Path CONFIG =
            FabricLoader.getInstance().getConfigDir().resolve("myvisual.properties");

    @Override
    public void onInitializeClient() {
        load();
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("myvisual", "main"));
        KeyMapping openMenu = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.myvisual.menu", InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_RIGHT_SHIFT, category));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (openMenu.consumeClick()) {
                if (mc.screen == null) mc.setScreen(new Menu());
            }
            if (mc.player == null || mc.level == null) {
                weatherApplied = false;
                return;
            }
            if (mc.player.hurtTime > lastHurt) {
                lastCombat = System.currentTimeMillis();
                combo = 0;
            }
            lastHurt = mc.player.hurtTime;
            if (WEATHER.on && !mc.isPaused()) weatherEffects(mc);
            if (mc.player.isDeadOrDying()) {
                deathText = "Смерть: " + mc.player.blockPosition().toShortString();
            }
            if (WEATHER.on) {
                if (!weatherApplied) {
                    oldRain = mc.level.getRainLevel(1);
                    oldThunder = mc.level.getThunderLevel(1);
                    weatherApplied = true;
                }
                int type = WEATHER.settings[0].value;
                mc.level.setRainLevel(type == 1 || type == 2 ? 1 : 0);
                mc.level.setThunderLevel(type == 2 ? 1 : 0);
            } else if (weatherApplied) {
                mc.level.setRainLevel(oldRain);
                mc.level.setThunderLevel(oldThunder);
                weatherApplied = false;
            }
        });

        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (world.isClientSide() && entity instanceof Player) {
                lastCombat = System.currentTimeMillis();
                if (((Player) entity).hurtTime == 0) {
                    combo++;
                    lastHit = System.currentTimeMillis();
                }
                if (SOUND.on) {
                    player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6f,
                            0.8f + SOUND.settings[0].value * 0.5f);
                }
            }
            return InteractionResult.PASS;
        });

        HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, original -> (g, delta) -> {
            if (CROSS.on && Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
                drawCrosshair(g);
            } else {
                original.render(g, delta);
            }
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("myvisual", "hud"),
                (g, delta) -> {
                    drawHud(g);
                    drawMarker(g, delta.getGameTimeDeltaPartialTick(true));
                });

        ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
            if (screen instanceof ChatScreen) {
                dragged = null;
                ScreenEvents.afterRender(screen).register(
                        (s, g, mouseX, mouseY, delta) -> drag(g, mouseX, mouseY));
                ScreenEvents.remove(screen).register(s -> {
                    dragged = null;
                    save();
                });
            }
            if (screen instanceof PauseScreen) protectExit(screen);
        });
    }

    // Перетаскивание элементов, пока открыт чат
    private static void drag(GuiGraphics g, int mouseX, int mouseY) {
        boolean down = GLFW.glfwGetMouseButton(Minecraft.getInstance().getWindow().handle(),
                GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        for (Module m : MODULES) {
            if (!m.on || m.w == 0) continue;
            g.fill(m.x, m.y, m.x + m.w, m.y + 1, 0xAA55FF66);
            g.fill(m.x, m.y + m.h - 1, m.x + m.w, m.y + m.h, 0xAA55FF66);
            if (down && dragged == null && mouseX >= m.x && mouseX < m.x + m.w
                    && mouseY >= m.y && mouseY < m.y + m.h) {
                dragged = m;
                dragX = mouseX - m.x;
                dragY = mouseY - m.y;
            }
        }
        if (!down) {
            if (dragged != null) save();
            dragged = null;
        } else if (dragged != null) {
            dragged.x = Math.max(0, Math.min(g.guiWidth() - dragged.w, mouseX - dragX));
            dragged.y = Math.max(0, Math.min(g.guiHeight() - dragged.h, mouseY - dragY));
        }
    }

    static long combatLeft() {
        int[] times = {15000, 30000, 60000};
        return lastCombat + times[SAFE.settings[0].value] - System.currentTimeMillis();
    }

    // Пока идёт таймер боя, выйти через меню нельзя
    private static void protectExit(Screen screen) {
        if (!SAFE.on || combatLeft() <= 0) return;
        List<AbstractWidget> locked = new ArrayList<>();
        for (AbstractWidget widget : Screens.getButtons(screen)) {
            String text = widget.getMessage().getString();
            if (text.equals(Component.translatable("menu.disconnect").getString())
                    || text.equals(Component.translatable("menu.returnToMenu").getString())) {
                widget.active = false;
                locked.add(widget);
            }
        }
        List<Component> names = new ArrayList<>();
        for (AbstractWidget widget : locked) names.add(widget.getMessage());
        // Проверяем каждый кадр, чтобы игра не включила кнопку обратно
        ScreenEvents.beforeRender(screen).register((sc, g, mouseX, mouseY, delta) -> {
            long left = combatLeft();
            for (int i = 0; i < locked.size(); i++) {
                AbstractWidget widget = locked.get(i);
                widget.active = left <= 0;
                widget.setMessage(left <= 0 ? names.get(i)
                        : Component.literal("PvP-сейв: " + (left / 1000 + 1)));
            }
        });
    }

    private static void drawMarker(GuiGraphics g, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (!MARKER.on || mc.player == null || !mc.options.getCameraType().isFirstPerson()) return;
        if (!(mc.hitResult instanceof EntityHitResult hit)) return;
        if (!(hit.getEntity() instanceof Player target) || target.isInvisible()) return;

        Vec3 to = target.getPosition(partial).add(0, target.getBbHeight() * 0.6, 0)
                .subtract(mc.player.getEyePosition(partial));
        Vec3 look = mc.player.getViewVector(partial);
        Vec3 up = mc.player.getUpVector(partial);
        double depth = to.dot(look);
        if (depth < 0.1) return;
        double scale = (g.guiHeight() / 2.0)
                / Math.tan(Math.toRadians(mc.options.fov().get()) / 2.0);
        float x = (float) (g.guiWidth() / 2.0 + to.dot(look.cross(up)) / depth * scale);
        float y = (float) (g.guiHeight() / 2.0 - to.dot(up) / depth * scale);

        int color = target.hurtTime > 0 ? 0xFFFFFFFF : COLORS[MARKER.settings[0].value];
        int size = 8 + MARKER.settings[1].value * 4;
        int speed = MARKER.settings[2].value;
        float angle = speed == 0 ? 0 : (System.currentTimeMillis() % (4000 / speed))
                / (float) (4000 / speed) * (float) (Math.PI * 2);

        int shape = MARKER.settings[3].value;
        if (MARKER.settings[6].value == 0) size += target.hurtTime / 2;

        g.pose().pushMatrix();
        g.pose().translate(x, y);
        if (shape == 3) {
            g.pose().scale(size / 5f, size / 5f);
            g.drawCenteredString(mc.font, "☠", 0, -4, color);
        } else {
            g.pose().rotate(shape == 2 ? angle + (float) (Math.PI / 4) : angle);
            int arm = shape == 0 ? 7 : size;
            for (int turn = 0; turn < 4; turn++) {
                g.fill(-size, -size, -size + arm, -size + 2, color);
                g.fill(-size, -size, -size + 2, -size + arm, color);
                g.pose().rotate((float) (Math.PI / 2));
            }
        }
        g.pose().popMatrix();

        int textY = (int) y + size + 8;
        if (MARKER.settings[4].value == 0) {
            String line = target.getName().getString() + "  ❤ "
                    + (int) Math.ceil(target.getHealth());
            g.drawCenteredString(mc.font, line, (int) x, textY, 0xFFFFFFFF);
            textY += 10;
        }
        if (MARKER.settings[5].value == 0) {
            String line = String.format("%.1f бл.", mc.player.distanceTo(target));
            g.drawCenteredString(mc.font, line, (int) x, textY, color);
        }
    }

    private static void drawCrosshair(GuiGraphics g) {
        int color = COLORS[CROSS.settings[0].value];
        int len = 3 + CROSS.settings[1].value * 2;
        int t = 1 + CROSS.settings[2].value;
        int x = g.guiWidth() / 2 - t / 2, y = g.guiHeight() / 2 - t / 2;
        g.fill(x - 2 - len, y, x - 2, y + t, color);
        g.fill(x + t + 2, y, x + t + 2 + len, y + t, color);
        g.fill(x, y - 2 - len, x + t, y - 2, color);
        g.fill(x, y + t + 2, x + t, y + t + 2 + len, color);
    }

    private static void drawHud(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        for (Module m : MODULES) m.w = 0;
        if (mc.player == null) return;

        if (FPS.on) text(g, FPS, 5, 5, List.of("FPS: " + mc.getFps()));
        if (COORDS.on) {
            text(g, COORDS, 5, 18, List.of("XYZ: " + mc.player.blockPosition().toShortString()));
        }
        if (TOTEMS.on) {
            text(g, TOTEMS, 5, 31, List.of("Тотемы: "
                    + mc.player.getInventory().countItem(Items.TOTEM_OF_UNDYING)));
        }
        if (DEATH.on && !deathText.isEmpty()) text(g, DEATH, 5, 44, List.of(deathText));
        if (KEYS.on) drawKeys(g);
        if (EFFECTS.on) {
            List<String> lines = new ArrayList<>();
            for (MobEffectInstance e : mc.player.getActiveEffects()) {
                int sec = e.getDuration() / 20;
                String time = e.isInfiniteDuration() ? "∞"
                        : String.format("%d:%02d", sec / 60, sec % 60);
                String level = e.getAmplifier() > 0 ? " " + (e.getAmplifier() + 1) : "";
                lines.add(e.getEffect().value().getDisplayName().getString() + level + " " + time);
            }
            if (!lines.isEmpty()) text(g, EFFECTS, 5, 135, lines);
        }
        if (ARMOR.on) drawArmor(g);
        if (INV.on) drawInventory(g);
        drawCombat(g);
    }

    private static void weatherEffects(Minecraft mc) {
        int type = WEATHER.settings[0].value;
        if (type >= 3) {
            var random = mc.level.getRandom();
            for (int i = 0; i < (type == 3 ? 12 : 3); i++) {
                mc.level.addParticle(type == 3 ? ParticleTypes.SNOWFLAKE : ParticleTypes.CHERRY_LEAVES,
                        mc.player.getX() + random.nextDouble() * 20 - 10,
                        mc.player.getY() + 3 + random.nextDouble() * 5,
                        mc.player.getZ() + random.nextDouble() * 20 - 10,
                        0, -0.05, 0);
            }
        }
        long now = System.currentTimeMillis();
        if (type == 2 && now > nextThunder) {
            nextThunder = now + 4000 + (long) (Math.random() * 8000);
            flashUntil = now + 150;
            mc.player.playSound(SoundEvents.LIGHTNING_BOLT_THUNDER, 1.0f,
                    0.8f + (float) Math.random() * 0.3f);
        }
    }

    private static void drawCombat(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        int cx = g.guiWidth() / 2, cy = g.guiHeight() / 2;
        long now = System.currentTimeMillis();
        if (WEATHER.on && now < flashUntil) g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0x40FFFFFF);
        if (COMBO.on && combo > 0 && now - lastHit < 3000) {
            g.drawCenteredString(mc.font, "x" + combo, cx, cy + 16,
                    COLORS[COMBO.settings[0].value]);
        } else if (now - lastHit >= 3000) {
            combo = 0;
        }
        if (SAFE.on && combatLeft() > 0) {
            g.drawCenteredString(mc.font, "PvP: " + (combatLeft() / 1000 + 1) + " с",
                    cx, 6, 0xFFFF5555);
        }
        if (!WARN.on) return;
        int y = cy + 30;
        int[] limits = {8, 6, 4};
        if (mc.player.getHealth() <= limits[WARN.settings[0].value]) {
            g.drawCenteredString(mc.font, "⚠ МАЛО ЗДОРОВЬЯ", cx, y, 0xFFFF3333);
            y += 11;
        }
        for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack item = mc.player.getItemBySlot(slot);
            if (item.isDamageableItem()
                    && item.getMaxDamage() - item.getDamageValue() < item.getMaxDamage() / 10) {
                g.drawCenteredString(mc.font, "⚠ БРОНЯ СКОРО СЛОМАЕТСЯ", cx, y, 0xFFFFDD33);
                break;
            }
        }
    }

    private static void drawInventory(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        place(INV, g.guiWidth() - 170, 5, 164, 56);
        g.fill(INV.x, INV.y, INV.x + INV.w, INV.y + INV.h, 0x80000000);
        for (int i = 0; i < 27; i++) {
            ItemStack item = mc.player.getInventory().getItem(i + 9);
            int x = INV.x + 2 + (i % 9) * 18, y = INV.y + 2 + (i / 9) * 18;
            g.renderItem(item, x, y);
            g.renderItemDecorations(mc.font, item, x, y);
        }
    }

    private static void place(Module m, int defX, int defY, int w, int h) {
        if (m.x < 0) m.x = defX;
        if (m.y < 0) m.y = defY;
        m.w = w;
        m.h = h;
    }

    private static void text(GuiGraphics g, Module m, int defX, int defY, List<String> lines) {
        Minecraft mc = Minecraft.getInstance();
        int width = 0;
        for (String line : lines) width = Math.max(width, mc.font.width(line));
        place(m, defX, defY, width + 6, lines.size() * 10 + 2);
        g.fill(m.x, m.y, m.x + m.w, m.y + m.h, 0x80000000);
        int y = m.y + 2;
        for (String line : lines) {
            g.drawString(mc.font, line, m.x + 3, y, COLORS[m.settings[0].value]);
            y += 10;
        }
    }

    private static void drawKeys(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        place(KEYS, 5, 58, 64, 70);
        key(g, "W", mc.options.keyUp, 22, 0, 20);
        key(g, "A", mc.options.keyLeft, 0, 17, 20);
        key(g, "S", mc.options.keyDown, 22, 17, 20);
        key(g, "D", mc.options.keyRight, 44, 17, 20);
        key(g, "ЛКМ", mc.options.keyAttack, 0, 34, 31);
        key(g, "ПКМ", mc.options.keyUse, 33, 34, 31);
        key(g, "ПРОБЕЛ", mc.options.keyJump, 0, 51, 64);
    }

    private static void key(GuiGraphics g, String name, KeyMapping key, int dx, int dy, int w) {
        int x = KEYS.x + dx, y = KEYS.y + dy;
        int color = COLORS[KEYS.settings[0].value];
        g.fill(x, y, x + w, y + 15, key.isDown() ? color : 0x80000000);
        g.drawCenteredString(Minecraft.getInstance().font, name, x + w / 2, y + 4,
                key.isDown() ? 0xFF000000 : color);
    }

    private static void drawArmor(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                EquipmentSlot.LEGS, EquipmentSlot.FEET};
        boolean any = false;
        for (EquipmentSlot slot : slots) {
            if (!mc.player.getItemBySlot(slot).isEmpty()) any = true;
        }
        if (!any) return;
        place(ARMOR, g.guiWidth() - 52, g.guiHeight() / 2 - 36, 46, 72);
        int y = ARMOR.y;
        for (EquipmentSlot slot : slots) {
            ItemStack item = mc.player.getItemBySlot(slot);
            if (!item.isEmpty()) {
                g.renderItem(item, ARMOR.x, y);
                if (item.isDamageableItem()) {
                    int left = item.getMaxDamage() - item.getDamageValue();
                    g.drawString(mc.font, String.valueOf(left), ARMOR.x + 19, y + 4, 0xFFFFFFFF);
                }
            }
            y += 18;
        }
    }

    private static void load() {
        if (!Files.exists(CONFIG)) return;
        Properties p = new Properties();
        try (var in = Files.newInputStream(CONFIG)) {
            p.load(in);
            for (Module m : MODULES) {
                m.on = Boolean.parseBoolean(p.getProperty(m.id, "" + m.on));
                m.x = Integer.parseInt(p.getProperty(m.id + ".x", "-1"));
                m.y = Integer.parseInt(p.getProperty(m.id + ".y", "-1"));
                for (Setting s : m.settings) {
                    int v = Integer.parseInt(p.getProperty(m.id + "." + s.id, "" + s.value));
                    if (v >= 0 && v < s.options.length) s.value = v;
                }
            }
        } catch (IOException | NumberFormatException e) {
            System.err.println("LeafClient: настройки не прочитаны: " + e);
        }
    }

    private static void save() {
        Properties p = new Properties();
        for (Module m : MODULES) {
            p.setProperty(m.id, "" + m.on);
            p.setProperty(m.id + ".x", "" + m.x);
            p.setProperty(m.id + ".y", "" + m.y);
            for (Setting s : m.settings) p.setProperty(m.id + "." + s.id, "" + s.value);
        }
        try (var out = Files.newOutputStream(CONFIG)) {
            p.store(out, "LeafClient");
        } catch (IOException e) {
            System.err.println("LeafClient: настройки не сохранены: " + e);
        }
    }

    static class Menu extends Screen {
        private int tab;
        private Module opened;

        Menu() {
            super(Component.literal("LeafClient"));
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            super.render(g, mouseX, mouseY, delta);
            int left = width / 2 - 120, top = height / 2 - 100;
            g.fill(left, top, left + 240, top + 215, 0xE0102015);
            g.fill(left, top, left + 240, top + 2, 0xFF55FF66);
            g.drawCenteredString(font, "LeafClient", width / 2, top + 7, 0xFF55FF66);

            for (int i = 0; i < TABS.length; i++) {
                int x = left + i * 60;
                g.fill(x + 1, top + 20, x + 59, top + 34, i == tab ? 0xFF2E7D32 : 0xFF1B3322);
                g.drawCenteredString(font, TABS[i], x + 30, top + 23, 0xFFFFFFFF);
            }

            int y = top + 40;
            for (Module m : MODULES) {
                if (m.tab != tab) continue;
                g.fill(left + 6, y, left + 234, y + 16, m.on ? 0xFF2E7D32 : 0xFF26302A);
                g.drawString(font, m.name, left + 11, y + 4, 0xFFFFFFFF);
                g.drawString(font, m.on ? "ВКЛ" : "ВЫКЛ", left + 204, y + 4, 0xFFFFFFFF);
                y += 18;
                if (m != opened) continue;
                for (Setting s : m.settings) {
                    g.fill(left + 16, y, left + 234, y + 13, 0xFF17251B);
                    g.drawString(font, s.name + ": " + s.options[s.value],
                            left + 21, y + 3, 0xFFB9F6CA);
                    y += 14;
                }
            }
            g.drawCenteredString(font, "ЛКМ: вкл/выкл   ПКМ: настройки",
                    width / 2, top + 204, 0xFF9E9E9E);
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            double mx = event.x(), my = event.y();
            int left = width / 2 - 120, top = height / 2 - 100;
            if (mx < left || mx >= left + 240) return false;

            if (my >= top + 20 && my < top + 34) {
                tab = Math.min(TABS.length - 1, (int) ((mx - left) / 60));
                opened = null;
                return true;
            }
            int y = top + 40;
            for (Module m : MODULES) {
                if (m.tab != tab) continue;
                if (my >= y && my < y + 16) {
                    if (event.button() == 1) {
                        opened = opened == m ? null : m;
                    } else {
                        m.on = !m.on;
                        save();
                    }
                    return true;
                }
                y += 18;
                if (m != opened) continue;
                for (Setting s : m.settings) {
                    if (my >= y && my < y + 13) {
                        s.value = (s.value + 1) % s.options.length;
                        save();
                        return true;
                    }
                    y += 14;
                }
            }
            return false;
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
