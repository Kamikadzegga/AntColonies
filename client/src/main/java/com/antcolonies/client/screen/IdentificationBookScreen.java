package com.antcolonies.client.screen;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import java.util.stream.IntStream;

import com.antcolonies.client.ClientResearch;
import com.antcolonies.client.ClientSpecies;
import com.antcolonies.colony.research.Knowledge;
import com.antcolonies.colony.research.Researches;
import com.antcolonies.colony.model.StructureKind;
import com.antcolonies.colony.species.AntSpecies;
import com.antcolonies.content.item.ChitinGear;
import com.antcolonies.content.item.Tooltips;
import com.antcolonies.core.registry.ModBlocks;
import com.antcolonies.core.registry.ModDecor;
import com.antcolonies.core.registry.ModItems;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import org.jspecify.annotations.Nullable;

/**
 * The Ant Identification Book: five sections over one list and one page, with a search box over the list. What the
 * Species, Research, Compatibility and Production sections show follows what the reader and their team have discovered.
 */
public class IdentificationBookScreen extends Screen {
    private static final int WIDTH = 330;
    private static final int LIST_W = 122;
    private static final int HEIGHT = 196;
    private static final int ROWS = 13;
    /** The search box under the row of section buttons, and the list under it. */
    private static final int SEARCH_Y = 28;
    private static final int LIST_Y = 43;

    private static final int GUIDE = 0;
    private static final int SPECIES = 1;
    private static final int RESEARCH = 2;
    private static final int COMPATIBILITY = 3;
    private static final int PRODUCTION = 4;
    private static final String[] SECTIONS = {"guide", "species", "research", "compatibility", "production"};

    /** The section last open, kept between openings. */
    private static int lastSection = GUIDE;

    /** A how-to-play page: its name in the lang file and the items it is about. */
    private record Guide(String page, Supplier<List<ItemStack>> items) {}

    private static final List<Guide> GUIDES = List.of(
            new Guide("start", () -> stacks(ModItems.TWEEZERS.get(), ModItems.TEST_TUBE.get(), ModItems.TERRARIUM.get(), ModItems.ANT_FOOD.get())),
            new Guide("founding", () -> stacks(ModItems.QUEEN_TEST_TUBE.get(), ModItems.TERRARIUM.get(), ModItems.ANT_FOOD.get())),
            new Guide("chambers", () -> {
                List<ItemStack> list = new ArrayList<>();
                for (StructureKind kind : StructureKind.values()) {
                    list.add(new ItemStack(ModBlocks.STRUCTURES.get(kind).get()));
                }
                return list;
            }),
            new Guide("climate", () -> stacks(Items.SNOW_BLOCK, Items.SAND, Items.GRASS_BLOCK, Items.STONE, Items.NETHERRACK)),
            new Guide("food", () -> stacks(ModItems.ANT_FOOD.get(), ModItems.ROYAL_JELLY.get(), ModItems.MINERAL_ANT_FOOD.get())),
            new Guide("jobs", () -> stacks(ModBlocks.STRUCTURES.get(StructureKind.FORAGING_SITE).get().asItem(),
                    ModBlocks.STRUCTURES.get(StructureKind.HARVESTING_SITE).get().asItem(),
                    ModBlocks.STRUCTURES.get(StructureKind.HUNTING_GROUND).get().asItem())),
            new Guide("evolution", () -> stacks(ModItems.EVOLUTION_CATALYST.get(), Items.IRON_INGOT,
                    ModBlocks.STRUCTURES.get(StructureKind.QUEEN_CHAMBER).get().asItem())),
            new Guide("genetics", () -> stacks(ModItems.GENETIC_LAB.get(), ModItems.GENERATOR.get(), ModItems.GENETIC_CIRCUIT.get())),
            new Guide("research", () -> stacks(ModItems.GENETIC_LAB.get(), Items.SPYGLASS, ModItems.EVOLUTION_CATALYST.get(),
                    ModItems.ANT_IDENTIFICATION_BOOK.get())),
            new Guide(InfoPanel.TREE_PAGE, () -> stacks(ModItems.TWEEZERS.get(), ModItems.EVOLUTION_CATALYST.get(), ModItems.GENETIC_LAB.get(),
                    ModBlocks.STRUCTURES.get(StructureKind.QUEEN_CHAMBER).get())),
            new Guide("upgrades", () -> stacks(ModItems.UPGRADE_BASE.get(), ModItems.UPGRADE_STATION.get())),
            new Guide("automation", () -> stacks(Items.HOPPER, Items.COMPARATOR, Items.REDSTONE_BLOCK)),
            new Guide("liquid", () -> stacks(ModBlocks.STRUCTURES.get(StructureKind.LIQUID_CHAMBER).get(), ModItems.CENTRIFUGE.get(), Items.BUCKET)),
            new Guide("expeditions", () -> stacks(ModItems.NETHER_TRAIL_PHEROMONE.get(),
                    ModBlocks.STRUCTURES.get(StructureKind.NETHER_FORAGING_SITE).get(),
                    ModItems.END_TRAIL_PHEROMONE.get(), ModBlocks.STRUCTURES.get(StructureKind.END_FORAGING_SITE).get())),
            new Guide("connectors", () -> stacks(ModBlocks.STRUCTURES.get(StructureKind.COLONY_CONNECTOR).get())),
            new Guide("home_nests", () -> stacks(ModBlocks.NESTS.get("common").get(), Items.WHEAT, Items.HOPPER)),
            new Guide("building", () -> stacks(ModDecor.ANTHILL_BRICKS.get(),
                    ModDecor.CHITIN_BRICKS.get(),
                    ModDecor.AMBER_BLOCK.get(), ModDecor.ROYAL_CHITIN_BLOCK.get())),
            new Guide("gear", () -> stacks(ModItems.CHITIN_CHESTPLATE.get(),
                    ModItems.CHITIN_TIERS.get(ChitinGear.Tier.HARDENED).get("chestplate").get(),
                    ModItems.CHITIN_TIERS.get(ChitinGear.Tier.INFERNAL).get("chestplate").get(),
                    ModItems.CHITIN_TIERS.get(ChitinGear.Tier.VOID).get("chestplate").get())),
            new Guide("companions", () -> stacks(ModItems.RALLY_PHEROMONE.get(), ModItems.GUARD_ANT.get(),
                    ModItems.COMPANION_ARMOR.get(ChitinGear.Tier.CHITIN).get(), ModItems.ANT_CART.get(), ModItems.ANT_WINGS.get(),
                    ModItems.ANT_LASER.get(), ModItems.DIAMOND_JAWS.get())));

