package dev.codex.mycompanion.client;

import dev.codex.mycompanion.CompanionControlMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class CompanionControlScreen extends AbstractContainerScreen<CompanionControlMenu> {
    private Button feetButton;
    private Button trapsButton;

    public CompanionControlScreen(CompanionControlMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 200, 112);
    }

    private Component label(String key, int option) {
        return CommonComponents.optionStatus(Component.translatable(key), menu.enabled(option));
    }

    private void toggle(int option) {
        if (minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, option);
    }

    @Override
    protected void init() {
        super.init();
        feetButton = addToggle("screen.my_companion.feet", 0, topPos + 24);
        trapsButton = addToggle("screen.my_companion.traps", 1, topPos + 48);
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
                .bounds(leftPos, topPos + 92, imageWidth, 20).build());
    }

    private Button addToggle(String key, int option, int buttonY) {
        return addRenderableWidget(Button.builder(label(key, option), button -> toggle(option))
                .tooltip(Tooltip.create(Component.translatable(key + "_hint")))
                .bounds(leftPos, buttonY, imageWidth, 20).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        feetButton.setMessage(label("screen.my_companion.feet", 0));
        trapsButton.setMessage(label("screen.my_companion.traps", 1));
        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        graphics.centeredText(font, title, imageWidth / 2, 0, 0xFFFFFFFF);
    }
}
