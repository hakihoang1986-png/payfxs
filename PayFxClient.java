package com.payfx;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.Random;

public class PayFxClient implements ClientModInitializer {
    private static final int BIG_TICKS = 160;      // 8 seconds
    private static final long POPUP_MS = 6000;
    private static final double DISTANCE = 30;     // blocks in front of you

    private record Popup(String text, long born) {}

    private final Random random = new Random();
    private final ArrayDeque<PaymentParser.Payment> queue = new ArrayDeque<>();
    private final ArrayDeque<Popup> popups = new ArrayDeque<>();

    private PaymentParser.Payment active;
    private ClientLevel activeLevel;
    private int age;
    private double ox, oy, oz;
    private boolean menuKeyWasDown;
    private boolean openMenu;

    @Override
    public void onInitializeClient() {
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) handle(PaymentParser.parse(message.getString()));
        });
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("payfx", "hud"), this::draw);

        // /payfx test 10m   (runs only on your computer, nothing is sent to the server)
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) ->
            dispatcher.register(ClientCommands.literal("payfx")
                .then(ClientCommands.literal("auction").executes(context -> {
                    openMenu = true;
                    return 1;
                }))
                .then(ClientCommands.literal("refunds").executes(context -> {
                    Auction.listRefunds();
                    return 1;
                }))
                .then(ClientCommands.literal("test")
                    .then(ClientCommands.argument("amount", StringArgumentType.word())
                        .executes(context -> {
                            String text = StringArgumentType.getString(context, "amount");
                            long amount = PaymentParser.parseAmount(text);
                            if (amount < 0) {
                                context.getSource().sendFeedback(Component.literal("Try 10m, 1b or 10b"));
                                return 0;
                            }
                            handle(new PaymentParser.Payment("TestPlayer", amount, "$" + text.toUpperCase()));
                            return 1;
                        })))));
    }

    private void handle(PaymentParser.Payment payment) {
        if (payment == null) return;
        Auction.onPayment(payment.name(), payment.amount());
        PaymentParser.Tier tier = PaymentParser.tierFor(payment.amount());
        if (tier == PaymentParser.Tier.NONE) return;

        popups.addFirst(new Popup(payment.name() + " paid " + payment.shown(), System.currentTimeMillis()));
        while (popups.size() > 5) popups.removeLast();

        if (tier != PaymentParser.Tier.SIDE && queue.size() < 5) queue.add(payment);
    }

    // Ctrl+J (or /payfx auction) opens the auction menu.
    private void menuKey(Minecraft client) {
        boolean ctrl = InputConstants.isKeyDown(client.getWindow(), InputConstants.KEY_LCONTROL)
                || InputConstants.isKeyDown(client.getWindow(), InputConstants.KEY_RCONTROL);
        boolean down = ctrl && InputConstants.isKeyDown(client.getWindow(), InputConstants.KEY_J);
        if (client.player != null && client.screen == null && ((down && !menuKeyWasDown) || openMenu)) {
            openMenu = false;
            client.setScreen(new AuctionScreen());
        }
        menuKeyWasDown = down;
    }

    private void tick(Minecraft client) {
        menuKey(client);
        Auction.tick();
        if (client.player == null || client.level == null) {
            active = null;
            queue.clear();
            return;
        }
        if (active != null && activeLevel != client.level) active = null;

        if (active == null) {
            active = queue.poll();
            if (active == null) return;
            activeLevel = client.level;
            age = 0;
            double yaw = Math.toRadians(client.player.getYRot());
            ox = client.player.getX() - Math.sin(yaw) * DISTANCE;
            oy = client.player.getY();
            oz = client.player.getZ() + Math.cos(yaw) * DISTANCE;
        }

        if (isVolcano()) volcano(client); else nuke(client);
        extraEffects(client);
        if (++age >= BIG_TICKS) active = null;
    }

    private boolean isVolcano() {
        return PaymentParser.tierFor(active.amount()) == PaymentParser.Tier.VOLCANO;
    }

    // Everything below is particles and sound only. No blocks change.
    private void nuke(Minecraft client) {
        if (age == 0) {
            sound(client, "entity.generic.explode", 1.0f, 0.5f);
            sound(client, "entity.lightning_bolt.thunder", 1.0f, 0.6f);
            for (int i = 0; i < 12; i++) {
                spawn(client, ParticleTypes.EXPLOSION_EMITTER, spread(6), 1 + spread(2), spread(6), 0, 0, 0);
            }
        }
        if (age == 15 || age == 35) sound(client, "entity.generic.explode", 1.0f, 0.4f);

        double top = Math.min(24, age * 0.6);
        if (age < 100) {
            // stem
            for (int i = 0; i < 14; i++) {
                spawn(client, ParticleTypes.CAMPFIRE_SIGNAL_SMOKE,
                        spread(2), random.nextDouble() * top, spread(2), 0, 0.02, 0);
                spawn(client, ParticleTypes.FLAME,
                        spread(2), random.nextDouble() * top, spread(2), 0, 0.15, 0);
            }
            // shockwave along the ground
            if (age < 30) {
                for (int i = 0; i < 40; i++) {
                    double a = i * Math.PI * 2 / 40;
                    spawn(client, ParticleTypes.LARGE_SMOKE,
                            Math.cos(a) * age * 0.8, 0.5, Math.sin(a) * age * 0.8, 0, 0.02, 0);
                }
            }
            // mushroom cap
            if (age > 30) {
                for (int i = 0; i < 30; i++) {
                    double a = random.nextDouble() * Math.PI * 2;
                    double r = Math.sqrt(random.nextDouble()) * 11;
                    spawn(client, i % 3 == 0 ? ParticleTypes.FLAME : ParticleTypes.CAMPFIRE_SIGNAL_SMOKE,
                            Math.cos(a) * r, 24 + (11 - r) * 0.5 + spread(1), Math.sin(a) * r, 0, 0.01, 0);
                }
                if (age % 10 == 0) spawn(client, ParticleTypes.EXPLOSION_EMITTER, spread(7), 25, spread(7), 0, 0, 0);
            }
        }
    }

    private void volcano(Minecraft client) {
        if (age == 0) sound(client, "entity.lightning_bolt.thunder", 1.0f, 0.5f);
        if (age % 20 == 0) sound(client, "entity.generic.explode", 0.9f, 0.5f);
        if (age % 8 == 0) sound(client, "block.lava.pop", 1.0f, 0.7f);

        // cone: wide at the bottom, narrow at the top
        for (int i = 0; i < 40; i++) {
            double h = random.nextDouble() * 14;
            double r = 16 - h * 0.9;
            double a = random.nextDouble() * Math.PI * 2;
            spawn(client, i % 4 == 0 ? ParticleTypes.LAVA : ParticleTypes.FLAME,
                    Math.cos(a) * r, h, Math.sin(a) * r, 0, 0, 0);
        }
        if (age > 20) {
            // eruption
            for (int i = 0; i < 25; i++) {
                spawn(client, ParticleTypes.FLAME, spread(2), 14, spread(2),
                        spread(0.4), 0.6 + random.nextDouble() * 0.8, spread(0.4));
                spawn(client, ParticleTypes.LAVA, spread(3), 14 + random.nextDouble() * 6, spread(3), 0, 0, 0);
            }
            for (int i = 0; i < 6; i++) {
                spawn(client, ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, spread(3), 16, spread(3), 0, 0.15, 0);
            }
            if (age % 12 == 0) spawn(client, ParticleTypes.EXPLOSION_EMITTER, spread(2), 15, spread(2), 0, 0, 0);
        }
    }

    // Extra VFX on top of the nuke and volcano.
    private void extraEffects(Minecraft client) {
        boolean volcano = isVolcano();

        // opening blast: sparks flying in every direction
        if (age == 0) {
            for (int i = 0; i < 250; i++) {
                spawn(client, i % 2 == 0 ? ParticleTypes.FIREWORK : ParticleTypes.END_ROD,
                        0, 4, 0, spread(1.2), random.nextDouble() * 1.2, spread(1.2));
            }
            spawn(client, ParticleTypes.SONIC_BOOM, 0, 4, 0, 0, 0, 0);
        }

        // two spinning spirals around the blast
        if (age < 100) {
            for (int i = 0; i < 2; i++) {
                for (int j = 0; j < 6; j++) {
                    double h = (age * 0.4 + j * 4) % 28;
                    double a = age * 0.3 + i * Math.PI + j * 0.5;
                    spawn(client, volcano ? ParticleTypes.FLAME : ParticleTypes.SOUL_FIRE_FLAME,
                            Math.cos(a) * 13, h, Math.sin(a) * 13, 0, 0.05, 0);
                }
            }
        }

        // repeating shockwave rings
        if (age % 20 < 10 && age < 120) {
            double r = (age % 20) * 2.2 + 3;
            for (int i = 0; i < 48; i++) {
                double a = i * Math.PI * 2 / 48;
                spawn(client, ParticleTypes.ELECTRIC_SPARK, Math.cos(a) * r, 1, Math.sin(a) * r, 0, 0.1, 0);
            }
        }

        // fireworks bursting in the sky
        if (age > 30 && age % 10 == 0) {
            double x = spread(18), y = 20 + random.nextDouble() * 14, z = spread(18);
            for (int i = 0; i < 70; i++) {
                spawn(client, volcano ? ParticleTypes.LAVA : ParticleTypes.FIREWORK,
                        x, y, z, spread(0.5), spread(0.5), spread(0.5));
            }
            sound(client, "entity.firework_rocket.large_blast", 0.8f, 0.9f);
        }

        // ash raining down around you
        for (int i = 0; i < 15; i++) {
            spawn(client, volcano ? ParticleTypes.WHITE_ASH : ParticleTypes.ASH,
                    spread(25), 4 + random.nextDouble() * 12, spread(25), 0, -0.05, 0);
        }
    }

    private double spread(double size) {
        return (random.nextDouble() * 2 - 1) * size;
    }

    private void spawn(Minecraft client, ParticleOptions type, double x, double y, double z,
                       double vx, double vy, double vz) {
        client.level.addParticle(type, true, true, ox + x, oy + y, oz + z, vx, vy, vz);
    }

    private void sound(Minecraft client, String id, float volume, float pitch) {
        SoundEvent event = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace(id));
        client.level.playLocalSound(client.player.getX(), client.player.getY(), client.player.getZ(),
                event, SoundSource.PLAYERS, volume, pitch, false);
    }

    private void draw(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        Minecraft client = Minecraft.getInstance();
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        Auction.draw(graphics);

        if (active != null) {
            // screen flash at the start
            if (age < 20) {
                int alpha = (20 - age) * 10;
                int rgb = isVolcano() ? 0xFF4500 : 0xFFFFFF;
                graphics.fill(0, 0, width, height, (alpha << 24) | rgb);
            }
            int color = isVolcano() ? 0xFF7700 : 0xFFEE33;

            // glowing border that pulses
            int glow = 40 + (int) (30 * Math.sin(age * 0.5));
            for (int i = 0; i < 6; i++) {
                int a = (glow * (6 - i) / 6) << 24;
                int d = i * 4;
                graphics.fill(d, d, width - d, d + 4, a | color);
                graphics.fill(d, height - d - 4, width - d, height - d, a | color);
                graphics.fill(d, d + 4, d + 4, height - d - 4, a | color);
                graphics.fill(width - d - 4, d + 4, width - d, height - d - 4, a | color);
            }

            // embers falling down the screen
            for (int i = 0; i < 60; i++) {
                int x = Math.floorMod(i * 97 + age, Math.max(1, width));
                int y = Math.floorMod(i * 53 + age * (3 + i % 4), Math.max(1, height));
                graphics.fill(x, y, x + 2, y + 2, 0xC0000000 | color);
            }

            // big pulsing title
            String title = isVolcano() ? "VOLCANO!" : "NUKE!";
            float scale = 3.0f + (float) Math.sin(age * 0.4) * 0.3f;
            graphics.pose().pushMatrix();
            graphics.pose().translate(width / 2.0f, height / 5.0f);
            graphics.pose().scale(scale, scale);
            graphics.text(client.font, title, -client.font.width(title) / 2, -4, 0xFF000000 | color, true);
            graphics.pose().popMatrix();

            String who = active.name() + " paid " + active.shown();
            graphics.text(client.font, who, (width - client.font.width(who)) / 2, height / 5 + 22,
                    0xFFFFFFFF, true);
        }

        // side popups, right edge
        long now = System.currentTimeMillis();
        int y = height / 3;
        for (Iterator<Popup> it = popups.iterator(); it.hasNext(); ) {
            Popup popup = it.next();
            if (now - popup.born() > POPUP_MS) {
                it.remove();
                continue;
            }
            int w = client.font.width(popup.text()) + 12;
            graphics.fill(width - w - 4, y, width - 4, y + 16, 0xB0000000);
            graphics.fill(width - w - 4, y, width - w - 2, y + 16, 0xFF55FF55);
            graphics.text(client.font, popup.text(), width - w + 2, y + 4, 0xFF55FF55, true);
            y += 19;
        }
    }
}
