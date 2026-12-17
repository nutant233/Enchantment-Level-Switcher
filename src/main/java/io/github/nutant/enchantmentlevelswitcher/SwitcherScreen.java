package io.github.nutant.enchantmentlevelswitcher;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import io.github.nutant.enchantmentlevelswitcher.api.SwitcherTypes.Row;

import java.util.*;

public final class SwitcherScreen extends Screen {

    SwitcherMod.State state;
    private final int[] offsets = { 0, 0 };
    private List<Row> current = List.of(), deleted = List.of();
    private boolean waiting;

    SwitcherScreen(SwitcherMod.State state) {
        super(Component.translatable("screen.enchantmentlevelswitcher.title"));
        this.state = state;
    }

    void update(SwitcherMod.State value) {
        state = value;
        waiting = false;
        rebuildWidgets();
    }

    private int visible() {
        return Math.max(1, (height - 110) / 46);
    }

    private int left() {
        return Math.max(8, (width - Math.min(760, width - 16)) / 2);
    }

    private int columnWidth() {
        return (Math.min(760, width - 16) - 12) / 2;
    }

    @Override
    protected void init() {
        if (minecraft.level == null) return;
        var rows = EditData.rows(state.stack(), minecraft.level.registryAccess());
        current = rows.stream().filter(r -> r.level() > 0).toList();
        deleted = rows.stream().filter(r -> r.level() == 0 && r.recorded()).toList();
        for (int col = 0; col < 2; col++) {
            List<Row> list = col == 0 ? current : deleted;
            offsets[col] = Math.min(offsets[col], Math.max(0, list.size() - visible()));
            int x = left() + col * (columnWidth() + 12);
            for (int index = offsets[col]; index < Math.min(list.size(), offsets[col] + visible()); index++) {
                var row = list.get(index);
                int y = 66 + (index - offsets[col]) * 46;
                if (col == 0) {
                    int bw = (columnWidth() - 4) / 3;
                    button(x, y + 16, bw, "screen.enchantmentlevelswitcher.lower", row, 0);
                    button(x + bw + 2, y + 16, bw, "screen.enchantmentlevelswitcher.delete", row, 1);
                    button(x + 2 * (bw + 2), y + 16, bw, "screen.enchantmentlevelswitcher.restore", row, 2);
                } else button(x, y + 16, Math.min(110, columnWidth()), "screen.enchantmentlevelswitcher.restore", row, 2);
            }
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose()).bounds(width / 2 - 45, height - 28, 90, 20).build());
    }

    private void button(int x, int y, int w, String key, Row row, int action) {
        Button b = Button.builder(Component.translatable(key), widget -> {
            waiting = true;
            ClientPacketDistributor.sendToServer(new SwitcherMod.Request(state.token(), state.slot(), row.list(), row.id(), action));
            rebuildWidgets();
        }).bounds(x, y, w, 20).build();
        String reason = state.restrictions().getOrDefault(row.id(), "unknown");
        b.active = Engine.plan(row, action).isPresent() && reason.isEmpty() && !waiting;
        var tip = SwitcherClient.name(row).copy().append("\n").append(Component.translatable(row.list() == 0 ? "screen.enchantmentlevelswitcher.normal" : "screen.enchantmentlevelswitcher.stored"));
        if (row.recorded()) tip.append("\n").append(Component.translatable(row.level() == 0 ? "tooltip.enchantmentlevelswitcher.deleted" : "tooltip.enchantmentlevelswitcher.entry", SwitcherClient.name(row), row.original(), row.level()));
        if (!reason.isEmpty()) tip.append("\n").append(Component.translatable("tooltip.enchantmentlevelswitcher.restricted." + reason));
        if (!row.consistent()) tip.append("\n").append(Component.translatable("tooltip.enchantmentlevelswitcher.conflict"));
        b.setTooltip(Tooltip.create(tip));
        addRenderableWidget(b);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
        // Screen's wrapper already extracts the background, then starts the foreground stratum.
        g.centeredText(font, title, width / 2, 12, 0xFFFFFF);
        g.centeredText(font, state.stack().getHoverName(), width / 2, 28, 0xAAAAAA);
        for (int col = 0; col < 2; col++) {
            int x = left() + col * (columnWidth() + 12);
            var list = col == 0 ? current : deleted;
            g.text(font, Component.translatable(col == 0 ? "screen.enchantmentlevelswitcher.current" : "screen.enchantmentlevelswitcher.deleted", list.size()), x, 48, 0xFFDD88);
            for (int i = offsets[col]; i < Math.min(list.size(), offsets[col] + visible()); i++) {
                var row = list.get(i);
                String label = SwitcherClient.name(row).getString() + " " + (row.level() == 0 ? row.original() : row.level()) + (row.recorded() && row.level() > 0 ? " ← " + row.original() : "");
                g.text(font, font.plainSubstrByWidth(label, columnWidth()), x, 66 + (i - offsets[col]) * 46, row.known() && row.consistent() ? 0xFFFFFF : 0xFF7777);
            }
            if (list.size() > visible()) {
                int top = 65, bottom = height - 45;
                g.fill(x + columnWidth() - 3, top, x + columnWidth(), bottom, 0x88444444);
                int pos = top + (bottom - top - 12) * offsets[col] / Math.max(1, list.size() - visible());
                g.fill(x + columnWidth() - 3, pos, x + columnWidth(), pos + 12, 0xFFFFFFFF);
            }
        }
        super.extractRenderState(g, mouseX, mouseY, partial);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (y >= 60 && y < height - 35) {
            int col = x >= left() + columnWidth() + 6 ? 1 : 0;
            int size = col == 0 ? current.size() : deleted.size();
            offsets[col] = Math.clamp(offsets[col] - (int) Math.signum(vertical), 0, Math.max(0, size - visible()));
            rebuildWidgets();
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        ClientPacketDistributor.sendToServer(new SwitcherMod.Request(state.token(), state.slot(), 0, "", 3));
        super.onClose();
    }
}
