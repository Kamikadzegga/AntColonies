package com.antcolonies.client.screen;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import com.antcolonies.AntColonies;
import com.antcolonies.client.ClientResearch;
import com.antcolonies.client.ClientSpecies;
import com.antcolonies.colony.breeding.Hybrid;
import com.antcolonies.colony.evolution.Evolution;
import com.antcolonies.colony.evolution.SpeciesMutation;
import com.antcolonies.colony.genetics.Mutation;
import com.antcolonies.colony.research.Knowledge;
import com.antcolonies.colony.research.Research;
import com.antcolonies.colony.research.Researches;
import com.antcolonies.colony.research.SpeciesOrigin;
import com.antcolonies.colony.species.Cost;
import com.antcolonies.colony.model.StructureKind;
import com.antcolonies.content.blockentity.WildNestBlockEntity;
import com.antcolonies.core.registry.ModBlocks;
import com.antcolonies.core.registry.ModDataMaps;
import com.antcolonies.core.registry.ModItems;
import com.antcolonies.colony.simulation.ColonySimulator;
import com.antcolonies.colony.species.AntSpecies;
import com.antcolonies.colony.species.Climate;
import com.antcolonies.colony.species.SpeciesOutput;
import com.antcolonies.content.item.Tooltips;
import com.antcolonies.content.recipe.CentrifugingRecipe;
import com.antcolonies.core.registry.ModRegistries;

import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.Util;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

/** A scrolling page of text and item icons: a species in full, or one of the Identification Book's how-to-play pages. */
public final class InfoPanel {
    static final int TITLE = 0xFF4FE3FF;
    static final int TEXT = 0xFFD8F2FF;
    static final int DIM = 0xFF7896A8;
    static final int GOOD = 0xFF6CF08A;
    static final int BAD = 0xFFFF6E6E;
    static final int ACCENT = 0xFFE07AFF;

    private interface Row {
        int height();

        void draw(GuiGraphics graphics, Font font, int x, int y, int w, List<Hover> hovers);
    }

    private record Hover(int x, int y, int w, int h, List<Component> lines) {}

    private record Text(FormattedCharSequence text, int color) implements Row {
        @Override
        public int height() {
            return 10;
        }

        @Override
        public void draw(GuiGraphics graphics, Font font, int x, int y, int w, List<Hover> hovers) {
            graphics.drawString(font, text, x, y, color, false);
        }
    }

    private record Gap(int height) implements Row {
        @Override
        public void draw(GuiGraphics graphics, Font font, int x, int y, int w, List<Hover> hovers) {
        }
    }

    /** A row of item icons, each with its own tooltip. An icon that stands for several items cycles through them, one a second. */
    private record Icons(List<List<ItemStack>> stacks, List<List<Component>> tips) implements Row {
        @Override
        public int height() {
            return 18;
        }

        @Override
        public void draw(GuiGraphics graphics, Font font, int x, int y, int w, List<Hover> hovers) {
            long second = Util.getMillis() / 1000;
            for (int i = 0; i < stacks.size(); i++) {
                List<ItemStack> family = stacks.get(i);
                graphics.renderItem(family.get((int) (second % family.size())), x + i * 18, y);
                hovers.add(new Hover(x + i * 18, y, 16, 16, tips.get(i)));
            }
        }
    }

    /** An item and a line beside it: a line too long is cut with "...", and its hover then starts with the whole line. */
    private record ItemLine(ItemStack stack, Component text, int color, List<Component> tip) implements Row {
        @Override
        public int height() {
            return 17;
        }

        @Override
        public void draw(GuiGraphics graphics, Font font, int x, int y, int w, List<Hover> hovers) {
            graphics.renderItem(stack, x, y);
            String full = text.getString();
            String shown = AntScreen.cut(font, full, w - 19);
            graphics.drawString(font, shown, x + 19, y + 4, color, false);
            hovers.add(new Hover(x, y, w, 16, shown.equals(full) ? tip : withFirst(Component.literal(full), tip)));
        }
    }

    /** A line of text cut to the page's width with "...", the whole of it (wrapped) on hover. */
    private static final class CutText implements Row {
        private final String text;
        private final int color;
        /** The cut line and its hover lines, made again only when the width changes: a long line costs much to cut. */
        private int cutWidth = Integer.MIN_VALUE;
        private String shown = "";
        private List<Component> lines = List.of();

        CutText(String text, int color) {
            this.text = text;
            this.color = color;
        }

        @Override
        public int height() {
            return 10;
        }

        @Override
        public void draw(GuiGraphics graphics, Font font, int x, int y, int w, List<Hover> hovers) {
            if (w != cutWidth) {
                cutWidth = w;
                shown = AntScreen.cut(font, text, w);
                List<Component> wrapped = new ArrayList<>();
                if (!shown.equals(text)) {
                    font.getSplitter().splitLines(text, 220, Style.EMPTY).forEach(part -> wrapped.add(Component.literal(part.getString())));
                }
                lines = wrapped;
            }
            graphics.drawString(font, shown, x, y, color, false);
            if (!lines.isEmpty()) {
                hovers.add(new Hover(x, y - 1, font.width(shown), 10, lines));
            }
        }
    }

    /** A wrapped line with a coloured mark on the first line of its entry: a colony's problem or note, coloured by how bad it is. */
    private record Marked(FormattedCharSequence text, int color, boolean first) implements Row {
        @Override
        public int height() {
            return 10;
        }

        @Override
        public void draw(GuiGraphics graphics, Font font, int x, int y, int w, List<Hover> hovers) {
            if (first) {
                graphics.fill(x, y - 1, x + 2, y + 8, color);
            }
            graphics.drawString(font, text, x + 5, y, color, false);
        }
    }

    /** A thin bar of how full something is, under the line it belongs to. */
    private record Bar(double fill, int color) implements Row {
        @Override
        public int height() {
            return 5;
        }

        @Override
        public void draw(GuiGraphics graphics, Font font, int x, int y, int w, List<Hover> hovers) {
            graphics.fill(x, y, x + w, y + 2, 0xFF06121A);
            graphics.fill(x, y, x + (int) Math.round(w * Mth.clamp(fill, 0, 1)), y + 2, color);
        }
    }

    /** A tooltip with {@code first} on top, unless it already starts with that text. */
    private static List<Component> withFirst(Component first, List<Component> tip) {
        if (!tip.isEmpty() && tip.get(0).getString().equals(first.getString())) {
            return tip;
        }
        List<Component> lines = new ArrayList<>(tip.size() + 1);
        lines.add(first);
        lines.addAll(tip);
        return lines;
    }

    private final List<Row> rows = new ArrayList<>();
    private final List<Hover> hovers = new ArrayList<>();
    private int scroll;
    private final ScrollBar bar = new ScrollBar();
    private int width = 100;
    private @Nullable Object shown;

    private void begin(Object what, int width) {
        if (!what.equals(shown)) {
            scroll = 0;
            shown = what;
        }
        // The text keeps clear of the scroll bar at the page's right edge.
        this.width = width - ScrollBar.WIDTH - 2;
        rows.clear();
    }

