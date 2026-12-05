package com.payfx;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.LinkedHashMap;
import java.util.Map;

/** A highest-bid-wins auction. It only reads payments and draws on your screen. */
final class Auction {
    static final String HOST = "wrexps";

    private static final Map<String, Long> bids = new LinkedHashMap<>(); // name -> total paid
    private static ItemStack item = ItemStack.EMPTY;
    private static long minimum;
    private static long endsAt;
    private static boolean running;
    private static String leader;
    private static String result = "";
    private static long resultUntil;

    static boolean running() {
        return running;
    }

    static void start(ItemStack chosen, long minimumBid, int seconds) {
        bids.clear();
        item = chosen.copy();
        minimum = minimumBid;
        endsAt = System.currentTimeMillis() + seconds * 1000L;
        leader = null;
        result = "";
        resultUntil = 0;
        running = true;
    }

    static void onPayment(String name, long amount) {
        if (!running) {
            // late payment after an auction: it must be paid back too
            if (!item.isEmpty() && !name.equals(leader)) {
                bids.merge(name, amount, Long::sum);
                say("Late payment from " + name + ". Refund " + money(amount));
            }
            return;
        }
        long total = bids.merge(name, amount, Long::sum);
        if (total >= minimum && (leader == null || total > bids.get(leader))) leader = name;
    }

    static void tick() {
        if (running && System.currentTimeMillis() >= endsAt) finish();
    }

    static void finish() {
        if (!running) return;
        running = false;
        result = leader == null ? "No winner"
                : "WINNER: " + leader + " with " + money(bids.get(leader));
        resultUntil = System.currentTimeMillis() + 15000;
        say(result + " - " + itemName());
        listRefunds();
    }

    static void listRefunds() {
        boolean any = false;
        for (Map.Entry<String, Long> bid : bids.entrySet()) {
            if (bid.getKey().equals(leader)) continue;
            say("Refund: /pay " + bid.getKey() + " " + bid.getValue());
            any = true;
        }
        if (!any) say("Nobody to refund.");
    }

    private static String itemName() {
        return item.getCount() + "x " + item.getHoverName().getString();
    }

    private static void say(String text) {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null) {
            client.player.sendSystemMessage(Component.literal("[Auction] " + text));
        }
    }

    static String money(long amount) {
        String[] units = {"", "K", "M", "B", "T"};
        double value = amount;
        int unit = 0;
        while (value >= 1000 && unit < units.length - 1) {
            value /= 1000;
            unit++;
        }
        String number = String.format(java.util.Locale.ROOT, "%.2f", value).replaceAll("\\.?0+$", "");
        return "$" + number + units[unit];
    }

    static void draw(GuiGraphicsExtractor graphics) {
        if (!running && System.currentTimeMillis() > resultUntil) return;
        Minecraft client = Minecraft.getInstance();
        int x = 6, y = 6;
        graphics.fill(x, y, x + 190, y + 66, 0xC0000000);
        graphics.fill(x, y, x + 190, y + 2, 0xFFFFAA00);
        graphics.text(client.font, HOST + "'s AUCTION", x + 6, y + 7, 0xFFFFAA00, true);
        graphics.item(item, x + 6, y + 20);
        graphics.text(client.font, itemName(), x + 26, y + 24, 0xFFFFFFFF, true);

        String top = leader == null ? "No bids yet. Min " + money(minimum)
                : "Top: " + leader + " " + money(bids.get(leader));
        graphics.text(client.font, top, x + 6, y + 40, 0xFF55FF55, true);

        long left = Math.max(0, (endsAt - System.currentTimeMillis() + 999) / 1000);
        String status = running ? "/pay " + HOST + " to bid  |  " + left + "s" : result;
        graphics.text(client.font, status, x + 6, y + 53, 0xFFFFFF55, true);
    }
}
