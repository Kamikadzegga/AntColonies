package com.antcolonies.client.screen;

import java.util.List;

import com.antcolonies.companion.Companions;
import com.antcolonies.companion.menu.CallCompanionPayload;
import com.antcolonies.companion.menu.RosterPayload;
import com.antcolonies.content.item.Tooltips;
import com.antcolonies.core.registry.ModItems;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;

/** A player's Guard Ants out in the world: each one's name, level and where it is, and a button that calls it. */
public class CompanionRosterScreen extends Screen {
    private static final int WIDTH = 236;
    private static final int ROWS = 6;
    private static final int ROW_H = 24;
    private static final int LIST_Y = 22;
    private static final int HEIGHT = LIST_Y + ROWS * ROW_H + 22;
    private static final int CALL_W = 46;
    /** Nearer than this (blocks) an ant counts as being with its owner. */
    private static final int WITH_YOU = 12;

    /** Calls sent whose answering roster has not come yet: the server answers each with one, in order. */
    private static int callsAwaiting;

    private RosterPayload roster;
    private int scroll;

    /** Whether a roster from the server answers a call (it then only updates an open screen); counts that answer off. */
    public static boolean answersCall() {
        if (callsAwaiting <= 0) {
            return false;
        }
        callsAwaiting--;
        return true;
    }

    /** Forgets unanswered calls on leaving a server. */
    public static void clearCalls() {
        callsAwaiting = 0;
    }

    public CompanionRosterScreen(RosterPayload roster) {
        super(Component.translatable("gui.antcolonies.roster.title"));
        this.roster = roster;
    }

    /** The server's newer list, after a call. */
    public void update(RosterPayload newer) {
        roster = newer;
    }

    private int left() {
        return (width - WIDTH) / 2;
    }

    private int top() {
        return (height - HEIGHT) / 2;
    }

    private int callX() {
        return left() + WIDTH - 12 - CALL_W;
    }

    private static boolean over(double mouseX, double mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseY >= y && mouseX < x + w && mouseY < y + h;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        super.extractRenderState(graphics, mouseX, mouseY, a);
        int left = left();
        int top = top();
        AntScreen.drawPanel(graphics, left, top, WIDTH, HEIGHT);
        graphics.text(font, title, left + 8, top + 7, AntScreen.LABEL, false);
        AntScreen.drawWell(graphics, left + 6, top + LIST_Y - 3, WIDTH - 12, ROWS * ROW_H + 4);
        List<RosterPayload.Row> rows = roster.rows();
        scroll = Math.clamp(scroll, 0, Math.max(0, rows.size() - ROWS));
        List<Component> tip = null;
        if (rows.isEmpty()) {
            tip = text(graphics, Component.translatable("gui.antcolonies.roster.empty").getString(), left + 12, top + LIST_Y + 4,
                    WIDTH - 24, AntScreen.DIM, mouseX, mouseY, tip);
        }
        // Text keeps clear of the Call button; what is cut shows whole on hover.
        int textW = callX() - left - 16;
        for (int i = 0; i < ROWS && scroll + i < rows.size(); i++) {
            RosterPayload.Row row = rows.get(scroll + i);
            int y = top + LIST_Y + i * ROW_H;
            Component kind = Companions.guardName(row.species());
            String name = row.name().isEmpty() ? kind.getString() : row.name();
            String shown = AntScreen.cut(font, name, textW);
            graphics.text(font, shown, left + 12, y + 2, AntScreen.LABEL, false);
            if (over(mouseX, mouseY, left + 12, y + 1, textW, 10) && (!row.name().isEmpty() || !shown.equals(name))) {
                // A named ant's kind under its name; a cut name in full.
                tip = row.name().isEmpty() ? List.of(kind) : List.of(Component.literal(row.name()), kind.copy().withStyle(ChatFormatting.GRAY));
            }
            Component second = Component.translatable("gui.antcolonies.roster.level", row.level()).append("  ").append(where(row));
            tip = text(graphics, second.getString(), left + 12, y + 12, textW, AntScreen.DIM, mouseX, mouseY, tip);
            if (row.called()) {
                tip = text(graphics, Component.translatable("gui.antcolonies.roster.called").getString(), callX(), y + 7,
                        left + WIDTH - 8 - callX(), AntScreen.GOOD, mouseX, mouseY, tip);
                continue;
            }
            // Greyed out without a Rally Pheromone to pay with: its hover says why.
            boolean hovered = over(mouseX, mouseY, callX(), y + 3, CALL_W, 16);
            boolean canPay = canPay();
            AntScreen.sprite(graphics, !canPay ? "button_disabled" : hovered ? "button_hover" : "button", callX(), y + 3, CALL_W, 16);
            String call = Component.translatable("gui.antcolonies.roster.call").getString();
            graphics.text(font, call, callX() + (CALL_W - font.width(call)) / 2, y + 7, canPay ? AntScreen.LABEL : 0xFF5E7484, false);
            if (hovered) {
                tip = canPay ? List.of(Component.translatable("gui.antcolonies.roster.call.hint").withStyle(ChatFormatting.GRAY))
                        : List.of(Component.translatable("gui.antcolonies.roster.call.hint").withStyle(ChatFormatting.GRAY),
                                Component.translatable("message.antcolonies.companion.call.pheromone").withStyle(ChatFormatting.RED));
            }
        }
        Component count = roster.most() > 0 ? Component.translatable("gui.antcolonies.roster.count", rows.size(), roster.most())
                : Component.translatable("gui.antcolonies.roster.count.any", rows.size());
        String more = rows.size() > ROWS ? (scroll + 1) + "-" + Math.min(rows.size(), scroll + ROWS) : "";
        if (!more.isEmpty()) {
            graphics.text(font, more, left + WIDTH - 8 - font.width(more), top + HEIGHT - 14, AntScreen.FAINT, false);
        }
        tip = text(graphics, count.getString(), left + 8, top + HEIGHT - 14, WIDTH - 16 - (more.isEmpty() ? 0 : font.width(more) + 6),
                rows.size() >= roster.most() && roster.most() > 0 ? AntScreen.WARN : AntScreen.DIM, mouseX, mouseY, tip);
        if (tip != null) {
            graphics.setComponentTooltipForNextFrame(font, tip, mouseX, mouseY);
        }
    }