    private final InfoPanel info = new InfoPanel();
    private final ScrollBar listBar = new ScrollBar();
    private int section = lastSection;
    /** The chosen entry (its place in the section's whole list) and the scroll (rows of the shown list) of each section. */
    private final int[] selected = new int[SECTIONS.length];
    private final int[] scroll = new int[SECTIONS.length];
    private @Nullable EditBox search;
    private String query = "";

    // --- Worked out again only when what they come from changes ---

    /** What the lists were made from: the reader's knowledge and the loaded data. */
    private @Nullable List<Object> listsKey;
    private List<Holder.Reference<AntSpecies>> species = List.of();
    /** The species the reader has met (or knows from the wild): the Compatibility and Production sections list only these. */
    private List<Holder.Reference<AntSpecies>> met = List.of();
    /** Each section's entry names, for the search; null until asked for. */
    private final List<List<String>> names = new ArrayList<>(Collections.nCopies(SECTIONS.length, null));
    /** Each section's entries that match the search, as places in its whole list; null until asked for. */
    private final int[][] shown = new int[SECTIONS.length][];
    /** What the page was last made from. */
    private @Nullable List<Object> pageKey;

    public IdentificationBookScreen() {
        super(Component.translatable("item.antcolonies.ant_identification_book"));
    }

    /** A book opened at a section and one of its entries (for the dev showcase). */
    public static IdentificationBookScreen at(int section, int entry) {
        IdentificationBookScreen book = new IdentificationBookScreen();
        book.section = Mth.clamp(section, 0, SECTIONS.length - 1);
        book.selected[book.section] = Math.max(0, entry);
        book.scroll[book.section] = Math.max(0, entry - ROWS / 2);
        return book;
    }

    private static List<ItemStack> stacks(ItemLike... items) {
        List<ItemStack> list = new ArrayList<>();
        for (ItemLike item : items) {
            list.add(new ItemStack(item));
        }
        return list;
    }

    private int left() {
        return (width - WIDTH) / 2;
    }

    private int top() {
        return (height - HEIGHT) / 2;
    }

