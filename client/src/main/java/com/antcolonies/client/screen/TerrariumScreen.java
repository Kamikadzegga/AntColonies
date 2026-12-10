package com.antcolonies.client.screen;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

import com.antcolonies.AntColonies;
import com.antcolonies.client.ClientResearch;
import com.antcolonies.client.ClientSpecies;
import com.antcolonies.client.model.SideSprites;
import com.antcolonies.colony.expedition.Expedition;
import com.antcolonies.colony.genetics.Genetics;
import com.antcolonies.colony.genetics.Genome;
import com.antcolonies.colony.genetics.Mutation;
import com.antcolonies.colony.genetics.QueenData;
import com.antcolonies.colony.genetics.Trait;
import com.antcolonies.colony.liquid.LiquidKind;
import com.antcolonies.colony.liquid.LiquidKinds;
import com.antcolonies.colony.model.Colony;
import com.antcolonies.colony.model.ColonyHistory;
import com.antcolonies.colony.model.ColonyStatus;
import com.antcolonies.colony.model.ForagingMode;
import com.antcolonies.colony.model.Founding;
import com.antcolonies.colony.model.ProductionLog;
import com.antcolonies.colony.model.StructureKind;
import com.antcolonies.colony.simulation.ColonySimulator;
import com.antcolonies.colony.simulation.ProductionMath;
import com.antcolonies.colony.species.AntLook;
import com.antcolonies.colony.species.AntSpecies;
import com.antcolonies.colony.species.Caste;
import com.antcolonies.colony.species.SpeciesOutput;
import com.antcolonies.content.block.WildNestBlock;
import com.antcolonies.content.blockentity.TerrariumBlockEntity;
import com.antcolonies.content.item.AntSample;
import com.antcolonies.content.item.Tooltips;
import com.antcolonies.content.item.TweezersItem;
import com.antcolonies.content.menu.AdjustSitePayload;
import com.antcolonies.content.menu.StructureMenu;
import com.antcolonies.content.menu.TerrariumMenu;
import com.antcolonies.core.config.AntConfig;
import com.antcolonies.core.registry.ModBlocks;
import com.antcolonies.core.registry.ModDataComponents;
import com.antcolonies.core.registry.ModItems;
import com.antcolonies.core.registry.ModRegistries;
import com.antcolonies.colony.upgrade.UpgradeEffects;
import com.antcolonies.colony.upgrade.UpgradeType;

import java.util.Map;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;

/** The Terrarium's screen: eight tabbed pages over its slots, in a Visual or a Detailed mode. Everything shown is the server's. */
public class TerrariumScreen extends AntScreen<TerrariumMenu> {
    private static final String[] PAGES = {"overview", "colony", "jobs", "production", "genetics", "network", "statistics", "species"};
    private static final int CONTENT_X = 48;
    private static final int CONTENT_Y = 20;
    private static final int CONTENT_W = 196;
    private static final int CONTENT_H = 116;
    /** The Queen's card on the Overview: wide enough for "Colony stage 4". */
    private static final int QUEEN_CARD_W = 80;
    /** The Detailed Jobs list: two sites in view, four lines each (name, place, ants, priority and mode in whole words). */
    private static final int JOB_ROWS = 2;
    private static final int JOB_ROW_H = 46;
    /** Pixels the Genetics page moves per notch of the mouse wheel: a line of text. */
    private static final int GENETICS_STEP = 9;
    private static final int BUTTON_MODE = -50;
    private static final int BUTTON_CARD = -60;
    private static final int BUTTON_SERIES = -80;
    private static final int BUTTON_NET_FIT = -90;
    /** The Network picture's zoom: how far out and in the mouse wheel goes, and its step. */
    private static final double NET_MIN_ZOOM = 0.25;
    private static final double NET_MAX_ZOOM = 2.5;
    private static final double NET_ZOOM_STEP = 1.25;
    /** Room for a colony's name in the Network picture, and how near the middle's level a node has its name beside it. */
    private static final int NET_NAME = 56;
    private static final int NET_LEVEL = 14;
    /** A colony's two lines in the Detailed network list. */
    private static final int NET_ROW_H = 19;
    /** The Working Sites grid's tiles (Visual mode): one id per site, down from here, below every other button's id. */
    private static final int BUTTON_TILE = -2000;
    /** The Detailed Jobs list's buttons: down from here, 20 ids per shown row (row * 20 + the action). */
    private static final int BUTTON_SITE = -1000;
    private static final Identifier SIDE = AntColonies.id("textures/entity/ant_side.png");
    /** Card colours: a lighter slate than the glass, so pages read as bright panels, and an accent per page. */
    private static final int CARD = 0xFF1F3647;
    private static final int CARD_HI = 0xFF2A4A60;
    private static final int[] ACCENTS = {0xFF4FE3FF, 0xFFFFC85A, 0xFF6CF08A, 0xFFE0B040, 0xFFE07AFF, 0xFF7AA8FF, 0xFFFF8A6E, 0xFF9AD0C0};

    private static int page;
    private static int colonyCard;
    private static int series;
    private int jobScroll;
    private final ScrollBar jobBar = new ScrollBar();
    /** How far the Working Sites grid (Visual mode) is scrolled, in rows of tiles. */
    private int gridScroll;
    private final ScrollBar gridBar = new ScrollBar();
    /** How far the Genetics page is scrolled, in pixels; new screens start at {@link #startScroll}. */
    private static int startScroll;
    private int geneticsScroll = startScroll;
    private final ScrollBar geneticsBar = new ScrollBar();
    private int productionCardsY = CONTENT_Y + 26;
    /** How far the Production page is scrolled, in rows (of cards, or of the table in Detailed Mode). */
    private static int startProductionScroll;
    private int productionScroll = startProductionScroll;
    private final ScrollBar productionBar = new ScrollBar();
    private static final int CARDS_PER_ROW = 7;
    private static final int CARD_ROW_H = 33;
    /** The cards as they were last drawn, for the hover: how many rows fit, and how far apart the cards stand. */
    private int productionRows = 2;
    private int productionPitch = 27;
    private final InfoPanel info = new InfoPanel();
    /** What the Species page's rows were last made from. */
    private @Nullable List<Object> infoKey;
    /** The Network page: the Detailed table's scroll (rows), and the picture's zoom and how far it is moved (screen pixels). */
    private int networkScroll;
    private final ScrollBar networkBar = new ScrollBar();
    private double netZoom = 1;
    private double netPanX;
    private double netPanY;
    private boolean netDragging;
    /** How many other colonies the picture was last fitted to: a new network is shown whole again. */
    private int netFitFor = -1;
    /** Network nodes drawn this frame, for their tooltips: x, y, width and height as shown in the panel, index into the network list. */
    private final List<int[]> nodes = new ArrayList<>();
    /** The site of each Jobs row shown this frame: a row's buttons name it, not its place in a list that may be re-sorted. */
    private final List<BlockPos> rowSites = new ArrayList<>();

