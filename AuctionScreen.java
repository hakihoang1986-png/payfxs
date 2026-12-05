package com.payfx;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** The Ctrl+J menu. */
final class AuctionScreen extends Screen {
    private static final int[] TIMES = {30, 60, 120, 300};
    private static int time = 1;
    private static int slot = -1;
    private static String minimumText = "1m";

    private EditBox minimumBox;
    private String error = "";

    AuctionScreen() {
        super(Component.literal("Auction"));
    }

    private int gridX() {
        return width / 2 - 99;
    }

    private int top() {
        return Math.max(4, height / 2 - 100);
    }

    private int slotX(int i) {
        return gridX() + (i % 9) * 22;
    }

    private int slotY(int i) {
        return top() + 24 + (i / 9) * 22;
    }

    private ItemStack stack(int i) {
        return Minecraft.getInstance().player.getInventory().getItem(i);
    }

    @Override
    protected void init() {
        for (int i = 0; i < 36; i++) {
            final int index = i;
            addRenderableWidget(Button.builder(Component.empty(), button -> slot = index)
                    .bounds(slotX(i), slotY(i), 20, 20).build());
        }

        minimumBox = new EditBox(font, gridX() + 80, top() + 128, 118, 18, Component.literal("Minimum bid"));
        minimumBox.setValue(minimumText);
        minimumBox.setResponder(text -> minimumText = text);
        addRenderableWidget(minimumBox);

        addRenderableWidget(Button.builder(Component.literal("Timer: " + TIMES[time] + "s"), button -> {
            time = (time + 1) % TIMES.length;
            button.setMessage(Component.literal("Timer: " + TIMES[time] + "s"));
        }).bounds(gridX(), top() + 150, 198, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Start auction"), button -> start())
                .bounds(gridX(), top() + 173, 98, 20).build());
        addRenderableWidget(Button.builder(Component.literal("End now"), button -> {
            Auction.finish();
            onClose();
        }).bounds(gridX() + 100, top() + 173, 98, 20).build());
    }

    private void start() {
        long minimum = PaymentParser.parseAmount(minimumText);
        if (Auction.running()) {
            error = "An auction is already running";
        } else if (slot < 0 || stack(slot).isEmpty()) {
            error = "Click an item first";
        } else if (minimum < 0) {
            error = "Minimum bid: try 500k, 1m or 2b";
        } else {
            Auction.start(stack(slot), minimum, TIMES[time]);
            onClose();
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);

        String title = Auction.HOST + "'s Auction - click your item";
        graphics.text(font, title, width / 2 - font.width(title) / 2, top() + 8, 0xFFFFAA00, true);

        for (int i = 0; i < 36; i++) {
            if (i == slot) graphics.fill(slotX(i), slotY(i), slotX(i) + 20, slotY(i) + 20, 0x8055FF55);
            if (!stack(i).isEmpty()) graphics.item(stack(i), slotX(i) + 2, slotY(i) + 2);
        }

        String chosen = slot < 0 || stack(slot).isEmpty() ? "No item picked"
                : "Selling: " + stack(slot).getCount() + "x " + stack(slot).getHoverName().getString();
        graphics.text(font, chosen, gridX(), top() + 116, 0xFFFFFFFF, true);
        graphics.text(font, "Minimum bid", gridX(), top() + 133, 0xFFFFFFFF, true);
        if (!error.isEmpty()) graphics.text(font, error, gridX(), top() + 196, 0xFFFF5555, true);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