    @Override
    protected void init() {
        super.init();
        // The box draws over the panel, so it is drawn by hand after it rather than as one of the screen's renderables.
        search = new EditBox(font, left() + 8, top() + SEARCH_Y, LIST_W - 4, 12, Component.translatable("book.antcolonies.search"));
        search.setMaxLength(40);
        search.setValue(query);
        // The newer game greys an unstyled hint itself; 1.20.1 draws it in the text colour.
        search.setHint(Component.translatable("book.antcolonies.search").withStyle(ChatFormatting.DARK_GRAY));
        search.setResponder(text -> {
            query = text;
            Arrays.fill(shown, null);
            Arrays.fill(scroll, 0);
        });
        addWidget(search);
    }

    // --- What each section lists ---

    /** Every species: the named ones (met, or researched) A to Z, then the unknown. */
    public static List<Holder.Reference<AntSpecies>> ordered() {
        List<Holder.Reference<AntSpecies>> list = new ArrayList<>(ClientSpecies.all());
        list.sort(Comparator.<Holder.Reference<AntSpecies>, Boolean>comparing(entry -> familiarity(entry.key().location()) == Familiarity.UNKNOWN)
                .thenComparing(entry -> familiarity(entry.key().location()) == Familiarity.UNKNOWN ? entry.key().location().toString()
                        : Tooltips.species(entry.key().location()).getString(), String.CASE_INSENSITIVE_ORDER));
        return list;
    }

    /** How much is known about a species: nothing, its mutation only, or the ant itself. */
    private enum Familiarity {
        UNKNOWN,
        RESEARCHED,
        MET
    }

    private static Familiarity familiarity(ResourceLocation species) {
        Knowledge knowledge = ClientResearch.view();
        if (ClientResearch.knowsSpecies(species)) {
            return Familiarity.MET;
        }
        Researches.Entry research = Researches.forSpecies(ClientSpecies.registries(), species);
        return research != null && knowledge.knowsResearch(research.id()) ? Familiarity.RESEARCHED : Familiarity.UNKNOWN;
    }

    /** Makes the lists again when the reader learns something or the data changes. */
    private void refresh() {
        List<Object> key = Arrays.asList(ClientResearch.view(), ClientSpecies.registries());
        if (key.equals(listsKey)) {
            return;
        }
        listsKey = key;
        // The lists' order follows what the reader knows: each section's chosen species is found again in the new ones.
        @Nullable ResourceLocation[] chosen = new ResourceLocation[SECTIONS.length];
        for (int i = 0; i < SECTIONS.length; i++) {
            chosen[i] = speciesAt(i, selected[i]);
        }
        species = ordered();
        met = species.stream().filter(entry -> familiarity(entry.key().location()) == Familiarity.MET).toList();
        for (int i = 0; i < SECTIONS.length; i++) {
            names.set(i, null);
            List<Holder.Reference<AntSpecies>> list = speciesList(i);
            for (int index = 0; chosen[i] != null && list != null && index < list.size(); index++) {
                if (list.get(index).key().location().equals(chosen[i])) {
                    selected[i] = index;
                    break;
                }
            }
        }
        Arrays.fill(shown, null);
        pageKey = null;
    }

    /** The species a section lists (Species, Compatibility, Production), or null for a section of other entries. */
    private @Nullable List<Holder.Reference<AntSpecies>> speciesList(int which) {
        return switch (which) {
            case SPECIES -> species;
            case COMPATIBILITY, PRODUCTION -> met;
            default -> null;
        };
    }

    /** The species at a place in a section's list, or null. */
    private @Nullable ResourceLocation speciesAt(int which, int index) {
        List<Holder.Reference<AntSpecies>> entries = speciesList(which);
        return entries == null || index < 0 || index >= entries.size() ? null : entries.get(index).key().location();
    }

    /** How many entries the open section has in all. */
    private int entries() {
        return switch (section) {
            case GUIDE -> GUIDES.size();
            case SPECIES -> species.size();
            case RESEARCH -> Researches.all(ClientSpecies.registries()).size();
            default -> met.size();
        };
    }

