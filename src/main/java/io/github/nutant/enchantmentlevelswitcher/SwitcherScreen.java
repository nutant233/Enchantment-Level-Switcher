package io.github.nutant.enchantmentlevelswitcher;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import io.github.nutant.enchantmentlevelswitcher.api.SwitcherTypes.Reason;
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
                    int bw = (columnWidth() - 6) / 3;
                    button(x, y + 16, bw, "screen.enchantmentlevelswitcher.lower", row, 0);
                    button(x + bw + 3, y + 16, bw, "screen.enchantmentlevelswitcher.delete", row, 1);
                    button(x + 2 * (bw + 3), y + 16, bw, "screen.enchantmentlevelswitcher.restore", row, 2);
                } else button(x, y + 16, Math.min(110, columnWidth()), "screen.enchantmentlevelswitcher.restore", row, 2);
            }
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose()).bounds(width / 2 - 45, height - 28, 90, 20).build());
    }

    private void button(int x, int y, int w, String key, Row row, int action) {
        Button b = Button.builder(Component.translatable(key), widget -> {
            waiting = true;
            PacketDistributor.sendToServer(new SwitcherMod.Request(state.token(), state.slot(), row.list(), row.id(), action));
            rebuildWidgets();
        }).bounds(x, y, w, 20).build();
        Reason reason = state.permissions().getOrDefault(row.id(), Reason.UNKNOWN);
        b.active = Engine.plan(row, action).isPresent() && !waiting && reason == Reason.ALLOWED;
        var tip = Component.translatable(row.list() == 0 ? "screen.enchantmentlevelswitcher.normal" : "screen.enchantmentlevelswitcher.stored").append("\n").append((row.level() == 0 ? Component.translatable("tooltip.enchantmentlevelswitcher.deleted", SwitcherClient.name(row), row.original()) : row.recorded() ? Component.translatable("tooltip.enchantmentlevelswitcher.entry", SwitcherClient.name(row), row.original(), row.level()) : Component.translatable("tooltip.enchantmentlevelswitcher.current", SwitcherClient.name(row), row.level()))).append(row.known() ? Component.empty() : Component.translatable("screen.enchantmentlevelswitcher.unknown")).append(reason == Reason.ALLOWED ? Component.empty() : Component.literal("\n").append(Component.translatable(reason.translation())));
        if (!row.consistent()) tip.append("\n").append(Component.translatable("tooltip.enchantmentlevelswitcher.conflict"));
        b.setTooltip(Tooltip.create(tip));
        addRenderableWidget(b);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        g.drawCenteredString(font, title, width / 2, 12, 0xFFFFFF);
        g.drawCenteredString(font, state.stack().getHoverName(), width / 2, 28, 0xAAAAAA);
        for (int col = 0; col < 2; col++) {
            int x = left() + col * (columnWidth() + 12);
            var list = col == 0 ? current : deleted;
            g.drawString(font, Component.translatable(col == 0 ? "screen.enchantmentlevelswitcher.current" : "screen.enchantmentlevelswitcher.deleted", list.size()), x, 48, 0xFFDD88);
            for (int i = offsets[col]; i < Math.min(list.size(), offsets[col] + visible()); i++) {
                var row = list.get(i);
                String label = SwitcherClient.name(row).getString() + (col == 1 ? " (" + row.original() + ")" : " " + row.level() + (row.recorded() ? " ← " + row.original() : ""));
                g.drawString(font, font.plainSubstrByWidth(label, columnWidth()), x, 66 + (i - offsets[col]) * 46, row.known() && row.consistent() ? 0xFFFFFF : 0xFF7777);
            }
            if (list.size() > visible()) {
                int top = 65, bottom = height - 45;
                g.fill(x + columnWidth() - 3, top, x + columnWidth(), bottom, 0x88444444);
                int pos = top + (bottom - top - 12) * offsets[col] / Math.max(1, list.size() - visible());
                g.fill(x + columnWidth() - 3, pos, x + columnWidth(), pos + 12, 0xFFFFFFFF);
            }
        }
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
        SwitcherClient.pending = false;
        PacketDistributor.sendToServer(new SwitcherMod.Request(state.token(), state.slot(), 0, "", 3));
        super.onClose();
    }
}
