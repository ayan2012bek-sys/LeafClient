package com.myvisual;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.glfw.GLFW;

public class MyVisual implements ClientModInitializer {
    static boolean skull = true, crosshair = true, keys = true, hitSound = true;
    static boolean armor = true, effects = true, totems = true, deathMark = true;
    static String death = "";
    private static final Path CONFIG =
            FabricLoader.getInstance().getConfigDir().resolve("myvisual.properties");

    @Override
    public void onInitializeClient() {
        load();
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player != null && client.player.isDeadOrDying()) {
                death = "Смерть: " + client.player.blockPosition().toShortString();
            }
        });
        HudElementRegistry.addLast(
                Identifier.fromNamespaceAndPath("myvisual", "info"),
                (graphics, delta) -> drawInfo(graphics));
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("myvisual", "main"));
        KeyMapping openMenu = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.myvisual.menu", InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_RIGHT_SHIFT, category));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openMenu.consumeClick()) {
                if (client.screen == null) client.setScreen(new Menu());
            }
        });

        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (hitSound && world.isClientSide() && entity instanceof Player) {
                player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6f, 1.5f);
            }
            return InteractionResult.PASS;
        });

        HudElementRegistry.addLast(
                Identifier.fromNamespaceAndPath("myvisual", "crosshair"),
                (graphics, delta) -> drawCrosshair(graphics));

        HudElementRegistry.addLast(
                Identifier.fromNamespaceAndPath("myvisual", "keys"),
                (graphics, delta) -> drawKeys(graphics));

        HudElementRegistry.addLast(
                Identifier.fromNamespaceAndPath("myvisual", "skull"),
                (graphics, delta) -> drawSkull(graphics));
    }

    private static void drawSkull(GuiGraphics graphics) {
        Minecraft mc = Minecraft.getInstance();
        if (!skull || !(mc.hitResult instanceof EntityHitResult hit)) return;
        if (!(hit.getEntity() instanceof Player target) || target.isInvisible()) return;

        graphics.drawCenteredString(mc.font, "☠",
                graphics.guiWidth() / 2, graphics.guiHeight() / 2 - 20, 0xFFFF3333);
    }

    private static void drawCrosshair(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (!crosshair || !mc.options.getCameraType().isFirstPerson()) return;
        boolean onPlayer = mc.hitResult instanceof EntityHitResult hit
                && hit.getEntity() instanceof Player target && !target.isInvisible();
        int color = onPlayer ? 0xFFFF3333 : 0xFF33FFFF;
        int x = g.guiWidth() / 2, y = g.guiHeight() / 2;
        g.fill(x - 7, y, x - 2, y + 1, color);
        g.fill(x + 3, y, x + 8, y + 1, color);
        g.fill(x, y - 7, x + 1, y - 2, color);
        g.fill(x, y + 3, x + 1, y + 8, color);
    }

    private static void drawKeys(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (!keys) return;
        key(g, "W", mc.options.keyUp, 27, 30, 20);
        key(g, "A", mc.options.keyLeft, 5, 52, 20);
        key(g, "S", mc.options.keyDown, 27, 52, 20);
        key(g, "D", mc.options.keyRight, 49, 52, 20);
        key(g, "ЛКМ", mc.options.keyAttack, 5, 74, 31);
        key(g, "ПКМ", mc.options.keyUse, 38, 74, 31);
        key(g, "ПРОБЕЛ", mc.options.keyJump, 5, 96, 64);
    }

    private static void key(GuiGraphics g, String name, KeyMapping key, int x, int y, int w) {
        g.fill(x, y, x + w, y + 20, key.isDown() ? 0xCCFFFFFF : 0x80000000);
        g.drawCenteredString(Minecraft.getInstance().font, name, x + w / 2, y + 6,
                key.isDown() ? 0xFF000000 : 0xFFFFFFFF);
    }

    private static void drawInfo(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        int y = 125;
        if (totems) {
            int count = mc.player.getInventory().countItem(Items.TOTEM_OF_UNDYING);
            y = line(g, "Тотемы: " + count, y);
        }
        if (effects) {
            for (MobEffectInstance e : mc.player.getActiveEffects()) {
                int sec = e.getDuration() / 20;
                String time = e.isInfiniteDuration() ? "∞"
                        : String.format("%d:%02d", sec / 60, sec % 60);
                String level = e.getAmplifier() > 0 ? " " + (e.getAmplifier() + 1) : "";
                y = line(g, e.getEffect().value().getDisplayName().getString()
                        + level + " " + time, y);
            }
        }
        if (deathMark && !death.isEmpty()) line(g, death, y);
        if (armor) {
            EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                    EquipmentSlot.LEGS, EquipmentSlot.FEET};
            int ay = g.guiHeight() / 2 - 36;
            for (EquipmentSlot slot : slots) {
                ItemStack item = mc.player.getItemBySlot(slot);
                if (!item.isEmpty()) {
                    int x = g.guiWidth() - 55;
                    g.renderItem(item, x, ay);
                    if (item.isDamageableItem()) {
                        int left = item.getMaxDamage() - item.getDamageValue();
                        g.drawString(mc.font, String.valueOf(left), x + 20, ay + 4, 0xFFFFFFFF);
                    }
                }
                ay += 18;
            }
        }
    }

    private static int line(GuiGraphics g, String text, int y) {
        g.drawString(Minecraft.getInstance().font, text, 5, y, 0xFFFFFFFF);
        return y + 11;
    }

    private static void load() {
        if (!Files.exists(CONFIG)) return;
        Properties p = new Properties();
        try (var in = Files.newInputStream(CONFIG)) {
            p.load(in);
        } catch (IOException e) {
            return;
        }
        skull = read(p, "skull");
        crosshair = read(p, "crosshair");
        keys = read(p, "keys");
        hitSound = read(p, "hitSound");
        armor = read(p, "armor");
        effects = read(p, "effects");
        totems = read(p, "totems");
        deathMark = read(p, "deathMark");
    }

    private static boolean read(Properties p, String name) {
        return Boolean.parseBoolean(p.getProperty(name, "true"));
    }

    private static void save() {
        Properties p = new Properties();
        p.setProperty("skull", "" + skull);
        p.setProperty("crosshair", "" + crosshair);
        p.setProperty("keys", "" + keys);
        p.setProperty("hitSound", "" + hitSound);
        p.setProperty("armor", "" + armor);
        p.setProperty("effects", "" + effects);
        p.setProperty("totems", "" + totems);
        p.setProperty("deathMark", "" + deathMark);
        try (var out = Files.newOutputStream(CONFIG)) {
            p.store(out, "My Visual");
        } catch (IOException e) {
            System.err.println("MyVisual: настройки не сохранены: " + e);
        }
    }

    static class Menu extends Screen {
        Menu() {
            super(Component.literal("My Visual"));
        }

        @Override
        protected void init() {
            toggle(0, "Череп", () -> skull, () -> skull = !skull);
            toggle(1, "Прицел", () -> crosshair, () -> crosshair = !crosshair);
            toggle(2, "Keystrokes", () -> keys, () -> keys = !keys);
            toggle(3, "Звук удара", () -> hitSound, () -> hitSound = !hitSound);
            toggle(4, "Броня", () -> armor, () -> armor = !armor);
            toggle(5, "Эффекты", () -> effects, () -> effects = !effects);
            toggle(6, "Тотемы", () -> totems, () -> totems = !totems);
            toggle(7, "Место смерти", () -> deathMark, () -> deathMark = !deathMark);
        }

        private void toggle(int row, String name, java.util.function.BooleanSupplier on, Runnable flip) {
            addRenderableWidget(Button.builder(label(name, on.getAsBoolean()), button -> {
                flip.run();
                save();
                button.setMessage(label(name, on.getAsBoolean()));
            }).bounds(width / 2 - 154 + (row % 2) * 158, height / 2 - 45 + (row / 2) * 24, 150, 20).build());
        }

        private static Component label(String name, boolean on) {
            return Component.literal(name + ": " + (on ? "ВКЛ" : "ВЫКЛ"));
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            super.render(graphics, mouseX, mouseY, delta);
            graphics.drawCenteredString(font, title, width / 2, height / 2 - 60, 0xFFFFFFFF);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