    public TerrariumScreen(TerrariumMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 252, 238);
        inventoryLabelX = TerrariumMenu.INVENTORY_X;
        inventoryLabelY = TerrariumMenu.INVENTORY_Y - 11;
    }

    /** A Jobs tile clicked in Visual Mode shows this screen in Detailed Mode, without changing the mode it remembers. */
    private boolean detailedHere;

    private boolean detailed() {
        return detailedHere || AntConfig.client(AntConfig.DETAILED_COLONY_VIEW);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int xm, int ym) {
        graphics.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, LABEL, false);
        // A renamed Formicarium's name, on the inventory's line at the right (the tabs fill the top).
        Component name = menu.terrarium().getCustomName();
        if (name != null) {
            int left = inventoryLabelX + font.width(playerInventoryTitle) + 8;
            String shown = fit(name.getString(), imageWidth - 8 - left);
            int nameX = imageWidth - 8 - font.width(shown);
            graphics.text(font, shown, nameX, inventoryLabelY, INFO, false);
            noteDrawn(shown, leftPos + nameX, topPos + inventoryLabelY);
        }
    }

    /** Which chart the Statistics page shows (the showcase's screenshots). */
    public static void showSeries(int index) {
        series = index;
    }

    /** Scrolls the Genetics page of screens opened from now on (for the in-game showcase). */
    public static void showScroll(int pixels) {
        startScroll = pixels;
    }

    /** Scrolls the Production page of screens opened from now on (for the in-game showcase). */
    public static void showProductionScroll(int rows) {
        startProductionScroll = rows;
    }

    /** Opens a page (for the in-game showcase). */
    public static void showPage(int index) {
        page = Math.clamp(index, 0, PAGES.length - 1);
    }

    /** Sets the mode (for the in-game showcase). */
    public static void showDetailed(boolean detailed) {
        AntConfig.DETAILED_COLONY_VIEW.set(detailed);
    }

    // --- Frame: tabs, mode switch, the page ---

    @Override
    protected void extractPage(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        nodes.clear();
        // The mode switch, top left over the slots.
        String modeText = Component.translatable(detailed() ? "gui.antcolonies.view.detailed" : "gui.antcolonies.view.visual").getString();
        boolean detailed = detailed();
        lazyToggle(4, 4, 40, 13, modeText, BUTTON_MODE, () -> List.of(Component.translatable("gui.antcolonies.view"),
                Component.translatable(detailed ? "gui.antcolonies.view.detailed.hint"
                        : "gui.antcolonies.view.visual.hint").withStyle(ChatFormatting.GRAY),
                Component.translatable("gui.antcolonies.view.click").withStyle(ChatFormatting.DARK_GRAY)), detailed);
        // Tabs: an item icon each, the page's accent under the open one.
        ItemStack[] icons = tabIcons();
        for (int i = 0; i < PAGES.length; i++) {
            int tx = CONTENT_X + i * 24 + 1;
            String name = PAGES[i];
            lazyToggle(tx, 2, 22, 17, "", -100 - i, () -> List.of(Component.translatable("gui.antcolonies.page." + name),
                    Component.translatable("gui.antcolonies.page." + name + ".hint").withStyle(ChatFormatting.GRAY)), page == i);
        }
        drawWell(graphics, leftPos + CONTENT_X, topPos + CONTENT_Y, CONTENT_W, CONTENT_H);
        graphics.fill(leftPos + CONTENT_X + 1, topPos + CONTENT_Y + 1, leftPos + CONTENT_X + CONTENT_W - 1, topPos + CONTENT_Y + 2, ACCENTS[page]);
        Colony colony = menu.colony();
        if (minecraft.level != null) {
            rates.observe(minecraft.level.getGameTime(), colony.stats(), colony.history(), colony.detailSyncs());
        }
        // Whatever a page draws stays inside its panel, however long a name or number gets.
        graphics.enableScissor(leftPos + CONTENT_X + 1, topPos + CONTENT_Y + 1,
                leftPos + CONTENT_X + CONTENT_W - 1, topPos + CONTENT_Y + CONTENT_H - 1);
        switch (page) {
            case 0 -> overview(graphics, colony);
            case 1 -> colonyPage(graphics, colony);
            case 2 -> jobs(graphics, colony);
            case 3 -> production(graphics, colony);
            case 4 -> genetics(graphics, colony);
            case 5 -> network(graphics, colony);
            case 6 -> statistics(graphics, colony, mouseX, mouseY);
            default -> species(graphics, colony);
        }
        graphics.disableScissor();
        // Icons go over the tab buttons (drawn after this page), so they are drawn in drawButton.
        tabIconsThisFrame = icons;
    }

    private ItemStack[] tabIconsThisFrame = new ItemStack[0];
    /** The tab icons, kept until the colony's Queen changes (her tube shows her), and the Queen they were made for. */
    private ItemStack @Nullable [] tabIcons;
    private @Nullable QueenData tabIconsQueen;

    private ItemStack[] tabIcons() {
        Colony colony = menu.colony();
        QueenData queenData = colony.queen();
        if (tabIcons != null && queenData == tabIconsQueen) {
            return tabIcons;
        }
        ItemStack queen = new ItemStack(ModItems.QUEEN_TEST_TUBE.get());
        if (queenData != null) {
            queen.set(ModDataComponents.QUEEN.get(), queenData);
        }
        // Icons that look different at a glance (the chambers all look alike as items: glass cases).
        tabIconsQueen = queenData;
        tabIcons = new ItemStack[] {new ItemStack(ModItems.TERRARIUM.get()), queen, new ItemStack(ModItems.CHITIN_PICKAXE.get()),
                new ItemStack(Items.CHEST), new ItemStack(ModItems.GENETIC_CIRCUIT.get()), new ItemStack(ModItems.RALLY_PHEROMONE.get()),
                new ItemStack(ModItems.COLONY_SCANNER.get()), new ItemStack(ModItems.ANT_IDENTIFICATION_BOOK.get())};
        return tabIcons;
    }

    @Override
    protected void drawButton(GuiGraphicsExtractor graphics, Button button, boolean hovered) {
        if (button.id() <= BUTTON_TILE) {
            drawTile(graphics, button, hovered);
            return;
        }
        super.drawButton(graphics, button, hovered);
        int id = button.id();
        if (id <= -100 && id > -100 - PAGES.length && -100 - id < tabIconsThisFrame.length) {
            graphics.item(tabIconsThisFrame[-100 - id], button.x() + 3, button.y());
        }
        if (id <= BUTTON_SERIES && id > BUTTON_SERIES - VIEWS.length) {
            // The chart's colour as a chip at the button's left edge, clear of the name; a pair's two colours one over the other.
            View view = VIEWS[BUTTON_SERIES - id];
            int x0 = button.x() + 2;
            int y0 = button.y() + 2;
            int y1 = button.y() + button.h() - 2;
            if (view.second() == null) {
                graphics.fill(x0, y0, x0 + 2, y1, view.main().color());
            } else {
                int mid = (y0 + y1) / 2;
                graphics.fill(x0, y0, x0 + 2, mid, view.main().color());
                graphics.fill(x0, mid, x0 + 2, y1, view.second().color());
            }
        }
    }

    @Override
    protected void onButton(int id) {
        if (id <= BUTTON_SITE && id > BUTTON_SITE - JOB_ROWS * 20) {
            int row = (BUTTON_SITE - id) / 20;
            if (row < rowSites.size()) {
                ClientPacketDistributor.sendToServer(new AdjustSitePayload(rowSites.get(row), (BUTTON_SITE - id) % 20));
                clickSound();
            }
            return;
        }
        if (id <= BUTTON_TILE) {
            // A site's tile: open it in the Detailed list, where its controls are (for this screen only).
            detailedHere = true;
            jobScroll = BUTTON_TILE - id;
            clickSound();
            return;
        }
        if (id <= -100) {
            page = -100 - id;
            clickSound();
            return;
        }
        if (id == BUTTON_NET_FIT) {
            netFitFor = -1;
            clickSound();
            return;
        }
        if (id == BUTTON_MODE) {
            AntConfig.DETAILED_COLONY_VIEW.set(!detailed());
            AntConfig.CLIENT_SPEC.save();
            detailedHere = false;
            clickSound();
            return;
        }
        if (id <= BUTTON_CARD && id > BUTTON_CARD - 5) {
            colonyCard = BUTTON_CARD - id;
            clickSound();
            return;
        }
        if (id <= BUTTON_SERIES && id > BUTTON_SERIES - VIEWS.length) {
            series = BUTTON_SERIES - id;
            clickSound();
            return;
        }
        super.onButton(id);
    }

    /** Which Terrarium slot this is (queen, food, feed, output, upgrade), or null for the player's inventory. */
    private static @Nullable String slotKind(Slot slot) {
        if (slot.container instanceof TerrariumBlockEntity) {
            return switch (slot.getContainerSlot()) {
                case TerrariumBlockEntity.SLOT_QUEEN -> "queen";
                case TerrariumBlockEntity.SLOT_FOOD -> "food";
                case TerrariumBlockEntity.SLOT_OUTPUT -> "output";
                default -> "feed";
            };
        }
        return slot.container instanceof Inventory ? null : "upgrade";
    }

    @Override
    protected void drawSlotBackground(GuiGraphicsExtractor graphics, Slot slot, int x, int y) {
        super.drawSlotBackground(graphics, slot, x, y);
        String kind = slotKind(slot);
        if (kind != null && !slot.hasItem()) {
            drawGlyph(graphics, kind, x, y);
        }
    }

    // --- Drawing helpers ---

    private void card(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int accent, boolean lit) {
        graphics.fill(leftPos + x, topPos + y, leftPos + x + w, topPos + y + h, lit ? CARD_HI : CARD);
        graphics.fill(leftPos + x, topPos + y, leftPos + x + w, topPos + y + 1, accent);
        graphics.outline(leftPos + x - 1, topPos + y - 1, w + 2, h + 2, 0xFF0B1820);
    }

    private int chip(GuiGraphicsExtractor graphics, String text, int x, int y, int color) {
        // A solid dark plate with a coloured bar on its left: the text reads on it whatever its colour.
        int w = font.width(text) + 7;
        graphics.fill(leftPos + x, topPos + y, leftPos + x + w, topPos + y + 10, 0xFF0C1820);
        graphics.fill(leftPos + x, topPos + y, leftPos + x + 2, topPos + y + 10, color);
        label(graphics, text, x + 5, y + 1, color);
        return w;
    }

    /** A number or value: light, with a shadow, so it reads on any background. */
    private void value(GuiGraphicsExtractor graphics, String text, int x, int y, int color) {
        graphics.text(font, text, leftPos + x, topPos + y, color, true);
        noteDrawn(text, leftPos + x, topPos + y);
    }

    /** An ant drawn from the side, from the sprites the Terrarium's tunnels use, in the species' colours, {@code scale} times its size. */
    private void sideAnt(GuiGraphicsExtractor graphics, Caste caste, AntLook look, int x, int y, int scale) {
        int casteRow = caste == Caste.QUEEN ? 2 : caste == Caste.SOLDIER ? 1 : 0;
        int frame = (int) (System.currentTimeMillis() / 400 % 4);
        boolean replete = look.crop().isPresent();
        // Rows of the sheet and their colours, in drawing order: body, gaster (a Liquid Ant's crop and its plates instead), crystals.
        int[] rows = replete ? new int[] {casteRow * 3, 10 + casteRow, 13 + casteRow, casteRow * 3 + 2}
                : new int[] {casteRow * 3, casteRow * 3 + 1, casteRow * 3 + 2};
        int[] tints = replete ? new int[] {look.body(), look.crop().get(), look.gaster(), look.crystal().orElse(-1)}
                : new int[] {look.body(), look.gaster(), look.crystal().orElse(-1)};
        for (int part = 0; part < rows.length; part++) {
            if (tints[part] == -1) {
                continue;
            }
            graphics.blit(RenderPipelines.GUI_TEXTURED, SIDE, leftPos + x, topPos + y, frame * 24, rows[part] * 12, 24 * scale, 12 * scale,
                    24, 12, SideSprites.TEX_W, SideSprites.TEX_H, 0xFF000000 | tints[part]);
        }
        if (look.costume().isPresent()) {
            // What the species wears, in its own colours.
            graphics.blit(RenderPipelines.GUI_TEXTURED, SIDE, leftPos + x, topPos + y, frame * 24, SideSprites.costumeRow(look.costume().get(), caste) * 12,
                    24 * scale, 12 * scale, 24, 12, SideSprites.TEX_W, SideSprites.TEX_H, -1);
        }
    }

    private static int bright(int rgb) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        int max = Math.max(r, Math.max(g, b));
        float factor = max < 170 ? 170F / Math.max(1, max) : 1;
        return 0xFF000000 | Math.min(255, (int) (r * factor)) << 16 | Math.min(255, (int) (g * factor)) << 8 | Math.min(255, (int) (b * factor));
    }

    private int speciesColor(Colony colony) {
        AntSpecies species = ClientSpecies.get(colony.species());
        return species == null ? LABEL : bright(species.look().crystal().orElse(species.look().gaster()));
    }

    private static String percent(double share) {
        return Math.round(share * 100) + "%";
    }

    // --- Overview ---

    private void overview(GuiGraphicsExtractor graphics, Colony colony) {
        int x = CONTENT_X + 4;
        int y = CONTENT_Y + 5;
        AntLook look = ClientSpecies.look(colony.species());
        // The Queen's card: her portrait on terrarium soil (dark ants read on it as well as pale ones). Under it the colony's
        // stage with its progress, and the Queen's own: a new Queen in a grown colony is behind it for a while.
        card(graphics, x, y, QUEEN_CARD_W, 58, ACCENTS[0], false);
        graphics.fill(leftPos + x + 2, topPos + y + 3, leftPos + x + QUEEN_CARD_W - 2, topPos + y + 31, 0xFFB79A72);
        graphics.fill(leftPos + x + 2, topPos + y + 25, leftPos + x + QUEEN_CARD_W - 2, topPos + y + 31, 0xFF9C7F5A);
        QueenData queen = colony.queen();
        if (queen != null) {
            sideAnt(graphics, Caste.QUEEN, look, x + 16, y + 4, 2);
        } else {
            label(graphics, "?", x + QUEEN_CARD_W / 2 - 3, y + 12, 0xFF5A4630);
        }
        Component stage = Component.translatable("gui.antcolonies.stage.colony", colony.stage());
        label(graphics, fit(stage.getString(), QUEEN_CARD_W - 4), x + 3, y + 33, INFO);
        drawBar(graphics, leftPos + x + 3, topPos + y + 43, QUEEN_CARD_W - 6, 3, stageProgress(colony), INFO);
        if (queen != null) {
            // A Queen from an old save has no stage of her own: she counts as grown into her colony's.
            int grown = queen.grown() > 0 ? queen.grown() : colony.stage();
            label(graphics, fit(Component.translatable("gui.antcolonies.stage.queen", grown).getString(), QUEEN_CARD_W - 4), x + 3, y + 48,
                    grown < colony.stage() ? WARN : DIM);
        }
        // Name and Queen, to the right.
        int rx = x + QUEEN_CARD_W + 6;
        int room = CONTENT_X + CONTENT_W - 4 - rx;
        label(graphics, fit(Tooltips.species(colony.species()).getString(), room), rx, y, speciesColor(colony));
        if (queen != null) {
            label(graphics, fit(Component.translatable("scanner.antcolonies.queen", queen.genome().lineage().name(),
                    Tooltips.rarity(queen.genome().rarity())).getString(), room), rx, y + 10, LABEL); // as the Colony Scanner says it
        } else {
            label(graphics, fit(Component.translatable("status.antcolonies.no_queen").getString(), room), rx, y + 10, BAD);
        }
        // Health and food bars, with an icon each and the value at the end (a percentage, or the food itself in Detailed Mode).
        int barW = room - 17 - 28;
        double capacity = foodRoom(colony);
        graphics.item(new ItemStack(Items.GLISTERING_MELON_SLICE), leftPos + rx - 1, topPos + y + 20);
        drawBar(graphics, leftPos + rx + 17, topPos + y + 24, barW, 7, colony.health(), colony.health() < 0.5 ? BAD : GOOD);
        value(graphics, percent(colony.health()), rx + 20 + barW, y + 24, LABEL);
        hoverText(rx - 1, y + 20, room + 1, 16, healthHover(colony));
        graphics.item(new ItemStack(ModItems.ANT_FOOD.get()), leftPos + rx - 1, topPos + y + 37);
        drawBar(graphics, leftPos + rx + 17, topPos + y + 41, barW, 7, colony.food() / capacity, colony.food() <= 0 ? BAD
                : colony.foodFactor() < 0.999 ? WARN : 0xFFE0B040);
        value(graphics, fit(detailed() ? ShortNumbers.compact(colony.food()) : percent(colony.food() / capacity), 27), rx + 20 + barW, y + 41, LABEL);
        hoverText(rx - 1, y + 37, room + 1, 12, foodHover(colony, capacity, rates.average(MinuteRates.FOOD_IN), rates.average(MinuteRates.FOOD_OUT)));
        specialFood(graphics, colony, rx, y + 50, barW);
        y += 61;
        growthChip = null;
        if (detailed()) {
            // Detailed Mode: a list that scrolls, every number written out and every problem in full.
            detailedList(graphics, colony, x, y + 2); // a little room under the Queen's card
        } else {
            if (colony.founding().active()) {
                // Queen-only founding takes the population's place until her first workers are grown.
                founding(graphics, colony, x, y + 1);
                y += 35;
            } else {
                // Visual Mode: the brood on its way to adults as tiles, then the food coming and going.
                populationTiles(graphics, colony, x, y + 1); // a little room under the Queen's card
                foodRow(graphics, colony, x, y + TILE_H + 4);
                y += TILE_H + 16;
            }
            statusChips(graphics, colony, x, y);
        }
        // Workers into a tube, to move them (a broken Terrarium keeps none): in the slot column, under the upgrades.
        String workersText = Component.translatable("gui.antcolonies.take.workers").getString();
        button(4, 134, 40, 13, workersText, TerrariumMenu.BUTTON_TAKE_WORKERS,
                List.of(Component.translatable("gui.antcolonies.take.hint", AntSample.MAX),
                        Component.translatable("gui.antcolonies.take.move").withStyle(ChatFormatting.GRAY),
                        Component.translatable("gui.antcolonies.take.whole").withStyle(ChatFormatting.GRAY)), colony.workers() > 0);
    }

    /** The health bar's hover: the value, and what is lowering it now. */
    private static String healthHover(Colony colony) {
        List<String> lines = new ArrayList<>();
        lines.add(Component.translatable("gui.antcolonies.health").getString() + " " + percent(colony.health()));
        for (ColonyStatus status : ColonyStatus.of(colony.status())) {
            if (status == ColonyStatus.LOW_HEALTH || status == ColonyStatus.CLIMATE || status == ColonyStatus.STARVING) {
                lines.add(Component.translatable(status.translationKey()).getString());
            }
        }
        return String.join("\n", lines);
    }

    /** The food bar's hover: what is stored of the room, what comes in and goes out, and a shortage. */
    private static String foodHover(Colony colony, double capacity, double in, double out) {
        String perMinute = Component.translatable("gui.antcolonies.per_minute").getString();
        List<String> lines = new ArrayList<>();
        lines.add(Component.translatable("gui.antcolonies.food").getString() + " " + number(colony.food()) + " / " + number(capacity));
        lines.add(Component.translatable("gui.antcolonies.food_balance", rate(in) + perMinute, rate(out) + perMinute).getString());
        for (ColonyStatus status : ColonyStatus.of(colony.status())) {
            if (status == ColonyStatus.NO_FOOD || status == ColonyStatus.LOW_FOOD || status == ColonyStatus.STARVING) {
                lines.add(Component.translatable(status.translationKey()).getString());
            }
        }
        return String.join("\n", lines);
    }

    // --- Special food: what mineral, crystal and nether ants' eggs need ---

    /** The food the colony has room for: its last step's figure, or the Formicarium's own room while it has none (a species gone). */
    private static double foodRoom(Colony colony) {
        return colony.stats().foodCapacity() > 0 ? colony.stats().foodCapacity() : AntConfig.get(AntConfig.TERRARIUM_FOOD_CAPACITY);
    }

    /** How much special food is stored: the units the Formicarium keeps for it, a quarter of its food room. */
    private static double specialRoom(Colony colony) {
        return foodRoom(colony) / 4;
    }

    /** A small row under the food bar for species whose eggs need a special food: its items in turn, a bar and the amount. */
    private void specialFood(GuiGraphicsExtractor graphics, Colony colony, int rx, int y, int barW) {
        specialFoodTip = null;
        AntSpecies species = ClientSpecies.get(colony.species());
        if (species == null || !species.needsSpecialFood()) {
            return;
        }
        String kind = species.diet().specialKind();
        List<ItemStack> items = info.specialFoodItems(kind);
        if (!items.isEmpty()) {
            graphics.pose().pushMatrix();
            graphics.pose().translate(leftPos + rx + 17, topPos + y);
            graphics.pose().scale(0.5F, 0.5F);
            graphics.item(items.get((int) (Util.getMillis() / 1000 % items.size())), 0, 0);
            graphics.pose().popMatrix();
        }
        double room = specialRoom(colony);
        double stored = colony.specialFood();
        boolean lacking = ColonyStatus.NO_SPECIAL_FOOD.in(colony.status());
        drawBar(graphics, leftPos + rx + 27, topPos + y + 3, barW - 10, 3, stored / Math.max(1, room), lacking ? BAD : ACCENT);
        String amount = detailed() ? number(stored) : percent(stored / Math.max(1, room));
        label(graphics, fit(amount, 27), rx + 20 + barW, y, lacking ? BAD : DIM);
        // The hover: what it is, how much is kept, why it matters and the items that give it.
        List<Component> tip = new ArrayList<>();
        tip.add(Component.translatable("book.antcolonies.diet_special", kind));
        tip.add(Component.translatable("gui.antcolonies.special_food.stored", number(stored), number(room)).withStyle(ChatFormatting.AQUA));
        tip.add(Component.translatable("gui.antcolonies.special_food.hint").withStyle(ChatFormatting.GRAY));
        if (lacking) {
            tip.add(Component.translatable("status.antcolonies.no_special_food").withStyle(ChatFormatting.RED));
        }
        if (items.isEmpty()) {
            tip.add(Component.translatable("gui.antcolonies.special_food.none").withStyle(ChatFormatting.DARK_GRAY));
        } else {
            tip.add(Component.translatable("gui.antcolonies.special_food.items").withStyle(ChatFormatting.GRAY));
            for (int i = 0; i < Math.min(8, items.size()); i++) {
                tip.add(Component.literal(" ").append(items.get(i).getHoverName()).withStyle(ChatFormatting.YELLOW));
            }
            if (items.size() > 8) {
                tip.add(Component.translatable("tooltip.antcolonies.species.more", items.size() - 8).withStyle(ChatFormatting.DARK_GRAY));
            }
        }
        specialFoodTip = tip;
        specialFoodArea = new int[] {rx + 16, y - 1, CONTENT_X + CONTENT_W - 4 - (rx + 16), 10};
    }

    /** The special food row's tooltip and area as last drawn (panel coordinates); null without one. */
    private @Nullable List<Component> specialFoodTip;
    private int[] specialFoodArea = new int[4];

    // --- The colony stage ---

    /** Adults the colony needs for a stage (2 to 4), from the config. */
    private static int stageAdults(int stage) {
        List<? extends Integer> thresholds = AntConfig.get(AntConfig.STAGE_POPULATIONS);
        int[] defaults = {100, 1000, 5000};
        int i = Math.clamp(stage - 2, 0, 2);
        return thresholds.size() > i ? thresholds.get(i) : defaults[i];
    }

    /** What the next stage needs and what the colony has: the stage bar's tooltip. */
    private List<Component> stageTooltip(Colony colony) {
        List<Component> lines = new ArrayList<>();
        int stage = colony.stage();
        lines.add(Component.translatable("gui.antcolonies.stage.colony", stage));
        if (colony.earnedStage() > 0) {
            // A stage earned over time short of the adults it needs: kept while the colony keeps its size.
            lines.add(Component.translatable("gui.antcolonies.stage.earned", colony.earnedStage()).withStyle(ChatFormatting.AQUA));
        }
        if (stage >= 4) {
            lines.add(Component.translatable("gui.antcolonies.stage.top").withStyle(ChatFormatting.GREEN));
            return lines;
        }
        int next = stage + 1;
        lines.add(Component.translatable("gui.antcolonies.stage.next", next).withStyle(ChatFormatting.GRAY));
        long need = stageAdults(next);
        boolean enough = colony.adults() >= need;
        lines.add(Component.translatable("gui.antcolonies.stage.next.adults", number(colony.adults()), number(need))
                .withStyle(enough ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
        if (next == 4) {
            AntSpecies species = ClientSpecies.get(colony.species());
            if (species != null && species.tier() >= 1) {
                lines.add(Component.translatable("gui.antcolonies.stage.next.species").withStyle(ChatFormatting.GREEN));
            } else {
                double average = colony.queen() == null ? 0 : colony.queen().genome().averageLevel();
                lines.add(Component.translatable("gui.antcolonies.stage.next.queen", oneDecimal(average), oneDecimal(ColonySimulator.STAGE_FOUR_QUEEN_LEVEL))
                        .withStyle(average >= ColonySimulator.STAGE_FOUR_QUEEN_LEVEL ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
            }
        }
        if (colony.earnMinutesLeft() >= 0) {
            // At its limit, it earns the next stage over time: about how long that still takes, in whole minutes.
            String time = Component.translatable("gui.antcolonies.stats.minutes", Math.max(1, (long) Math.ceil(colony.earnMinutesLeft()))).getString();
            lines.add(Component.translatable("gui.antcolonies.stage.earning", next, time).withStyle(ChatFormatting.AQUA));
        }
        return lines;
    }

    /** Progress to the next colony stage (adults against its threshold); full at stage 4. */
    private static double stageProgress(Colony colony) {
        List<? extends Integer> thresholds = AntConfig.get(AntConfig.STAGE_POPULATIONS);
        int stage = colony.stage();
        if (stage >= 4 || stage - 1 >= thresholds.size()) {
            return 1;
        }
        double from = stage == 1 ? 0 : thresholds.get(stage - 2);
        double to = thresholds.get(stage - 1);
        return Math.clamp((colony.exactAdults() - from) / Math.max(1, to - from), 0, 1);
    }

    // --- The Overview's Detailed list ---

    /** The Detailed Overview's list under the Queen's card: it scrolls when it runs past the page. */
    private final InfoPanel overviewList = new InfoPanel();
    /** Whether the showcase's start scroll has been given to the list yet. */
    private boolean overviewScrollSet;

    /** The top of the Detailed list (panel coordinates). */
    private static final int LIST_TOP = CONTENT_Y + 66;
    /** What the Detailed list was last made from: the synced stats (a new object each sync), the statuses and the second. */
    private Colony.@Nullable Stats listStats;
    private int listStatus = -1;
    private long listSecond = -1;

    /** The Detailed list, made again when a sync brought new numbers or the statuses changed, and once a second. */
    private void detailedList(GuiGraphicsExtractor graphics, Colony colony, int x, int y) {
        int status = colony.status() | menu.terrarium().feedStatus();
        long second = Util.getMillis() / 1000;
        if (colony.stats() != listStats || status != listStatus || second != listSecond) {
            listStats = colony.stats();
            listStatus = status;
            listSecond = second;
            buildDetailedList(colony);
        }
        overviewList.draw(graphics, font, leftPos + x, topPos + y, CONTENT_Y + CONTENT_H - 1 - y);
    }

    /**
     * Everything a player may want, in readable lines with labels and units: the adults first, then every problem and note in
     * full, then the ants, the brood, the food and the colony's growth. Nothing is cut; what does not fit scrolls.
     */
    private void buildDetailedList(Colony colony) {
        Colony.Stats stats = colony.stats();
        String perMinute = Component.translatable("gui.antcolonies.per_minute").getString();
        overviewList.startList("overview", CONTENT_W - 8);
        if (!overviewScrollSet) {
            overviewScrollSet = true;
            overviewList.scrollTo(startScroll);
        }
        // Founding: her step and its progress come first while it lasts.
        if (colony.founding().active()) {
            boolean feeding = colony.founding() == Founding.FEEDING;
            double needed = ColonySimulator.foundingFood();
            int target = AntConfig.get(AntConfig.FOUNDING_WORKERS);
            overviewList.line(font, Component.translatable("gui.antcolonies.founding").append(": ")
                    .append(Component.translatable(feeding ? "gui.antcolonies.founding.feed" : "gui.antcolonies.founding.brood")), 0xFFE0B040);
            overviewList.line(font, Component.literal(feeding ? count(Math.round(colony.food())) + " / " + count(Math.round(needed))
                    : count(Math.round(colony.foundingRaised())) + " / " + count(target)), LABEL);
            overviewList.bar(feeding ? colony.food() / Math.max(1, needed) : colony.foundingRaised() / target, 0xFFE0B040);
        }
        // The adults, plainly, with their housing as a bar.
        long housing = Math.max(1, stats.adultCapacity());
        double housed = colony.adults() / (double) housing;
        overviewList.line(font, Component.translatable("gui.antcolonies.housing", count(colony.adults()), count(stats.adultCapacity())), LABEL);
        overviewList.bar(housed, housed >= 0.999 ? BAD : housed >= 0.9 ? WARN : GOOD);
        // Every problem and note in full, the worst first, each marked in its colour; how the colony and its Queen grow after them.
        List<ColonyStatus> statuses = new ArrayList<>(ColonyStatus.of(colony.status() | menu.terrarium().feedStatus()));
        statuses.sort((a, b) -> Boolean.compare(b.problem(), a.problem()));
        for (ColonyStatus status : statuses) {
            overviewList.marked(font, Component.literal(statusText(colony, status, true)),
                    status == ColonyStatus.WORKING ? GOOD : status.problem() ? BAD : WARN);
        }
        QueenData queen = colony.queen();
        if (queen != null && queen.grown() > 0 && queen.grown() < colony.stage()) {
            overviewList.marked(font, Component.translatable("gui.antcolonies.queen_growing", queen.grown() + 1,
                    WildNestBlock.timer((int) Math.ceil(queen.minutesToNext() * 60 / AntConfig.breedingGrowthSpeed(menu.terrarium().upgradeTier(UpgradeType.BREEDING))))), INFO);
        }
        if (colony.earnMinutesLeft() >= 0 && colony.stage() < 4) {
            String time = Component.translatable("gui.antcolonies.stats.minutes", Math.max(1, (long) Math.ceil(colony.earnMinutesLeft()))).getString();
            overviewList.marked(font, Component.translatable("gui.antcolonies.stage.earning", colony.stage() + 1, time), INFO);
        }
        if (statuses.isEmpty()) {
            overviewList.marked(font, Component.translatable("gui.antcolonies.overview.no_problems"), GOOD);
        }
        // The ants: where they are, and how many die.
        overviewList.heading(font, Component.translatable("gui.antcolonies.overview.ants"));
        long assigned = colony.assignments().stream().mapToLong(Colony.Assignment::assigned).sum();
        long idle = Math.max(0, colony.workers() - assigned - colony.maintenanceWorkers());
        overviewList.line(font, Component.translatable("gui.antcolonies.card.workers.split", count(assigned), count(colony.maintenanceWorkers()),
                count(idle)), LABEL);
        double died = rates.average(MinuteRates.DIED);
        overviewList.line(font, Component.translatable("gui.antcolonies.card.workers.deaths", rate(died) + perMinute), died > 0.005 ? WARN : LABEL);
        // The brood: eggs laid and hatching, larvae growing up, and their room.
        overviewList.heading(font, Component.translatable("gui.antcolonies.overview.brood"));
        overviewList.line(font, Component.translatable("gui.antcolonies.eggs", count(colony.eggs())), LABEL);
        overviewList.line(font, Component.translatable("gui.antcolonies.card.eggs.laid", rate(rates.average(MinuteRates.EGGS)) + perMinute), LABEL);
        overviewList.line(font, Component.translatable("gui.antcolonies.card.eggs.hatch", rate(AntConfig.get(AntConfig.EGG_HATCH_MINUTES))), DIM);
        overviewList.line(font, Component.translatable("gui.antcolonies.larvae", count(colony.larvae())), LABEL);
        overviewList.line(font, Component.translatable("gui.antcolonies.card.larvae.raised", rate(rates.average(MinuteRates.RAISED)) + perMinute), LABEL);
        long larvaeRoom = Math.max(1, stats.larvaeCapacity());
        double larvaeFull = colony.larvae() / (double) larvaeRoom;
        overviewList.line(font, Component.translatable("gui.antcolonies.stat.larvae_room", count(stats.larvaeCapacity())), DIM);
        overviewList.bar(larvaeFull, larvaeFull >= 0.999 ? BAD : larvaeFull >= 0.9 ? WARN : GOOD);
        // The food: what is stored, what comes and goes a minute, how long it lasts, and what it lets the colony do.
        overviewList.heading(font, Component.translatable("gui.antcolonies.food"));
        double capacity = foodRoom(colony);
        double in = rates.average(MinuteRates.FOOD_IN);
        double out = rates.average(MinuteRates.FOOD_OUT);
        overviewList.line(font, Component.translatable("gui.antcolonies.special_food.stored", count(Math.round(colony.food())),
                count(Math.round(capacity))), LABEL);
        overviewList.line(font, Component.translatable("gui.antcolonies.network.flow", rate(in), rate(out)), out > in + 0.005 ? WARN : GOOD);
        double net = in - out;
        if (net < -0.005 && colony.food() > 0) {
            double minutes = colony.food() / -net;
            overviewList.line(font, Component.translatable("gui.antcolonies.overview.lasts", duration(minutes)),
                    minutes < 5 ? BAD : minutes < 30 ? WARN : LABEL);
        } else {
            overviewList.line(font, Component.translatable(net < -0.005 ? "gui.antcolonies.overview.empty"
                    : colony.food() >= capacity * 0.999 ? "gui.antcolonies.overview.full" : "gui.antcolonies.overview.filling"), net < -0.005 ? BAD : GOOD);
        }
        overviewList.line(font, Component.translatable("gui.antcolonies.efficiency", percent(colony.foodFactor())),
                colony.foodFactor() < 0.999 ? WARN : LABEL);
        AntSpecies species = ClientSpecies.get(colony.species());
        if (species != null && species.needsSpecialFood()) {
            double room = specialRoom(colony);
            overviewList.line(font, Component.translatable("book.antcolonies.diet_special", species.diet().specialKind()), LABEL);
            overviewList.line(font, Component.translatable("gui.antcolonies.special_food.stored", count(Math.round(colony.specialFood())),
                    count(Math.round(room))), ColonyStatus.NO_SPECIAL_FOOD.in(colony.status()) ? BAD : LABEL);
        }
        // Growth: the colony's stage, what the next one needs, and a stage earned over time.
        overviewList.heading(font, Component.translatable("gui.antcolonies.overview.growth"));
        for (Component line : stageTooltip(colony)) {
            overviewList.line(font, line, line.getStyle().getColor() == null ? LABEL : 0xFF000000 | line.getStyle().getColor().getValue());
        }
        if (queen != null) {
            int grown = queen.grown() > 0 ? queen.grown() : colony.stage();
            overviewList.line(font, Component.translatable("gui.antcolonies.stage.queen", grown), grown < colony.stage() ? WARN : LABEL);
        }
        overviewList.line(font, Component.translatable("gui.antcolonies.overview.average"), FAINT);
    }

    // --- The Overview's lower half: the brood pipeline and the food coming and going ---

    /** The pipeline's tiles: three across the page with room for an arrow between them. */
    private static final int TILE_W = 56;
    private static final int TILE_H = 22;
    /** Room between the tiles for the arrows: seven free columns between the frames, the arrow in the middle five. */
    private static final int TILE_GAP = 9;

    /** Eggs, larvae and adults as tiles, each with its count and what flows on a minute; a red frame where that part has a problem. */
    private void populationTiles(GuiGraphicsExtractor graphics, Colony colony, int x, int y) {
        Colony.Stats stats = colony.stats();
        String perMinute = Component.translatable("gui.antcolonies.per_minute").getString();
        ItemStack egg = new ItemStack(ModItems.ANT_EGG.get());
        egg.set(ModDataComponents.SPECIES.get(), colony.species());
        ItemStack larva = new ItemStack(ModItems.ANT_LARVA.get());
        larva.set(ModDataComponents.SPECIES.get(), colony.species());
        ItemStack adult = TweezersItem.antTube(new AntSample(colony.species(), Caste.WORKER, 1));
        double laid = rates.average(MinuteRates.EGGS);
        double raised = rates.average(MinuteRates.RAISED);
        double died = rates.average(MinuteRates.DIED);

        // Eggs: how many the Queen lays a minute.
        List<String> eggs = new ArrayList<>();
        eggs.add(Component.translatable("gui.antcolonies.eggs", count(colony.eggs())).getString());
        eggs.add(Component.translatable("gui.antcolonies.card.eggs.laid", rate(laid) + perMinute).getString());
        eggs.add(Component.translatable("gui.antcolonies.card.eggs.hatch", rate(AntConfig.get(AntConfig.EGG_HATCH_MINUTES))).getString());
        statusLines(colony, eggs, ColonyStatus.LAYING_LIMITED, ColonyStatus.NO_QUEEN, ColonyStatus.NO_SPECIAL_FOOD);
        boolean eggsWrong = ColonyStatus.LAYING_LIMITED.in(colony.status()) || ColonyStatus.NO_QUEEN.in(colony.status())
                || ColonyStatus.NO_SPECIAL_FOOD.in(colony.status());
        tile(graphics, x, y, egg, colony.eggs(), tileRate(laid) + perMinute, laid > 0.005 ? GOOD : DIM, eggsWrong, eggs);

        // Larvae: how many grow into adults a minute, and how full their room is.
        long larvaeRoom = Math.max(1, stats.larvaeCapacity());
        List<String> larvae = new ArrayList<>();
        larvae.add(Component.translatable("gui.antcolonies.larvae", count(colony.larvae())).getString());
        larvae.add(Component.translatable("gui.antcolonies.card.larvae.raised", rate(raised) + perMinute).getString());
        larvae.add(Component.translatable("gui.antcolonies.stat.larvae_room", count(stats.larvaeCapacity())).getString());
        larvae.add(Component.translatable("gui.antcolonies.card.larvae.food").getString());
        boolean larvaeFull = colony.larvae() >= larvaeRoom * 0.999;
        if (larvaeFull) {
            larvae.add(Component.translatable("gui.antcolonies.overview.larvae_full").getString());
        }
        int lx = x + TILE_W + TILE_GAP;
        tile(graphics, lx, y, larva, colony.larvae(), tileRate(raised) + perMinute, raised > 0.005 ? GOOD : DIM, larvaeFull, larvae);

        // Adults: how many die a minute (red); a red frame when their housing is full, where the colony stops growing.
        long housing = Math.max(1, stats.adultCapacity());
        List<String> adults = new ArrayList<>();
        adults.add(Component.translatable("gui.antcolonies.housing", count(colony.adults()), count(stats.adultCapacity())).getString());
        long assigned = colony.assignments().stream().mapToLong(Colony.Assignment::assigned).sum();
        long idle = Math.max(0, colony.workers() - assigned - colony.maintenanceWorkers());
        adults.add(Component.translatable("gui.antcolonies.card.workers.split", count(assigned), count(colony.maintenanceWorkers()), count(idle))
                .getString());
        adults.add(Component.translatable("gui.antcolonies.card.workers.deaths", rate(died) + perMinute).getString());
        statusLines(colony, adults, ColonyStatus.POPULATION_FULL, ColonyStatus.NO_NEST_CHAMBER);
        int ax = lx + TILE_W + TILE_GAP;
        boolean adultsWrong = colony.adults() >= housing * 0.999 || ColonyStatus.POPULATION_FULL.in(colony.status())
                || ColonyStatus.NO_NEST_CHAMBER.in(colony.status());
        tile(graphics, ax, y, adult, colony.adults(), tileRate(died) + perMinute, died > 0.005 ? BAD : DIM, adultsWrong, adults);

        // Arrows in the gaps between the tiles, clear of both frames: eggs become larvae, larvae become adults.
        for (int ix : new int[] {x + TILE_W, lx + TILE_W}) {
            int ax0 = leftPos + ix + 2;
            int cy = topPos + y + TILE_H / 2;
            for (int col = 0; col < 5; col++) {
                graphics.fill(ax0 + col, cy - 4 + col, ax0 + col + 1, cy + 5 - col, LABEL);
            }
        }
    }

    /**
     * One pipeline tile: its icon, the count (exact with separators in Detailed Mode), a rate a minute under it, and when
     * {@code fill} is not negative a thin bar of how full its room is (green, gold near full, red when full).
     */
    private void tile(GuiGraphicsExtractor graphics, int tx, int ty, ItemStack icon, long amount, String rateText, int rateColor, boolean problem,
                      List<String> hover) {
        // A plain card whose frame says how that part of the colony is: green when fine, red with a problem (the hover says which).
        graphics.fill(leftPos + tx, topPos + ty, leftPos + tx + TILE_W, topPos + ty + TILE_H, CARD);
        graphics.outline(leftPos + tx - 1, topPos + ty - 1, TILE_W + 2, TILE_H + 2, problem ? BAD : GOOD);
        graphics.item(icon, leftPos + tx + 1, topPos + ty + 3);
        int textW = TILE_W - 18;
        // Separators, compact from ten thousand on.
        String shown = amount < 10_000 ? count(amount) : ShortNumbers.compact(amount);
        value(graphics, font.width(shown) > textW ? ShortNumbers.compact(amount) : shown, tx + 17, ty + 3, LABEL);
        label(graphics, fit(rateText, textW), tx + 17, ty + 12, rateColor);
        List<String> lines = new ArrayList<>(hover);
        lines.add(Component.translatable("gui.antcolonies.overview.average").getString());
        hoverText(tx, ty, TILE_W, TILE_H, String.join("\n", lines));
    }

    /** The food row: what comes in and goes out a minute, and how long the stored food lasts at that rate. */
    private void foodRow(GuiGraphicsExtractor graphics, Colony colony, int x, int y) {
        String perMinute = Component.translatable("gui.antcolonies.per_minute").getString();
        double in = rates.average(MinuteRates.FOOD_IN);
        double out = rates.average(MinuteRates.FOOD_OUT);
        double capacity = foodRoom(colony);
        graphics.pose().pushMatrix();
        graphics.pose().translate(leftPos + x, topPos + y);
        graphics.pose().scale(0.5F, 0.5F);
        graphics.item(new ItemStack(ModItems.ANT_FOOD.get()), 0, 0);
        graphics.pose().popMatrix();
        String inText = "+" + rate(in) + perMinute;
        String outText = "-" + rate(out) + perMinute;
        label(graphics, inText, x + 11, y, in > 0.005 ? GOOD : DIM);
        int outX = x + 11 + font.width(inText) + 6;
        label(graphics, outText, outX, y, out > in + 0.005 ? WARN : DIM);
        // How long it lasts: a time while more goes out than comes in, else whether it fills up or stays full.
        double net = in - out;
        String lasts;
        int lastsColor;
        if (net < -0.005 && colony.food() > 0) {
            double minutes = colony.food() / -net;
            lasts = Component.translatable("gui.antcolonies.overview.lasts", duration(minutes)).getString();
            lastsColor = minutes < 5 ? BAD : minutes < 30 ? WARN : LABEL;
        } else if (net < -0.005) {
            lasts = Component.translatable("gui.antcolonies.overview.empty").getString();
            lastsColor = BAD;
        } else {
            boolean full = colony.food() >= capacity * 0.999;
            lasts = Component.translatable(full ? "gui.antcolonies.overview.full" : "gui.antcolonies.overview.filling").getString();
            lastsColor = GOOD;
        }
        int right = CONTENT_X + CONTENT_W - 4;
        String lastsShown = fit(lasts, right - (outX + font.width(outText) + 6));
        label(graphics, lastsShown, right - font.width(lastsShown), y, lastsColor);
        // The hover: the stored food, both rates in words, how long it lasts, and the work speed food allows.
        List<String> lines = new ArrayList<>();
        lines.add(Component.translatable("gui.antcolonies.food").getString() + " " + count(Math.round(colony.food())) + " / "
                + count(Math.round(capacity)));
        lines.add(Component.translatable("gui.antcolonies.food_balance", rate(in) + perMinute, rate(out) + perMinute).getString());
        lines.add(lasts);
        lines.add(Component.translatable("gui.antcolonies.efficiency", percent(colony.foodFactor())).getString());
        statusLines(colony, lines, ColonyStatus.NO_FOOD, ColonyStatus.LOW_FOOD, ColonyStatus.STARVING);
        lines.add(Component.translatable("gui.antcolonies.overview.average").getString());
        hoverText(x, y - 1, CONTENT_W - 8, 10, String.join("\n", lines));
    }

    /** The full sentences of those of {@code statuses} the colony has now, added to {@code lines}. */
    private static void statusLines(Colony colony, List<String> lines, ColonyStatus... statuses) {
        for (ColonyStatus status : statuses) {
            if (status.in(colony.status())) {
                lines.add(Component.translatable(status.translationKey()).getString());
            }
        }
    }

    /** A count with thousands separators: "6,284". */
    private static String count(long amount) {
        return String.format(Locale.ROOT, "%,d", amount);
    }

    /** A rate for a tile, short enough for it (the Detailed list has the exact one): "0.4", "26", "1k". */
    private static String tileRate(double perMinute) {
        return perMinute >= 1000 ? String.format(Locale.ROOT, "%.0fk", perMinute / 1000)
                : String.format(Locale.ROOT, perMinute >= 10 ? "%.0f" : "%.1f", perMinute);
    }

    /** A length of time from minutes: "45 min", "2.5 h", "30 h". */
    private static String duration(double minutes) {
        if (minutes < 60) {
            return Component.translatable("gui.antcolonies.stats.minutes", Math.max(1, Math.round(minutes))).getString();
        }
        double hours = minutes / 60;
        return Component.translatable("gui.antcolonies.overview.hours", hours < 10 ? oneDecimal(hours) : String.valueOf(Math.round(hours)))
                .getString();
    }

    /** The colony's rates a minute, averaged over the last minute this screen saw. */
    private final MinuteRates rates = new MinuteRates();

    /** A chip of the Overview's row: its short text, its whole sentence for the hover, its colour; {@code growth} for the Queen's. */
    private record Chip(String text, String hover, int color, boolean growth) {}

    private void statusChips(GuiGraphicsExtractor graphics, Colony colony, int x, int y) {
        // Problems first, then the other notes, then how the colony and its Queen grow; "Working" only when nothing else shows.
        List<ColonyStatus> statuses = new ArrayList<>(ColonyStatus.of(colony.status() | menu.terrarium().feedStatus()));
        statuses.sort((a, b) -> Boolean.compare(b.problem(), a.problem()));
        List<Chip> chips = new ArrayList<>();
        for (ColonyStatus status : statuses) {
            if (status != ColonyStatus.WORKING) {
                chips.add(new Chip(statusText(colony, status, false), statusText(colony, status, true), status.problem() ? BAD : WARN, false));
            }
        }
        // A Queen younger than her colony (a new one put into it): how long until her next stage.
        QueenData queen = colony.queen();
        growthChip = null;
        if (queen != null && queen.grown() > 0 && queen.grown() < colony.stage()) {
            String text = Component.translatable("gui.antcolonies.queen_growing", queen.grown() + 1,
                    WildNestBlock.timer((int) Math.ceil(queen.minutesToNext() * 60))).getString();
            chips.add(new Chip(text, text, INFO, true));
        }
        // A colony at its limit earns its next stage over time: when.
        if (colony.earnMinutesLeft() >= 0 && colony.stage() < 4) {
            String time = Component.translatable("gui.antcolonies.stats.minutes", Math.max(1, (long) Math.ceil(colony.earnMinutesLeft()))).getString();
            chips.add(new Chip(Component.translatable("gui.antcolonies.overview.stage_in", colony.stage() + 1, time).getString(),
                    Component.translatable("gui.antcolonies.stage.earning", colony.stage() + 1, time).getString(), INFO, false));
        }
        if (chips.isEmpty() && statuses.contains(ColonyStatus.WORKING)) {
            chips.add(new Chip(statusText(colony, ColonyStatus.WORKING, false), statusText(colony, ColonyStatus.WORKING, true), GOOD, false));
        }
        List<String> texts = chips.stream().map(Chip::text).toList();
        // Rows of chips down to the page's bottom edge; what does not fit goes behind a "+N" chip that lists it on hover.
        int cx = x;
        int right = CONTENT_X + CONTENT_W - 4;
        int rows = Math.max(0, (CONTENT_Y + CONTENT_H - 11 - y) / 12 + 1);
        int shown = chips.size();
        while (shown > 0 && chipRows(texts, shown, 0, right - x) > rows) {
            shown--;
        }
        for (int i = 0; i < shown; i++) {
            Chip entry = chips.get(i);
            int w = chipWidth(entry.text());
            if (cx + w > right && cx > x) {
                cx = x;
                y += 12;
            }
            chip(graphics, fit(entry.text(), CONTENT_W - 10), cx, y, entry.color());
            if (entry.growth()) {
                growthChip = new int[] {page, cx, y, w}; // its own tooltip: every stage she still grows into
            } else {
                hoverText(cx, y, w, 10, entry.hover()); // short in both modes: the whole sentence on hover
            }
            cx += w + 3;
        }
        if (shown < chips.size() && rows > 0) {
            String more = "+" + (chips.size() - shown);
            if (cx + chipWidth(more) > right && cx > x) {
                cx = x;
                y += 12;
            }
            List<Chip> rest = chips.subList(shown, chips.size());
            int w = chip(graphics, more, cx, y, rest.stream().anyMatch(entry -> entry.color() == BAD) ? BAD : rest.getFirst().color());
            hoverText(cx, y, w, 10, rest.stream().map(Chip::hover).collect(Collectors.joining("\n")));
        }
    }

    /** A status as its chip (short) or its hover (full) says it; Liquid Ants of a fluid that is gone name the mod they need back. */
    private static String statusText(Colony colony, ColonyStatus status, boolean full) {
        if (status == ColonyStatus.UNKNOWN_SPECIES) {
            LiquidKind kind = LiquidKinds.bySpecies(colony.species());
            if (kind != null) {
                String mods = kind.sources().stream().map(source -> Component.translatable("mod.antcolonies." + source.mod()).getString())
                        .distinct().collect(Collectors.joining(" / "));
                return Component.translatable("gui.antcolonies.liquid.missing", mods).getString();
            }
        }
        return Component.translatable(status.translationKey() + (full ? "" : ".short")).getString();
    }

    private int chipWidth(String text) {
        return Math.min(font.width(text), CONTENT_W - 10) + 7;
    }

    /** The rows the first {@code count} chips take, a "+N" chip after them when some are left out. */
    private int chipRows(List<String> texts, int count, int start, int width) {
        List<String> chips = new ArrayList<>(texts.subList(0, count));
        if (count < texts.size()) {
            chips.add("+" + (texts.size() - count));
        }
        int cx = start;
        int rows = 1;
        for (String text : chips) {
            int w = chipWidth(text);
            if (cx + w > width && cx > 0) {
                cx = 0;
                rows++;
            }
            cx += w + 3;
        }
        return rows;
    }

    private void founding(GuiGraphicsExtractor graphics, Colony colony, int x, int y) {
        double needed = ColonySimulator.foundingFood();
        int target = AntConfig.get(AntConfig.FOUNDING_WORKERS);
        boolean feeding = colony.founding() == Founding.FEEDING;
        int w = CONTENT_W - 8;
        card(graphics, x, y, w, 30, ACCENTS[1], false);
        // The three steps, the current one lit: her food, her first brood, founded.
        String[] steps = {"1", "2", "3"};
        int current = feeding ? 0 : 1;
        for (int i = 0; i < 3; i++) {
            int sx = x + 3 + i * 12;
            graphics.fill(leftPos + sx, topPos + y + 3, leftPos + sx + 10, topPos + y + 12,
                    i == current ? ACCENTS[1] : i < current ? GOOD : 0xFF33495A);
            label(graphics, steps[i], sx + 3, y + 4, i == current ? 0xFF1A1206 : LABEL);
        }
        label(graphics, fit(Component.translatable("gui.antcolonies.founding").getString() + ": "
                + Component.translatable(feeding ? "gui.antcolonies.founding.feed" : "gui.antcolonies.founding.brood").getString(), w - 44),
                x + 40, y + 4, LABEL);
        double progress = feeding ? colony.food() / Math.max(1, needed) : colony.foundingRaised() / target;
        String numbers = feeding ? number(colony.food()) + " / " + number(needed) : (int) colony.foundingRaised() + " / " + target;
        int numbersW = font.width(numbers);
        drawBar(graphics, leftPos + x + 4, topPos + y + 18, w - 12 - numbersW, 7, progress, feeding ? 0xFFE0B040 : GOOD);
        value(graphics, numbers, x + w - 3 - numbersW, y + 18, LABEL);
    }

    /** The page, place and width of the Queen's growth chip as it was last drawn, for its tooltip; null without one. */
    private int @Nullable [] growthChip;

    // --- Colony: the castes as cards; click one for its details ---

    private void colonyPage(GuiGraphicsExtractor graphics, Colony colony) {
        int x = CONTENT_X + 4;
        int y = CONTENT_Y + 5;
        AntLook look = ClientSpecies.look(colony.species());
        AntSpecies species = ClientSpecies.get(colony.species());
        String[] names = {"queen", "eggs", "larvae", "workers", "specialists"};
        long specialists = colony.assignments().stream().filter(a -> a.kind().job().any()).mapToLong(Colony.Assignment::assigned).sum();
        long[] counts = {colony.queen() != null ? 1 : 0, colony.eggs(), colony.larvae(), colony.workers(), specialists};
        int w = 36;
        for (int i = 0; i < 5; i++) {
            int cx = x + i * (w + 2);
            boolean selected = colonyCard == i;
            card(graphics, cx, y, w, 44, ACCENTS[1], selected);
            if (selected) {
                graphics.outline(leftPos + cx - 1, topPos + y - 1, w + 2, 46, ACCENTS[1]);
            }
            drawCardPicture(graphics, colony, look, i, cx, y);
            String count = detailed() ? String.valueOf(counts[i]) : number(counts[i]);
            value(graphics, fit(count, w - 2), cx + (w - Math.min(w - 2, font.width(count))) / 2, y + 26, selected ? 0xFFFFFFFF : LABEL);
            // The name under it; a long one in smaller letters rather than cut.
            String name = Component.translatable("gui.antcolonies.card." + names[i]).getString();
            if (font.width(name) > w - 2) {
                graphics.pose().pushMatrix();
                graphics.pose().translate(leftPos + cx + (w - font.width(name) * 0.75F) / 2, topPos + y + 36);
                graphics.pose().scale(0.75F, 0.75F);
                graphics.text(font, name, 0, 0, DIM, false);
                graphics.pose().popMatrix();
            } else {
                label(graphics, name, cx + (w - font.width(name)) / 2, y + 35, DIM);
            }
        }
        // The chosen card's details.
        y += 50;
        card(graphics, x, y, CONTENT_W - 8, CONTENT_H - 56, ACCENTS[1], false);
        List<Component> lines = cardDetails(colony, species);
        int ly = y + 4;
        // As many lines as the card holds; when more follow, the last one ends in "..." and the rest shows on hover.
        int room = (CONTENT_Y + CONTENT_H - 10 - ly) / 9 + 1;
        for (int i = 0; i < Math.min(room, lines.size()); i++) {
            Component line = lines.get(i);
            int color = line.getStyle().getColor() == null ? LABEL : 0xFF000000 | line.getStyle().getColor().getValue();
            if (i == room - 1 && lines.size() > room) {
                label(graphics, cutMore(font, line.getString(), CONTENT_W - 16), x + 4, ly, color);
                hoverText(x + 4, ly - 1, CONTENT_W - 16, 10, lines.subList(i, lines.size()).stream().map(Component::getString)
                        .collect(Collectors.joining("\n")));
            } else {
                label(graphics, fit(line.getString(), CONTENT_W - 16), x + 4, ly, color);
            }
            ly += 9;
        }
    }

    /** The Colony page's cards: where they are, for clicks and tooltips. */
    private static int cardX(int i) {
        return CONTENT_X + 4 + i * 38;
    }

    @Override
    protected boolean clickPage(double mouseX, double mouseY) {
        if (page == 7 && info.press(mouseX, mouseY)) {
            return true;
        }
        if (page == 0 && detailed() && overviewList.press(mouseX, mouseY)) {
            return true;
        }
        if (page == 2 && detailed() && jobBar.press(mouseX, mouseY)) {
            jobScroll = jobBar.offsetAt(mouseY);
            return true;
        }
        if (page == 2 && !detailed() && gridBar.press(mouseX, mouseY)) {
            gridScroll = gridBar.offsetAt(mouseY);
            return true;
        }
        if (page == 4 && geneticsBar.press(mouseX, mouseY)) {
            geneticsScroll = geneticsBar.offsetAt(mouseY);
            return true;
        }
        if (page == 5 && detailed() && networkBar.press(mouseX, mouseY)) {
            networkScroll = networkBar.offsetAt(mouseY);
            return true;
        }
        if (page == 5 && !detailed() && !menu.colony().network().isEmpty() && over(mouseX, mouseY, CONTENT_X, CONTENT_Y, CONTENT_W, CONTENT_H)) {
            netDragging = true;
            return true;
        }
        if (page == 3 && productionBar.press(mouseX, mouseY)) {
            productionScroll = productionBar.offsetAt(mouseY);
            return true;
        }
        if (page == 1) {
            for (int i = 0; i < 5; i++) {
                if (over(mouseX, mouseY, cardX(i), CONTENT_Y + 5, 36, 44)) {
                    colonyCard = i;
                    clickSound();
                    return true;
                }
            }
        }
        return super.clickPage(mouseX, mouseY);
    }

    private void drawCardPicture(GuiGraphicsExtractor graphics, Colony colony, AntLook cardLook, int card, int x, int y) {
        switch (card) {
            case 0 -> {
                if (colony.queen() != null) {
                    sideAnt(graphics, Caste.QUEEN, cardLook, x + 6, y + 6, 1);
                }
            }
            case 1, 2 -> {
                ItemStack stack = new ItemStack(card == 1 ? ModItems.ANT_EGG.get() : ModItems.ANT_LARVA.get());
                stack.set(ModDataComponents.SPECIES.get(), colony.species());
                graphics.item(stack, leftPos + x + 10, topPos + y + 5);
            }
            case 3 -> sideAnt(graphics, Caste.WORKER, cardLook, x + 6, y + 8, 1);
            default -> {
                // The colony's kind of job site: a Liquid Chamber for Liquid Ants.
                AntSpecies cardSpecies = ClientSpecies.get(colony.species());
                StructureKind site = cardSpecies != null && cardSpecies.liquidOnly() ? StructureKind.LIQUID_CHAMBER : StructureKind.FORAGING_SITE;
                graphics.item(new ItemStack(ModBlocks.STRUCTURES.get(site).get()), leftPos + x + 10, topPos + y + 5);
            }
        }
    }

    private List<Component> cardDetails(Colony colony, @Nullable AntSpecies species) {
        List<Component> lines = new ArrayList<>();
        Colony.Stats stats = colony.stats();
        String perMinute = Component.translatable("gui.antcolonies.per_minute").getString();
        switch (colonyCard) {
            case 0 -> {
                QueenData queen = colony.queen();
                if (queen == null) {
                    lines.add(Component.translatable("status.antcolonies.no_queen").withStyle(ChatFormatting.RED));
                    lines.add(Component.translatable("gui.antcolonies.card.queen.none"));
                    break;
                }
                Genome genome = queen.genome();
                lines.add(Component.translatable("gui.antcolonies.genetics_of", genome.lineage().name(), genome.lineage().generation()));
                lines.add(Component.translatable("gui.antcolonies.card.queen.laying", rate(rates.average(MinuteRates.EGGS))));
                lines.add(Component.translatable("gui.antcolonies.card.queen.best", bestTraits(genome)).withStyle(ChatFormatting.GREEN));
                if (colony.founding().active()) {
                    lines.add(Component.translatable("gui.antcolonies.founding").withStyle(ChatFormatting.GOLD));
                } else if (colony.queenFounded()) {
                    lines.add(Component.translatable("gui.antcolonies.card.queen.founded").withStyle(ChatFormatting.GOLD));
                }
            }
            case 1 -> {
                lines.add(Component.translatable("gui.antcolonies.eggs", number(colony.eggs())));
                lines.add(Component.translatable("gui.antcolonies.card.eggs.laid", rate(rates.average(MinuteRates.EGGS)) + perMinute));
                lines.add(Component.translatable("gui.antcolonies.card.eggs.hatch", rate(AntConfig.get(AntConfig.EGG_HATCH_MINUTES))));
                lines.add(Component.translatable("gui.antcolonies.card.eggs.total", number(colony.totalLaid())).withStyle(ChatFormatting.GRAY));
            }
            case 2 -> {
                lines.add(Component.translatable("gui.antcolonies.larvae", number(colony.larvae())));
                lines.add(Component.translatable("gui.antcolonies.card.larvae.raised", rate(rates.average(MinuteRates.RAISED)) + perMinute));
                lines.add(Component.translatable("gui.antcolonies.stat.larvae_room", number(stats.larvaeCapacity())));
                lines.add(Component.translatable("gui.antcolonies.card.larvae.food").withStyle(ChatFormatting.GRAY));
            }
            case 3 -> {
                long assigned = colony.assignments().stream().mapToLong(Colony.Assignment::assigned).sum();
                long idle = Math.max(0, colony.workers() - assigned - colony.maintenanceWorkers());
                lines.add(Component.translatable("gui.antcolonies.workers", number(colony.workers())));
                lines.add(Component.translatable("gui.antcolonies.housing", number(colony.adults()), number(stats.adultCapacity())));
                lines.add(Component.translatable("gui.antcolonies.card.workers.split", number(assigned),
                        number(colony.maintenanceWorkers()), number(idle)));
                lines.add(Component.translatable("gui.antcolonies.card.workers.deaths",
                        rate(rates.average(MinuteRates.DIED)) + perMinute).withStyle(ChatFormatting.GRAY));
            }
            default -> {
                // Who does which job: farmers, hunters, foragers and expedition ants.
                long[] byJob = new long[StructureKind.values().length];
                for (Colony.Assignment a : colony.assignments()) {
                    byJob[a.kind().ordinal()] += a.assigned();
                }
                lines.add(Component.translatable("gui.antcolonies.card.specialists.list").withStyle(ChatFormatting.GRAY));
                for (StructureKind kind : StructureKind.values()) {
                    if (kind.job().any() && byJob[kind.ordinal()] > 0) {
                        lines.add(Component.translatable("gui.antcolonies.card.job", Component.translatable(kind.translationKey()),
                                number(byJob[kind.ordinal()])));
                    }
                }
                if (lines.size() == 1) {
                    lines.add(Component.translatable("gui.antcolonies.no_jobs"));
                }
                if (species != null && species.liquidOnly()) {
                    // Liquid Ants: how many there are, and the fluid they are full of.
                    lines.add(Component.translatable("gui.antcolonies.card.liquid", number(colony.workers()),
                            liquidName(species)).withStyle(ChatFormatting.AQUA));
                } else if (species != null && species.canHunt()) {
                    lines.add(Component.translatable("gui.antcolonies.card.hunters").withStyle(ChatFormatting.GOLD));
                } else if (species != null && species.canFarm()) {
                    lines.add(Component.translatable("gui.antcolonies.card.farmers").withStyle(ChatFormatting.GREEN));
                }
            }
        }
        return lines;
    }

    private static String bestTraits(Genome genome) {
        List<Trait> traits = new ArrayList<>(List.of(Trait.values()));
        traits.sort((a, b) -> Integer.compare(genome.level(b), genome.level(a)));
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < 2; i++) {
            if (!out.isEmpty()) {
                out.append(", ");
            }
            out.append(Component.translatable(traits.get(i).translationKey() + ".short").getString()).append(' ').append(genome.level(traits.get(i)));
        }
        return out.toString();
    }

    // --- Jobs ---

    private void jobs(GuiGraphicsExtractor graphics, Colony colony) {
        int x = CONTENT_X + 4;
        int y = CONTENT_Y + 5;
        List<Colony.Assignment> list = colony.assignments();
        liquidIcon = colonyDroplet(colony);
        jobScroll = Math.clamp(jobScroll, 0, Math.max(0, list.size() - JOB_ROWS));
        String range = detailed() && list.size() > JOB_ROWS
                ? (jobScroll + 1) + "-" + Math.min(list.size(), jobScroll + JOB_ROWS) + "/" + list.size() : "";
        int rangeW = range.isEmpty() ? 0 : font.width(range) + 4;
        label(graphics, fit(Component.translatable("gui.antcolonies.jobs_header", colony.maintenanceWorkers()).getString(), CONTENT_W - 8 - rangeW),
                x, y, LABEL);
        if (!range.isEmpty()) {
            label(graphics, range, CONTENT_X + CONTENT_W - 4 - font.width(range), y, DIM);
        }
        y += 11;
        rowSites.clear();
        if (list.isEmpty()) {
            gridBar.hide();
            wrapped(graphics, Component.translatable("gui.antcolonies.no_jobs"), x, y, CONTENT_W - 8, 9, DIM);
            return;
        }
        if (!detailed()) {
            siteGrid(graphics, list, x, y);
            return;
        }
        // With more sites than fit, the plates make room for a scroll bar at the page's right edge.
        int bar = list.size() > JOB_ROWS ? ScrollBar.WIDTH + 1 : 0;
        jobBar.draw(graphics, leftPos + CONTENT_X + CONTENT_W - 1 - ScrollBar.WIDTH, topPos + y - 2, JOB_ROWS * JOB_ROW_H - 1, jobScroll,
                Math.max(0, list.size() - JOB_ROWS), JOB_ROWS / (double) Math.max(1, list.size()), -1, -1);
        String[] steps = {"less_10", "less_1", "more_1", "more_10"};
        int[] ids = {StructureMenu.LESS_10, StructureMenu.LESS, StructureMenu.MORE, StructureMenu.MORE_10};
        for (int row = 0; row < JOB_ROWS && jobScroll + row < list.size(); row++) {
            int index = jobScroll + row;
            Colony.Assignment job = list.get(index);
            int rowY = y + row * JOB_ROW_H;
            boolean problem = ColonyStatus.of(job.status()).stream().anyMatch(ColonyStatus::problem);
            // Each site its own plate, with a dark gap to the next. Its state is a stripe down its left edge.
            int plateTop = topPos + rowY - 1;
            int plateBottom = topPos + rowY + JOB_ROW_H - 3;
            graphics.outline(leftPos + x - 3, plateTop - 1, CONTENT_W - 2 - bar, plateBottom - plateTop + 2, 0xFF0B1820);
            graphics.fill(leftPos + x - 2, plateTop, leftPos + x - 2 + CONTENT_W - 4 - bar, plateBottom, row % 2 == 0 ? CARD : 0xFF243F52);
            graphics.fill(leftPos + x - 2, plateTop, leftPos + x, plateBottom, job.enabled() ? (problem ? BAD : GOOD) : FAINT);
            // An icon per kind of site (as items they are all the same glass case).
            siteIconAt(graphics, job, leftPos + x + 1, topPos + rowY + 1);
            int right = CONTENT_X + CONTENT_W - 6 - bar;
            // Line 1: its name, numbered when the colony has more than one of the kind, and its rate.
            String perMinute = rate(job.rate()) + Component.translatable("gui.antcolonies.per_minute").getString();
            int rateX = right - font.width(perMinute) + 1;
            label(graphics, fit(siteName(list, index), rateX - x - 22), x + 19, rowY, job.enabled() ? LABEL : DIM);
            value(graphics, perMinute, rateX, rowY, INFO);
            // Line 2: where it is from the Formicarium, a problem's short name in red after the place, and its ants as numbers.
            String workers = Component.translatable("gui.antcolonies.job_workers", job.assigned(), job.capacity()).getString();
            int workersX = right - font.width(workers) + 1;
            value(graphics, workers, workersX, rowY + 9, problem ? BAD : INFO);
            String note = ColonyStatus.of(job.status()).stream().filter(ColonyStatus::problem).findFirst()
                    .map(s -> " - " + Component.translatable(s.translationKey() + ".short").getString()).orElse("");
            label(graphics, fit(sitePlace(job.pos()) + note, workersX - x - 23), x + 19, rowY + 9, problem ? BAD : DIM);
            // Line 3: how many ants it wants (the step buttons and Auto), and on or off at the right. A click names the site itself.
            rowSites.add(job.pos());
            int base = BUTTON_SITE - row * 20;
            int bx = x;
            int lineY = rowY + 19;
            for (int i = 0; i < steps.length; i++) {
                String text = Component.translatable("gui.antcolonies." + steps[i]).getString();
                int w = buttonWidth(text);
                button(bx, lineY, w, 11, text, base - ids[i], List.of(Component.literal(text)), true);
                bx += w + 1;
            }
            String auto = Component.translatable("gui.antcolonies.auto").getString();
            int autoW = buttonWidth(auto);
            toggle(bx, lineY, autoW, 11, auto, base - StructureMenu.AUTO, List.of(Component.translatable("gui.antcolonies.auto.hint")),
                    job.requested() < 0);
            String onOff = Component.translatable(job.enabled() ? "gui.antcolonies.site.on" : "gui.antcolonies.site.off").getString();
            int onW = buttonWidth(onOff);
            toggle(Math.max(right + 1 - onW, bx + autoW + 2), lineY, onW, 11, onOff, base - StructureMenu.TOGGLE,
                    List.of(Component.translatable("gui.antcolonies.site.toggle.hint")), job.enabled());
            // Line 4: its priority and a Foraging Site's mode, in whole words; a label too long for the room left is cut, whole on hover.
            int settingsY = rowY + 31;
            String prio = Component.translatable("gui.antcolonies.priority." + job.priority()).getString();
            int pw = Math.min(buttonWidth(prio), right + 1 - x);
            button(x, settingsY, pw, 11, prio, base - StructureMenu.CYCLE_PRIORITY, List.of(Component.translatable("gui.antcolonies.priority"),
                    Component.translatable("gui.antcolonies.priority." + job.priority()).withStyle(ChatFormatting.GRAY),
                    Component.translatable("gui.antcolonies.priority.hint").withStyle(ChatFormatting.DARK_GRAY)), true);
            if (job.kind() == StructureKind.FORAGING_SITE) {
                ForagingMode mode = ForagingMode.byId(job.mode());
                String modeText = Component.translatable(mode.translationKey()).getString();
                int mx = x + pw + 2;
                button(mx, settingsY, Math.max(12, Math.min(buttonWidth(modeText), right + 1 - mx)), 11, modeText, base - StructureMenu.CYCLE_MODE,
                        List.of(Component.translatable("gui.antcolonies.mode"), Component.translatable(mode.translationKey()).withStyle(ChatFormatting.AQUA),
                                Component.translatable(mode.translationKey() + ".hint").withStyle(ChatFormatting.GRAY),
                                Component.translatable("gui.antcolonies.mode.click").withStyle(ChatFormatting.DARK_GRAY)), true);
            }
        }
    }

    /** The Working Sites grid's tile size and step, px: eight across, four down, room for a colony's 32 chambers. */
    private static final int TILE = 23;
    private static final int TILE_STEP = 24;
    /** The site each tile shows this frame, by its index in the list (for drawing the tile). */
    private final Map<Integer, Colony.Assignment> tileSites = new HashMap<>();

    private void siteGrid(GuiGraphicsExtractor graphics, List<Colony.Assignment> list, int x, int y) {
        tileSites.clear();
        int columns = Math.max(1, (CONTENT_W - 4) / TILE_STEP);
        int count = list.size();
        // Every site has a tile: the wheel and the bar scroll them a row at a time, and the tiles stand closer for the bar.
        int rows = Math.max(1, (CONTENT_Y + CONTENT_H - y + TILE_STEP - TILE) / TILE_STEP);
        int overflow = Math.max(0, (count + columns - 1) / columns - rows);
        gridScroll = Math.clamp(gridScroll, 0, overflow);
        int step = overflow > 0 ? TILE_STEP - 1 : TILE_STEP;
        gridBar.draw(graphics, leftPos + CONTENT_X + CONTENT_W - 1 - ScrollBar.WIDTH, topPos + y, rows * TILE_STEP - 1, gridScroll, overflow,
                rows / (double) (rows + overflow), -1, -1);
        int first = gridScroll * columns;
        for (int i = first; i < count && i < first + rows * columns; i++) {
            Colony.Assignment job = list.get(i);
            int tx = x - 2 + (i % columns) * step;
            int ty = y + ((i - first) / columns) * TILE_STEP;
            tileSites.put(i, job);
            lazyButton(tx, ty, step - 1, TILE, "", BUTTON_TILE - i, () -> {
                List<Component> tooltip = new ArrayList<>(jobTooltip(job));
                tooltip.add(Component.translatable("gui.antcolonies.site.tile.hint").withStyle(ChatFormatting.DARK_GRAY));
                return tooltip;
            }, true);
        }
    }

    private void drawTile(GuiGraphicsExtractor graphics, Button button, boolean hovered) {
        Colony.Assignment job = tileSites.get(BUTTON_TILE - button.id());
        if (job == null) {
            return;
        }
        int x = button.x();
        int y = button.y();
        graphics.outline(x - 1, y - 1, button.w() + 2, button.h() + 2, 0xFF0B1820);
        graphics.fill(x, y, x + button.w(), y + button.h(), hovered ? CARD_HI : CARD);
        if (hovered) {
            graphics.outline(x, y, button.w(), button.h(), 0xFF9FE3FF);
        }
        siteIconAt(graphics, job, x + 2, y + 2);
        boolean problem = ColonyStatus.of(job.status()).stream().anyMatch(ColonyStatus::problem);
        int light = job.enabled() ? (problem ? BAD : GOOD) : FAINT;
        int lx = x + button.w() - 6;
        int ly = y + button.h() - 6;
        graphics.fill(lx - 1, ly - 1, lx + 6, ly + 6, 0xFF0B1820);
        graphics.fill(lx, ly, lx + 5, ly + 5, light);
        // A mark in the light that reads without its colour: "!" for a problem, a dash for a site turned off.
        if (!job.enabled()) {
            graphics.fill(lx + 1, ly + 2, lx + 4, ly + 3, 0xFF0B1820);
        } else if (problem) {
            graphics.fill(lx + 2, ly + 1, lx + 3, ly + 3, 0xFF0B1820);
            graphics.fill(lx + 2, ly + 4, lx + 3, ly + 5, 0xFF0B1820);
        } else {
            graphics.fill(lx, ly, lx + 2, ly + 2, 0x55FFFFFF);
        }
    }

    /** A site's own icon (the chamber itself, not what it makes): a sprite name for {@link #sprite}. */
    /** Each kind's site icon name, made once. */
    private static final Map<StructureKind, String> SITE_ICONS = new EnumMap<>(StructureKind.class);

    private static String siteIcon(StructureKind kind) {
        return SITE_ICONS.computeIfAbsent(kind, key -> "site_" + key.getSerializedName());
    }

    /** The colony's own droplet while its ants are Liquid Ants (the Liquid Chamber's icon then), else empty. */
    private ItemStack liquidIcon = ItemStack.EMPTY;

    private static ItemStack colonyDroplet(Colony colony) {
        AntSpecies species = ClientSpecies.get(colony.species());
        return species == null ? ItemStack.EMPTY : species.liquid()
                .map(liquid -> BuiltInRegistries.ITEM.getOptional(liquid.droplet()).map(ItemStack::new).orElse(ItemStack.EMPTY))
                .orElse(ItemStack.EMPTY);
    }

    private void siteIconAt(GuiGraphicsExtractor graphics, Colony.Assignment job, int x, int y) {
        boolean item = job.kind() == StructureKind.LIQUID_CHAMBER && !liquidIcon.isEmpty();
        if (item) {
            graphics.item(liquidIcon, x, y);
        } else {
            sprite(graphics, siteIcon(job.kind()), x, y, 16, 16);
        }
    }

    /** "Foraging Site", or "Foraging Site 2" when the colony has more than one: numbered in the list's order. */
    private static String siteName(List<Colony.Assignment> list, int index) {
        StructureKind kind = list.get(index).kind();
        int same = 0;
        int number = 0;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).kind() == kind) {
                same++;
                if (i <= index) {
                    number = same;
                }
            }
        }
        String name = Component.translatable(kind.translationKey()).getString();
        return same > 1 ? name + " " + number : name;
    }

    /** Where a site is from the Formicarium, by the compass: "2 W, 1 N", "1 up". */
    private String sitePlace(BlockPos pos) {
        BlockPos home = menu.terrarium().getBlockPos();
        int dx = pos.getX() - home.getX();
        int dy = pos.getY() - home.getY();
        int dz = pos.getZ() - home.getZ();
        List<String> parts = new ArrayList<>();
        if (dx != 0) {
            parts.add(Component.translatable(dx > 0 ? "gui.antcolonies.site.east" : "gui.antcolonies.site.west", Math.abs(dx)).getString());
        }
        if (dz != 0) {
            parts.add(Component.translatable(dz > 0 ? "gui.antcolonies.site.south" : "gui.antcolonies.site.north", Math.abs(dz)).getString());
        }
        if (dy != 0) {
            parts.add(Component.translatable(dy > 0 ? "gui.antcolonies.site.up" : "gui.antcolonies.site.down", Math.abs(dy)).getString());
        }
        return String.join(", ", parts);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (jobBar.dragging()) {
            jobScroll = jobBar.offsetAt(event.y());
            return true;
        }
        if (gridBar.dragging()) {
            gridScroll = gridBar.offsetAt(event.y());
            return true;
        }
        if (geneticsBar.dragging()) {
            geneticsScroll = geneticsBar.offsetAt(event.y());
            return true;
        }
        if (productionBar.dragging()) {
            productionScroll = productionBar.offsetAt(event.y());
            return true;
        }
        if (networkBar.dragging()) {
            networkScroll = networkBar.offsetAt(event.y());
            return true;
        }
        if (netDragging) {
            // Never so far that the picture is lost: its middle stays within reach of the panel.
            netPanX = Math.clamp(netPanX + dx, -CONTENT_W * 2.0, CONTENT_W * 2.0);
            netPanY = Math.clamp(netPanY + dy, -CONTENT_H * 3.0, CONTENT_H * 3.0);
            return true;
        }
        return page == 7 && info.drag(event.y()) || page == 0 && overviewList.drag(event.y()) || super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        info.release();
        overviewList.release();
        jobBar.release();
        gridBar.release();
        geneticsBar.release();
        productionBar.release();
        networkBar.release();
        netDragging = false;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        // A page keeps its offset within its list when it is drawn; the wheel itself never takes it above the top.
        if (page == 2 && over(x, y, CONTENT_X, CONTENT_Y, CONTENT_W, CONTENT_H)) {
            if (detailed()) {
                jobScroll = Math.max(0, jobScroll - (int) Math.signum(scrollY));
            } else {
                gridScroll = Math.max(0, gridScroll - (int) Math.signum(scrollY));
            }
            return true;
        }
        if (page == 0 && detailed() && over(x, y, CONTENT_X, LIST_TOP, CONTENT_W, CONTENT_Y + CONTENT_H - LIST_TOP)) {
            overviewList.scroll(scrollY);
            return true;
        }
        if (page == 3 && over(x, y, CONTENT_X, CONTENT_Y, CONTENT_W, CONTENT_H)) {
            productionScroll = Math.max(0, productionScroll - (int) Math.signum(scrollY));
            return true;
        }
        if (page == 4 && over(x, y, CONTENT_X, CONTENT_Y, CONTENT_W, CONTENT_H)) {
            geneticsScroll = Math.max(0, geneticsScroll - (int) Math.signum(scrollY) * GENETICS_STEP);
            return true;
        }
        if (page == 7 && over(x, y, CONTENT_X, CONTENT_Y, CONTENT_W, CONTENT_H)) {
            info.scroll(scrollY);
            return true;
        }
        if (page == 5 && over(x, y, CONTENT_X, CONTENT_Y, CONTENT_W, CONTENT_H)) {
            if (detailed()) {
                networkScroll = Math.max(0, networkScroll - (int) Math.signum(scrollY));
            } else {
                // The picture zooms round the mouse: the spot under it stays under it.
                double next = Math.clamp(scrollY > 0 ? netZoom * NET_ZOOM_STEP : netZoom / NET_ZOOM_STEP, NET_MIN_ZOOM, NET_MAX_ZOOM);
                double mx = x - (leftPos + CONTENT_X + CONTENT_W / 2.0);
                double my = y - (topPos + CONTENT_Y + CONTENT_H / 2.0 - 2);
                netPanX = mx - (mx - netPanX) * next / netZoom;
                netPanY = my - (my - netPanY) * next / netZoom;
                netZoom = next;
            }
            return true;
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    // --- Production ---

    private record Find(ItemStack item, double perMinute, long stored) {}

    /** The minutes the Production page's rates are averaged over, or 0 while the colony has brought nothing in yet (it shows estimates). */
    private double productionWindow(Colony colony) {
        if (minecraft.level == null) {
            return 0;
        }
        long now = minecraft.level.getGameTime();
        return colony.production().isEmpty(now) ? 0 : colony.production().minutes(now);
    }

    /** The window as the page names it: whole minutes, and 30 once the log is full (it then covers 29 to 30 minutes). */
    private static long shownMinutes(double window) {
        return window >= ProductionLog.MINUTES - 1 ? ProductionLog.MINUTES
                : Math.round(window);
    }

    /** The note on what the rates are, right-aligned to {@code right}; returns where it starts. */
    private int productionWindowNote(GuiGraphicsExtractor graphics, Colony colony, int right, int y) {
        double window = productionWindow(colony);
        String note = window > 0 ? Component.translatable("gui.antcolonies.production.window", shownMinutes(window)).getString()
                : Component.translatable("gui.antcolonies.production.estimate").getString();
        int w = font.width(note);
        label(graphics, note, right - w, y, FAINT);
        hoverText(right - w, y - 1, w, 10, window > 0
                ? Component.translatable("gui.antcolonies.production.window.hint", shownMinutes(window)).getString()
                : Component.translatable("gui.antcolonies.production.estimate.hint").getString());
        return right - w;
    }

    private void production(GuiGraphicsExtractor graphics, Colony colony) {
        int x = CONTENT_X + 4;
        int y = CONTENT_Y + 5;
        List<Find> finds = finds(colony);
        String perMinute = Component.translatable("gui.antcolonies.per_minute").getString();
        // Storage use and the food balance, on top.
        if (colony.storageSlots() > 0) {
            Component storage = Component.translatable("gui.antcolonies.production.storage");
            label(graphics, storage, x, y, LABEL);
            // Right to left: the note at the edge, the slots used before it ("5/18 slots"), and the bar in the room left.
            int barX = x + font.width(storage) + 4;
            int noteX = productionWindowNote(graphics, colony, x + 190, y);
            String count = fit(Component.translatable("gui.antcolonies.storage.slots", colony.storageUsed() + "/" + colony.storageSlots()).getString(),
                    noteX - 6 - (barX + 12));
            int countX = noteX - 6 - font.width(count);
            label(graphics, count, countX, y, DIM);
            drawBar(graphics, leftPos + barX, topPos + y + 1, Math.max(8, countX - 4 - barX), 6,
                    colony.storageUsed() / (double) colony.storageSlots(), colony.storageUsed() >= colony.storageSlots() ? BAD : INFO);
        } else {
            label(graphics, fit(Component.translatable("gui.antcolonies.production.no_storage").getString(), CONTENT_W - 8), x, y, WARN);
        }
        y += 10;
        // Averages of the last minute, as on the Overview (one step's figure jumps).
        double foodIn = rates.average(MinuteRates.FOOD_IN);
        double foodOut = rates.average(MinuteRates.FOOD_OUT);
        label(graphics, fit(Component.translatable("gui.antcolonies.food_balance", rate(foodIn) + perMinute, rate(foodOut) + perMinute)
                .getString(), CONTENT_W - 8), x, y, foodOut > foodIn ? WARN : GOOD);
        y += 11;
        AntSpecies liquidSpecies = ClientSpecies.get(colony.species());
        if (liquidSpecies != null && liquidSpecies.makesLiquid()) {
            y = liquidLine(graphics, colony, liquidSpecies, x, y);
        }
        productionBar.hide();
        if (finds.isEmpty()) {
            productionScroll = 0;
            wrapped(graphics, Component.translatable("gui.antcolonies.production.none"), x, y, CONTENT_W - 8, 9, DIM);
            return;
        }
        int barX = leftPos + CONTENT_X + CONTENT_W - 1 - ScrollBar.WIDTH;
        if (detailed()) {
            // A table: item, stored, finds per minute, share. A name too long for its column is cut, whole on hover.
            double total = finds.stream().mapToDouble(Find::perMinute).sum();
            // Every item has a row: the wheel and the bar scroll them, and the share column makes room for the bar.
            int rows = (CONTENT_Y + CONTENT_H - 12 - (y + 9)) / 9 + 1;
            int overflow = Math.max(0, finds.size() - rows);
            productionScroll = Math.clamp(productionScroll, 0, overflow);
            int right = x + 190 - (overflow > 0 ? ScrollBar.WIDTH + 1 : 0);
            // The rates stand right-aligned to their own edge, so their header keeps a gap from "Stored".
            int rateRight = x + 164;
            String perMinuteHeader = Component.translatable("gui.antcolonies.per_minute").getString();
            label(graphics, Component.translatable("gui.antcolonies.production.col.item"), x + 10, y, FAINT);
            label(graphics, Component.translatable("gui.antcolonies.production.col.stored"), x + 104, y, FAINT);
            label(graphics, perMinuteHeader, rateRight - font.width(perMinuteHeader), y, FAINT);
            label(graphics, "%", right - font.width("%"), y, FAINT);
            y += 9;
            productionBar.draw(graphics, barX, topPos + y - 1, rows * 9, productionScroll, overflow, rows / (double) finds.size(), -1, -1);
            for (int row = 0; row < rows && productionScroll + row < finds.size(); row++) {
                Find find = finds.get(productionScroll + row);
                graphics.pose().pushMatrix();
                graphics.pose().translate(leftPos + x, topPos + y);
                graphics.pose().scale(0.5F, 0.5F);
                graphics.item(find.item(), 0, 0);
                graphics.pose().popMatrix();
                label(graphics, fit(find.item().getHoverName().getString(), 90), x + 10, y, LABEL); // a cut name shows whole on hover
                label(graphics, number(find.stored()), x + 104, y, INFO);
                String findRate = rate(find.perMinute());
                label(graphics, findRate, rateRight - font.width(findRate), y, GOOD);
                String share = percent(total <= 0 ? 0 : find.perMinute() / total);
                label(graphics, share, right - font.width(share), y, DIM); // right-aligned: clear of the rate
                y += 9;
            }
        } else {
            // Icons: the item, how many are stored, a green bar for how fast it comes in.
            double most = finds.stream().mapToDouble(Find::perMinute).max().orElse(1);
            productionCardsY = y; // the hover looks here too (a Liquid Ant colony's liquid line pushes the cards down)
            // Every item has a card: the wheel and the bar scroll them a row at a time, and the cards stand closer for the bar.
            productionRows = Math.max(1, (CONTENT_Y + CONTENT_H - y) / CARD_ROW_H);
            int overflow = Math.max(0, (finds.size() + CARDS_PER_ROW - 1) / CARDS_PER_ROW - productionRows);
            productionScroll = Math.clamp(productionScroll, 0, overflow);
            productionPitch = overflow > 0 ? 26 : 27;
            productionBar.draw(graphics, barX, topPos + y, productionRows * CARD_ROW_H - 2, productionScroll, overflow,
                    productionRows / (double) (productionRows + overflow), -1, -1);
            int first = productionScroll * CARDS_PER_ROW;
            for (int i = first; i < finds.size() && i < first + productionRows * CARDS_PER_ROW; i++) {
                Find find = finds.get(i);
                int cx = x + (i % CARDS_PER_ROW) * productionPitch;
                int cy = y + ((i - first) / CARDS_PER_ROW) * CARD_ROW_H;
                card(graphics, cx, cy, 25, 31, ACCENTS[3], false);
                graphics.item(find.item(), leftPos + cx + 4, topPos + cy + 2);
                // How many are stored, under the icon; a green bar for how fast it comes in.
                String stored = fit(number(find.stored()), 25);
                value(graphics, stored, cx + (26 - font.width(stored)) / 2, cy + 19, find.stored() > 0 ? LABEL : FAINT);
                // How fast it comes in: a bar of its own under the number, never behind it.
                drawBar(graphics, leftPos + cx + 3, topPos + cy + 28, 19, 2, find.perMinute() / Math.max(0.0001, most), GOOD);
            }
        }
    }

    private List<Find> finds(Colony colony) {
        List<Find> finds = new ArrayList<>();
        // What the ants really brought in over the last half hour, once there is any: it stays when the Storage is emptied.
        double window = productionWindow(colony);
        if (window > 0) {
            long now = minecraft.level.getGameTime();
            for (ProductionLog.Total total : colony.production().totals(now)) {
                add(finds, new ItemStack(total.item()), total.count() / window, 0);
            }
            for (Colony.StoredItem stored : colony.stored()) {
                add(finds, stored.item(), 0, stored.count());
            }
            finds.sort((a, b) -> a.perMinute() != b.perMinute() ? Double.compare(b.perMinute(), a.perMinute())
                    : Long.compare(b.stored(), a.stored()));
            return finds;
        }
        // Nothing brought in yet (a new colony, or one from before this was kept): an estimate from the sites' rates.
        AntSpecies species = ClientSpecies.get(colony.species());
        int stage = colony.stage();
        double gathering = 1;
        if (colony.queen() != null && ClientSpecies.registries() != null) {
            Genome genome = colony.queen().genome();
            gathering = ProductionMath.bonus(genome.multiplier(Trait.GATHERING_EFFICIENCY)
                    * Genetics.effects(genome, ClientSpecies.registries()).gathering());
        }
        double specialWeight = 1;
        for (Colony.Assignment job : colony.assignments()) {
            if (job.kind() == StructureKind.LIQUID_CHAMBER && job.rate() > 0 && species != null && species.liquid().isPresent()
                    && species.liquid().get().available()) {
                // Liquid Ants: droplets of their one fluid.
                add(finds, new ItemStack(species.liquid().get().dropletItem().get()), job.rate() * gathering, 0);
                continue;
            }
            if (!job.kind().foraging() || job.rate() <= 0) {
                continue;
            }
            List<SpeciesOutput> outputs;
            ForagingMode mode = ForagingMode.byId(job.mode());
            if (job.kind().expedition()) {
                Expedition expedition = Expedition.forSite(ClientSpecies.registries(), job.kind());
                outputs = expedition == null ? List.of() : expedition.outputsFor(colony.species());
                mode = ForagingMode.BALANCED;
            } else {
                outputs = species == null ? List.of() : species.production().outputs();
            }
            double total = 0;
            for (SpeciesOutput output : outputs) {
                if (output.minStage() <= stage && output.available()) {
                    total += ColonySimulator.pickWeight(output, specialWeight, mode);
                }
            }
            if (total <= 0) {
                continue;
            }
            for (SpeciesOutput output : outputs) {
                if (output.minStage() > stage || !output.available()) {
                    continue;
                }
                double share = ColonySimulator.pickWeight(output, specialWeight, mode) / total;
                double count = output.special() ? output.count() : output.count() * gathering;
                add(finds, output.create(1), job.rate() * share * count, 0);
            }
        }
        for (Colony.StoredItem stored : colony.stored()) {
            add(finds, stored.item(), 0, stored.count());
        }
        finds.sort((a, b) -> a.perMinute() != b.perMinute() ? Double.compare(b.perMinute(), a.perMinute()) : Long.compare(b.stored(), a.stored()));
        return finds;
    }

    private static String liquidName(AntSpecies species) {
        return species.liquid().flatMap(AntSpecies.Liquid::fluidValue).map(fluid -> fluid.getFluidType().getDescription().getString()).orElse("-");
    }

    private int liquidLine(GuiGraphicsExtractor graphics, Colony colony, AntSpecies species, int x, int y) {
        AntSpecies.Liquid liquid = species.liquid().orElse(null);
        long ants = 0;
        double droplets = 0;
        for (Colony.Assignment job : colony.assignments()) {
            if (job.kind() == StructureKind.LIQUID_CHAMBER) {
                ants += job.assigned();
                droplets += job.rate();
            }
        }
        if (liquid == null || !liquid.available()) {
            label(graphics, fit(Component.translatable("status.antcolonies.no_droplet").getString(), CONTENT_W - 8), x, y, BAD);
            return y + 11;
        }
        ItemStack droplet = new ItemStack(liquid.dropletItem().get());
        graphics.pose().pushMatrix();
        graphics.pose().translate(leftPos + x, topPos + y);
        graphics.pose().scale(0.5F, 0.5F);
        graphics.item(droplet, 0, 0);
        graphics.pose().popMatrix();
        double efficiency = ProductionMath.healthFactor(colony.health()) * colony.foodFactor();
        String text = Component.translatable("gui.antcolonies.liquid.line", number(ants), liquidName(species), rate(droplets),
                percent(efficiency)).getString();
        label(graphics, fit(text, CONTENT_W - 20), x + 10, y, ants > 0 ? (efficiency < 0.999 ? WARN : GOOD) : DIM);
        return y + 11;
    }

    private static void add(List<Find> finds, ItemStack item, double perMinute, long stored) {
        for (int i = 0; i < finds.size(); i++) {
            Find find = finds.get(i);
            if (ItemStack.isSameItemSameComponents(find.item(), item)) {
                finds.set(i, new Find(find.item(), find.perMinute() + perMinute, find.stored() + stored));
                return;
            }
        }
        finds.add(new Find(item.copyWithCount(1), perMinute, stored));
    }

    // --- Genetics ---

    private void genetics(GuiGraphicsExtractor graphics, Colony colony) {
        int x = CONTENT_X + 4;
        int top = CONTENT_Y + 5;
        QueenData queen = colony.queen();
        if (queen == null) {
            geneticsBar.hide();
            geneticsScroll = 0;
            label(graphics, Component.translatable("status.antcolonies.no_queen"), x, top, BAD);
            return;
        }
        // The whole page scrolls when her mutations don't fit under her traits.
        int y = top - geneticsScroll;
        Genome genome = queen.genome();
        if (y > CONTENT_Y - 10) {
            sideAnt(graphics, Caste.QUEEN, ClientSpecies.look(colony.species()), CONTENT_X + CONTENT_W - 30, y - 2, 1);
            label(graphics, fit(Component.translatable("gui.antcolonies.genetics_of", genome.lineage().name(),
                    genome.lineage().generation()).getString(), 150), x, y, LABEL);
        }
        y += 11;
        int max = Trait.maxLevel();
        for (Trait trait : Trait.values()) {
            if (y <= CONTENT_Y - 8) {
                y += 8;
                continue;
            }
            int level = genome.level(trait);
            double multiplier = Trait.multiplier(level);
            if (trait.ordinal() % 2 == 0) {
                graphics.fill(leftPos + CONTENT_X + 2, topPos + y - 1, leftPos + CONTENT_X + CONTENT_W - 2, topPos + y + 7, 0x30000000);
            }
            label(graphics, fit(Component.translatable(trait.translationKey() + ".short").getString(), 68), x, y, LABEL);
            for (int i = 0; i < max; i++) {
                int sx = leftPos + x + 72 + i * 6;
                graphics.fill(sx, topPos + y + 1, sx + 5, topPos + y + 7, i < level ? 0xFF000000 | Tooltips.levelRgb(level) : 0xFF1E2E3A);
            }
            // Above 1x helps the colony, below 1x hurts it: green or red.
            String text = detailed() ? String.format(Locale.ROOT, "x%.2f", multiplier) : multiplier >= 1.0 ? "+" : "-";
            label(graphics, text, x + 76 + max * 6, y, multiplier > 1.001 ? GOOD : multiplier < 0.999 ? BAD : DIM);
            y += 8;
        }
        y += 1;
        if (genome.mutations().isEmpty()) {
            label(graphics, Component.translatable("gui.antcolonies.no_mutations"), x, y, DIM);
            y += 10;
        }
        // The text keeps clear of the scroll bar at the page's right edge.
        int right = CONTENT_X + CONTENT_W - 4 - ScrollBar.WIDTH - 1;
        for (Identifier id : genome.mutations()) {
            Mutation mutation = ModRegistries.lookup(ClientSpecies.registries(), ModRegistries.MUTATION)
                    .flatMap(lookup -> lookup.get(ResourceKey.create(ModRegistries.MUTATION, id)))
                    .map(Holder::value).orElse(null);
            boolean bad = mutation != null && mutation.negative();
            int w = chip(graphics, Component.translatable(Mutation.translationKey(id)).getString(), x, y, bad ? BAD : GOOD);
            // What it does: beside its name when it fits there, under it when not.
            String effects = Tooltips.mutationEffectLine(ClientSpecies.registries(), id);
            if (font.width(effects) <= right - (x + w + 4)) {
                label(graphics, effects, x + w + 4, y + 1, LABEL);
                y += 11;
            } else {
                y = wrapped(graphics, Component.literal(effects), x + 5, y + 10, right - x - 5, 9, LABEL) + 1;
            }
        }
        // Each row ends in a pixel of spacing, which may fall outside the page.
        int bottom = y - 1 + geneticsScroll;
        int overflow = Math.max(0, bottom - (CONTENT_Y + CONTENT_H - 1));
        geneticsScroll = Math.clamp(geneticsScroll, 0, overflow);
        geneticsBar.draw(graphics, leftPos + CONTENT_X + CONTENT_W - 1 - ScrollBar.WIDTH, topPos + CONTENT_Y + 2, CONTENT_H - 4, geneticsScroll, overflow,
                (CONTENT_H - 6) / (double) Math.max(1, bottom - top), -1, -1);
    }

    // --- Network ---

    private void network(GuiGraphicsExtractor graphics, Colony colony) {
        int x = CONTENT_X + 4;
        int y = CONTENT_Y + 5;
        List<Colony.NetworkLink> links = colony.network();
        networkBar.hide();
        if (links.isEmpty()) {
            y = wrapped(graphics, Component.translatable("gui.antcolonies.network.none"), x, y,
                    CONTENT_W - 8, 9, DIM);
            graphics.item(new ItemStack(ModBlocks.STRUCTURES.get(StructureKind.COLONY_CONNECTOR).get()),
                    leftPos + CONTENT_X + CONTENT_W / 2 - 8, topPos + y + 8);
            return;
        }
        if (detailed()) {
            // A list, two lines a colony: its name with the food flow a minute, then its fill, food and items. The name has
            // the row's width; the wheel and the bar scroll the list, and the rows make room for the bar.
            int rows = Math.max(1, (CONTENT_Y + CONTENT_H - 1 - y) / NET_ROW_H);
            int overflow = Math.max(0, links.size() - rows);
            networkScroll = Math.clamp(networkScroll, 0, overflow);
            int end = CONTENT_X + CONTENT_W - 4 - (overflow > 0 ? ScrollBar.WIDTH + 1 : 0);
            networkBar.draw(graphics, leftPos + CONTENT_X + CONTENT_W - 1 - ScrollBar.WIDTH, topPos + y - 1, rows * NET_ROW_H - 1, networkScroll,
                    overflow, rows / (double) Math.max(1, links.size()), -1, -1);
            String perMinute = Component.translatable("gui.antcolonies.per_minute").getString();
            for (int row = 0; row < rows && networkScroll + row < links.size(); row++) {
                int i = networkScroll + row;
                Colony.NetworkLink link = links.get(i);
                graphics.fill(leftPos + x, topPos + y, leftPos + x + 6, topPos + y + 7,
                        0xFF000000 | DyeColor.byId(link.channel()).getTextureDiffuseColor());
                int nameEnd = end;
                if (link.online()) {
                    // Food in less food out, a minute, at the right of the name line; both numbers are on hover.
                    double net = link.inPerMinute() - link.outPerMinute();
                    String flow = (net > 0 ? "+" : net < 0 ? "-" : "") + rate(Math.abs(net)) + perMinute;
                    int flowX = end - font.width(flow);
                    label(graphics, flow, flowX, y, net > 0.01 ? GOOD : net < -0.01 ? WARN : DIM);
                    String flowHeader = Component.translatable("gui.antcolonies.network.col.flow").getString();
                    nameEnd = flowX - 4 - font.width(flowHeader);
                    label(graphics, flowHeader, nameEnd, y, FAINT);
                    nameEnd -= 6;
                    int lx = x + 10;
                    lx = netValue(graphics, "level", percent(link.food() / Math.max(1, link.capacity())), lx, y + 9, INFO);
                    lx = netValue(graphics, "food", direction(link.mode()), lx, y + 9, link.mode() == 0 ? FAINT : 0xFFE0B040);
                    netValue(graphics, "items", direction(link.itemMode()), lx, y + 9, link.itemMode() == 0 ? FAINT : INFO);
                } else {
                    label(graphics, fit(Component.translatable("gui.antcolonies.network.offline").getString(), end - x - 10), x + 10, y + 9, FAINT);
                }
                label(graphics, fit(linkName(link), nameEnd - (x + 10)), x + 10, y, link.online() ? LABEL : FAINT);
                nodes.add(new int[] {x, y, end - x, NET_ROW_H - 1, i});
                y += NET_ROW_H;
            }
            return;
        }
        // A picture: this colony in the middle, the others on rings round it, each joined by a line in its channel's colour
        // with an arrowhead at whoever receives. One piece: the mouse wheel zooms it, dragging moves it, Fit shows it whole.
        int cx = CONTENT_X + CONTENT_W / 2;
        int cy = CONTENT_Y + CONTENT_H / 2 - 2;
        List<Colony.NetworkLink> others = links.stream().filter(link -> !link.self()).toList();
        Colony.NetworkLink self = links.stream().filter(Colony.NetworkLink::self).findFirst().orElse(null);
        int[][] spots = netSpots(others.size());
        if (netFitFor != others.size()) {
            netFitFor = others.size();
            netFit(spots);
        }
        String[] legend = {Component.translatable("gui.antcolonies.connector.food").getString(),
                Component.translatable("gui.antcolonies.connector.items").getString()};
        long time = System.currentTimeMillis();
        var pose = graphics.pose();
        pose.pushMatrix();
        // Picture coordinates (this colony at 0, 0) to the screen: drawn as if at the panel's corner, then zoomed and moved.
        pose.translate(leftPos + cx + (float) netPanX, topPos + cy + (float) netPanY);
        pose.scale((float) netZoom, (float) netZoom);
        pose.translate(-leftPos, -topPos);
        for (int i = 0; i < others.size(); i++) {
            Colony.NetworkLink link = others.get(i);
            int nx = spots[i][0];
            int ny = spots[i][1];
            int color = link.online() ? 0xFF000000 | DyeColor.byId(link.channel()).getTextureDiffuseColor() : 0xFF3A4A55;
            dottedLine(graphics, 0, 0, nx, ny, color);
            Colony.NetworkLink own = own(links, link);
            if (link.online() && own != null) {
                boolean foodOut = sends(own.mode(), link.mode());
                boolean foodIn = sends(link.mode(), own.mode());
                boolean itemsOut = own.itemMode() == 1 && (link.itemMode() == 2 || link.mode() == 2);
                boolean itemsIn = link.itemMode() == 1 && (own.itemMode() == 2 || own.mode() == 2);
                if (foodOut || itemsOut) {
                    arrowHead(graphics, 0, 0, nx, ny, 16, color);
                }
                if (foodIn || itemsIn) {
                    arrowHead(graphics, nx, ny, 0, 0, 18, color);
                }
                // What is moving now: gold dots for food, blue for items, running towards the colony that gets them.
                flowDots(graphics, 0, 0, nx, ny, time, 0, foodOut && link.flow().foodIn() > 0.01, foodIn && link.flow().foodOut() > 0.01, 0xFFE0B040);
                flowDots(graphics, 0, 0, nx, ny, time, 17, itemsOut && link.flow().itemsIn() > 0.01, itemsIn && link.flow().itemsOut() > 0.01, INFO);
            }
            node(graphics, link, nx, ny, 13);
            // Its name: over a node in the upper half, under one in the lower, beside one level with the middle (where
            // the nodes over and under it stand), so it never lies on another node.
            boolean beside = Math.abs(ny) < NET_LEVEL;
            int nameY = beside ? ny - 4 : ny < 0 ? ny - 22 : ny + 19;
            String full = linkName(link);
            String name = cut(font, full, NET_NAME);
            int nameX = !beside ? nx - font.width(name) / 2 : nx > 0 ? nx + 16 : nx - 16 - font.width(name);
            graphics.text(font, name, leftPos + nameX, topPos + nameY, link.online() ? DIM : FAINT, false);
            if (!name.equals(full)) {
                netHover(nameX, nameY, font.width(name), 9, full);
            }
            netNode(nx, ny, 13, links.indexOf(link));
        }
        if (self != null) {
            node(graphics, self, 0, 0, 15);
            netNode(0, 0, 15, links.indexOf(self));
        }
        pose.popMatrix();
        String fitText = Component.translatable("gui.antcolonies.network.fit").getString();
        button(CONTENT_X + 3, CONTENT_Y + CONTENT_H - 15, font.width(fitText) + 6, 12, fitText, BUTTON_NET_FIT,
                List.of(Component.translatable("gui.antcolonies.network.fit.hint")), true);
        int lx = CONTENT_X + CONTENT_W - 4 - Math.max(font.width(legend[0]), font.width(legend[1]));
        // What the dots mean, in the bottom right corner, on a plate: the picture may be moved under it.
        graphics.fill(leftPos + lx - 7, topPos + CONTENT_Y + CONTENT_H - 22, leftPos + CONTENT_X + CONTENT_W - 2,
                topPos + CONTENT_Y + CONTENT_H - 2, CARD);
        for (int row = 0; row < 2; row++) {
            int ly = CONTENT_Y + CONTENT_H - 20 + row * 9;
            label(graphics, legend[row], lx, ly, DIM);
            graphics.fill(leftPos + lx - 5, topPos + ly + 2, leftPos + lx - 2, topPos + ly + 5, row == 0 ? 0xFFE0B040 : INFO);
        }
    }

    /**
     * Where the other colonies stand in the Network picture, as x and y: eight on the first ring (as the picture always had),
     * then wider rings with a few more each; a ring not full is spread all round.
     */
    private static int[][] netSpots(int count) {
        int[][] spots = new int[count][];
        int placed = 0;
        for (int ring = 1; placed < count; ring++) {
            int here = Math.min(8 + 4 * (ring - 1), count - placed);
            double rx = 66 + 70 * (ring - 1);
            double ry = 32 + 46 * (ring - 1);
            for (int i = 0; i < here; i++) {
                // Outer rings never put a colony level with the middle, where the first ring's side names are.
                double turn = ring == 1 ? 0 : here % 2 == 0 ? 0.5 : 0.25;
                double angle = (i + turn) * Math.PI * 2 / here;
                spots[placed++] = new int[] {(int) Math.round(Math.cos(angle) * rx), (int) Math.round(Math.sin(angle) * ry)};
            }
        }
        return spots;
    }

    /** Zooms and moves the picture so all of it shows, names too, at most at full size. */
    private void netFit(int[][] spots) {
        int left = -30;
        int right = 30;
        int top = -30;
        int bottom = 30;
        for (int[] spot : spots) {
            boolean beside = Math.abs(spot[1]) < NET_LEVEL;
            int halfW = beside ? 16 + NET_NAME : NET_NAME / 2 + 4;
            int halfH = beside ? 14 : 32;
            left = Math.min(left, spot[0] - halfW);
            right = Math.max(right, spot[0] + halfW);
            top = Math.min(top, spot[1] - halfH);
            bottom = Math.max(bottom, spot[1] + halfH);
        }
        // Above the bottom strip, where the Fit button and the legend are.
        netZoom = Math.clamp(Math.min((CONTENT_W - 8.0) / (right - left), (CONTENT_H - 30.0) / (bottom - top)), NET_MIN_ZOOM, 1.0);
        netPanX = -(left + right) / 2.0 * netZoom;
        netPanY = -(top + bottom) / 2.0 * netZoom - 9;
    }

    /** Where a spot of the picture is on the screen, relative to the panel's corner. */
    private double netScreenX(double x) {
        return CONTENT_X + CONTENT_W / 2.0 + netPanX + x * netZoom;
    }

    private double netScreenY(double y) {
        return CONTENT_Y + CONTENT_H / 2.0 - 2 + netPanY + y * netZoom;
    }

    /** A node of the picture, for its tooltip: the part of it the panel shows. */
    private void netNode(int x, int y, int r, int index) {
        int[] shown = netClip(x - r, y - r, 2 * r, 2 * r);
        if (shown != null) {
            nodes.add(new int[] {shown[0], shown[1], shown[2], shown[3], index});
        }
    }

    /** A name cut short in the picture: whole on hover, over the part of it the panel shows. */
    private void netHover(int x, int y, int w, int h, String full) {
        int[] shown = netClip(x, y, w, h);
        if (shown != null) {
            hoverText(shown[0], shown[1], shown[2], shown[3], full);
        }
    }

    /** Where a box of the picture is in the panel (x, y, width, height, panel coordinates), cut to the panel; null when outside. */
    private int @Nullable [] netClip(int x, int y, int w, int h) {
        int left = Math.max(CONTENT_X + 1, (int) Math.round(netScreenX(x)));
        int top = Math.max(CONTENT_Y + 1, (int) Math.round(netScreenY(y)));
        int right = Math.min(CONTENT_X + CONTENT_W - 1, (int) Math.round(netScreenX(x + w)));
        int bottom = Math.min(CONTENT_Y + CONTENT_H - 1, (int) Math.round(netScreenY(y + h)));
        return right > left && bottom > top ? new int[] {left, top, right - left, bottom - top} : null;
    }

    /** A value of the Detailed network list's second line after its column's name; returns where the next one starts. */
    private int netValue(GuiGraphicsExtractor graphics, String column, String value, int x, int y, int color) {
        String name = Component.translatable("gui.antcolonies.network.col." + column).getString();
        label(graphics, name, x, y, FAINT);
        label(graphics, value, x + font.width(name) + 4, y, color);
        return x + font.width(name) + 4 + font.width(value) + 10;
    }

    /**
     * A colony's name on the network: the one typed in its connector, else its Formicarium's anvil name (when the client has
     * that Formicarium loaded), else its species (this colony: "Here").
     */
    private String linkName(Colony.NetworkLink link) {
        if (!link.name().isEmpty()) {
            return link.name();
        }
        Component named = formicariumName(link);
        if (named != null) {
            return named.getString();
        }
        if (link.self()) {
            return Component.translatable("gui.antcolonies.network.self.short").getString();
        }
        return link.online() ? Tooltips.species(link.species()).getString() : link.terrarium().getX() + "," + link.terrarium().getZ();
    }

    /** The anvil name of a network colony's Formicarium, when it has one and the client has it loaded. */
    private @Nullable Component formicariumName(Colony.NetworkLink link) {
        if (link.self()) {
            return menu.terrarium().getCustomName();
        }
        return minecraft.level != null && minecraft.level.isLoaded(link.terrarium())
                && minecraft.level.getBlockEntity(link.terrarium()) instanceof TerrariumBlockEntity other ? other.getCustomName() : null;
    }

    /** This colony's own entry on the channel of another colony's entry. */
    private static Colony.@Nullable NetworkLink own(List<Colony.NetworkLink> links, Colony.NetworkLink other) {
        return links.stream().filter(link -> link.self() && link.channel() == other.channel()).findFirst().orElse(null);
    }

    /** Whether a connector in the first food mode sends food to one in the second. */
    private static boolean sends(int from, int to) {
        return from == 1 && to == 2;
    }

    private String direction(int mode) {
        return mode == 0 ? "-" : Component.translatable(mode == 1 ? "gui.antcolonies.network.out" : "gui.antcolonies.network.in").getString();
    }

    /** An arrowhead on the line from one node to another, {@code gap} pixels short of the second's middle. */
    private void arrowHead(GuiGraphicsExtractor graphics, int x0, int y0, int x1, int y1, int gap, int color) {
        double length = Math.max(1, Math.hypot(x1 - x0, y1 - y0));
        double ux = (x1 - x0) / length;
        double uy = (y1 - y0) / length;
        double tipX = x1 - ux * gap;
        double tipY = y1 - uy * gap;
        for (int back = 0; back < 5; back++) {
            for (int side = -back; side <= back; side++) {
                int px = (int) Math.round(tipX - ux * back - uy * side * 0.7);
                int py = (int) Math.round(tipY - uy * back + ux * side * 0.7);
                graphics.fill(leftPos + px, topPos + py, leftPos + px + 1, topPos + py + 1, color);
            }
        }
    }

    /** Dots running along a link: away from this colony, towards it, or both. */
    private void flowDots(GuiGraphicsExtractor graphics, int cx, int cy, int nx, int ny, long time, int shift, boolean out, boolean in, int color) {
        for (int d = 0; d < 3 && (out || in); d++) {
            double t = ((time / 30.0 + d * 33 + shift) % 100) / 100.0;
            for (boolean outward : new boolean[] {true, false}) {
                if (outward ? !out : !in) {
                    continue;
                }
                double f = outward ? t : 1 - t;
                int px = (int) Math.round(cx + (nx - cx) * f);
                int py = (int) Math.round(cy + (ny - cy) * f);
                graphics.fill(leftPos + px - 1, topPos + py - 1, leftPos + px + 1, topPos + py + 1, color);
            }
        }
    }

    private String modeName(int mode) {
        return Component.translatable("gui.antcolonies.connector.food." + (mode == 1 ? "supply" : mode == 2 ? "request" : "off")).getString();
    }

    private void node(GuiGraphicsExtractor graphics, Colony.NetworkLink link, int x, int y, int r) {
        int color = link.online() ? 0xFF000000 | DyeColor.byId(link.channel()).getTextureDiffuseColor() : 0xFF3A4A55;
        for (int dy = -r; dy <= r; dy++) {
            int half = (int) Math.sqrt(r * r - dy * dy);
            graphics.fill(leftPos + x - half, topPos + y + dy, leftPos + x + half, topPos + y + dy + 1, dy == -r || dy == r ? color : CARD_HI);
            graphics.fill(leftPos + x - half, topPos + y + dy, leftPos + x - half + 1, topPos + y + dy + 1, color);
            graphics.fill(leftPos + x + half - 1, topPos + y + dy, leftPos + x + half, topPos + y + dy + 1, color);
        }
        if (link.online()) {
            sideAnt(graphics, Caste.WORKER, ClientSpecies.look(link.species()), x - 12, y - 6, 1);
            drawBar(graphics, leftPos + x - r, topPos + y + r + 2, r * 2, 3, link.food() / Math.max(1, link.capacity()),
                    link.paused() ? WARN : 0xFFE0B040);
        } else {
            label(graphics, "?", x - 2, y - 4, FAINT);
        }
    }

    private void dottedLine(GuiGraphicsExtractor graphics, int x0, int y0, int x1, int y1, int color) {
        int steps = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        for (int i = 0; i <= steps; i += 2) {
            double t = steps == 0 ? 0 : i / (double) steps;
            int px = (int) Math.round(x0 + (x1 - x0) * t);
            int py = (int) Math.round(y0 + (y1 - y0) * t);
            graphics.fill(leftPos + px, topPos + py, leftPos + px + 1, topPos + py + 1, color);
        }
    }

    private List<Component> nodeTooltip(Colony.NetworkLink link) {
        List<Component> lines = new ArrayList<>();
        Component species = link.self() ? Component.translatable("gui.antcolonies.network.self") : Tooltips.species(link.species());
        Component named = link.name().isEmpty() ? formicariumName(link) : Component.literal(link.name());
        if (named == null) {
            lines.add(species);
        } else {
            lines.add(named);
            lines.add(species.copy().withStyle(ChatFormatting.GRAY));
        }
        BlockPos pos = link.terrarium();
        lines.add(Component.literal(pos.getX() + ", " + pos.getY() + ", " + pos.getZ()).withStyle(ChatFormatting.DARK_GRAY));
        lines.add(Component.translatable("gui.antcolonies.network.channel",
                Component.translatable("color.minecraft." + DyeColor.byId(link.channel()).getName())).withStyle(ChatFormatting.GRAY));
        if (!link.online()) {
            lines.add(Component.translatable("gui.antcolonies.network.offline").withStyle(ChatFormatting.DARK_GRAY));
            return lines;
        }
        lines.add(Component.translatable("gui.antcolonies.network.food", number(link.food()),
                number(link.capacity())).withStyle(ChatFormatting.GOLD));
        MutableComponent food = Component.translatable("gui.antcolonies.connector.food").append(": ").append(modeName(link.mode()));
        if (link.mode() == 1) {
            food.append(", ").append(Component.translatable("gui.antcolonies.network.keeps", percent(link.reserve())));
        } else if (link.mode() == 2) {
            food.append(", ").append(Component.translatable("gui.antcolonies.network.asks", percent(link.target())));
        }
        lines.add(food.withStyle(ChatFormatting.YELLOW));
        if (link.mode() != 0) {
            lines.add(Component.translatable("gui.antcolonies.network.flow", rate(link.inPerMinute()),
                    rate(link.outPerMinute())).withStyle(ChatFormatting.GRAY));
        }
        String[] itemModes = {"off", "send", "receive"};
        lines.add(Component.translatable("gui.antcolonies.connector.items").append(": ")
                .append(Component.translatable("gui.antcolonies.connector.items." + itemModes[Math.clamp(link.itemMode(), 0, 2)]))
                .withStyle(ChatFormatting.AQUA));
        if (link.flow().itemsIn() > 0.01 || link.flow().itemsOut() > 0.01) {
            lines.add(Component.translatable("gui.antcolonies.network.item_flow", rate(link.flow().itemsIn()),
                    rate(link.flow().itemsOut())).withStyle(ChatFormatting.GRAY));
        }
        if (link.paused()) {
            lines.add(Component.translatable("status.antcolonies.paused").withStyle(ChatFormatting.GOLD));
        }
        return lines;
    }

    // --- Statistics ---

    /** One chart of the Statistics page: a series, or a pair drawn together. {@code rate}: a per-minute series, not a count. */
    private record View(String key, ColonyHistory.Series main, ColonyHistory.@Nullable Series second, boolean rate) {}

    private static final View[] VIEWS = {
            new View("adults", ColonyHistory.Series.ADULTS, null, false),
            new View("brood", ColonyHistory.Series.BROOD, null, false),
            new View("food", ColonyHistory.Series.FOOD, null, false),
            new View("eggs_laid", ColonyHistory.Series.EGGS_LAID, null, true),
            new View("finds", ColonyHistory.Series.FINDS, null, true),
            new View("food_flow", ColonyHistory.Series.FOOD_IN, ColonyHistory.Series.FOOD_OUT, true),
            new View("born_died", ColonyHistory.Series.BORN, ColonyHistory.Series.DIED, true)};

    private static String viewKey(View view) {
        return "gui.antcolonies.stats.view." + view.key();
    }

    private void statistics(GuiGraphicsExtractor graphics, Colony colony, int mouseX, int mouseY) {
        int x = CONTENT_X + 4;
        int y = CONTENT_Y + 5;
        ColonyHistory history = colony.history();
        // The charts down the left; each button has its colour as a chip at its left edge.
        for (int i = 0; i < VIEWS.length; i++) {
            toggle(x - 1, y + i * 15, 44, 13, Component.translatable(viewKey(VIEWS[i]) + ".short").getString(), BUTTON_SERIES - i,
                    List.of(Component.translatable(viewKey(VIEWS[i]))), series == i);
        }
        View view = VIEWS[Math.clamp(series, 0, VIEWS.length - 1)];
        int chartX = x + 50;
        int chartY = y + 11;
        int chartW = CONTENT_W - 60;
        int chartH = detailed() ? 56 : 76;
        card(graphics, chartX - 2, chartY - 2, chartW + 4, chartH + 4, view.main().color(), false);
        float[] values = history.values(view.main());
        if (values.length < 2) {
            wrapped(graphics, Component.translatable("gui.antcolonies.stats.collecting", ColonyHistory.INTERVAL / 20),
                    chartX + 2, chartY + 4, chartW - 4, 9, DIM);
            return;
        }
        float[] second = view.second() == null ? null : history.values(view.second());
        float lowest = Float.MAX_VALUE;
        float highest = -Float.MAX_VALUE;
        float sum = 0;
        for (float v : values) {
            lowest = Math.min(lowest, v);
            highest = Math.max(highest, v);
            sum += v;
        }
        float top = highest;
        float bottom = lowest;
        if (second != null) {
            for (float v : second) {
                top = Math.max(top, v);
                bottom = Math.min(bottom, v);
            }
        }
        // The scale: rates from zero; counts over the range they moved in (with a little room), so a change shows.
        float min;
        float max;
        if (view.rate()) {
            min = 0;
            max = Math.max(top * 1.1F, 0.01F);
        } else {
            float pad = Math.max((top - bottom) * 0.15F, Math.max(1, Math.abs(top) * 0.02F));
            min = Math.max(0, bottom - pad);
            max = top + pad;
        }
        float span = Math.max(0.0001F, max - min);
        for (int g = 1; g < 4; g++) {
            int gy = chartY + chartH - chartH * g / 4;
            graphics.fill(leftPos + chartX, topPos + gy, leftPos + chartX + chartW, topPos + gy + 1, 0x20FFFFFF);
        }
        if (second != null) {
            plot(graphics, second, chartX, chartY, chartW, chartH, min, span, view.second().color());
        }
        plot(graphics, values, chartX, chartY, chartW, chartH, min, span, view.main().color());
        float now = values[values.length - 1];
        double minutes = (values.length - 1) * ColonyHistory.INTERVAL / 1200.0;
        String perMinute = Component.translatable("gui.antcolonies.per_minute").getString();
        // Above the chart: where it stands now. A count with its change over the chart; a pair with both its numbers.
        int ty = chartY - 11;
        int topEnd;
        if (second != null) {
            String a = Component.translatable(view.main().translationKey() + ".short").getString() + " " + number(now) + perMinute;
            String b = Component.translatable(view.second().translationKey() + ".short").getString() + " "
                    + number(second[second.length - 1]) + perMinute;
            value(graphics, fit(a, chartW / 2), chartX - 2, ty, view.main().color());
            int bx = chartX - 2 + Math.min(chartW / 2, font.width(a) + 8);
            String shownB = fit(b, chartW / 2);
            value(graphics, shownB, bx, ty, view.second().color());
            topEnd = bx + font.width(shownB);
        } else if (view.rate()) {
            String nowText = fit(number(now) + perMinute, chartW + 4);
            value(graphics, nowText, chartX - 2, ty, view.main().color());
            topEnd = chartX - 2 + font.width(nowText);
        } else {
            String nowText = number(now);
            value(graphics, nowText, chartX - 2, ty, view.main().color());
            float change = now - values[0];
            String changeText = (change >= 0 ? "+" : "-") + number(Math.abs(change));
            if (values[0] > 0 && Math.abs(change) >= 0.5F) {
                changeText += " (" + Math.round(Math.abs(change) / values[0] * 100) + "%)";
            }
            int cx = chartX - 2 + font.width(nowText) + 6;
            String shownChange = fit(changeText, chartX + chartW + 2 - cx);
            value(graphics, shownChange, cx, ty, change > 0.5F ? GOOD : change < -0.5F ? BAD : DIM);
            topEnd = cx + font.width(shownChange);
        }
        // Under it: its low and high, and how long it covers.
        int by = chartY + chartH + 4;
        String span2 = Component.translatable("gui.antcolonies.stats.minutes", oneDecimal(minutes)).getString();
        int spanX = chartX + chartW + 2 - font.width(span2);
        // The chart's minutes at the top right when the numbers there leave room, else under the chart.
        boolean spanOnTop = topEnd + 6 <= spanX;
        label(graphics, span2, spanX, spanOnTop ? ty : by, DIM);
        int bottomW = spanOnTop ? chartW + 4 : chartW - font.width(span2) - 2;
        float otherAverage = 0;
        if (second != null) {
            for (float v : second) {
                otherAverage += v;
            }
            otherAverage /= second.length;
            // A pair: what it comes to, in minus out (born minus died), over the chart's minutes.
            float net = sum / values.length - otherAverage;
            label(graphics, fit(Component.translatable("gui.antcolonies.stats.net",
                    (net >= 0 ? "+" : "-") + number(Math.abs(net)) + perMinute).getString(), bottomW), chartX - 2, by, net >= 0 ? GOOD : BAD);
        } else {
            label(graphics, fit(Component.translatable("gui.antcolonies.stats.low_high", number(lowest), number(highest)).getString(), bottomW),
                    chartX - 2, by, LABEL);
        }
        // The value under the mouse.
        if (over(mouseX, mouseY, chartX, chartY, chartW, chartH)) {
            int index = (int) Math.round((mouseX - leftPos - chartX) / (double) chartW * (values.length - 1));
            index = Math.clamp(index, 0, values.length - 1);
            int px = chartX + (int) Math.round(index * chartW / (double) (values.length - 1));
            graphics.fill(leftPos + px, topPos + chartY, leftPos + px + 1, topPos + chartY + chartH, 0x60FFFFFF);
            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable(view.main().translationKey()));
            lines.add(Component.literal(number(values[index]) + (view.rate() ? perMinute : "")).withColor(view.main().color() & 0xFFFFFF));
            if (second != null) {
                lines.add(Component.translatable(view.second().translationKey()));
                lines.add(Component.literal(number(second[Math.min(index, second.length - 1)])
                        + perMinute).withColor(view.second().color() & 0xFFFFFF));
            }
            lines.add(Component.translatable("gui.antcolonies.stats.ago", oneDecimal((values.length - 1 - index) * ColonyHistory.INTERVAL / 1200.0))
                    .withStyle(ChatFormatting.DARK_GRAY));
            hoverStat = lines;
        }
        if (detailed()) {
            int sy = by + 11;
            float average = sum / values.length;
            if (view.rate()) {
                // Rates: the average and what it came to over the chart's minutes; a pair's each side named in its colour.
                String main = Component.translatable("gui.antcolonies.stats.average_total", number(average) + perMinute,
                        number(average * minutes)).getString();
                if (second == null) {
                    label(graphics, fit(main, chartW + 4), chartX - 2, sy, LABEL);
                } else {
                    String mainName = Component.translatable(view.main().translationKey() + ".short").getString() + ": ";
                    String otherName = Component.translatable(view.second().translationKey() + ".short").getString() + ": ";
                    label(graphics, fit(mainName + main, chartW + 4), chartX - 2, sy, view.main().color());
                    label(graphics, fit(otherName + Component.translatable("gui.antcolonies.stats.average_total", number(otherAverage) + perMinute,
                            number(otherAverage * minutes)).getString(), chartW + 4), chartX - 2, sy + 10, view.second().color());
                }
            } else {
                label(graphics, fit(Component.translatable("gui.antcolonies.stats.average_only", number(average)).getString(), chartW + 4),
                        chartX - 2, sy, LABEL);
            }
        }
    }

    private static String oneDecimal(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private @Nullable List<Component> hoverStat;

    private void plot(GuiGraphicsExtractor graphics, float[] values, int x, int y, int w, int h, float min, float span, int color) {
        int fill = (color & 0x00FFFFFF) | 0x22000000;
        int last = Math.max(1, values.length - 1);
        // A faint area under the line, filled once per pixel column.
        for (int col = 0; col <= w; col++) {
            double at = col * last / (double) Math.max(1, w);
            int i = Math.min(last - 1, (int) at);
            double t = values.length < 2 ? 0 : at - i;
            double v = values.length < 2 ? values[0] : values[i] + (values[Math.min(last, i + 1)] - values[i]) * t;
            int py = y + h - 1 - (int) Math.round((v - min) / span * (h - 2));
            graphics.fill(leftPos + x + col, topPos + py + 1, leftPos + x + col + 1, topPos + y + h, fill);
        }
        // Then the line itself, one pixel wide.
        int lastX = -1;
        int lastY = -1;
        for (int i = 0; i < values.length; i++) {
            int px = x + (int) Math.round(i * w / (double) last);
            int py = y + h - 1 - (int) Math.round((values[i] - min) / span * (h - 2));
            if (lastX >= 0) {
                int steps = Math.max(Math.abs(px - lastX), Math.abs(py - lastY));
                for (int s = 0; s <= steps; s++) {
                    double t = steps == 0 ? 0 : s / (double) steps;
                    int lx = (int) Math.round(lastX + (px - lastX) * t);
                    int ly = (int) Math.round(lastY + (py - lastY) * t);
                    graphics.fill(leftPos + lx, topPos + ly, leftPos + lx + 1, topPos + ly + 1, color);
                }
            }
            lastX = px;
            lastY = py;
        }
    }

    // --- Species (the Info page) ---

    private void species(GuiGraphicsExtractor graphics, Colony colony) {
        boolean right = !ColonyStatus.CLIMATE.in(colony.status());
        AntSpecies data = ClientSpecies.get(colony.species());
        // The rows are made again when what they show changes: the species, its climate, research, the server's tags and recipes, the language.
        List<Object> key = Arrays.asList(colony.species(), data, right, menu.terrarium().floor(), ClientResearch.version(), ClientSpecies.dataVersion(),
                Minecraft.getInstance().options.languageCode);
        if (!key.equals(infoKey)) {
            infoKey = key;
            info.species(font, colony.species(), data, right, menu.terrarium().floor(), CONTENT_W - 8);
        }
        info.draw(graphics, font, leftPos + CONTENT_X + 4, topPos + CONTENT_Y + 4, CONTENT_H - 6);
    }

    @Override
    protected void init() {
        super.init();
        // A resize or a resource reload (font, GUI scale): the Species page's rows are made again.
        infoKey = null;
    }

    // --- Tooltips ---

    @Override
    protected void extractPageTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        Colony shown = menu.colony();
        QueenData growing = shown.queen();
        if (hoveredSlot == null && growthChip != null && growthChip[0] == page && growing != null
                && over(mouseX, mouseY, growthChip[1], growthChip[2], growthChip[3], 10)) {
            // Every stage she still has to grow into, each with its time.
            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable("gui.antcolonies.queen_growing.title"));
            for (int stage = growing.grown() + 1; stage <= shown.stage(); stage++) {
                lines.add(Component.translatable("gui.antcolonies.queen_growing", stage,
                        WildNestBlock.timer((int) Math.ceil(growing.minutesTo(stage) * 60))).withStyle(ChatFormatting.AQUA));
            }
            lines.add(Component.translatable("gui.antcolonies.queen_growing.hint", AntConfig.get(AntConfig.QUEEN_GROWTH_TRAITS), QueenData.growthCap())
                    .withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("gui.antcolonies.queen_growing.pause").withStyle(ChatFormatting.GRAY));
            graphics.setComponentTooltipForNextFrame(font, lines, mouseX, mouseY);
            return;
        }
        if (page == 0 && hoveredSlot == null) {
            if (over(mouseX, mouseY, CONTENT_X + 6, CONTENT_Y + 37, QUEEN_CARD_W - 4, 11)) {
                graphics.setComponentTooltipForNextFrame(font, stageTooltip(shown), mouseX, mouseY);
                return;
            }
            if (specialFoodTip != null && over(mouseX, mouseY, specialFoodArea[0], specialFoodArea[1], specialFoodArea[2], specialFoodArea[3])) {
                graphics.setComponentTooltipForNextFrame(font, specialFoodTip, mouseX, mouseY);
                return;
            }
        }
        if (page == 7 && hoveredSlot == null) {
            List<Component> lines = info.hover(mouseX, mouseY);
            if (lines != null) {
                graphics.setComponentTooltipForNextFrame(font, lines, mouseX, mouseY);
                return;
            }
        }
        if (hoveredSlot != null && !hoveredSlot.hasItem() && "upgrade".equals(slotKind(hoveredSlot))) {
            graphics.setComponentTooltipForNextFrame(font, UpgradeEffects.Host.TERRARIUM.slotLines(), mouseX, mouseY);
            return;
        }
        if (hoveredSlot != null && !hoveredSlot.hasItem() && slotKind(hoveredSlot) != null) {
            String key = "gui.antcolonies.slot." + slotKind(hoveredSlot);
            graphics.setComponentTooltipForNextFrame(font, List.of(Component.translatable(key),
                    Component.translatable(key + ".hint").withStyle(ChatFormatting.GRAY)), mouseX, mouseY);
            return;
        }
        if (page == 4 && menu.colony().queen() != null && over(mouseX, mouseY, CONTENT_X, CONTENT_Y, CONTENT_W, CONTENT_H)) {
            // The rows are where the page's scroll has put them.
            int top = CONTENT_Y - geneticsScroll;
            if (over(mouseX, mouseY, CONTENT_X + 2, top + 3, 150, 10)) {
                // The Queen herself: her lineage, and how far she has grown with her colony.
                List<Component> lines = new ArrayList<>();
                Tooltips.queen(menu.colony().queen(), lines::add, true, ClientSpecies.registries());
                graphics.setComponentTooltipForNextFrame(font, lines, mouseX, mouseY);
                return;
            }
            for (Trait trait : Trait.values()) {
                if (over(mouseX, mouseY, CONTENT_X + 2, top + 16 + trait.ordinal() * 8 - 1, CONTENT_W - 4, 8)) {
                    int level = menu.colony().queen().genome().level(trait);
                    graphics.setComponentTooltipForNextFrame(font, List.of(Component.translatable(trait.translationKey()),
                            Component.translatable(trait.translationKey() + ".desc").withStyle(ChatFormatting.GRAY),
                            Component.translatable("gui.antcolonies.trait.level", level, String.format(Locale.ROOT, "x%.2f", Trait.multiplier(level)))
                                    .withStyle(ChatFormatting.AQUA)), mouseX, mouseY);
                    return;
                }
            }
        }
        if (page == 3) {
            List<Find> finds = finds(menu.colony());
            if (!detailed()) {
                int first = Math.max(0, productionScroll) * CARDS_PER_ROW;
                for (int i = first; i < finds.size() && i < first + productionRows * CARDS_PER_ROW; i++) {
                    int cx = CONTENT_X + 4 + (i % CARDS_PER_ROW) * productionPitch;
                    int cy = productionCardsY + ((i - first) / CARDS_PER_ROW) * CARD_ROW_H;
                    if (over(mouseX, mouseY, cx, cy, 25, 31)) {
                        Find find = finds.get(i);
                        double window = productionWindow(menu.colony());
                        graphics.setComponentTooltipForNextFrame(font, List.of(find.item().getHoverName(),
                                Component.translatable("gui.antcolonies.production.stored", number(find.stored())).withStyle(ChatFormatting.AQUA),
                                (window > 0 ? Component.translatable("gui.antcolonies.production.rate_measured", rate(find.perMinute()), shownMinutes(window))
                                        : Component.translatable("gui.antcolonies.production.rate", rate(find.perMinute()))).withStyle(ChatFormatting.GREEN)),
                                mouseX, mouseY);
                        return;
                    }
                }
            }
        }
        if (page == 5 && (hoveredSlot == null || !hoveredSlot.hasItem())) {
            List<Colony.NetworkLink> links = menu.colony().network();
            for (int[] node : nodes) {
                if (over(mouseX, mouseY, node[0], node[1], node[2], node[3]) && node[4] < links.size()) {
                    graphics.setComponentTooltipForNextFrame(font, nodeTooltip(links.get(node[4])), mouseX, mouseY);
                    return;
                }
            }
        }
        if (page == 1) {
            String[] names = {"queen", "eggs", "larvae", "workers", "specialists"};
            for (int i = 0; i < 5; i++) {
                if (over(mouseX, mouseY, cardX(i), CONTENT_Y + 5, 36, 44)) {
                    graphics.setComponentTooltipForNextFrame(font, List.of(Component.translatable("gui.antcolonies.card." + names[i]),
                            Component.translatable("gui.antcolonies.card.click").withStyle(ChatFormatting.DARK_GRAY)), mouseX, mouseY);
                    return;
                }
            }
        }
        if (page == 6 && hoverStat != null) {
            graphics.setComponentTooltipForNextFrame(font, hoverStat, mouseX, mouseY);
            hoverStat = null;
            return;
        }
        hoverStat = null;
        if (page == 2 && detailed()) {
            List<Colony.Assignment> list = menu.colony().assignments();
            int first = Math.max(0, jobScroll);
            for (int row = 0; row < JOB_ROWS && first + row < list.size(); row++) {
                Colony.Assignment job = list.get(first + row);
                if (over(mouseX, mouseY, CONTENT_X + 2, CONTENT_Y + 16 + row * JOB_ROW_H - 1, CONTENT_W - 4, 12)) {
                    graphics.setComponentTooltipForNextFrame(font, jobTooltip(job), mouseX, mouseY);
                    return;
                }
            }
        }
    }

    private List<Component> jobTooltip(Colony.Assignment job) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal(siteName(menu.colony().assignments(), Math.max(0, menu.colony().assignments().indexOf(job)))));
        lines.add(Component.translatable("gui.antcolonies.site.place", sitePlace(job.pos()),
                job.pos().getX() + ", " + job.pos().getY() + ", " + job.pos().getZ())
                .withStyle(ChatFormatting.DARK_GRAY));
        lines.add(Component.translatable(job.kind() == StructureKind.HARVESTING_SITE ? "gui.antcolonies.site.farmers"
                : job.kind() == StructureKind.HUNTING_GROUND ? "gui.antcolonies.site.hunters"
                : job.kind() == StructureKind.LIQUID_CHAMBER ? "gui.antcolonies.site.liquid_ants" : "gui.antcolonies.site.workers",
                job.assigned(), job.capacity(),
                job.requested() < 0 ? Component.translatable("gui.antcolonies.auto") : Component.literal(String.valueOf(job.requested())))
                .withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable(job.kind() == StructureKind.HARVESTING_SITE ? "gui.antcolonies.site.food_rate"
                : job.kind() == StructureKind.HUNTING_GROUND ? "gui.antcolonies.site.hunt_rate"
                : job.kind() == StructureKind.LIQUID_CHAMBER ? "gui.antcolonies.site.droplet_rate" : "gui.antcolonies.site.rate", rate(job.rate()))
                .withStyle(ChatFormatting.GRAY));
        if (job.kind() == StructureKind.FORAGING_SITE) {
            lines.add(Component.translatable(ForagingMode.byId(job.mode()).translationKey()).withStyle(ChatFormatting.AQUA));
        }
        lines.add(Component.translatable("gui.antcolonies.priority." + job.priority()).withStyle(ChatFormatting.GRAY));
        for (ColonyStatus status : ColonyStatus.of(job.status())) {
            lines.add(Component.translatable(status.translationKey()).withStyle(status.color()));
        }
        if (job.kind() == StructureKind.HARVESTING_SITE) {
            lines.add(Component.translatable("gui.antcolonies.farm.hint").withStyle(ChatFormatting.GRAY));
        }
        return lines;
    }
}
