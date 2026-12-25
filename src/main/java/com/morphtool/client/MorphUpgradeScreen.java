package com.morphtool.client;

import com.morphtool.capability.CombatPreference;
import com.morphtool.capability.IMorphToolData;
import com.morphtool.capability.MorphToolCapability;
import com.morphtool.menu.MorphUpgradeMenu;
import com.morphtool.network.C2SCycleProximityPacket;
import com.morphtool.network.C2SToggleCombatPrefPacket;
import com.morphtool.network.C2SToggleSkinMimicPacket;
import com.morphtool.network.C2SToggleStandingCritPacket;
import com.morphtool.network.ModNetwork;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public class MorphUpgradeScreen extends AbstractContainerScreen<MorphUpgradeMenu> {
    private Button combatModeButton;
    private Button proximityRangeButton;
    private Button standingCritButton;
    private Button skinMimicButton;

    public MorphUpgradeScreen(MorphUpgradeMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 176;
        this.imageHeight = 184;
        this.inventoryLabelY = 90;
    }

    @Override
    protected void init() {
        super.init();

        // 2x2 整齐对称布局（横向对齐 9 格槽位 leftPos + 7 ~ leftPos + 169）
        this.combatModeButton = this.addRenderableWidget(Button.builder(
                        getCombatModeLabel(),
                        btn -> ModNetwork.sendToServer(new C2SToggleCombatPrefPacket()))
                .bounds(this.leftPos + 7, this.topPos + 48, 79, 16)
                .build());

        this.proximityRangeButton = this.addRenderableWidget(Button.builder(
                        getProximityRangeLabel(),
                        btn -> ModNetwork.sendToServer(new C2SCycleProximityPacket()))
                .bounds(this.leftPos + 90, this.topPos + 48, 79, 16)
                .build());

        this.standingCritButton = this.addRenderableWidget(Button.builder(
                        getStandingCritLabel(),
                        btn -> ModNetwork.sendToServer(new C2SToggleStandingCritPacket()))
                .bounds(this.leftPos + 7, this.topPos + 67, 79, 16)
                .build());

        this.skinMimicButton = this.addRenderableWidget(Button.builder(
                        getSkinMimicLabel(),
                        btn -> ModNetwork.sendToServer(new C2SToggleSkinMimicPacket()))
                .bounds(this.leftPos + 90, this.topPos + 67, 79, 16)
                .build());
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (this.combatModeButton != null) {
            this.combatModeButton.setMessage(getCombatModeLabel());
        }
        if (this.proximityRangeButton != null) {
            this.proximityRangeButton.setMessage(getProximityRangeLabel());
        }
        if (this.standingCritButton != null) {
            this.standingCritButton.setMessage(getStandingCritLabel());
        }
        if (this.skinMimicButton != null) {
            this.skinMimicButton.setMessage(getSkinMimicLabel());
        }
    }

    private Component getCombatModeLabel() {
        if (this.minecraft != null && this.minecraft.player != null) {
            CombatPreference pref = MorphToolCapability.get(this.minecraft.player)
                    .map(IMorphToolData::getCombatPreference)
                    .orElse(CombatPreference.SWORD);
            return Component.translatable(pref == CombatPreference.AXE
                    ? "gui.morphtool.combat_mode.axe"
                    : "gui.morphtool.combat_mode.sword");
        }
        return Component.translatable("gui.morphtool.combat_mode.sword");
    }

    private Component getProximityRangeLabel() {
        int range = 2;
        if (this.minecraft != null && this.minecraft.player != null) {
            range = MorphToolCapability.get(this.minecraft.player)
                    .map(IMorphToolData::getCombatProximityRange)
                    .orElse(2);
        }
        if (range <= 0) {
            return Component.translatable("gui.morphtool.proximity.off");
        }
        return Component.translatable("gui.morphtool.proximity.range", range);
    }

    private Component getStandingCritLabel() {
        boolean enabled = false;
        if (this.minecraft != null && this.minecraft.player != null) {
            enabled = MorphToolCapability.get(this.minecraft.player)
                    .map(IMorphToolData::isStandingCritEnabled)
                    .orElse(false);
        }
        return Component.translatable(enabled
                ? "gui.morphtool.standing_crit.on"
                : "gui.morphtool.standing_crit.off");
    }

    private Component getSkinMimicLabel() {
        boolean enabled = true;
        if (this.minecraft != null && this.minecraft.player != null) {
            enabled = MorphToolCapability.get(this.minecraft.player)
                    .map(IMorphToolData::isSkinMimicEnabled)
                    .orElse(true);
        }
        return Component.translatable(enabled
                ? "gui.morphtool.skin_mimic.on"
                : "gui.morphtool.skin_mimic.off");
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        int x = this.leftPos;
        int y = this.topPos;

        guiGraphics.fill(x, y, x + imageWidth, y + imageHeight, 0xFFC6C6C6);
        guiGraphics.fill(x + 2, y + 2, x + imageWidth - 2, y + imageHeight - 2, 0xFFD8D8D8);

        for (int col = 0; col < IMorphToolData.SLOT_COUNT; col++) {
            drawSlotBox(guiGraphics, x + 7 + col * 18, y + 25);
        }

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                drawSlotBox(guiGraphics, x + 7 + col * 18, y + 101 + row * 18);
            }
        }
        for (int col = 0; col < 9; col++) {
            drawSlotBox(guiGraphics, x + 7 + col * 18, y + 159);
        }
    }

    private void drawSlotBox(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 18, y + 18, 0xFF373737);
        g.fill(x + 1, y + 1, x + 17, y + 17, 0xFF8B8B8B);
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(guiGraphics);
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        this.renderTooltip(guiGraphics, mouseX, mouseY);
    }
}