    /** An entry's name as its row shows it. */
    private String name(int index) {
        return switch (section) {
            case GUIDE -> Component.translatable("guide.antcolonies." + GUIDES.get(index).page() + ".title").getString();
            case SPECIES -> {
                ResourceLocation id = species.get(index).key().location();
                yield familiarity(id) == Familiarity.UNKNOWN ? Component.translatable("book.antcolonies.unknown.name").getString()
                        : Tooltips.species(id).getString();
            }
            case RESEARCH -> {
                Researches.Entry entry = Researches.all(ClientSpecies.registries()).get(index);
                yield ClientResearch.view().knowsResearch(entry.id()) ? entry.research().title().getString()
                        : Component.translatable(entry.research().unlocksSpecies() ? "book.antcolonies.research.unknown_species"
                        : "book.antcolonies.research.unknown_gene").getString();
            }
            default -> Tooltips.species(met.get(index).key().location()).getString();
        };
    }

    /** The open section's entries that match the search, as places in its whole list. */
    private int[] shownEntries() {
        if (shown[section] == null) {
            List<String> list = names.get(section);
            if (list == null) {
                list = new ArrayList<>();
                for (int i = 0; i < entries(); i++) {
                    list.add(name(i).toLowerCase(Locale.ROOT));
                }
                names.set(section, list);
            }
            String wanted = query.trim().toLowerCase(Locale.ROOT);
            List<String> all = list;
            shown[section] = IntStream.range(0, all.size()).filter(i -> wanted.isEmpty() || all.get(i).contains(wanted)).toArray();
        }
        return shown[section];
    }

    /** Draws one row's mark; {@code color[0]} is set to the name's color. */
    private void mark(GuiGraphics graphics, int index, int x, int y, int[] color) {
        Knowledge knowledge = ClientResearch.view();
        switch (section) {
            case GUIDE -> {
                graphics.drawString(font, "?", x + 3, y, 0xFFFFC85A, false);
                color[0] = 0xFFFFE6A8;
            }
            case SPECIES -> {
                Holder.Reference<AntSpecies> entry = species.get(index);
                Familiarity familiarity = familiarity(entry.key().location());
                if (familiarity == Familiarity.MET) {
                    graphics.fill(x + 2, y + 1, x + 8, y + 7, 0xFF000000 | entry.value().look().gaster());
                } else {
                    // A silhouette: an empty chip, lit at the edge once its mutation is researched.
                    graphics.fill(x + 2, y + 1, x + 8, y + 7, familiarity == Familiarity.RESEARCHED ? 0xFF4FE3FF : 0xFF2B4A5A);
                    graphics.fill(x + 3, y + 2, x + 7, y + 6, 0xFF0A1A24);
                }
                color[0] = familiarity == Familiarity.MET ? 0xFFD8F2FF : familiarity == Familiarity.RESEARCHED ? 0xFF4FE3FF : 0xFF4E6676;
            }
            case RESEARCH -> {
                Researches.Entry entry = Researches.all(ClientSpecies.registries()).get(index);
                boolean known = knowledge.knowsResearch(entry.id());
                int tier = switch (entry.research().tier()) {
                    case BASIC -> 0xFF6CF08A;
                    case ADVANCED -> 0xFF4FE3FF;
                    case EXPERIMENTAL -> 0xFFE07AFF;
                };
                graphics.fill(x + 2, y + 1, x + 8, y + 7, known ? tier : 0xFF2B4A5A);
                if (!known) {
                    graphics.fill(x + 3, y + 2, x + 7, y + 6, 0xFF0A1A24);
                }
                color[0] = known ? 0xFFD8F2FF : 0xFF4E6676;
            }
            default -> {
                Holder.Reference<AntSpecies> entry = met.get(index);
                graphics.fill(x + 2, y + 1, x + 8, y + 7, 0xFF000000 | entry.value().look().gaster());
                // Compatibility: a green name once a Queen of the species has been analysed.
                color[0] = section == COMPATIBILITY && knowledge.hasAnalysed(entry.key().location()) ? 0xFF6CF08A : 0xFFD8F2FF;
            }
        }
    }

