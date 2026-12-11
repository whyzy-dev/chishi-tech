package dev.codex.villagerbalance;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.MerchantScreen;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;

public final class BalanceTradeScreen extends MerchantScreen {
    private final BalanceTradeHandler balance;

    public BalanceTradeScreen(BalanceTradeHandler handler, PlayerInventory inventory, Text title) {
        super(handler, inventory, title);
        this.balance = handler;
    }

    @Override
    protected void drawForeground(DrawContext context, int mouseX, int mouseY) {
        super.drawForeground(context, mouseX, mouseY);
        drawStack(context, 0, balance.depositedCurrency(0));
        drawStack(context, 1, balance.depositedCurrency(1));
        drawStack(context, 2, balance.availableOutput());
    }

    private void drawStack(DrawContext context, int slotId, ItemStack stack) {
        if (!stack.isEmpty()) {
            var slot = balance.getSlot(slotId);
            context.drawItem(stack, slot.x, slot.y);
            drawTradeStackCount(context, textRenderer, stack, slot.x, slot.y);
        }
    }

    public static void drawTradeStackCount(DrawContext context, TextRenderer renderer, ItemStack stack, int x, int y) {
        if (stack.getCount() < 1_000) {
            context.drawItemInSlot(renderer, stack, x, y);
            return;
        }
        String count = Integer.toString(stack.getCount());
        int width = renderer.getWidth(count);
        float scale = Math.min(1.0F, 20.0F / width);
        var matrices = context.getMatrices();
        matrices.push();
        matrices.translate(x + 17, y + 10, 200);
        matrices.scale(scale, scale, 1.0F);
        context.drawTextWithShadow(renderer, count, -width, 0, 0xFFFFFF);
        matrices.pop();
    }

    @Override
    protected void drawMouseoverTooltip(DrawContext context, int mouseX, int mouseY) {
        super.drawMouseoverTooltip(context, mouseX, mouseY);
        if (focusedSlot == null) {
            return;
        }
        ItemStack stack = focusedSlot.id == 2 ? balance.availableOutput() : balance.depositedCurrency(focusedSlot.id);
        if (!stack.isEmpty()) {
            context.drawItemTooltip(textRenderer, stack, mouseX, mouseY);
        }
    }
}