    private void text(Font font, Component text, int color) {
        for (FormattedCharSequence line : font.split(text, width)) {
            rows.add(new Text(line, color));
        }
    }

    private void icons(List<ItemStack> stacks, List<List<Component>> tips) {
        cyclingIcons(stacks.stream().map(List::of).toList(), tips);
    }

    private void cyclingIcons(List<List<ItemStack>> families, List<List<Component>> tips) {
        int perRow = Math.max(1, width / 18);
        for (int i = 0; i < families.size(); i += perRow) {
            rows.add(new Icons(families.subList(i, Math.min(families.size(), i + perRow)), tips.subList(i, Math.min(tips.size(), i + perRow))));
        }
    }

    private static final Pattern BLOCK_SUFFIX = Pattern.compile("_blocks?$");

    /** A climate's floor blocks in families: a family is the last word of the blocks' names, after dropping "block". */
    static Map<String, List<ItemStack>> floorFamilies(Climate climate) {
        Map<String, List<ItemStack>> families = new LinkedHashMap<>();
        for (Holder<Block> block : BuiltInRegistries.BLOCK.getTagOrEmpty(climate.floorTag())) {
            ItemStack stack = new ItemStack(block.value());
            if (stack.isEmpty()) {
                continue;
            }
            String name = BLOCK_SUFFIX.matcher(BuiltInRegistries.BLOCK.getKey(block.value()).getPath()).replaceAll("");
            families.computeIfAbsent(name.substring(name.lastIndexOf('_') + 1), key -> new ArrayList<>()).add(stack);
        }
        return families;
    }

    // --- What a species is ---

    /**
     * Everything about a species. In a Terrarium, {@code here} is whether its climate is right there and {@code floor} the
     * climate the block under it gives; both are null in the book.
     */
    public void species(Font font, ResourceLocation id, @Nullable AntSpecies data, @Nullable Boolean here, @Nullable Climate floor, int width) {
        begin(id, width);
        text(font, Tooltips.species(id), TITLE);
        if (data == null) {
            return;
        }
        text(font, Component.translatable("book.antcolonies.kind",
                Component.translatable("category.antcolonies." + data.category().getSerializedName()), data.tier(),
                Component.translatable("climate.antcolonies." + data.climate().getSerializedName())), DIM);
        SpeciesOrigin origin = SpeciesOrigin.of(ClientSpecies.registries(), id);
        text(font, Component.translatable(origin.translationKey()), originColor(origin));
        // Climate, and what fixes it.
        rows.add(new Gap(3));
        if (data.climate() == Climate.ANY) {
            text(font, Component.translatable("info.antcolonies.climate.any"), GOOD);
        } else {
            if (here != null) {
                text(font, Component.translatable(here ? "info.antcolonies.climate.right" : "info.antcolonies.climate.wrong"), here ? GOOD : BAD);
            }
            text(font, Component.translatable("info.antcolonies.climate.fix"), DIM);
            // One icon per family of blocks, cycling through its variants (all of them work).
            List<List<ItemStack>> families = new ArrayList<>();
            List<List<Component>> tips = new ArrayList<>();
            for (List<ItemStack> family : floorFamilies(data.climate()).values()) {
                families.add(family);
                List<Component> tip = new ArrayList<>();
                tip.add(family.get(0).getHoverName());
                if (family.size() > 1) {
                    tip.add(Component.translatable("info.antcolonies.climate.variants", family.size()).withStyle(ChatFormatting.AQUA));
                }
                tip.add(Component.translatable("info.antcolonies.climate.under").withStyle(ChatFormatting.GRAY));
                tips.add(tip);
            }
            cyclingIcons(families, tips);
            if (floor != null) {
                text(font, Component.translatable("info.antcolonies.climate.floor",
                        Component.translatable("climate.antcolonies." + floor.getSerializedName())), DIM);
            }
        }
        // Where it lives, then what it eats.
        rows.add(new Gap(3));
        whereToFind(font, id, data);
        rows.add(new Gap(3));
        String diet = data.needsSpecialFood() ? Component.translatable("book.antcolonies.diet_special", data.diet().specialKind()).getString()
                : Component.translatable("book.antcolonies.diet").getString();
        text(font, Component.literal(diet + String.format(Locale.ROOT, " (x%.2f)", data.diet().consumption())), DIM);
        if (data.needsSpecialFood()) {
            // The items that give its special food, each with its name.
            List<ItemStack> foods = specialFoodItems(data.diet().specialKind());
            List<List<Component>> tips = new ArrayList<>();
            for (ItemStack food : foods) {
                tips.add(List.of(food.getHoverName(), Component.translatable("book.antcolonies.special_food").withStyle(ChatFormatting.GRAY)));
            }
            icons(foods, tips);
        }
        // What its workers find, or what its farmers grow.
        rows.add(new Gap(3));
        if (data.makesLiquid()) {
            // What it gives at a Liquid Chamber, with the droplet itself and the fluid it becomes.
            text(font, Component.translatable(data.liquidOnly() ? "info.antcolonies.liquid" : "info.antcolonies.liquid.also"), TEXT);
            AntSpecies.Liquid liquid = data.liquid().orElse(null);
            if (liquid != null && liquid.available()) {
                ItemStack droplet = new ItemStack(liquid.dropletItem().get());
                Component fluid = liquid.fluidValue().get().getFluidType().getDescription();
                Component line = Component.translatable("info.antcolonies.liquid.makes", droplet.getHoverName());
                List<Component> tip = new ArrayList<>(List.of(droplet.getHoverName(),
                        Component.translatable("info.antcolonies.liquid.fluid", fluid).withStyle(ChatFormatting.GRAY)));
                var recipe = CentrifugingRecipe.find(Minecraft.getInstance().level, droplet);
                if (recipe != null) {
                    tip.add(Component.translatable("info.antcolonies.liquid.centrifuge", recipe.amount(),
                            recipe.fluid().getDisplayName(), recipe.energyCost()).withStyle(ChatFormatting.AQUA));
                }
                tip.add(Component.translatable("info.antcolonies.liquid.rate",
                        String.format(Locale.ROOT, "%.2f", liquid.rate())).withStyle(ChatFormatting.DARK_GRAY));
                rows.add(new ItemLine(droplet, line, ACCENT, tip));
            } else {
                text(font, Component.translatable("status.antcolonies.no_droplet"), BAD);
            }
        }
        if (!data.liquidOnly()) {
            outputs(font, data.production().outputs(), "info.antcolonies.finds");
        }
        if (data.canFarm()) {
            text(font, Component.translatable("info.antcolonies.farms", String.format(Locale.ROOT, "%.1f", data.farming().foodPerMinute())), TEXT);
            outputs(font, data.farming().harvest(), null);
        }
        // What hunters hunt at a Hunting Ground.
        if (data.canHunt()) {
            List<AntSpecies.Combat.Target> targets = data.combat().targets().isEmpty() ? ColonySimulator.DEFAULT_TARGETS : data.combat().targets();
            MutableComponent mobs = Component.empty();
            for (int i = 0; i < targets.size(); i++) {
                mobs.append(i == 0 ? Component.empty() : Component.literal(", ")).append(targets.get(i).entity().value().getDescription());
            }
            rows.add(new Gap(3));
            text(font, Component.translatable("info.antcolonies.hunts", mobs), TEXT);
        }
        // Evolutions into and out of it.
        var registries = ClientSpecies.registries();
        if (registries != null) {
            List<Holder.Reference<Evolution>> evolutions = ModRegistries.lookup(registries, ModRegistries.EVOLUTION)
                    .map(lookup -> lookup.listElements().toList()).orElse(List.of());
            boolean header = false;
            for (Holder.Reference<Evolution> entry : evolutions) {
                Evolution evolution = entry.value();
                boolean into = evolution.from().equals(id);
                if (!into && !evolution.to().equals(id)) {
                    continue;
                }
                if (!header) {
                    rows.add(new Gap(3));
                    text(font, Component.translatable("info.antcolonies.evolution"), TEXT);
                    header = true;
                }
                ItemStack item = Arrays.stream(evolution.item().getItems()).findFirst().orElse(ItemStack.EMPTY);
                Researches.Entry research = Researches.forSpecies(registries, evolution.to());
                if (research != null && !ClientResearch.view().knowsResearch(research.id())) {
                    // A species mutation nobody here has researched: it is there, but not named.
                    rows.add(new ItemLine(new ItemStack(ModItems.GENETIC_LAB.get()),
                            Component.translatable("info.antcolonies.mutation.unknown"), DIM,
                            List.of(Component.translatable("info.antcolonies.mutation.unknown"),
                                    ClientResearch.hint(research.id(), research.research()).copy().withStyle(ChatFormatting.GRAY),
                                    Component.translatable(research.research().tier().translationKey()).withStyle(ChatFormatting.DARK_AQUA))));
                    continue;
                }
                Component line = into ? Component.translatable("info.antcolonies.evolves_into", Tooltips.species(evolution.to()))
                        : Component.translatable("info.antcolonies.evolves_from", Tooltips.species(evolution.from()));
                List<Component> tip = new ArrayList<>(List.of(line));
                if (research != null) {
                    tip.add(Component.translatable("info.antcolonies.mutation.lab", evolution.labAmount(), item.getHoverName())
                            .withStyle(ChatFormatting.GRAY));
                    tip.add(Component.translatable("info.antcolonies.mutation.needs", evolution.minStage()).withStyle(ChatFormatting.GRAY));
                } else {
                    tip.add(Component.translatable("info.antcolonies.evolution.feed", item.getHoverName()).withStyle(ChatFormatting.GRAY));
                    tip.add(Component.translatable("info.antcolonies.evolution.needs", evolution.minStage(), evolution.minPopulation(),
                            Math.round(evolution.chance() * 100), evolution.guaranteedAfter()).withStyle(ChatFormatting.GRAY));
                }
                evolution.dimension().ifPresent(dimension -> tip.add(Component.translatable(research != null
                        ? "info.antcolonies.mutation.dimension" : "tooltip.antcolonies.species.evolves_in",
                        Tooltips.dimension(dimension)).withStyle(ChatFormatting.RED)));
                rows.add(new ItemLine(item, line, ACCENT, tip));
            }
        }
    }