    /** Makes the page for an entry again when it, the reader's knowledge or the data changed. */
    private void page(int index, int w) {
        List<Object> key = Arrays.asList(section, index, w, entries(), listsKey);
        if (key.equals(pageKey)) {
            return;
        }
        pageKey = key;
        if (entries() == 0) {
            info.note(font, "book.antcolonies.section." + SECTIONS[section] + ".empty", w);
            return;
        }
        switch (section) {
            case GUIDE -> info.guide(font, GUIDES.get(index).page(), GUIDES.get(index).items().get(), w);
            case SPECIES -> {
                Holder.Reference<AntSpecies> entry = species.get(index);
                if (familiarity(entry.key().location()) == Familiarity.MET) {
                    info.species(font, entry.key().location(), entry.value(), null, null, w);
                } else {
                    info.unknownSpecies(font, entry.key().location(), entry.value(), w);
                }
            }
            case RESEARCH -> info.research(font, Researches.all(ClientSpecies.registries()).get(index), w);
            case COMPATIBILITY -> info.compatibility(font, met.get(index).key().location(), w);
            default -> info.production(font, met.get(index).key().location(), met.get(index).value(), w);
        }
    }

    private ItemStack sectionIcon(int index) {
        return new ItemStack(switch (index) {
            case GUIDE -> ModItems.ANT_IDENTIFICATION_BOOK.get();
            case SPECIES -> ModItems.TWEEZERS.get();
            case RESEARCH -> Items.SPYGLASS;
            case COMPATIBILITY -> ModItems.GENETIC_SAMPLE.get();
            default -> ModItems.CHITIN_PICKAXE.get();
        });
    }

    private boolean overSection(double mouseX, double mouseY, int index) {
        int x = left() + 8 + index * 24;
        int y = top() + 8;
        return mouseX >= x && mouseX < x + 22 && mouseY >= y && mouseY < y + 17;
    }

