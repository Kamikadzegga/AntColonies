package com.antcolonies.client.screen;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import com.mojang.blaze3d.platform.InputConstants;

import com.antcolonies.AntColonies;
import com.antcolonies.port.ARGB;

import java.util.Locale;
import java.util.regex.Pattern;
import net.minecraft.client.gui.Font;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.DyeColor;
import org.jspecify.annotations.Nullable;

/** The look the mod's GUIs share: a gunmetal console with glass panels, lit slots and buttons that send menu button clicks. */
public abstract class AntScreen<T extends AbstractContainerMenu> extends AbstractContainerScreen<T> {
    protected static final int LABEL = 0xFFD8F2FF;
    protected static final int DIM = 0xFF7896A8;
    protected static final int FAINT = 0xFF4E6676;
    protected static final int GOOD = 0xFF6CF08A;
    protected static final int BAD = 0xFFFF6E6E;
    protected static final int WARN = 0xFFFFC85A;
    protected static final int INFO = 0xFF4FE3FF;
    protected static final int ACCENT = 0xFFE07AFF;
    protected static final int TRACK = 0xFF06121A;
    protected static final int RIM = 0xFF2B6E86;

    /** A button drawn this frame: where, what it sends, what it says on hover. */
    protected record Button(int x, int y, int w, int h, String label, int id, @Nullable List<Component> tooltip, boolean enabled, boolean selected) {
        boolean contains(double mx, double my) {
            return mx >= x && my >= y && mx < x + w && my < y + h;
        }
    }

    protected final List<Button> buttons = new ArrayList<>();

    /** Text drawn cut short this frame: where (screen coordinates) and the whole text, shown on hover. */
    private record Cut(int x, int y, int w, int h, String text) {
    }

    private final List<Cut> cuts = new ArrayList<>();
    /** Buttons whose label was drawn cut this frame, with the whole label: it heads their tooltip. */
    private final Map<Button, String> cutLabels = new IdentityHashMap<>();
    /** Buttons of this frame whose tooltip is made only when the mouse is over them. */
    private final Map<Button, Supplier<List<Component>>> lazyTooltips = new IdentityHashMap<>();

    protected AntScreen(T menu, Inventory inventory, Component title, int width, int height) {
        super(menu, inventory, title);
        imageWidth = width;
        imageHeight = height;
        // 1.20.1 places the inventory label from the default height in its constructor; the newer game from the given one.
        inventoryLabelY = height - 94;
    }

    /** The first row (panel coordinates) that holds anything a player uses; above it is only the frame. */
    protected int contentTop() {
        return 0;
    }

    /** The row under the last one that holds anything a player uses; below it is only the frame. */
    protected int contentBottom() {
        return imageHeight;
    }

    @Override
    protected void init() {
        super.init();
        // A window shorter than the panel: the panel's contents are centered, and only the frame's edge runs off.
        int used = contentBottom() - contentTop();
        if (height < imageHeight && used <= height) {
            topPos = (height - used) / 2 - contentTop();
        }
    }

