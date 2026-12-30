package com.myvisual;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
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
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.effect.MobEffects;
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
        boolean isSlider;

        Setting slider() {
            isSlider = true;
            return this;
        }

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
            new Setting("size", "Размер", 2, "1", "2", "3", "4", "5", "6", "7", "8", "9").slider(),
            new Setting("speed", "Вращение", 2, "0", "1", "2", "3", "4", "5").slider(),
            new Setting("shape", "Форма", 0, "Уголки", "Квадрат", "Ромб", "Череп"),
            new Setting("pulse", "Пульс при ударе", 0, "Да", "Нет"));
    static final Module SOUND = new Module("sound", "Звук удара", 0, true,
            new Setting("tone", "Тон", 1, "Низкий", "Средний", "Высокий"));
    static final Module WEATHER = new Module("weather", "Своя погода", 0, false,
            new Setting("type", "Погода", 0, "Ясно", "Дождь", "Гроза", "Снег", "Осень"),
            new Setting("amount", "Количество", 7, "1", "2", "3", "4", "5",
                    "6", "7", "8", "9", "10", "11", "12", "13", "14", "15", "16").slider());
    static final Module CROSS = new Module("cross", "Прицел", 1, true, color(1),
            new Setting("length", "Длина", 3, "1", "2", "3", "4", "5", "6", "7", "8", "9", "10").slider(),
            new Setting("width", "Толщина", 0, "1", "2", "3", "4").slider(),
            new Setting("aim", "При наводке", 0, "Уголки", "Крестик", "Только цвет", "Нет"));
    static final Module HITBOX = new Module("hitbox", "Подсветка хитбокса", 0, true, color(2));
    static final Module XMARK = new Module("xmark", "Крестик попадания", 2, true, color(5));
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

    static final Module BRIGHT = new Module("bright", "Fullbright", 0, false);
    static final Module KILL = new Module("kill", "Анимация убийства", 0, true,
            new Setting("type", "Вид", 0, "Самолёт", "Распад", "Взрыв", "Метеор",
                    "Молния", "Портал", "Листопад", "Призрак", "Случайно"),
            new Setting("time", "Длительность", 2, "1", "2", "3", "4", "5", "6").slider(),
            new Setting("scale", "Размер", 2, "1", "2", "3", "4", "5").slider(),
            new Setting("mobs", "На мобах", 0, "Да", "Нет"));
    static final Module HITCOLOR = new Module("hitcolor", "Цвет удара", 0, true, color(3));
    static final Module PET = new Module("pet", "Питомец", 0, false,
            new Setting("type", "Кто", 0, "Тихоня", "Собака", "Кошка"));
    static final Module HANDS = new Module("hands", "Руки и удар", 0, false,
            new Setting("x", "Вправо / влево", 5, "-5", "-4", "-3", "-2", "-1", "0",
                    "1", "2", "3", "4", "5").slider(),
            new Setting("y", "Выше / ниже", 5, "-5", "-4", "-3", "-2", "-1", "0",
                    "1", "2", "3", "4", "5").slider(),
            new Setting("z", "Дальше / ближе", 5, "-5", "-4", "-3", "-2", "-1", "0",
                    "1", "2", "3", "4", "5").slider(),
            new Setting("swing", "Удар", 0, "Обычный", "Сверху", "Вращение", "Толчок"));
    static final Module FRIENDS = new Module("friends", "Друзья (клавиша G)", 2, true,
            new Setting("protect", "Не бить друзей", 1, "Да", "Нет"));
    static final java.util.Set<String> friendNames = new java.util.TreeSet<>();
    private static final Path FRIEND_FILE =
            FabricLoader.getInstance().getConfigDir().resolve("leafclient_friends.txt");
    static Vec3 petOffset = new Vec3(1.8, 0, 0);
    static long petNextMove;
    static final Module TARGET = new Module("target", "Target HUD", 1, true, color(3));
    static final Module TRAIL = new Module("trail", "След из листьев", 0, true,
            new Setting("color", "Цвет", 0, "Осень", "Золото", "Зелень"),
            new Setting("amount", "Количество", 1, "1", "2", "3", "4", "5").slider());
    static final Module JUMP = new Module("jump", "Круги от прыжка", 0, true, color(3));
    static final Module PEARL = new Module("pearl", "Бинд перки", 2, false);

    static int killKind;
    static LivingEntity pet;
    static int petKind, appliedColor = 0xFFFF0000;
    static LivingEntity victim;
    static long victimHit, killStart, jumpStart;
    static Vec3 killPos, jumpPos;
    static boolean wasOnGround = true, gaveVision;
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

        KeyMapping friendKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.myvisual.friend", InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_G, category));
        loadFriends();
        KeyMapping pearlKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.myvisual.pearl", InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_R, category));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (friendKey.consumeClick()) toggleFriend(mc);
            boolean pearlPressed = false;
            while (pearlKey.consumeClick()) pearlPressed = true;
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
            if (WEATHER.on && !mc.isPaused()) {
                thunder(mc);
                falling(mc);
            }
            if (pearlPressed && PEARL.on && mc.screen == null) throwPearl(mc);
            extras(mc);
            updatePet(mc);
            updateHitColor(mc);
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
                mc.level.setRainLevel(type == 1 || type == 2
                        ? Math.min(1, (WEATHER.settings[1].value + 1) / 8f) : 0);
                mc.level.setThunderLevel(type == 2 ? 1 : 0);
            } else if (weatherApplied) {
                mc.level.setRainLevel(oldRain);
                mc.level.setThunderLevel(oldThunder);
                weatherApplied = false;
            }
        });

        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) ->
                entity == pet ? InteractionResult.FAIL : InteractionResult.PASS);
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (entity == pet) return InteractionResult.FAIL;
            if (FRIENDS.on && FRIENDS.settings[0].value == 0 && isFriend(entity)) {
                return InteractionResult.FAIL;
            }
            if (world.isClientSide() && entity instanceof LivingEntity mob
                    && !(entity instanceof Player) && KILL.settings[3].value == 0) {
                victim = mob;
                victimHit = System.currentTimeMillis();
            }
            if (world.isClientSide() && entity instanceof Player) {
                lastCombat = System.currentTimeMillis();
                victim = (Player) entity;
                victimHit = lastCombat;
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
                    drawWorldEffects(g, delta.getGameTimeDeltaPartialTick(true));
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
        if (!(hit.getEntity() instanceof LivingEntity target) || target.isInvisible()
                || target == pet) return;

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
        int size = 6 + MARKER.settings[1].value * 2;
        int speed = MARKER.settings[2].value;
        float angle = speed == 0 ? 0 : (System.currentTimeMillis() % (8000 / speed))
                / (float) (8000 / speed) * (float) (Math.PI * 2);

        int shape = MARKER.settings[3].value;
        if (MARKER.settings[4].value == 0) size += target.hurtTime / 2;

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

    }

    private static void drawCrosshair(GuiGraphics g) {
        int color = COLORS[CROSS.settings[0].value];
        int len = 2 + CROSS.settings[1].value;
        int t = 1 + CROSS.settings[2].value;
        int x = g.guiWidth() / 2 - t / 2, y = g.guiHeight() / 2 - t / 2;
        int aim = CROSS.settings[3].value;
        Minecraft mc = Minecraft.getInstance();
        if (aim != 3 && mc.hitResult instanceof EntityHitResult hit
                && hit.getEntity() instanceof LivingEntity target
                && !target.isInvisible() && target != pet) {
            color = 0xFFFF3333;
            int cx = g.guiWidth() / 2, cy = g.guiHeight() / 2;
            if (aim == 0) {
                for (int dx : new int[] {-1, 1}) {
                    for (int dy : new int[] {-1, 1}) {
                        line(g, cx + dx * 7, cy + dy * 7, cx + dx * 3, cy + dy * 7, t, color);
                        line(g, cx + dx * 7, cy + dy * 7, cx + dx * 7, cy + dy * 3, t, color);
                    }
                }
                g.fill(cx - 1, cy - 1, cx + 1, cy + 1, color);
                return;
            }
            if (aim == 1) {
                line(g, cx - len - 2, cy - len - 2, cx + len + 2, cy + len + 2, t, color);
                line(g, cx - len - 2, cy + len + 2, cx + len + 2, cy - len - 2, t, color);
                return;
            }
        }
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
        if (EFFECTS.on) drawEffects(g);
        if (ARMOR.on) drawArmor(g);
        if (TARGET.on) drawTarget(g);
        if (INV.on) drawInventory(g);
        drawCombat(g);
    }

    private static void thunder(Minecraft mc) {
        long now = System.currentTimeMillis();
        if (WEATHER.settings[0].value == 2 && now > nextThunder) {
            nextThunder = now + 4000 + (long) (Math.random() * 8000);
            flashUntil = now + 150;
            mc.player.playSound(SoundEvents.LIGHTNING_BOLT_THUNDER, 1.0f,
                    0.8f + (float) Math.random() * 0.3f);
        }
    }

    // Снег и осенние листья падают в мире вокруг игрока, только под открытым небом
    private static void falling(Minecraft mc) {
        int type = WEATHER.settings[0].value;
        if (type < 3) return;
        var random = mc.level.getRandom();
        int[] autumn = {0xFFFF8C1A, 0xFFE5531A, 0xFFFFC23D};
        for (int i = 0; i < (WEATHER.settings[1].value + 1) * (type == 3 ? 5 : 1); i++) {
            double x = mc.player.getX() + random.nextDouble() * 32 - 16;
            double y = mc.player.getY() + 2 + random.nextDouble() * 10;
            double z = mc.player.getZ() + random.nextDouble() * 32 - 16;
            if (!mc.level.canSeeSky(BlockPos.containing(x, y, z))) continue;
            if (type == 3) {
                mc.level.addParticle(ParticleTypes.SNOWFLAKE, true, true, x, y, z, 0, -0.08, 0);
            } else {
                mc.level.addParticle(ColorParticleOption.create(ParticleTypes.TINTED_LEAVES,
                        autumn[random.nextInt(3)]), true, true, x, y, z, 0, 0, 0);
            }
        }
    }

    private static void throwPearl(Minecraft mc) {
        var inventory = mc.player.getInventory();
        for (int slot = 0; slot < 9; slot++) {
            if (!inventory.getItem(slot).is(Items.ENDER_PEARL)) continue;
            int old = inventory.getSelectedSlot();
            inventory.setSelectedSlot(slot);
            mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
            inventory.setSelectedSlot(old);
            return;
        }
    }

    private static void extras(Minecraft mc) {
        long now = System.currentTimeMillis();
        boolean recent = victim != null && now - victimHit < 3000;
        if (recent && (victim.isDeadOrDying() || victim.isRemoved() || victim.isSpectator())) {
            if (KILL.on) {
                killPos = victim.position().add(0, 1, 0);
                killStart = now;
                killKind = KILL.settings[0].value;
                if (killKind == 8) killKind = (int) (Math.random() * 8);
                if (killKind == 4) {
                    mc.player.playSound(SoundEvents.LIGHTNING_BOLT_THUNDER, 0.7f, 1.2f);
                }
                if (killKind == 2) {
                    mc.player.playSound(SoundEvents.GENERIC_EXPLODE.value(), 0.7f, 1.0f);
                }
            }
            victim = null;
        }
        // След из листьев, пока ты двигаешься
        double moved = Math.abs(mc.player.getX() - mc.player.xo)
                + Math.abs(mc.player.getZ() - mc.player.zo);
        if (TRAIL.on && moved > 0.05) {
            int[][] palettes = {{0xFFFF8C1A, 0xFFE5531A, 0xFF8B5A2B},
                    {0xFFFFC23D, 0xFFFFD86B, 0xFFD99A1E}, {0xFF2E7D32, 0xFF55A630, 0xFF80B918}};
            var random = mc.level.getRandom();
            if (random.nextInt(5) <= TRAIL.settings[1].value) {
                int leaf = palettes[TRAIL.settings[0].value][random.nextInt(3)];
                mc.level.addParticle(ColorParticleOption.create(ParticleTypes.TINTED_LEAVES, leaf),
                        true, true,
                        mc.player.xo + random.nextDouble() * 0.6 - 0.3,
                        mc.player.getY() + 0.2 + random.nextDouble() * 0.5,
                        mc.player.zo + random.nextDouble() * 0.6 - 0.3, 0, 0, 0);
            }
        }
        boolean ground = mc.player.onGround();
        if (wasOnGround && !ground && mc.player.getDeltaMovement().y > 0) {
            jumpPos = new Vec3(mc.player.xo, mc.player.yo + 0.05, mc.player.zo);
            jumpStart = now;
        }
        wasOnGround = ground;

        // Fullbright: ночное зрение только на твоём экране
        if (BRIGHT.on && !mc.player.hasEffect(MobEffects.NIGHT_VISION)) {
            mc.player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, -1, 0,
                    false, false, false));
            gaveVision = true;
        } else if (!BRIGHT.on && gaveVision) {
            mc.player.removeEffect(MobEffects.NIGHT_VISION);
            gaveVision = false;
        }
    }

    // Питомец существует только в твоей игре, сервер о нём не знает
    private static void updatePet(Minecraft mc) {
        int kind = PET.settings[0].value;
        if (pet != null && (!PET.on || pet.level() != mc.level || pet.isRemoved()
                || kind != petKind)) {
            if (pet.level() == mc.level) {
                mc.level.removeEntity(pet.getId(), Entity.RemovalReason.DISCARDED);
            }
            pet = null;
        }
        if (!PET.on) return;
        if (System.currentTimeMillis() > petNextMove) {
            petNextMove = System.currentTimeMillis() + 2500 + (long) (Math.random() * 3000);
            double angle = Math.random() * Math.PI * 2;
            double radius = 1.8 + Math.random() * 2;
            petOffset = new Vec3(Math.cos(angle) * radius, 0, Math.sin(angle) * radius);
        }
        Vec3 goal = mc.player.position().add(petOffset).add(0, kind == 0 ? 1.4 : 0, 0);
        if (pet == null) {
            EntityType<?> type = kind == 0 ? EntityType.ALLAY
                    : kind == 1 ? EntityType.WOLF : EntityType.CAT;
            if (!(type.create(mc.level, EntitySpawnReason.LOAD) instanceof LivingEntity mob)) return;
            pet = mob;
            petKind = kind;
            pet.setId(-7777);
            pet.setNoGravity(true);
            pet.setSilent(true);
            pet.setPos(goal.x, goal.y, goal.z);
            mc.level.addEntity(pet);
            return;
        }
        Vec3 now = pet.position();
        Vec3 step = goal.subtract(now).scale(0.12);
        if (step.length() > 0.35) step = step.normalize().scale(0.35);
        Vec3 next = now.distanceTo(goal) > 14 ? goal : now.add(step);
        pet.setPos(next.x, next.y, next.z);
        // Идёт: смотрит по ходу движения. Стоит: смотрит на тебя
        Vec3 face = step.horizontalDistance() > 0.03 ? step : mc.player.position().subtract(next);
        float yaw = (float) Math.toDegrees(Math.atan2(-face.x, face.z));
        pet.setYRot(yaw);
        pet.setYBodyRot(yaw);
        pet.setYHeadRot(yaw);
        pet.walkAnimation.update((float) Math.min(1, next.distanceTo(now) * 4), 0.4f, 1.0f);
    }

    // Меняет красную подсветку урона на выбранный цвет
    private static void updateHitColor(Minecraft mc) {
        int color = HITCOLOR.on ? COLORS[HITCOLOR.settings[0].value] : 0xFFFF0000;
        if (color == appliedColor) return;
        appliedColor = color;
        try {
            Object overlay = mc.gameRenderer.overlayTexture();
            for (var field : overlay.getClass().getDeclaredFields()) {
                if (field.getType() != DynamicTexture.class) continue;
                field.setAccessible(true);
                DynamicTexture texture = (DynamicTexture) field.get(overlay);
                for (int y = 0; y < 8; y++) {
                    for (int x = 0; x < 16; x++) {
                        texture.getPixels().setPixel(x, y, 0xB2000000 | (color & 0xFFFFFF));
                    }
                }
                texture.upload();
            }
        } catch (ReflectiveOperationException e) {
            System.err.println("LeafClient: цвет удара не изменён: " + e);
        }
    }

    private static void drawTarget(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.hitResult instanceof EntityHitResult hit)) return;
        if (!(hit.getEntity() instanceof LivingEntity target)) return;
        if (target == pet || target.isInvisible()) return;

        place(TARGET, g.guiWidth() / 2 + 20, g.guiHeight() / 2 + 10, 140, 40);
        int x = TARGET.x, y = TARGET.y;
        int color = COLORS[TARGET.settings[0].value];
        g.fill(x, y, x + 140, y + 40, 0xD0151210);
        g.fill(x, y, x + 140, y + 1, color);
        if (target instanceof AbstractClientPlayer other) {
            PlayerFaceRenderer.draw(g, other.getSkin(), x + 4, y + 5, 30);
        } else {
            // Крупный план: в рамку попадает только голова моба
            int scale = (int) (28 / Math.max(0.35f, target.getBbWidth()));
            InventoryScreen.renderEntityInInventoryFollowsMouse(g, x + 4, y + 5, x + 34, y + 35,
                    scale, target.getEyeHeight() - target.getBbHeight() / 2,
                    x + 19, y + 20, target);
        }
        String name = (isFriend(target) ? "[Друг] " : "") + target.getName().getString();
        g.drawString(mc.font, mc.font.plainSubstrByWidth(name, 98),
                x + 39, y + 5, isFriend(target) ? 0xFF55FF66 : 0xFFFFFFFF);
        g.drawString(mc.font, String.format("❤ %.1f  %.1f бл.", target.getHealth(),
                mc.player.distanceTo(target)), x + 39, y + 17, color);
        float part = Math.max(0, Math.min(1, target.getHealth() / target.getMaxHealth()));
        g.fill(x + 39, y + 30, x + 135, y + 34, 0xFF3A332E);
        g.fill(x + 39, y + 30, x + 39 + (int) (96 * part), y + 34, color);
    }

    private static boolean isFriend(Entity entity) {
        return entity instanceof Player && friendNames.contains(entity.getName().getString());
    }

    private static void toggleFriend(Minecraft mc) {
        if (!FRIENDS.on || mc.player == null) return;
        if (!(mc.hitResult instanceof EntityHitResult hit)
                || !(hit.getEntity() instanceof Player other)) return;
        String name = other.getName().getString();
        boolean added = friendNames.add(name);
        if (!added) friendNames.remove(name);
        mc.player.displayClientMessage(Component.literal(
                (added ? "Добавлен в друзья: " : "Убран из друзей: ") + name), true);
        try {
            Files.write(FRIEND_FILE, friendNames);
        } catch (IOException e) {
            System.err.println("LeafClient: друзья не сохранены: " + e);
        }
    }

    private static void loadFriends() {
        if (!Files.exists(FRIEND_FILE)) return;
        try {
            friendNames.addAll(Files.readAllLines(FRIEND_FILE));
        } catch (IOException e) {
            System.err.println("LeafClient: друзья не прочитаны: " + e);
        }
    }

    // Вызывается из HandMixin перед отрисовкой руки
    public static void handTransform(PoseStack pose, int side, float swing) {
        if (!HANDS.on) return;
        pose.translate((HANDS.settings[0].value - 5) * 0.08f * side,
                (HANDS.settings[1].value - 5) * 0.08f,
                (HANDS.settings[2].value - 5) * 0.08f);
        int style = HANDS.settings[3].value;
        if (style == 0 || swing <= 0) return;
        float wave = (float) Math.sin(swing * Math.PI);
        pose.translate(side * 0.56f, -0.52f, -0.72f);
        if (style == 1) pose.mulPose(Axis.XP.rotationDegrees(-70 * wave));
        if (style == 2) pose.mulPose(Axis.ZP.rotationDegrees(360 * swing * side));
        if (style == 3) pose.translate(0, 0, -0.45f * wave);
        pose.translate(-side * 0.56f, 0.52f, 0.72f);
    }

    // Только цель под прицелом: сквозь стены не видно, размер настоящий
    private static void drawHitbox(GuiGraphics g, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (!HITBOX.on || !(mc.hitResult instanceof EntityHitResult hit)) return;
        if (!(hit.getEntity() instanceof LivingEntity target)) return;
        if (target.isInvisible() || target == pet) return;

        var box = target.getBoundingBox()
                .move(target.getPosition(partial).subtract(target.position()));
        float[][] points = new float[8][];
        for (int i = 0; i < 8; i++) {
            points[i] = project(g, new Vec3((i & 1) == 0 ? box.minX : box.maxX,
                    (i & 2) == 0 ? box.minY : box.maxY,
                    (i & 4) == 0 ? box.minZ : box.maxZ), partial);
            if (points[i] == null) return;
        }
        int color = 0x99000000 | (COLORS[HITBOX.settings[0].value] & 0xFFFFFF);
        for (int i = 0; i < 8; i++) {
            for (int bit = 1; bit <= 4; bit *= 2) {
                if ((i & bit) != 0) continue;
                float[] a = points[i], b = points[i | bit];
                line(g, a[0], a[1], b[0], b[1], 1, color);
            }
        }
    }

    private static float[] project(GuiGraphics g, Vec3 point, float partial) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 to = point.subtract(mc.player.getEyePosition(partial));
        Vec3 look = mc.player.getViewVector(partial);
        Vec3 up = mc.player.getUpVector(partial);
        double depth = to.dot(look);
        if (depth < 0.2) return null;
        double scale = (g.guiHeight() / 2.0)
                / Math.tan(Math.toRadians(mc.options.fov().get()) / 2.0);
        return new float[] {
                (float) (g.guiWidth() / 2.0 + to.dot(look.cross(up)) / depth * scale),
                (float) (g.guiHeight() / 2.0 - to.dot(up) / depth * scale)};
    }

    private static void box(GuiGraphics g, float x, float y, int size, int color) {
        g.fill((int) x - size, (int) y - size, (int) x + size, (int) y + size, color);
    }

    private static void drawWorldEffects(GuiGraphics g, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        long now = System.currentTimeMillis();

        if (!mc.options.getCameraType().isFirstPerson()) return;

        float partialTick = partial;
        drawHitbox(g, partialTick);
        if (XMARK.on && now - victimHit < 180) {
            int cx = g.guiWidth() / 2, cy = g.guiHeight() / 2;
            int color = COLORS[XMARK.settings[0].value];
            for (int dx : new int[] {-1, 1}) {
                for (int dy : new int[] {-1, 1}) {
                    line(g, cx + dx * 4, cy + dy * 4, cx + dx * 9, cy + dy * 9, 1, color);
                }
            }
        }

        if (JUMP.on && jumpPos != null && now - jumpStart < 700) {
            double radius = 0.3 + (now - jumpStart) / 500.0;
            for (int i = 0; i < 40; i++) {
                double a = i / 40.0 * Math.PI * 2;
                float[] p = project(g,
                        jumpPos.add(Math.cos(a) * radius, 0, Math.sin(a) * radius), partial);
                if (p != null) box(g, p[0], p[1], 1, COLORS[JUMP.settings[0].value]);
            }
        }

        long duration = 1200 + KILL.settings[1].value * 500L;
        if (killPos == null || now - killStart > duration) return;
        float[] p = project(g, killPos, partial);
        if (p == null) return;
        float t = (now - killStart) / (float) duration;
        int guiScale = mc.getWindow().getGuiScale();
        // Рисуем в настоящих пикселях экрана, чтобы края были гладкими
        float size = (0.7f + KILL.settings[2].value * 0.3f)
                * mc.getWindow().getHeight() / 900f / guiScale;
        g.pose().pushMatrix();
        g.pose().translate(p[0], p[1]);
        g.pose().scale(size, size);
        drawKill(g, killKind, t);
        g.pose().popMatrix();
    }

    private static int fade(int color, float alpha) {
        int a = (int) (Math.max(0, Math.min(1, alpha)) * (color >>> 24));
        return (a << 24) | (color & 0xFFFFFF);
    }

    private static void oval(GuiGraphics g, float cx, float cy, float rx, float ry, int color) {
        for (int dy = (int) -ry; dy < ry; dy++) {
            float part = (dy + 0.5f) / ry;
            int half = (int) (rx * Math.sqrt(Math.max(0, 1 - part * part)));
            g.fill((int) cx - half, (int) cy + dy, (int) cx + half, (int) cy + dy + 1, color);
        }
    }

    private static void glow(GuiGraphics g, float x, float y, float r, int color, float alpha) {
        if (r < 2) return;
        for (int i = 3; i >= 1; i--) {
            oval(g, x, y, r * i / 3f, r * i / 3f, fade(color, alpha / (i + 0.5f)));
        }
    }

    private static void line(GuiGraphics g, float x1, float y1, float x2, float y2,
                             float width, int color) {
        g.pose().pushMatrix();
        g.pose().translate(x1, y1);
        g.pose().rotate((float) Math.atan2(y2 - y1, x2 - x1));
        int length = (int) Math.hypot(x2 - x1, y2 - y1);
        g.fill(0, (int) (-width / 2), length, (int) (width / 2) + 1, color);
        g.pose().popMatrix();
    }

    private static void leaf(GuiGraphics g, float x, float y, float angle, float size, int color) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().rotate(angle);
        oval(g, 0, 0, size, size * 0.5f, color);
        g.fill((int) -size, 0, (int) (size * 1.4f), 2, fade(0xFF7A3E12, (color >>> 24) / 255f));
        g.pose().popMatrix();
    }

    // Центр (0, 0) это место смерти, t идёт от 0 до 1
    private static void drawKill(GuiGraphics g, int kind, float t) {
        float out = Math.min(1, (1 - t) * 3);
        if (kind == 0) {
            if (t < 0.5f) {
                float k = 0.5f - t;
                float x = -k * 1400, y = -k * 360;
                for (int i = 1; i < 14; i++) {
                    oval(g, x - 70 - i * 26, y - i * 6, 22 - i, 22 - i, fade(0xAAFFFFFF, 1 - i / 14f));
                }
                line(g, x - 10, y, x - 55, y - 75, 26, 0xFFB8C2CC);
                line(g, x - 10, y, x - 55, y + 75, 26, 0xFFB8C2CC);
                line(g, x - 70, y, x - 95, y - 38, 14, 0xFFFF8C1A);
                oval(g, x, y, 90, 20, 0xFFF2F5F8);
                oval(g, x + 55, y - 5, 18, 9, 0xFF3A78C2);
            } else {
                burst(g, (t - 0.5f) * 2);
            }
        } else if (kind == 1) {
            for (int i = 0; i < 40; i++) {
                double a = i * 2.4;
                float dist = (float) Math.sqrt(t) * (90 + (i % 5) * 50);
                float x = (float) Math.cos(a) * dist;
                float y = (float) Math.sin(a) * dist + t * t * 260;
                int color = i % 3 == 0 ? 0xFFC68E6B : i % 3 == 1 ? 0xFF2FA8A8 : 0xFF3B3F9E;
                line(g, x, y, x + (float) Math.cos(a + t * 9) * 30,
                        y + (float) Math.sin(a + t * 9) * 30, 16 + i % 3 * 6, fade(color, out));
            }
        } else if (kind == 2) {
            burst(g, t);
        } else if (kind == 3) {
            if (t < 0.45f) {
                float k = 1 - t / 0.45f;
                for (int i = 14; i > 0; i--) {
                    glow(g, k * 420 + i * 18, -k * 640 - i * 27, 56 - i * 3,
                            i < 6 ? 0xFFFFC23D : 0xFFE5531A, 0.8f);
                }
                oval(g, k * 420, -k * 640, 34, 34, 0xFF5A3018);
                oval(g, k * 420 - 9, -k * 640 - 8, 11, 9, 0xFF8B5A2B);
            } else {
                float e = (t - 0.45f) / 0.55f;
                burst(g, e);
                oval(g, 0, 70, e * 380, e * 70, fade(0x99C98A4B, 1 - e));
            }
        } else if (kind == 4) {
            if (t < 0.55f && (t < 0.2f || t > 0.28f)) {
                float x = 0, y = 0;
                for (int i = 1; i <= 12; i++) {
                    float nx = (float) Math.sin(i * 12.9) * 55, ny = -i * 62;
                    line(g, x, y, nx, ny, 34, 0x555FB8FF);
                    line(g, x, y, nx, ny, 10, 0xFFFFFFFF);
                    if (i % 3 == 0) line(g, nx, ny, nx + 90, ny + 70, 5, 0xCCBFE9FF);
                    x = nx;
                    y = ny;
                }
            }
            glow(g, 0, 0, 80 + t * 220, 0xFF9FD8FF, 1 - t);
        } else if (kind == 5) {
            float open = Math.max(0, Math.min(1, Math.min(t * 4, (1 - t) * 4)));
            glow(g, 0, 0, 230 * open, 0xFF9B4DFF, 0.7f);
            oval(g, 0, 0, 95 * open, 150 * open, 0xFF4B1F8C);
            oval(g, 0, 0, 65 * open, 115 * open, 0xFF12001F);
            for (int i = 0; i < 70; i++) {
                float life = 1 - ((t * 2 + i / 70f) % 1);
                double a = i * 2.4 + (1 - life) * 4;
                float r = life * 260 * open;
                glow(g, (float) Math.cos(a) * r * 0.75f, (float) Math.sin(a) * r, 12,
                        0xFFD6A8FF, open);
            }
        } else if (kind == 6) {
            int[] colors = {0xFFFF8C1A, 0xFFE5531A, 0xFFFFC23D, 0xFFB5651D};
            glow(g, 0, 0, 120 + t * 200, 0xFFFFB347, 0.7f - t * 1.5f);
            for (int i = 0; i < 60; i++) {
                double a = i * 2.4;
                float dist = (float) Math.sqrt(t) * (80 + (i % 7) * 45);
                float x = (float) (Math.cos(a) * dist + Math.sin(t * 9 + i) * 26);
                float y = (float) (Math.sin(a) * dist) + t * t * 330;
                leaf(g, x, y, t * 7 + i, 16 + i % 4 * 5, fade(colors[i % 4], out));
            }
        } else {
            float x = (float) (Math.sin(t * 12) * 35), y = -t * 340;
            int white = fade(0xD8EAF6FF, out);
            glow(g, x, y, 130, 0xFFBFE9FF, 0.5f * out);
            oval(g, x, y - 25, 55, 60, white);
            g.fill((int) x - 55, (int) y - 25, (int) x + 55, (int) y + 45, white);
            for (int i = -1; i <= 1; i++) {
                oval(g, x + i * 37, y + 45, 19, 24 + (float) Math.sin(t * 20 + i) * 7, white);
            }
            oval(g, x - 20, y - 28, 9, 14, fade(0xFF101820, out));
            oval(g, x + 20, y - 28, 9, 14, fade(0xFF101820, out));
            oval(g, x, y + 2, 10, 16, fade(0xFF101820, out));
        }
    }

    private static void burst(GuiGraphics g, float t) {
        glow(g, 0, 0, 60 + t * 260, 0xFFFF8C1A, 1 - t);
        glow(g, 0, 0, 40 + t * 130, 0xFFFFF0B0, 1 - t * 2);
        for (int i = 0; i < 36; i++) {
            double a = i * Math.PI / 18;
            float dist = (float) Math.sqrt(t) * (170 + (i % 4) * 60);
            float x = (float) Math.cos(a) * dist, y = (float) Math.sin(a) * dist;
            line(g, x * 0.8f, y * 0.8f, x, y, 9 * (1 - t) + 2,
                    fade(i % 2 == 0 ? 0xFFFF8C1A : 0xFFFFDD33, 1 - t));
            if (i % 3 == 0) oval(g, x * 0.45f, y * 0.45f - t * 90, 30 * t + 8, 30 * t + 8,
                    fade(0x88555555, 1 - t));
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

    private static void drawEffects(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        List<MobEffectInstance> list = new ArrayList<>();
        for (MobEffectInstance e : mc.player.getActiveEffects()) {
            if (gaveVision && e.getEffect().equals(MobEffects.NIGHT_VISION)) continue;
            list.add(e);
        }
        if (list.isEmpty()) return;
        place(EFFECTS, 5, 135, 112, list.size() * 24);
        int y = EFFECTS.y;
        for (MobEffectInstance e : list) {
            int sec = e.getDuration() / 20;
            String time = e.isInfiniteDuration() ? "∞"
                    : String.format("%d:%02d", sec / 60, sec % 60);
            String level = e.getAmplifier() > 0 ? " " + (e.getAmplifier() + 1) : "";
            boolean ending = !e.isInfiniteDuration() && sec < 10;
            // Прозрачная плашка и значок эффекта из самой игры
            g.fill(EFFECTS.x, y, EFFECTS.x + 112, y + 22, 0x40000000);
            g.blitSprite(RenderPipelines.GUI_TEXTURED, Gui.getMobEffectSprite(e.getEffect()),
                    EFFECTS.x + 2, y + 2, 18, 18);
            g.drawString(mc.font, mc.font.plainSubstrByWidth(
                    e.getEffect().value().getDisplayName().getString() + level, 86),
                    EFFECTS.x + 23, y + 3, 0xFFFFFFFF);
            g.drawString(mc.font, time, EFFECTS.x + 23, y + 13,
                    ending ? 0xFFFF5555 : COLORS[EFFECTS.settings[0].value]);
            y += 24;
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

    record Hit(int x, int y, int w, int h, Module module, Setting setting, int option) {
        boolean contains(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    static class Menu extends Screen {
        private int tab, scroll, maxScroll;
        private Module opened;
        private Hit sliding;
        private String query = "";
        private final List<Hit> hits = new ArrayList<>();

        Menu() {
            super(Component.literal("LeafClient"));
        }

        @Override
        protected void init() {
            EditBox search = new EditBox(font, left() + 96, top() + 9, 232, 14,
                    Component.literal("Поиск"));
            search.setHint(Component.literal("Поиск функций..."));
            search.setValue(query);
            search.setResponder(text -> {
                query = text.toLowerCase();
                scroll = 0;
            });
            addRenderableWidget(search);
        }

        private boolean visible(Module m) {
            return query.isEmpty() ? m.tab == tab : m.name.toLowerCase().contains(query);
        }

        private int left() {
            return width / 2 - 170;
        }

        private int top() {
            return height / 2 - 105;
        }

        private static void card(GuiGraphics g, int x, int y, int w, int h, int color) {
            g.fill(x + 2, y, x + w - 2, y + h, color);
            g.fill(x, y + 2, x + 2, y + h - 2, color);
            g.fill(x + w - 2, y + 2, x + w, y + h - 2, color);
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            hits.clear();
            int left = left(), top = top();
            card(g, left, top, 340, 214, 0xF5141A12);
            card(g, left + 4, top + 4, 80, 206, 0xFF1D2A18);
            g.drawString(font, "LeafClient 2.3", left + 9, top + 11, 0xFFFFB627);
            for (int i = 0; i < TABS.length; i++) {
                int y = top + 32 + i * 22;
                boolean active = query.isEmpty() && i == tab;
                boolean hover = mouseX >= left + 8 && mouseX < left + 80
                        && mouseY >= y && mouseY < y + 18;
                card(g, left + 8, y, 72, 18,
                        active ? 0xFFD9781E : hover ? 0xFF3D4A2C : 0xFF26351F);
                g.drawString(font, TABS[i], left + 16, y + 5, 0xFFFFF3D6);
            }

            g.enableScissor(left + 88, top + 29, left + 340, top + 208);
            int y = top + 30 - scroll;
            for (Module m : MODULES) {
                if (!visible(m)) continue;
                boolean hover = mouseX >= left + 92 && mouseX < left + 336
                        && mouseY >= y && mouseY < y + 20;
                card(g, left + 92, y, 244, 20,
                        m == opened ? 0xFF4A3420 : hover ? 0xFF33422A : 0xFF222E1D);
                g.drawString(font, m.name, left + 99, y + 6, 0xFFFFFFFF);
                if (m.settings.length > 0 || m == PEARL) {
                    g.drawString(font, m == opened ? "▲" : "▼", left + 284, y + 6, 0xFF9E9E9E);
                }
                card(g, left + 304, y + 5, 24, 10, m.on ? 0xFFFF9F1C : 0xFF55504C);
                int knob = m.on ? left + 318 : left + 306;
                g.fill(knob, y + 6, knob + 8, y + 14, 0xFFFFFFFF);
                hits.add(new Hit(left + 92, y, 244, 20, m, null, 0));
                y += 23;
                if (m == opened) y = drawSettings(g, m, y);
            }
            g.disableScissor();
            maxScroll = Math.max(0, y + scroll - (top + 208));
            scroll = Math.min(scroll, maxScroll);
            g.drawString(font, "ПКМ: настройки", left + 9, top + 196, 0xFF8A9A7A);
            super.render(g, mouseX, mouseY, delta);
        }

        private int drawSettings(GuiGraphics g, Module m, int y) {
            int left = left();
            for (Setting s : m.settings) {
                if (s.isSlider) {
                    g.drawString(font, s.name + ": " + s.options[s.value],
                            left + 100, y, 0xFFBBBBBB);
                    int x = left + 100, w = 224;
                    int knob = x + w * s.value / (s.options.length - 1);
                    g.fill(x, y + 13, x + w, y + 15, 0xFF55504C);
                    g.fill(x, y + 13, knob, y + 15, 0xFFFF8C1A);
                    g.fill(knob - 2, y + 11, knob + 3, y + 17, 0xFFFFFFFF);
                    hits.add(new Hit(x, y + 8, w, 12, m, s, -1));
                    y += 23;
                    continue;
                }
                g.drawString(font, s.name, left + 100, y, 0xFFBBBBBB);
                y += 11;
                int x = left + 100;
                for (int i = 0; i < s.options.length; i++) {
                    int w = font.width(s.options[i]) + 10;
                    if (x + w > left + 334) {
                        x = left + 100;
                        y += 16;
                    }
                    card(g, x, y, w, 13, s.value == i ? 0xFFFF8C1A : 0xFF2A2421);
                    g.drawString(font, s.options[i], x + 5, y + 3, 0xFFFFFFFF);
                    hits.add(new Hit(x, y, w, 13, m, s, i));
                    x += w + 4;
                }
                y += 18;
            }
            if (m == PEARL) {
                g.drawString(font, "Может быть запрещено на сервере.", left + 100, y, 0xFFFF5555);
                g.drawString(font, "Если не боишься за акк, юзай.", left + 100, y + 10, 0xFFFF5555);
                y += 23;
            }
            return y;
        }

        private void slide(Hit hit, double mx) {
            double part = Math.max(0, Math.min(1, (mx - hit.x()) / hit.w()));
            hit.setting().value = (int) Math.round(part * (hit.setting().options.length - 1));
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            if (super.mouseClicked(event, doubleClick)) return true;
            double mx = event.x(), my = event.y();
            int left = left(), top = top();
            for (int i = 0; i < TABS.length; i++) {
                int y = top + 32 + i * 22;
                if (mx >= left + 8 && mx < left + 80 && my >= y && my < y + 18) {
                    tab = i;
                    scroll = 0;
                    opened = null;
                    query = "";
                    rebuildWidgets();
                    return true;
                }
            }
            if (mx < left + 88 || my < top + 29 || my >= top + 208) return false;
            for (Hit hit : hits) {
                if (!hit.contains(mx, my)) continue;
                Module m = hit.module();
                if (hit.setting() == null) {
                    if (event.button() == 1) {
                        opened = opened == m ? null : m;
                    } else {
                        m.on = !m.on;
                        if (m == PEARL && m.on) opened = m;
                    }
                } else if (hit.setting().isSlider) {
                    sliding = hit;
                    slide(hit, mx);
                } else {
                    hit.setting().value = hit.option();
                }
                save();
                return true;
            }
            return false;
        }

        @Override
        public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
            if (sliding == null) return false;
            slide(sliding, event.x());
            return true;
        }

        @Override
        public boolean mouseReleased(MouseButtonEvent event) {
            if (sliding != null) save();
            sliding = null;
            return true;
        }

        @Override
        public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
            scroll = Math.max(0, Math.min(maxScroll, scroll - (int) (vertical * 16)));
            return true;
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