    /**
     * How many entries of the open section are discovered, for the count under the list; -1 where nothing is hidden.
     * The species of the wild count as discovered: the book names them from the start.
     */
    private int discovered() {
        Knowledge knowledge = ClientResearch.view();
        return switch (section) {
            case SPECIES -> met.size();
            case RESEARCH -> (int) Researches.all(ClientSpecies.registries()).stream().filter(entry -> knowledge.knowsResearch(entry.id())).count();
            default -> -1;
        };
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float a) {
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, a);
        refresh();
        int left = left();
        int top = top();
        AntScreen.drawPanel(graphics, left, top, WIDTH, HEIGHT);
        AntScreen.drawWell(graphics, left + 6, top + 6, LIST_W, HEIGHT - 12);
        AntScreen.drawWell(graphics, left + LIST_W + 8, top + 6, WIDTH - LIST_W - 14, HEIGHT - 12);
        // The sections: an item icon each, the open one lit.
        List<Component> sectionTip = null;
        for (int i = 0; i < SECTIONS.length; i++) {
            int x = left + 8 + i * 24;
            boolean hovered = overSection(mouseX, mouseY, i);
            AntScreen.sprite(graphics, section == i ? (hovered ? "button_primary_hover" : "button_primary") : hovered ? "button_hover" : "button",
                    x, top + 8, 22, 17);
            graphics.renderItem(sectionIcon(i), x + 3, top + 8);
            if (hovered) {
                sectionTip = List.of(Component.translatable("book.antcolonies.section." + SECTIONS[i]),
                        Component.translatable("book.antcolonies.section." + SECTIONS[i] + ".hint").withStyle(ChatFormatting.GRAY));
            }
        }
        if (search != null) {
            search.render(graphics, mouseX, mouseY, a);
        }
        int entries = entries();
        int[] list = shownEntries();
        scroll[section] = Mth.clamp(scroll[section], 0, Math.max(0, list.length - ROWS));
        selected[section] = Mth.clamp(selected[section], 0, Math.max(0, entries - 1));
        // A search that leaves the chosen entry out chooses its first match, so the page always shows a listed entry.
        int chosen = selected[section];
        if (list.length > 0 && Arrays.stream(list).noneMatch(index -> index == chosen)) {
            selected[section] = list[0];
        }
        listBar.draw(graphics, left + LIST_W, top + LIST_Y - 1, ROWS * 10, scroll[section], Math.max(0, list.length - ROWS),
                list.length == 0 ? 1 : ROWS / (double) list.length, mouseX, mouseY);
        String cutName = null;
        int[] color = new int[1];
        for (int row = 0; row < ROWS && scroll[section] + row < list.length; row++) {
            int index = list[scroll[section] + row];
            int y = top + LIST_Y + row * 10;
            if (index == selected[section]) {
                graphics.fill(left + 7, y - 1, left + LIST_W - 2, y + 9, 0x553FB8E0);
            }
            mark(graphics, index, left + 7, y, color);
            String name = name(index);
            String drawn = AntScreen.cut(font, name, LIST_W - 22);
            if (!drawn.equals(name) && mouseX >= left + 7 && mouseX < left + LIST_W - 2 && mouseY >= y - 1 && mouseY < y + 9) {
                cutName = name; // shown whole on hover
            }
            graphics.drawString(font, drawn, left + 18, y, color[0], false);
        }
        if (list.length == 0 && entries > 0) {
            String none = Component.translatable("book.antcolonies.search.none").getString();
            cutName = cutText(graphics, none, left + 10, top + LIST_Y, LIST_W - 14, 0xFF7896A8, mouseX, mouseY, cutName);
        }
        // How far the section has been filled in.
        int discovered = discovered();
        if (discovered >= 0) {
            String count = Component.translatable("book.antcolonies.discovered", discovered, entries).getString();
            int countW = Math.min(font.width(count), LIST_W - 4);
            cutName = cutText(graphics, count, left + 6 + (LIST_W - countW) / 2, top + HEIGHT - 16, LIST_W - 4,
                    discovered == entries ? 0xFFFFD36A : 0xFF7896A8, mouseX, mouseY, cutName);
        }
        page(selected[section], WIDTH - LIST_W - 26);
        info.draw(graphics, font, left + LIST_W + 14, top + 10, HEIGHT - 20);
        if (sectionTip != null) {
            graphics.renderComponentTooltip(font, sectionTip, mouseX, mouseY);
            return;
        }
        if (cutName != null) {
            graphics.renderComponentTooltip(font, List.of(Component.literal(cutName)), mouseX, mouseY);
            return;
        }
        List<Component> tooltip = info.hover(mouseX, mouseY);
        if (tooltip != null) {
            graphics.renderComponentTooltip(font, tooltip, mouseX, mouseY);
        }
    }

    /** Text cut to a width with "..."; returns the whole text while a cut one is under the mouse (for its hover), else {@code hover}. */
    private @Nullable String cutText(GuiGraphics graphics, String text, int x, int y, int width, int color, int mouseX, int mouseY,
                                     @Nullable String hover) {
        String shown = AntScreen.cut(font, text, width);
        graphics.drawString(font, shown, x, y, color, false);
        boolean over = mouseX >= x && mouseX < x + font.width(shown) && mouseY >= y - 1 && mouseY < y + 9;
        return !shown.equals(text) && over ? text : hover;
    }

    @Override
    public boolean mouseClicked(double eventX, double eventY, int eventButton) {
        if (eventButton == InputConstants.MOUSE_BUTTON_LEFT) {
            int left = left();
            int top = top();
            if (listBar.press(eventX, eventY)) {
                scroll[section] = listBar.offsetAt(eventY);
                return true;
            }
            if (info.press(eventX, eventY)) {
                return true;
            }
            for (int i = 0; i < SECTIONS.length; i++) {
                if (overSection(eventX, eventY, i)) {
                    section = i;
                    lastSection = i;
                    return true;
                }
            }
            if (eventX >= left + 7 && eventX < left + LIST_W - 2 && eventY >= top + LIST_Y - 1) {
                int row = (int) ((eventY - top - LIST_Y + 1) / 10);
                int[] list = shownEntries();
                if (row >= 0 && row < ROWS && scroll[section] + row < list.length) {
                    selected[section] = list[scroll[section] + row];
                    return true;
                }
            }
        }
        return super.mouseClicked(eventX, eventY, eventButton);
    }

    @Override
    public boolean mouseDragged(double eventX, double eventY, int eventButton, double dx, double dy) {
        if (listBar.dragging()) {
            scroll[section] = listBar.offsetAt(eventY);
            return true;
        }
        return info.drag(eventY) || super.mouseDragged(eventX, eventY, eventButton, dx, dy);
    }

    @Override
    public boolean mouseReleased(double eventX, double eventY, int eventButton) {
        listBar.release();
        info.release();
        return super.mouseReleased(eventX, eventY, eventButton);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollY) {
        // Over the page: scroll the page; over the list: scroll the list.
        if (x >= left() + LIST_W + 8) {
            info.scroll(scrollY);
        } else {
            scroll[section] = Math.max(0, scroll[section] - (int) Math.signum(scrollY));
        }
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