    /** 1.20.1's container screen draws neither the dimmed world behind it nor the tooltips: both added here. */
    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float a) {
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, a);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float a, int mouseX, int mouseY) {
        buttons.clear();
        cuts.clear();
        cutLabels.clear();
        lazyTooltips.clear();
        drawFrame(graphics);
        for (Slot slot : menu.slots) {
            if (slot.isActive()) {
                drawSlotBackground(graphics, slot, leftPos + slot.x - 1, topPos + slot.y - 1);
            }
        }
        extractPage(graphics, mouseX, mouseY);
        for (Button button : buttons) {
            drawButton(graphics, button, button.contains(mouseX, mouseY));
        }
    }

    protected void drawFrame(GuiGraphics graphics) {
        drawPanel(graphics, leftPos, topPos, imageWidth, imageHeight);
    }

    /** The well behind a slot (x, y: its top-left corner, one pixel outside the item). */
    protected void drawSlotBackground(GuiGraphics graphics, Slot slot, int x, int y) {
        drawSlot(graphics, x, y);
    }

    /** A faint glyph in an empty slot for what goes in. */
    protected static void drawGlyph(GuiGraphics graphics, String kind, int x, int y) {
        int c = 0xFF2B4A5A;
        int cx = x + 9;
        int cy = y + 9;
        switch (kind) {
            case "queen" -> {
                graphics.fill(cx - 3, cy - 6, cx + 3, cy - 5, c);
                graphics.fill(cx - 2, cy - 5, cx - 1, cy + 5, c);
                graphics.fill(cx + 1, cy - 5, cx + 2, cy + 5, c);
                graphics.fill(cx - 1, cy + 5, cx + 1, cy + 6, c);
                graphics.fill(cx - 1, cy + 1, cx + 1, cy + 5, c);
            }
            case "sample" -> {
                // A tube like the Queen's, with a twist of genes inside in place of her.
                graphics.fill(cx - 3, cy - 6, cx + 3, cy - 5, c);
                graphics.fill(cx - 2, cy - 5, cx - 1, cy + 5, c);
                graphics.fill(cx + 1, cy - 5, cx + 2, cy + 5, c);
                graphics.fill(cx - 1, cy + 5, cx + 1, cy + 6, c);
                for (int i = 0; i < 4; i++) {
                    graphics.fill(cx - 1 + i % 2, cy - 3 + i * 2, cx + i % 2, cy - 2 + i * 2, c);
                }
            }
            case "food" -> {
                // A heap of food.
                graphics.fill(cx - 4, cy - 1, cx + 4, cy + 3, c);
                graphics.fill(cx - 3, cy - 3, cx + 2, cy - 1, c);
                graphics.fill(cx - 2, cy + 3, cx + 3, cy + 4, c);
            }
            case "feed" -> {
                // A tube lying on its side with three ants in it.
                graphics.fill(cx - 6, cy - 3, cx + 5, cy - 2, c);
                graphics.fill(cx - 6, cy + 2, cx + 5, cy + 3, c);
                graphics.fill(cx + 5, cy - 2, cx + 6, cy + 2, c);
                graphics.fill(cx - 7, cy - 4, cx - 6, cy + 4, c);
                for (int i = 0; i < 3; i++) {
                    graphics.fill(cx - 4 + i * 3, cy - 1, cx - 2 + i * 3, cy + 1, c);
                }
            }
            case "tube" -> {
                // An empty tube: the Queen's without her.
                graphics.fill(cx - 3, cy - 6, cx + 3, cy - 5, c);
                graphics.fill(cx - 2, cy - 5, cx - 1, cy + 5, c);
                graphics.fill(cx + 1, cy - 5, cx + 2, cy + 5, c);
                graphics.fill(cx - 1, cy + 5, cx + 1, cy + 6, c);
            }
            case "catalyst" -> {
                // A flask: rim, neck, and a body widening to its base.
                graphics.fill(cx - 2, cy - 6, cx + 2, cy - 5, c);
                graphics.fill(cx - 1, cy - 5, cx + 1, cy - 2, c);
                graphics.fill(cx - 2, cy - 2, cx + 2, cy - 1, c);
                graphics.fill(cx - 3, cy - 1, cx + 3, cy + 1, c);
                graphics.fill(cx - 4, cy + 1, cx + 4, cy + 3, c);
                graphics.fill(cx - 5, cy + 3, cx + 5, cy + 6, c);
            }
            case "material" -> {
                // An ingot seen from the side: narrow on top, wide below.
                graphics.fill(cx - 3, cy - 3, cx + 3, cy - 2, c);
                graphics.fill(cx - 4, cy - 2, cx + 4, cy - 1, c);
                graphics.fill(cx - 5, cy - 1, cx + 5, cy + 3, c);
            }
            case "jelly" -> {
                // A drop of Royal Jelly.
                graphics.fill(cx - 1, cy - 6, cx + 1, cy - 5, c);
                graphics.fill(cx - 2, cy - 5, cx + 2, cy - 3, c);
                graphics.fill(cx - 3, cy - 3, cx + 3, cy - 1, c);
                graphics.fill(cx - 4, cy - 1, cx + 4, cy + 4, c);
                graphics.fill(cx - 3, cy + 4, cx + 3, cy + 5, c);
                graphics.fill(cx - 2, cy + 5, cx + 2, cy + 6, c);
            }
            case "scan" -> {
                // A magnifying glass: a ring and its handle.
                graphics.fill(cx - 4, cy - 6, cx + 1, cy - 5, c);
                graphics.fill(cx - 4, cy + 0, cx + 1, cy + 1, c);
                graphics.fill(cx - 5, cy - 5, cx - 4, cy, c);
                graphics.fill(cx + 1, cy - 5, cx + 2, cy, c);
                for (int i = 0; i < 4; i++) {
                    graphics.fill(cx + 1 + i, cy + 1 + i, cx + 3 + i, cy + 2 + i, c);
                }
            }
            case "output" -> {
                graphics.fill(cx - 5, cy - 1, cx + 2, cy + 1, c);
                graphics.fill(cx + 1, cy - 3, cx + 3, cy + 3, c);
                graphics.fill(cx + 3, cy - 2, cx + 4, cy + 2, c);
                graphics.fill(cx + 4, cy - 1, cx + 5, cy + 1, c);
            }
            default -> {
                for (int i = 0; i < 4; i++) {
                    graphics.fill(cx - 4 + i, cy + 1 - i, cx - 2 + i, cy + 3 - i, c);
                    graphics.fill(cx + 2 - i, cy + 1 - i, cx + 4 - i, cy + 3 - i, c);
                }
            }
        }
    }

    /** The screen's own contents, in screen coordinates (leftPos and topPos are the panel's corner). */
    protected abstract void extractPage(GuiGraphics graphics, int mouseX, int mouseY);

    /** Title and inventory label in the console's light text (vanilla's dark grey vanishes on the dark panels). */
    @Override
    protected void renderLabels(GuiGraphics graphics, int xm, int ym) {
        graphics.drawString(font, title, titleLabelX, titleLabelY, LABEL, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, LABEL, false);
    }

    /** Text wrapped to {@code width}, one line per {@code lineHeight}; returns the y under the last line. */
    protected int wrapped(GuiGraphics graphics, Component text, int x, int y, int width, int lineHeight, int color) {
        for (FormattedCharSequence line : font.split(text, width)) {
            graphics.drawString(font, line, leftPos + x, topPos + y, color, false);
            y += lineHeight;
        }
        return y;
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderTooltip(graphics, mouseX, mouseY);
        for (Button button : buttons) {
            String whole = cutLabels.get(button);
            Supplier<List<Component>> lazy = lazyTooltips.get(button);
            if ((button.tooltip() != null || lazy != null || whole != null) && button.contains(mouseX, mouseY)) {
                List<Component> tooltip = button.tooltip() != null ? button.tooltip() : lazy != null ? lazy.get() : null;
                List<Component> lines = new ArrayList<>(tooltip == null ? List.of() : tooltip);
                if (whole != null && (lines.isEmpty() || !lines.get(0).getString().equals(whole))) {
                    lines.add(0, Component.literal(whole));
                }
                graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
                return;
            }
        }
        // A text cut short shows whole under the mouse (an item in a slot under it keeps its own tooltip).
        if (hoveredSlot == null || !hoveredSlot.hasItem()) {
            for (Cut cut : cuts) {
                if (mouseX >= cut.x() && mouseY >= cut.y() && mouseX < cut.x() + cut.w() && mouseY < cut.y() + cut.h()) {
                    List<Component> lines = new ArrayList<>();
                    font.getSplitter().splitLines(cut.text(), 220, Style.EMPTY)
                            .forEach(part -> lines.add(Component.literal(part.getString())));
                    graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
                    return;
                }
            }
        }
        extractPageTooltip(graphics, mouseX, mouseY);
    }

    /** Registers a hover with {@code text} over an area (panel coordinates), for text shown shortened some other way. */
    protected void hoverText(int x, int y, int w, int h, String text) {
        cuts.add(new Cut(leftPos + x, topPos + y, w, h, text));
    }

    /** Call after drawing {@code drawn} at screen coordinates: if it is the text {@link #fit} cut last, hovering it shows it whole. */
    protected void noteDrawn(String drawn, int screenX, int screenY) {
        if (lastCutShown != null && lastCutShown.equals(drawn)) {
            cuts.add(new Cut(screenX, screenY - 1, font.width(drawn), 10, lastCutFull));
        }
        lastCutShown = null;
        lastCutFull = null;
    }

    /** The last text {@link #fit} cut, as drawn and whole, until it is drawn. */
    private @Nullable String lastCutShown;
    private @Nullable String lastCutFull;

    protected void extractPageTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
    }

    @Override
    public boolean mouseClicked(double eventX, double eventY, int eventButton) {
        if (eventButton == InputConstants.MOUSE_BUTTON_LEFT) {
            for (Button button : buttons) {
                if (button.contains(eventX, eventY)) {
                    if (button.enabled()) {
                        onButton(button.id());
                    }
                    return true;
                }
            }
            if (clickPage(eventX, eventY)) {
                return true;
            }
        }
        return super.mouseClicked(eventX, eventY, eventButton);
    }

    /** Clicks on the page that aren't buttons (tabs, lists); true if used. */
    protected boolean clickPage(double mouseX, double mouseY) {
        return false;
    }

    protected void onButton(int id) {
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        clickSound();
    }

    protected void clickSound() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    protected void button(int x, int y, int w, int h, String label, int id, @Nullable List<Component> tooltip, boolean enabled) {
        buttons.add(new Button(leftPos + x, topPos + y, w, h, label, id, tooltip, enabled, false));
    }

    protected void toggle(int x, int y, int w, int h, String label, int id, @Nullable List<Component> tooltip, boolean selected) {
        buttons.add(new Button(leftPos + x, topPos + y, w, h, label, id, tooltip, true, selected));
    }

    /** {@link #button}, its tooltip made only while the mouse is over it. */
    protected void lazyButton(int x, int y, int w, int h, String label, int id, Supplier<List<Component>> tooltip, boolean enabled) {
        Button button = new Button(leftPos + x, topPos + y, w, h, label, id, null, enabled, false);
        buttons.add(button);
        lazyTooltips.put(button, tooltip);
    }

    /** {@link #toggle}, its tooltip made only while the mouse is over it. */
    protected void lazyToggle(int x, int y, int w, int h, String label, int id, Supplier<List<Component>> tooltip, boolean selected) {
        Button button = new Button(leftPos + x, topPos + y, w, h, label, id, null, true, selected);
        buttons.add(button);
        lazyTooltips.put(button, tooltip);
    }

    // --- Drawing ---

    /** The screens' sprite ids by name, made once each (render thread; a few dozen names, all from the mod's own code). */
    private static final Map<String, ResourceLocation> SPRITES = new HashMap<>();

    protected static ResourceLocation sprite(String name) {
        return SPRITES.computeIfAbsent(name, key -> AntColonies.id("lab/" + key));
    }

    protected static void sprite(GuiGraphics graphics, String name, int x, int y, int w, int h) {
        ResourceLocation texture = AntColonies.id("textures/gui/sprites/" + sprite(name).getPath() + ".png");
        Slice slice = SLICES.get(name);
        if (slice == null) {
            slice = name.startsWith("site_") ? new Slice(16, 16, 0) : new Slice(w, h, 0);
        }
        RenderSystem.enableBlend();
        int b = slice.border();
        int tw = slice.texW();
        int th = slice.texH();
        if (b == 0) {
            graphics.blit(texture, x, y, w, h, 0, 0, tw, th, tw, th);
            return;
        }
        // Nine-slice, stretched like 26.x's GUI sprites: the corners as they are, the edges and the middle stretched.
        graphics.blit(texture, x, y, b, b, 0, 0, b, b, tw, th);
        graphics.blit(texture, x + w - b, y, b, b, tw - b, 0, b, b, tw, th);
        graphics.blit(texture, x, y + h - b, b, b, 0, th - b, b, b, tw, th);
        graphics.blit(texture, x + w - b, y + h - b, b, b, tw - b, th - b, b, b, tw, th);
        graphics.blit(texture, x + b, y, w - 2 * b, b, b, 0, tw - 2 * b, b, tw, th);
        graphics.blit(texture, x + b, y + h - b, w - 2 * b, b, b, th - b, tw - 2 * b, b, tw, th);
        graphics.blit(texture, x, y + b, b, h - 2 * b, 0, b, b, th - 2 * b, tw, th);
        graphics.blit(texture, x + w - b, y + b, b, h - 2 * b, tw - b, b, b, th - 2 * b, tw, th);
        graphics.blit(texture, x + b, y + b, w - 2 * b, h - 2 * b, b, b, tw - 2 * b, th - 2 * b, tw, th);
    }

    /** The texture size and nine-slice border of the sprites that have one (their .mcmeta on 26.x). */
    private record Slice(int texW, int texH, int border) {
    }

    private static final Map<String, Slice> SLICES = Map.of(
            "frame", new Slice(32, 32, 6), "glass", new Slice(16, 16, 4), "slot", new Slice(18, 18, 0),
            "button", new Slice(24, 14, 2), "button_disabled", new Slice(24, 14, 2), "button_hover", new Slice(24, 14, 2),
            "button_primary", new Slice(24, 14, 2), "button_primary_hover", new Slice(24, 14, 2), "capsule", new Slice(28, 40, 0));

    /** A region of a texture drawn tinted (ARGB), like 26.x's blit with a colour. */
    protected static void blitTinted(GuiGraphics graphics, ResourceLocation texture, int x, int y, int u, int v, int w, int h,
            int regionW, int regionH, int texW, int texH, int argb) {
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(ARGB.red(argb) / 255.0F, ARGB.green(argb) / 255.0F, ARGB.blue(argb) / 255.0F, ARGB.alpha(argb) / 255.0F);
        graphics.blit(texture, x, y, w, h, u, v, regionW, regionH, texW, texH);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** A count drawn over an item (one layer up, like a stack's count), with a shadow. */
    protected void itemCount(GuiGraphics graphics, String text, int x, int y, int color) {
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 200);
        graphics.drawString(font, text, x, y, color, true);
        graphics.pose().popPose();
    }

    /** The colour dyed things show for a dye, as 26.x's getTextureDiffuseColor (0xRRGGBB). */
    protected static int dyeRgb(DyeColor dye) {
        float[] c = dye.getTextureDiffuseColors();
        return Math.round(c[0] * 255) << 16 | Math.round(c[1] * 255) << 8 | Math.round(c[2] * 255);
    }

    protected void drawButton(GuiGraphics graphics, Button button, boolean hovered) {
        boolean lit = button.selected();
        String name = !button.enabled() ? "button_disabled" : lit ? (hovered ? "button_primary_hover" : "button_primary")
                : hovered ? "button_hover" : "button";
        sprite(graphics, name, button.x(), button.y(), button.w(), button.h());
        int color = !button.enabled() ? 0xFF5E7484 : lit || hovered ? 0xFFFFFFFF : LABEL;
        // Flat text (a shadow smears on the lit buttons), centered on its glyphs: font widths count a trailing gap
        // column and capitals are 7 pixels tall.
        String label = button.label();
        int room = button.w() - 4;
        if (font.width(label) - 1 > room) {
            // Cut with "...": the whole label heads the button's tooltip.
            label = cut(font, label, room + 1);
            cutLabels.put(button, button.label());
        }
        int textW = font.width(label) - 1;
        graphics.drawString(font, label, button.x() + (button.w() - textW + 1) / 2, button.y() + (button.h() - 7) / 2, color, false);
    }

    protected int buttonWidth(String label) {
        return font.width(label) + 7;
    }

    protected static void drawPanel(GuiGraphics graphics, int x, int y, int width, int height) {
        sprite(graphics, "frame", x, y, width, height);
    }

    protected static void drawSlot(GuiGraphics graphics, int x, int y) {
        sprite(graphics, "slot", x, y, 18, 18);
    }

    protected static void drawWell(GuiGraphics graphics, int x, int y, int w, int h) {
        sprite(graphics, "glass", x, y, w, h);
    }

    protected static void drawBar(GuiGraphics graphics, int x, int y, int w, int h, double fraction, int color) {
        graphics.fill(x, y, x + w, y + h, TRACK);
        int filled = (int) Math.round((w - 2) * Mth.clamp(fraction, 0, 1));
        if (filled > 0) {
            graphics.fill(x + 1, y + 1, x + 1 + filled, y + h - 1, color);
            graphics.fill(x + 1, y + 1, x + 1 + filled, y + 2, 0x60FFFFFF);
        }
        graphics.renderOutline(x - 1, y - 1, w + 2, h + 2, RIM);
    }

    protected void label(GuiGraphics graphics, Component text, int x, int y, int color) {
        graphics.drawString(font, text, leftPos + x, topPos + y, color, false);
    }

    protected void label(GuiGraphics graphics, String text, int x, int y, int color) {
        graphics.drawString(font, text, leftPos + x, topPos + y, color, false);
        noteDrawn(text, leftPos + x, topPos + y);
    }

    /** Text cut to a width, with an ellipsis; drawn with {@link #label} (or noted with {@link #noteDrawn}) it shows whole on hover. */
    protected String fit(String text, int width) {
        String cut = cut(font, text, width);
        if (!cut.equals(text)) {
            lastCutShown = cut;
            lastCutFull = text;
        }
        return cut;
    }

    /** Text cut to a width with an ellipsis, for screens that are not AntScreens: they register their own hover. */
    public static String cut(Font font, String text, int width) {
        if (font.width(text) <= width) {
            return text;
        }
        // The longest start that fits with its "...", found by halving: a long line is measured a few times, not once a character.
        int low = 1;
        int high = text.length() - 1;
        while (low < high) {
            int mid = (low + high + 1) >>> 1;
            if (font.width(text.substring(0, mid) + "...") <= width) {
                low = mid;
            } else {
                high = mid - 1;
            }
        }
        return text.substring(0, Math.min(low, text.length())) + "...";
    }

    /** Text ending in "..." within a width even when it fits: more follows it (shown on hover). */
    public static String cutMore(Font font, String text, int width) {
        String cut = text.stripTrailing();
        while (cut.length() > 1 && font.width(cut + "...") > width) {
            cut = cut.substring(0, cut.length() - 1).stripTrailing();
        }
        return cut + "...";
    }

    protected boolean over(double mouseX, double mouseY, int x, int y, int w, int h) {
        return mouseX >= leftPos + x && mouseY >= topPos + y && mouseX < leftPos + x + w && mouseY < topPos + y + h;
    }

    protected static String number(double value) {
        if (value >= 1_000_000) {
            return String.format(Locale.ROOT, "%.1fM", value / 1_000_000);
        }
        if (value >= 10_000) {
            return String.format(Locale.ROOT, "%.1fk", value / 1000);
        }
        return String.valueOf((long) value);
    }

    /** An amount of Forge Energy, short: "850 FE", "62.5k FE", "1M FE". */
    public static String fe(long amount) {
        String text = amount >= 1_000_000 ? String.format(Locale.ROOT, "%.2fM", amount / 1_000_000.0)
                : amount >= 10_000 ? String.format(Locale.ROOT, "%.1fk", amount / 1000.0)
                : String.format(Locale.ROOT, "%,d", amount);
        // Drop trailing zeros of the fraction: "100.0k" -> "100k", "1.50M" -> "1.5M".
        text = TRAILING_ZEROS.matcher(text).replaceAll("$1$2").replace(".k", "k").replace(".M", "M");
        return text + " FE";
    }

    private static final Pattern TRAILING_ZEROS = Pattern.compile("(\\.\\d*?)0+([kM])$");

    protected static String rate(double perMinute) {
        return perMinute >= 100 ? String.format(Locale.ROOT, "%.0f", perMinute)
                : String.format(Locale.ROOT, perMinute >= 10 ? "%.1f" : perMinute >= 0.1 || perMinute == 0 ? "%.2f" : "%.3f", perMinute);
    }
}