    private void outputs(Font font, List<SpeciesOutput> outputs, @Nullable String header) {
        double total = outputs.stream().filter(SpeciesOutput::available).mapToDouble(o -> ColonySimulator.pickWeight(o, 1)).sum();
        List<ItemStack> stacks = new ArrayList<>();
        List<List<Component>> tips = new ArrayList<>();
        for (SpeciesOutput output : outputs) {
            ItemStack stack = output.available() ? output.create(output.count()) : ItemStack.EMPTY;
            if (stack.isEmpty()) {
                continue;
            }
            List<Component> tip = new ArrayList<>();
            tip.add(stack.getHoverName());
            double chance = total <= 0 ? 0 : ColonySimulator.pickWeight(output, 1) / total * 100;
            tip.add(Component.translatable("info.antcolonies.chance", chance >= 1 ? String.format(Locale.ROOT, "%.0f", chance)
                    : String.format(Locale.ROOT, "%.2f", chance)).withStyle(ChatFormatting.GRAY));
            if (output.minStage() > 1) {
                tip.add(Component.translatable("info.antcolonies.from_stage", output.minStage()).withStyle(ChatFormatting.GRAY));
            }
            if (output.special()) {
                tip.add(Component.translatable("info.antcolonies.signature").withStyle(ChatFormatting.LIGHT_PURPLE));
            }
            stacks.add(stack);
            tips.add(tip);
        }
        if (header != null) {
            text(font, Component.translatable(header), TEXT);
        }
        icons(stacks, tips);
    }

    // --- What is known, and what is not ---

    private static int originColor(SpeciesOrigin origin) {
        return switch (origin) {
            case NATURAL -> 0xFF7FD08A;
            case MODIFIED -> TITLE;
            case HYBRID -> ACCENT;
        };
    }

