package dev.codex.mycompanion;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.screen.ScreenTexts;
import net.minecraft.text.Text;

public final class CompanionControlScreen extends HandledScreen<CompanionControlHandler> {
    private ButtonWidget feetButton;
    private ButtonWidget trapsButton;

    public CompanionControlScreen(CompanionControlHandler handler, PlayerInventory inventory, Text title) {
        super(handler, inventory, title);
        backgroundWidth = 200;
        backgroundHeight = 112;
    }

    private Text label(String key, int option) {
        return ScreenTexts.composeToggleText(Text.translatable(key), handler.enabled(option));
    }

    private void toggle(int option) {
        if (client != null && client.interactionManager != null) client.interactionManager.clickButton(handler.syncId, option);
    }

    @Override
    protected void init() {
        super.init();
        feetButton = addToggle("screen.my_companion.feet", 0, y + 24);
        trapsButton = addToggle("screen.my_companion.traps", 1, y + 48);
        addDrawableChild(ButtonWidget.builder(ScreenTexts.DONE, button -> close())
                .dimensions(x, y + 92, backgroundWidth, 20).build());
    }

    private ButtonWidget addToggle(String key, int option, int buttonY) {
        return addDrawableChild(ButtonWidget.builder(label(key, option), button -> toggle(option))
                .tooltip(Tooltip.of(Text.translatable(key + "_hint")))
                .dimensions(x, buttonY, backgroundWidth, 20).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        feetButton.setMessage(label("screen.my_companion.feet", 0));
        trapsButton.setMessage(label("screen.my_companion.traps", 1));
        renderBackground(context);
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    protected void drawBackground(DrawContext context, float delta, int mouseX, int mouseY) {
        // The vanilla screen backdrop is drawn in render; there is no inventory panel.
    }

    @Override
    protected void drawForeground(DrawContext context, int mouseX, int mouseY) {
        context.drawCenteredTextWithShadow(textRenderer, title, backgroundWidth / 2, 0, 0xFFFFFF);
    }
}