    /** Draws text cut to a width; returns the whole text as the tooltip while a cut one is under the mouse, else {@code tip}. */
    private @Nullable List<Component> text(GuiGraphicsExtractor graphics, String text, int x, int y, int width, int color, int mouseX, int mouseY,
                                           @Nullable List<Component> tip) {
        String shown = AntScreen.cut(font, text, width);
        graphics.text(font, shown, x, y, color, false);
        return !shown.equals(text) && over(mouseX, mouseY, x, y - 1, font.width(shown), 10) ? List.of(Component.literal(text)) : tip;
    }

    /** Whether this player can pay for a call: a Rally Pheromone in the inventory, or creative mode (the server's own test). */
    private boolean canPay() {
        return minecraft.player != null && (minecraft.player.hasInfiniteMaterials()
                || minecraft.player.getInventory().contains(stack -> stack.is(ModItems.RALLY_PHEROMONE.get())));
    }

    /** Where an ant is, as its owner would say it: with them, so many blocks away, or in another dimension. */
    private Component where(RosterPayload.Row row) {
        if (minecraft.player == null || minecraft.level == null) {
            return Component.empty();
        }
        if (!row.dimension().equals(minecraft.level.dimension().identifier())) {
            return Tooltips.dimension(ResourceKey.create(Registries.DIMENSION, row.dimension()));
        }
        int blocks = (int) Math.round(Math.sqrt(row.pos().distSqr(minecraft.player.blockPosition())));
        return blocks <= WITH_YOU ? Component.translatable("gui.antcolonies.roster.here")
                : Component.translatable("gui.antcolonies.roster.away", blocks);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && over(event.x(), event.y(), callX(), top() + LIST_Y, CALL_W, ROWS * ROW_H)) {
            int i = (int) ((event.y() - top() - LIST_Y) / ROW_H);
            List<RosterPayload.Row> rows = roster.rows();
            if (scroll + i < rows.size() && !rows.get(scroll + i).called() && over(event.x(), event.y(), callX(), top() + LIST_Y + i * ROW_H + 3, CALL_W, 16)) {
                if (canPay()) {
                    ClientPacketDistributor.sendToServer(new CallCompanionPayload(rows.get(scroll + i).id()));
                    callsAwaiting++;
                    minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                }
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        scroll = Math.max(0, scroll - (int) Math.signum(scrollY));
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