    /** The names of the biomes a species lives in, A to Z; empty when it is not wild or the tag is not known here. */
    static List<String> biomeNames(AntSpecies data) {
        var registries = ClientSpecies.registries();
        List<String> names = new ArrayList<>();
        if (data.spawn().isEmpty() || registries == null) {
            return names;
        }
        registries.lookupOrThrow(Registries.BIOME).get(data.spawn().get()).ifPresent(tag -> {
            for (Holder<Biome> biome : tag) {
                biome.unwrapKey().ifPresent(key -> names.add(Component.translatable(Util.makeDescriptionId("biome", key.location())).getString()));
            }
        });
        names.sort(String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    /** Where a species is found, in one line: the biomes of its spawn tag by name, or that it is not out in the wild. */
    static String wildIn(AntSpecies data) {
        if (data.spawn().isEmpty()) {
            return Component.translatable("book.antcolonies.not_wild").getString();
        }
        List<String> names = biomeNames(data);
        String biomes = names.isEmpty() ? data.spawn().get().location().getPath().replace('_', ' ') : String.join(", ", names);
        return Component.translatable("book.antcolonies.wild", biomes).getString();
    }

    /** The nest block a species lives in, or empty: species with no nest of their own move into others (nest dwellers). */
    static ItemStack nestBlock(ResourceLocation species) {
        if (!AntColonies.MODID.equals(species.getNamespace())) {
            return ItemStack.EMPTY;
        }
        var nest = ModBlocks.NESTS.get(species.getPath());
        return nest == null ? ItemStack.EMPTY : new ItemStack(nest.get());
    }

    /** A species that lives in any wild nest standing in its biomes. */
    static boolean nestDweller(ResourceLocation species) {
        return ModRegistries.lookup(ClientSpecies.registries(), ModRegistries.SPECIES)
                .flatMap(lookup -> lookup.get(WildNestBlockEntity.NEST_DWELLERS))
                .map(set -> set.stream().anyMatch(holder -> holder.unwrapKey().map(key -> key.location().equals(species)).orElse(false)))
                .orElse(false);
    }

    /** Where to find a wild species: its biomes (cut, whole on hover) and the nest it lives in; one line for any other. */
    private void whereToFind(Font font, ResourceLocation id, AntSpecies data) {
        if (data.spawn().isEmpty()) {
            text(font, Component.translatable("book.antcolonies.not_wild"), DIM);
            return;
        }
        text(font, Component.translatable("book.antcolonies.where"), TEXT);
        rows.add(new CutText(wildIn(data), DIM));
        ItemStack nest = nestBlock(id);
        if (!nest.isEmpty()) {
            rows.add(new ItemLine(nest, Component.translatable("book.antcolonies.nest_block", nest.getHoverName()), DIM,
                    List.of(nest.getHoverName(), Component.translatable("book.antcolonies.nest_block.hint").withStyle(ChatFormatting.GRAY))));
        } else if (nestDweller(id)) {
            text(font, Component.translatable("book.antcolonies.nest_dweller"), DIM);
        }
    }

    /** The items that give a kind of special food ("mineral", "crystal", "nether"), found once per panel. */
    List<ItemStack> specialFoodItems(String kind) {
        return specialFoods.computeIfAbsent(kind, key -> {
            List<ItemStack> list = new ArrayList<>();
            for (Item item : BuiltInRegistries.ITEM) {
                ModDataMaps.AntFood food = ModDataMaps.food(item);
                if (food != null && key.equals(food.specialKind()) && food.special() > 0) {
                    list.add(new ItemStack(item));
                }
            }
            return list;
        });
    }

    private final Map<String, List<ItemStack>> specialFoods = new HashMap<>();

    private static Component speciesOrUnknown(ResourceLocation species, Knowledge knowledge) {
        return knowledge.knowsSpecies(ClientSpecies.registries(), species) ? Tooltips.species(species) : Component.translatable("book.antcolonies.unknown.name");
    }

    /**
     * A species the reader has not met: what kind of thing it is and where to look, never its finds. A genetically
     * modified one whose mutation is researched is named, with how it is made.
     */
    public void unknownSpecies(Font font, ResourceLocation id, AntSpecies data, int width) {
        begin("unknown:" + id, width);
        var registries = ClientSpecies.registries();
        Knowledge knowledge = ClientResearch.view();
        SpeciesOrigin origin = SpeciesOrigin.of(registries, id);
        Researches.Entry research = Researches.forSpecies(registries, id);
        boolean researched = research != null && knowledge.knowsResearch(research.id());
        text(font, researched ? Tooltips.species(id) : Component.translatable("book.antcolonies.unknown.title"), researched ? TITLE : DIM);
        text(font, Component.translatable(origin.translationKey()), originColor(origin));
        rows.add(new Gap(3));
        switch (origin) {
            case NATURAL -> {
                text(font, Component.translatable("book.antcolonies.unknown.natural"), TEXT);
                rows.add(new Gap(2));
                whereToFind(font, id, data);
                evolvesFrom(font, id, knowledge);
            }
            case HYBRID -> {
                text(font, Component.translatable("book.antcolonies.unknown.hybrid"), TEXT);
                rows.add(new Gap(2));
                ModRegistries.lookup(registries, ModRegistries.HYBRID).ifPresent(lookup -> lookup.listElements().forEach(holder -> {
                    if (holder.value().result().equals(id)) {
                        text(font, Component.translatable("book.antcolonies.unknown.cross", speciesOrUnknown(holder.value().first(), knowledge),
                                speciesOrUnknown(holder.value().second(), knowledge)), DIM);
                    }
                }));
            }
            case MODIFIED -> {
                if (!researched) {
                    text(font, Component.translatable("book.antcolonies.unknown.modified"), TEXT);
                    rows.add(new Gap(2));
                    text(font, Component.translatable(research.research().tier().translationKey()), DIM);
                    text(font, ClientResearch.hint(research.id(), research.research()), DIM);
                } else {
                    text(font, Component.translatable("book.antcolonies.researched"), TEXT);
                    rows.add(new Gap(2));
                    mutationRows(font, id, knowledge);
                    rows.add(new Gap(3));
                    text(font, Component.translatable("book.antcolonies.researched.make"), DIM);
                }
            }
        }
    }

    /** The feeding evolutions into a species, as hints: the material is shown, the source only once it is known. */
    private void evolvesFrom(Font font, ResourceLocation id, Knowledge knowledge) {
        ModRegistries.lookup(ClientSpecies.registries(), ModRegistries.EVOLUTION).ifPresent(lookup -> lookup.listElements().forEach(holder -> {
            Evolution evolution = holder.value();
            if (evolution.to().equals(id)) {
                ItemStack item = Arrays.stream(evolution.item().getItems()).findFirst().orElse(ItemStack.EMPTY);
                Component line = Component.translatable("book.antcolonies.unknown.evolves", speciesOrUnknown(evolution.from(), knowledge));
                List<Component> tip = new ArrayList<>(List.of(line,
                        Component.translatable("info.antcolonies.evolution.feed", item.getHoverName()).withStyle(ChatFormatting.GRAY)));
                evolution.dimension().ifPresent(dimension -> tip.add(Component.translatable("tooltip.antcolonies.species.evolves_in",
                        Tooltips.dimension(dimension)).withStyle(ChatFormatting.RED)));
                rows.add(new ItemLine(item, line, DIM, tip));
            }
        }));
    }

    /** Every laboratory mutation into a species: its source, its material and what else it asks for. */
    private void mutationRows(Font font, ResourceLocation target, Knowledge knowledge) {
        var registries = ClientSpecies.registries();
        ModRegistries.lookup(registries, ModRegistries.EVOLUTION).ifPresent(lookup -> lookup.listElements().forEach(holder -> {
            Evolution evolution = holder.value();
            if (!evolution.to().equals(target)) {
                return;
            }
            ItemStack item = Arrays.stream(evolution.item().getItems()).findFirst().orElse(ItemStack.EMPTY);
            item.setCount(Math.min(item.getMaxStackSize(), evolution.labAmount()));
            Component line = Component.translatable("info.antcolonies.evolves_from", Tooltips.species(evolution.from()));
            List<Component> tip = new ArrayList<>(List.of(line,
                    Component.translatable("info.antcolonies.mutation.lab", evolution.labAmount(), item.getHoverName()).withStyle(ChatFormatting.GRAY),
                    Component.translatable("info.antcolonies.mutation.needs", evolution.minStage()).withStyle(ChatFormatting.GRAY)));
            evolution.dimension().ifPresent(dimension -> tip.add(Component.translatable("info.antcolonies.mutation.dimension",
                    Tooltips.dimension(dimension)).withStyle(ChatFormatting.RED)));
            tip.add(Component.translatable(knowledge.hasAnalysed(evolution.from()) ? "book.antcolonies.compatibility.analysed"
                    : "book.antcolonies.compatibility.not_analysed").withStyle(ChatFormatting.DARK_AQUA));
            rows.add(new ItemLine(item, line, ACCENT, tip));
        }));
    }

    /** One research entry: hidden behind its hint until its material is scanned, then what it unlocks and what that takes. */
    public void research(Font font, Researches.Entry entry, int width) {
        begin("research:" + entry.id(), width);
        var registries = ClientSpecies.registries();
        Knowledge knowledge = ClientResearch.view();
        Research research = entry.research();
        boolean known = knowledge.knowsResearch(entry.id());
        text(font, known ? research.title() : Component.translatable(research.unlocksSpecies() ? "book.antcolonies.research.unknown_species"
                : "book.antcolonies.research.unknown_gene"), known ? TITLE : DIM);
        text(font, Component.translatable(research.tier().translationKey()), DIM);
        List<ResourceLocation> waits = Researches.missing(research, knowledge);
        if (!known) {
            text(font, Component.translatable(waits.isEmpty() ? "book.antcolonies.research.undiscovered" : "book.antcolonies.research.locked"),
                    waits.isEmpty() ? DIM : BAD);
            rows.add(new Gap(3));
            text(font, ClientResearch.hint(entry.id(), research), TEXT);
            rows.add(new Gap(2));
            text(font, Component.translatable("book.antcolonies.research.how"), DIM);
            for (ResourceLocation wait : waits) {
                Researches.Entry needed = Researches.byId(registries, wait);
                boolean named = needed != null && knowledge.knowsResearch(wait);
                text(font, Component.translatable("book.antcolonies.research.first", named ? needed.research().title()
                        : Component.translatable("book.antcolonies.research.unknown_species")), BAD);
            }
            return;
        }
        boolean team = ClientResearch.owner(Knowledge.Kind.RESEARCH, entry.id()) == ClientResearch.Owner.TEAM;
        text(font, Component.translatable(team ? "book.antcolonies.research.team" : "book.antcolonies.research.personal"), team ? 0xFFFFD36A : GOOD);
        rows.add(new Gap(3));
        // The material that was scanned (every item of a tag, in turn).
        List<ItemStack> materials = Arrays.stream(research.material().getItems()).toList();
        if (!materials.isEmpty()) {
            text(font, Component.translatable("book.antcolonies.research.material"), TEXT);
            cyclingIcons(List.of(materials), List.of(List.of(materials.get(0).getHoverName())));
        }
        if (research.unlocksSpecies()) {
            ResourceLocation target = research.species().get();
            text(font, Component.translatable("book.antcolonies.research.unlocks", Tooltips.species(target)), TEXT);
            mutationRows(font, target, knowledge);
            rows.add(new Gap(3));
            text(font, Component.translatable("book.antcolonies.research.power", AntScreen.fe(research.energyCost())), DIM);
            if (research.catalysts().isEmpty()) {
                text(font, Component.translatable("book.antcolonies.research.catalyst",
                        Component.translatable("book.antcolonies.research.no_catalyst")), DIM);
            }
            for (Cost catalyst : research.catalysts()) {
                ItemStack stack = Arrays.stream(catalyst.ingredient().getItems()).findFirst().orElse(ItemStack.EMPTY);
                Component line = Component.translatable("book.antcolonies.research.catalyst", catalyst.count() + "x " + stack.getHoverName().getString());
                rows.add(new ItemLine(stack, line, DIM, List.of(stack.getHoverName())));
            }
            text(font, Component.translatable(knowledge.knowsSpecies(ClientSpecies.registries(), target) ? "book.antcolonies.research.complete"
                    : "book.antcolonies.researched.make"), knowledge.knowsSpecies(ClientSpecies.registries(), target) ? GOOD : DIM);
        } else {
            ResourceLocation id = research.mutation().get();
            text(font, Component.translatable("book.antcolonies.research.gene", Component.translatable(Mutation.translationKey(id))), TEXT);
            Mutation mutation = ModRegistries.lookup(registries, ModRegistries.MUTATION)
                    .flatMap(lookup -> lookup.get(ResourceKey.create(ModRegistries.MUTATION, id))).map(Holder::value).orElse(null);
            if (mutation != null && mutation.catalyst().isPresent()) {
                Cost catalyst = mutation.catalyst().get();
                ItemStack stack = Arrays.stream(catalyst.ingredient().getItems()).findFirst().orElse(ItemStack.EMPTY);
                Component line = Component.translatable("book.antcolonies.research.takes", catalyst.count() + "x " + stack.getHoverName().getString());
                rows.add(new ItemLine(stack, line, DIM, List.of(stack.getHoverName())));
            }
            rows.add(new Gap(2));
            text(font, Component.translatable("book.antcolonies.research.on_editing"), DIM);
        }
    }

    /** What the Queens of a species can become, and what each change still waits for. */
    public void compatibility(Font font, ResourceLocation species, int width) {
        begin("compatibility:" + species, width);
        var registries = ClientSpecies.registries();
        Knowledge knowledge = ClientResearch.view();
        text(font, Tooltips.species(species), TITLE);
        boolean analysed = knowledge.hasAnalysed(species);
        text(font, Component.translatable(analysed ? "book.antcolonies.compatibility.analysed" : "book.antcolonies.compatibility.not_analysed"),
                analysed ? GOOD : DIM);
        rows.add(new Gap(3));
        List<SpeciesMutation.Option> options = SpeciesMutation.options(registries, species);
        List<Evolution> natural = SpeciesMutation.natural(registries, species);
        if (!options.isEmpty()) {
            text(font, Component.translatable("book.antcolonies.compatibility.mutations"), TEXT);
        }
        for (SpeciesMutation.Option option : options) {
            Evolution evolution = option.evolution();
            boolean researched = knowledge.knowsResearch(option.research().id());
            if (!researched) {
                rows.add(new ItemLine(new ItemStack(ModItems.GENETIC_LAB.get()),
                        Component.translatable("info.antcolonies.mutation.unknown"), DIM,
                        List.of(Component.translatable("book.antcolonies.research.not_researched").withStyle(ChatFormatting.RED),
                                ClientResearch.hint(option.research().id(), option.research().research()).copy().withStyle(ChatFormatting.GRAY),
                                Component.translatable(option.research().research().tier().translationKey()).withStyle(ChatFormatting.DARK_AQUA))));
                continue;
            }
            ItemStack item = Arrays.stream(evolution.item().getItems()).findFirst().orElse(ItemStack.EMPTY);
            item.setCount(Math.min(item.getMaxStackSize(), evolution.labAmount()));
            Component line = Component.translatable("info.antcolonies.evolves_into", Tooltips.species(evolution.to()));
            List<Component> tip = new ArrayList<>(List.of(line,
                    Component.translatable("book.antcolonies.research.researched").withStyle(ChatFormatting.GREEN),
                    Component.translatable("info.antcolonies.mutation.lab", evolution.labAmount(), item.getHoverName()).withStyle(ChatFormatting.GRAY)));
            for (Cost catalyst : option.research().research().catalysts()) {
                ItemStack stack = Arrays.stream(catalyst.ingredient().getItems()).findFirst().orElse(ItemStack.EMPTY);
                tip.add(Component.literal(catalyst.count() + "x ").append(stack.getHoverName()).withStyle(ChatFormatting.GRAY));
            }
            tip.add(Component.literal(AntScreen.fe(option.research().research().energyCost())).withStyle(ChatFormatting.DARK_AQUA));
            // Whether a Queen is ready is only known once one has been analysed.
            tip.add(analysed ? Component.translatable("info.antcolonies.mutation.needs", evolution.minStage()).withStyle(ChatFormatting.YELLOW)
                    : Component.translatable("book.antcolonies.compatibility.scan").withStyle(ChatFormatting.DARK_GRAY));
            evolution.dimension().ifPresent(dimension -> tip.add(Component.translatable("info.antcolonies.mutation.dimension",
                    Tooltips.dimension(dimension)).withStyle(ChatFormatting.RED)));
            rows.add(new ItemLine(item, line, ACCENT, tip));
        }
        if (!natural.isEmpty()) {
            rows.add(new Gap(3));
            text(font, Component.translatable("book.antcolonies.compatibility.natural"), TEXT);
        }
        for (Evolution evolution : natural) {
            ItemStack item = Arrays.stream(evolution.item().getItems()).findFirst().orElse(ItemStack.EMPTY);
            Component line = Component.translatable("info.antcolonies.evolves_into", Tooltips.species(evolution.to()));
            List<Component> tip = new ArrayList<>(List.of(line,
                    Component.translatable("book.antcolonies.compatibility.natural_change").withStyle(ChatFormatting.GREEN),
                    Component.translatable("info.antcolonies.evolution.feed", item.getHoverName()).withStyle(ChatFormatting.GRAY),
                    Component.translatable("info.antcolonies.evolution.needs", evolution.minStage(), evolution.minPopulation(),
                            Math.round(evolution.chance() * 100), evolution.guaranteedAfter()).withStyle(ChatFormatting.GRAY)));
            evolution.dimension().ifPresent(dimension -> tip.add(Component.translatable("tooltip.antcolonies.species.evolves_in",
                    Tooltips.dimension(dimension)).withStyle(ChatFormatting.RED)));
            rows.add(new ItemLine(item, line, 0xFF7FD08A, tip));
        }
        // The crosses it takes part in: the partner is named once it is known.
        boolean header = false;
        for (Holder.Reference<Hybrid> holder : ModRegistries.lookup(registries, ModRegistries.HYBRID)
                .map(lookup -> lookup.listElements().toList()).orElse(List.of())) {
            Hybrid hybrid = holder.value();
            if (!hybrid.first().equals(species) && !hybrid.second().equals(species)) {
                continue;
            }
            if (!header) {
                rows.add(new Gap(3));
                text(font, Component.translatable("book.antcolonies.compatibility.hybrids"), TEXT);
                header = true;
            }
            ResourceLocation partner = hybrid.first().equals(species) ? hybrid.second() : hybrid.first();
            text(font, Component.translatable("book.antcolonies.compatibility.cross", speciesOrUnknown(partner, knowledge),
                    speciesOrUnknown(hybrid.result(), knowledge), Math.round(hybrid.chance() * 100),
                    String.format(Locale.ROOT, "%.1f", hybrid.minAverageLevel())), DIM);
        }
        if (options.isEmpty() && natural.isEmpty() && !header) {
            text(font, Component.translatable("book.antcolonies.compatibility.nothing"), DIM);
        }
    }

    /** What a species brings in: its finds with their shares, its harvest, its pace and what it is best at. */
    public void production(Font font, ResourceLocation id, AntSpecies data, int width) {
        begin("production:" + id, width);
        text(font, Tooltips.species(id), TITLE);
        text(font, Component.translatable("book.antcolonies.production.kind",
                Component.translatable("category.antcolonies." + data.category().getSerializedName())), DIM);
        rows.add(new Gap(3));
        if (data.makesLiquid()) {
            AntSpecies.Liquid liquid = data.liquid().orElse(null);
            if (liquid != null && liquid.available()) {
                ItemStack droplet = new ItemStack(liquid.dropletItem().get());
                Component line = Component.translatable("info.antcolonies.liquid.makes", droplet.getHoverName());
                rows.add(new ItemLine(droplet, line, ACCENT, List.of(droplet.getHoverName(),
                        Component.translatable("info.antcolonies.liquid.rate", String.format(Locale.ROOT, "%.2f", liquid.rate()))
                                .withStyle(ChatFormatting.GRAY))));
            } else {
                text(font, Component.translatable("status.antcolonies.no_droplet"), BAD);
            }
        }
        if (!data.liquidOnly()) {
            text(font, Component.translatable("book.antcolonies.production.rate", String.format(Locale.ROOT, "%.2f", data.production().rate())), TEXT);
            outputs(font, data.production().outputs(), "info.antcolonies.finds");
        }
        if (data.canFarm()) {
            rows.add(new Gap(3));
            text(font, Component.translatable("info.antcolonies.farms", String.format(Locale.ROOT, "%.1f", data.farming().foodPerMinute())), TEXT);
            outputs(font, data.farming().harvest(), null);
        }
        if (data.canHunt()) {
            List<AntSpecies.Combat.Target> targets = data.combat().targets().isEmpty() ? ColonySimulator.DEFAULT_TARGETS : data.combat().targets();
            MutableComponent mobs = Component.empty();
            for (int i = 0; i < targets.size(); i++) {
                mobs.append(i == 0 ? Component.empty() : Component.literal(", ")).append(targets.get(i).entity().value().getDescription());
            }
            rows.add(new Gap(3));
            text(font, Component.translatable("info.antcolonies.hunts", mobs), TEXT);
        }
        // Its unique finds, and the upgrades made for it.
        List<SpeciesOutput> unique = data.production().outputs().stream().filter(output -> output.special() && output.available()).toList();
        if (!unique.isEmpty()) {
            rows.add(new Gap(3));
            outputs(font, unique, "book.antcolonies.production.unique");
        }
        if (data.signature().isPresent()) {
            rows.add(new Gap(3));
            ItemStack signature = new ItemStack(data.signature().get());
            Component line = Component.translatable("book.antcolonies.production.upgrades");
            rows.add(new ItemLine(signature, line, TEXT, List.of(signature.getHoverName(),
                    Component.translatable("book.antcolonies.production.signature").withStyle(ChatFormatting.GRAY))));
            for (String kind : List.of("extraction", "processing", "efficiency")) {
                text(font, Component.literal(" ").append(Component.translatable("upgrade." + id.getNamespace() + "." + id.getPath() + "." + kind)), DIM);
            }
        }
    }

    /** A note for an empty section of the book. */
    public void note(Font font, String key, int width) {
        begin("note:" + key, width);
        text(font, Component.translatable(key), DIM);
    }

    // --- Free lists (the Formicarium's Detailed Overview) ---

    /** Starts a list of the rows below; its scroll stays while {@code key} does. */
    public void startList(Object key, int width) {
        begin(key, width);
    }

    /** A heading, with a little room above it when rows come before. */
    public void heading(Font font, Component text) {
        if (!rows.isEmpty()) {
            rows.add(new Gap(3));
        }
        text(font, text, TITLE);
    }

    /** A line of text, wrapped: nothing is cut. */
    public void line(Font font, Component text, int color) {
        text(font, text, color);
    }

    /** An entry with a coloured mark, wrapped and indented under its mark. */
    public void marked(Font font, Component text, int color) {
        boolean first = true;
        for (FormattedCharSequence line : font.split(text, width - 5)) {
            rows.add(new Marked(line, color, first));
            first = false;
        }
    }

    /** A thin bar of how full something is. */
    public void bar(double fill, int color) {
        rows.add(new Bar(fill, color));
    }

    /** Scrolls the list to a row (for the in-game showcase); it is kept within the list when drawn. */
    public void scrollTo(int row) {
        scroll = Math.max(0, row);
    }

    // --- How to play ---

    public void guide(Font font, String page, List<ItemStack> items, int width) {
        begin("guide:" + page, width);
        text(font, Component.translatable("guide.antcolonies." + page + ".title"), TITLE);
        rows.add(new Gap(3));
        if (!items.isEmpty()) {
            List<List<Component>> tips = new ArrayList<>();
            for (ItemStack stack : items) {
                tips.add(List.of(stack.getHoverName()));
            }
            icons(items, tips);
            rows.add(new Gap(2));
        }
        for (String paragraph : Component.translatable("guide.antcolonies." + page + ".text").getString().split("\n")) {
            text(font, Component.literal(paragraph), TEXT);
            rows.add(new Gap(4));
        }
        if (page.equals(TREE_PAGE)) {
            speciesTree(font);
        }
    }

    // --- The Species Tree page ---

    /** The guide page that draws the species tree under its text. */
    static final String TREE_PAGE = "tree";
    private static final int TREE_STEP = 9;
    private static final int TREE_DEPTH = 8;
    private static final int TREE_LINE = 0xFF33495A;

    /** One way to a species: from what, how (feeding, the laboratory, a cross), the icon that says so and the hover. */
    private record Branch(ResourceLocation species, ItemStack how, List<Component> tip) {}

    /** One species in the tree: its depth, the ancestors' lines running past it, how it is come by (an icon) and its name. */
    private record TreeRow(int depth, boolean[] lines, boolean last, ItemStack how, int chip, boolean met, boolean named, String name,
                           int color, List<Component> tip) implements Row {
        @Override
        public int height() {
            return 10;
        }

        @Override
        public void draw(GuiGraphics graphics, Font font, int x, int y, int w, List<Hover> hovers) {
            // Plain grey lines, stopping short of the icons and the names.
            for (int d = 0; d < depth - 1; d++) {
                if (lines[d]) {
                    graphics.fill(x + d * TREE_STEP + 3, y, x + d * TREE_STEP + 4, y + 10, TREE_LINE);
                }
            }
            int cx = x + depth * TREE_STEP;
            if (depth > 0) {
                int lx = x + (depth - 1) * TREE_STEP + 3;
                graphics.fill(lx, y, lx + 1, last ? y + 5 : y + 10, TREE_LINE);
                graphics.fill(lx + 1, y + 4, cx - 1, y + 5, TREE_LINE);
            }
            if (!how.isEmpty()) {
                graphics.pose().pushPose();
                graphics.pose().translate(cx, y, 0);
                graphics.pose().scale(0.5F, 0.5F, 1);
                graphics.renderItem(how, 0, 0);
                graphics.pose().popPose();
                cx += 9;
            }
            if (met) {
                graphics.fill(cx, y + 1, cx + 6, y + 7, chip);
            } else {
                // A silhouette, as in the book's list: an empty chip, lit at the edge once its mutation is researched.
                graphics.fill(cx, y + 1, cx + 6, y + 7, named ? 0xFF4FE3FF : 0xFF2B4A5A);
                graphics.fill(cx + 1, y + 2, cx + 5, y + 6, 0xFF0A1A24);
            }
            String shown = AntScreen.cut(font, name, x + w - (cx + 8));
            graphics.drawString(font, shown, cx + 8, y, color, false);
            hovers.add(new Hover(x + depth * TREE_STEP, y - 1, w - depth * TREE_STEP, 10, tip));
        }
    }

    /** Whether the reader may see a species' name: met (or wild), or its mutation researched. */
    private static boolean named(ResourceLocation species, Knowledge knowledge) {
        var registries = ClientSpecies.registries();
        if (knowledge.knowsSpecies(registries, species)) {
            return true;
        }
        Researches.Entry research = Researches.forSpecies(registries, species);
        return research != null && knowledge.knowsResearch(research.id());
    }

    private static Component nameOf(ResourceLocation species, Knowledge knowledge) {
        return named(species, knowledge) ? Tooltips.species(species) : Component.translatable("book.antcolonies.unknown.name");
    }

    /** Wild species at the roots, A to Z, and under each what it becomes; a species' branches are shown once, the rest come last. */
    private void speciesTree(Font font) {
        var registries = ClientSpecies.registries();
        Knowledge knowledge = ClientResearch.view();
        Map<ResourceLocation, List<Branch>> children = new HashMap<>();
        ModRegistries.lookup(registries, ModRegistries.EVOLUTION).ifPresent(lookup -> lookup.listElements().forEach(holder -> {
            Evolution evolution = holder.value();
            if (ModRegistries.species(registries, evolution.to()) == null) {
                return;
            }
            ItemStack item = Arrays.stream(evolution.item().getItems()).findFirst().orElse(ItemStack.EMPTY);
            Researches.Entry research = Researches.forSpecies(registries, evolution.to());
            List<Component> tip = new ArrayList<>();
            tip.add(nameOf(evolution.to(), knowledge));
            tip.add(Component.translatable("info.antcolonies.evolves_from", nameOf(evolution.from(), knowledge)).withStyle(ChatFormatting.GRAY));
            if (research == null) {
                tip.add(Component.translatable("info.antcolonies.evolution.feed", item.getHoverName()).withStyle(ChatFormatting.GRAY));
                tip.add(Component.translatable("info.antcolonies.evolution.needs", evolution.minStage(), evolution.minPopulation(),
                        Math.round(evolution.chance() * 100), evolution.guaranteedAfter()).withStyle(ChatFormatting.DARK_GRAY));
            } else if (knowledge.knowsResearch(research.id())) {
                tip.add(Component.translatable("info.antcolonies.mutation.lab", evolution.labAmount(), item.getHoverName()).withStyle(ChatFormatting.GRAY));
                tip.add(Component.translatable("info.antcolonies.mutation.needs", evolution.minStage()).withStyle(ChatFormatting.DARK_GRAY));
            } else {
                tip.add(Component.translatable("info.antcolonies.mutation.unknown").withStyle(ChatFormatting.GRAY));
                tip.add(ClientResearch.hint(research.id(), research.research()).copy().withStyle(ChatFormatting.DARK_GRAY));
            }
            evolution.dimension().ifPresent(dimension -> tip.add(Component.translatable(research != null
                    ? "info.antcolonies.mutation.dimension" : "tooltip.antcolonies.species.evolves_in", Tooltips.dimension(dimension))
                    .withStyle(ChatFormatting.RED)));
            ItemStack how = research == null ? item : new ItemStack(ModItems.GENETIC_LAB.get());
            children.computeIfAbsent(evolution.from(), key -> new ArrayList<>()).add(new Branch(evolution.to(), how, tip));
        }));
        ItemStack chamber = new ItemStack(ModBlocks.STRUCTURES.get(StructureKind.QUEEN_CHAMBER).get());
        ModRegistries.lookup(registries, ModRegistries.HYBRID).ifPresent(lookup -> lookup.listElements().forEach(holder -> {
            Hybrid hybrid = holder.value();
            if (ModRegistries.species(registries, hybrid.result()) == null) {
                return;
            }
            List<Component> tip = List.of(nameOf(hybrid.result(), knowledge),
                    Component.translatable("origin.antcolonies.hybrid").withStyle(ChatFormatting.GRAY),
                    Component.translatable("book.antcolonies.unknown.cross", nameOf(hybrid.first(), knowledge), nameOf(hybrid.second(), knowledge))
                            .withStyle(ChatFormatting.GRAY));
            children.computeIfAbsent(hybrid.first(), key -> new ArrayList<>()).add(new Branch(hybrid.result(), chamber, tip));
            if (!hybrid.second().equals(hybrid.first())) {
                children.computeIfAbsent(hybrid.second(), key -> new ArrayList<>()).add(new Branch(hybrid.result(), chamber, tip));
            }
        }));
        // Feeding first, then the laboratory, then crosses; in each, by id (an unknown species' place gives nothing away).
        for (List<Branch> list : children.values()) {
            list.sort(Comparator.<Branch, Integer>comparing(branch -> branch.how().is(chamber.getItem()) ? 2
                    : branch.how().is(ModItems.GENETIC_LAB.get()) ? 1 : 0).thenComparing(branch -> branch.species().toString()));
        }
        List<Holder.Reference<AntSpecies>> all = new ArrayList<>(ClientSpecies.all());
        all.sort(Comparator.comparing(entry -> Tooltips.species(entry.key().location()).getString(), String.CASE_INSENSITIVE_ORDER));
        Set<ResourceLocation> placed = new HashSet<>();
        rows.add(new Gap(2));
        for (Holder.Reference<AntSpecies> entry : all) {
            if (entry.value().spawn().isPresent()) {
                ResourceLocation id = entry.key().location();
                List<Component> tip = List.of(nameOf(id, knowledge), Component.literal(wildIn(entry.value())).withStyle(ChatFormatting.GRAY));
                treeRow(id, ItemStack.EMPTY, tip, 0, new boolean[TREE_DEPTH], true, children, placed, knowledge);
            }
        }
        boolean header = false;
        for (Holder.Reference<AntSpecies> entry : all) {
            ResourceLocation id = entry.key().location();
            if (placed.contains(id)) {
                continue;
            }
            if (!header) {
                rows.add(new Gap(4));
                text(font, Component.translatable("book.antcolonies.tree.other"), DIM);
                header = true;
            }
            List<Component> tip = List.of(nameOf(id, knowledge), Component.translatable(SpeciesOrigin.of(registries, id).translationKey())
                    .withStyle(ChatFormatting.GRAY));
            treeRow(id, ItemStack.EMPTY, tip, 0, new boolean[TREE_DEPTH], true, children, placed, knowledge);
        }
    }

    private void treeRow(ResourceLocation id, ItemStack how, List<Component> tip, int depth, boolean[] lines, boolean last,
                         Map<ResourceLocation, List<Branch>> children, Set<ResourceLocation> placed, Knowledge knowledge) {
        boolean again = !placed.add(id);
        boolean named = named(id, knowledge);
        boolean met = knowledge.knowsSpecies(ClientSpecies.registries(), id);
        AntSpecies data = ClientSpecies.get(id);
        int chip = data == null ? 0xFF2B4A5A : 0xFF000000 | data.look().gaster();
        List<Branch> next = again || depth >= TREE_DEPTH - 1 ? List.of() : children.getOrDefault(id, List.of());
        List<Component> hover = again && !children.getOrDefault(id, List.of()).isEmpty()
                ? withLast(tip, Component.translatable("book.antcolonies.tree.again").withStyle(ChatFormatting.DARK_GRAY)) : tip;
        rows.add(new TreeRow(depth, lines.clone(), last, how, chip, met, named, nameOf(id, knowledge).getString(),
                !named ? DIM : met ? TEXT : TITLE, hover));
        for (int i = 0; i < next.size(); i++) {
            Branch branch = next.get(i);
            boolean[] below = lines.clone();
            if (depth > 0) {
                below[depth - 1] = !last;
            }
            treeRow(branch.species(), branch.how(), branch.tip(), depth + 1, below, i == next.size() - 1, children, placed, knowledge);
        }
    }

    private static List<Component> withLast(List<Component> tip, Component last) {
        List<Component> lines = new ArrayList<>(tip);
        lines.add(last);
        return lines;
    }

    // --- Drawing ---

    public void draw(GuiGraphics graphics, Font font, int x, int y, int h) {
        hovers.clear();
        shownHeight = h;
        scroll = Mth.clamp(scroll, 0, maxScroll());
        int top = y;
        for (int i = scroll; i < rows.size(); i++) {
            Row row = rows.get(i);
            if (y + row.height() > top + h) {
                break;
            }
            row.draw(graphics, font, x, y, width, hovers);
            y += row.height();
        }
        // A scroll bar in the margin kept free on the right, while the page is longer than its box.
        int total = 0;
        for (Row row : rows) {
            total += row.height();
        }
        bar.draw(graphics, x + width + 2, top, h, scroll, maxScroll(), total == 0 ? 1 : h / (double) total, -1, -1);
    }

    /** A click: true when it took hold of the scroll bar. */
    public boolean press(double mouseX, double mouseY) {
        if (bar.press(mouseX, mouseY)) {
            scroll = bar.offsetAt(mouseY);
            return true;
        }
        return false;
    }

    /** The mouse moved with its button down: true while it is dragging the scroll bar. */
    public boolean drag(double mouseY) {
        if (bar.dragging()) {
            scroll = bar.offsetAt(mouseY);
            return true;
        }
        return false;
    }

    public void release() {
        bar.release();
    }

    /** The box's height as last drawn (until then, any row can be the top one). */
    private int shownHeight = Integer.MAX_VALUE;

    /** The furthest row the page scrolls to: the one from which the last rows just fill the box, never past the end. */
    private int maxScroll() {
        if (shownHeight == Integer.MAX_VALUE) {
            return Math.max(0, rows.size() - 1);
        }
        int used = 0;
        for (int i = rows.size() - 1; i >= 0; i--) {
            used += rows.get(i).height();
            if (used > shownHeight) {
                return Math.min(i + 1, rows.size() - 1);
            }
        }
        return 0;
    }


    /** Rows a notch of the mouse wheel moves the page: a few at a time, as long pages like the Species Tree need. */
    private static final int ROWS_PER_NOTCH = 3;

    public boolean scroll(double amount) {
        int before = scroll;
        scroll = Mth.clamp(scroll - (int) Math.signum(amount) * ROWS_PER_NOTCH, 0, maxScroll());
        return scroll != before;
    }

    public @Nullable List<Component> hover(double mouseX, double mouseY) {
        for (Hover hover : hovers) {
            if (mouseX >= hover.x() && mouseX < hover.x() + hover.w() && mouseY >= hover.y() && mouseY < hover.y() + hover.h()) {
                return hover.lines();
            }
        }
        return null;
    }
}
