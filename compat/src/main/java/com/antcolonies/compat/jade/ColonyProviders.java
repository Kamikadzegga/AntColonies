package com.antcolonies.compat.jade;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import com.antcolonies.AntColonies;
import com.antcolonies.colony.liquid.LiquidKind;
import com.antcolonies.colony.liquid.LiquidKinds;
import com.antcolonies.colony.model.ForagingMode;
import com.antcolonies.colony.model.StructureKind;
import com.antcolonies.colony.network.ConnectorNote;
import com.antcolonies.content.blockentity.CentrifugeBlockEntity;
import com.antcolonies.content.blockentity.DecorBlockEntity;
import com.antcolonies.content.blockentity.GeneratorBlockEntity;
import com.antcolonies.content.blockentity.GeneticLabBlockEntity;
import com.antcolonies.content.blockentity.HomeNestBlockEntity;
import com.antcolonies.content.blockentity.StructureBlockEntity;
import com.antcolonies.content.blockentity.TerrariumBlockEntity;
import com.antcolonies.content.blockentity.WildNestBlockEntity;
import com.antcolonies.colony.model.Colony;
import com.antcolonies.colony.model.ColonyStatus;
import com.antcolonies.colony.genetics.Trait;
import com.antcolonies.content.item.Tooltips;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import com.antcolonies.content.block.WildNestBlock;
import com.antcolonies.companion.CompanionData;
import com.antcolonies.companion.Companions;
import com.antcolonies.content.entity.WildAnt;
import net.minecraft.world.item.DyeColor;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.EntityAccessor;
import snownee.jade.api.IEntityComponentProvider;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;
import org.jspecify.annotations.Nullable;

/** The Jade providers: for each block a server half (the numbers) and a client half (the lines), sharing one id. */
final class ColonyProviders {
    static final Server TERRARIUM_DATA = new Server("terrarium") {
        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            if (!(accessor.getBlockEntity() instanceof TerrariumBlockEntity terrarium)) {
                return;
            }
            Colony colony = terrarium.colony();
            data.putBoolean("queen", colony.hasQueen());
            data.putString("species", colony.species().toString());
            data.putInt("stage", colony.stage());
            data.putLong("adults", colony.adults());
            data.putLong("housing", colony.stats().adultCapacity());
            double capacity = colony.stats().foodCapacity();
            data.putInt("food", capacity <= 0 ? 0 : (int) Math.round(Math.min(1, colony.food() / capacity) * 100));
            // The feed slot's own note too, as the Formicarium's screen shows it.
            data.putInt("status", colony.status() | terrarium.feedStatus());
        }

    };

    static final Client TERRARIUM = new Client("terrarium") {
        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            CompoundTag data = accessor.getServerData();
            if (!data.contains("stage")) {
                return;
            }
            if (!data.getBooleanOr("queen", false)) {
                tooltip.add(Component.translatable("status.antcolonies.no_queen").withStyle(ChatFormatting.RED));
                return;
            }
            Identifier species = Identifier.tryParse(data.getStringOr("species", ""));
            if (species != null) {
                tooltip.add(Tooltips.species(species).append(" · ")
                        .append(Component.translatable("gui.antcolonies.stage", data.getIntOr("stage", 1))));
            }
            tooltip.add(Component.translatable("gui.antcolonies.housing", number(data.getLongOr("adults", 0)), number(data.getLongOr("housing", 0)))
                    .withStyle(ChatFormatting.GRAY));
            int food = data.getIntOr("food", 0);
            tooltip.add(Component.translatable("jade.antcolonies.food", food)
                    .withStyle(food < 10 ? ChatFormatting.RED : food < 30 ? ChatFormatting.GOLD : ChatFormatting.GRAY));
            statuses(tooltip, data.getIntOr("status", 0), true, species);
        }
    };

    static final Server STRUCTURE_DATA = new Server("structure") {
        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            if (!(accessor.getBlockEntity() instanceof StructureBlockEntity structure)) {
                return;
            }
            data.putBoolean("linked", structure.isLinked());
            data.putBoolean("job", structure.kind().job().any());
            data.putInt("assigned", structure.assigned());
            data.putBoolean("contested", structure.isContested());
            data.putInt("capacity", structure.capacity());
            data.putDouble("rate", structure.rate());
            data.putInt("status", structure.siteStatus() | structure.rearingStatus());
            if (structure.kind() == StructureKind.FORAGING_SITE) {
                data.putInt("mode", structure.mode().ordinal());
            }
            if (structure.kind().expedition()) {
                // Active (ants out through the portal), or which ants it needs.
                data.putBoolean("expedition", true);
            }
            if (structure.kind() == StructureKind.LIQUID_CHAMBER) {
                data.putBoolean("liquid", true);
            }
            var connector = structure.connector();
            if (connector != null) {
                data.putInt("channel", connector.channel);
                data.putInt("food_mode", connector.foodMode);
                data.putInt("item_mode", connector.itemMode);
                data.putInt("members", connector.members);
                data.putDouble("food_in", connector.foodIn);
                data.putDouble("food_out", connector.foodOut);
                data.putDouble("items_in", connector.itemsIn);
                data.putDouble("items_out", connector.itemsOut);
                data.putInt("food_note", connector.foodNote.ordinal());
                data.putInt("item_note", connector.itemNote.ordinal());
            }
        }

    };

    static final Client STRUCTURE = new Client("structure") {
        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            CompoundTag data = accessor.getServerData();
            if (!data.contains("linked")) {
                return;
            }
            if (!data.getBooleanOr("linked", false)) {
                tooltip.add(Component.translatable(data.getBooleanOr("contested", false) ? "gui.antcolonies.contested"
                        : "status.antcolonies.missing_connection").withStyle(ChatFormatting.RED));
                return;
            }
            if (data.contains("channel")) {
                // A Colony Connector: its channel, what it does with food and with items and why, what it moved.
                tooltip.add(Component.translatable("gui.antcolonies.network.channel", Component.translatable("color.minecraft."
                        + DyeColor.byId(data.getIntOr("channel", 0)).getName())).withStyle(ChatFormatting.GRAY));
                String[] foodModes = {"off", "supply", "request"};
                String[] itemModes = {"off", "send", "receive"};
                int foodMode = Math.clamp(data.getIntOr("food_mode", 0), 0, 2);
                int itemMode = Math.clamp(data.getIntOr("item_mode", 0), 0, 2);
                // What moved a minute: a short line each for food and items (not one line as wide as the screen).
                tooltip.add(connectorLine("food", foodModes[foodMode], foodMode, data.getIntOr("food_note", 0)));
                if (foodMode != 0) {
                    tooltip.add(Component.translatable("gui.antcolonies.network.flow", rate(data.getDoubleOr("food_in", 0)),
                            rate(data.getDoubleOr("food_out", 0))).withStyle(ChatFormatting.GRAY));
                }
                tooltip.add(connectorLine("items", itemModes[itemMode], itemMode, data.getIntOr("item_note", 0)));
                if (itemMode != 0) {
                    tooltip.add(Component.translatable("gui.antcolonies.network.item_flow", rate(data.getDoubleOr("items_in", 0)),
                            rate(data.getDoubleOr("items_out", 0))).withStyle(ChatFormatting.GRAY));
                }
                tooltip.add(Component.translatable("gui.antcolonies.connector.colonies", data.getIntOr("members", 0)).withStyle(ChatFormatting.GRAY));
            }
            if (data.contains("mode")) {
                tooltip.add(Component.translatable(ForagingMode.byId(data.getIntOr("mode", 0)).translationKey())
                        .withStyle(ChatFormatting.AQUA));
            }
            if (data.getBooleanOr("expedition", false)) {
                boolean active = data.getIntOr("assigned", 0) > 0;
                tooltip.add(Component.translatable(active ? "jade.antcolonies.expedition.active" : "jade.antcolonies.expedition.idle")
                        .withStyle(active ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.DARK_GRAY));
            }
            if (data.getBooleanOr("job", false)) {
                tooltip.add(Component.translatable("gui.antcolonies.job_workers", data.getIntOr("assigned", 0), data.getIntOr("capacity", 0))
                        .withStyle(ChatFormatting.GRAY));
                double rate = data.getDoubleOr("rate", 0);
                if (rate > 0) {
                    tooltip.add(Component.translatable(data.getBooleanOr("liquid", false) ? "gui.antcolonies.site.droplet_rate"
                            : "gui.antcolonies.site.rate", rate(rate)).withStyle(ChatFormatting.GRAY));
                }
            }
            statuses(tooltip, data.getIntOr("status", 0), false, null);
        }
    };

    static final Server DECOR_DATA = new Server("decor") {
        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            if (!(accessor.getBlockEntity() instanceof DecorBlockEntity decor)) {
                return;
            }
            BlockPos home = decor.terrarium();
            data.putBoolean("linked", home != null);
            if (home != null && accessor.getLevel().getBlockEntity(home) instanceof TerrariumBlockEntity terrarium && terrarium.colony().hasQueen()) {
                data.putString("species", terrarium.colony().species().toString());
            }
        }
    };

    /** A decorative block: its colony, and nothing else (it does nothing else). */
    static final Client DECOR = new Client("decor") {
        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            CompoundTag data = accessor.getServerData();
            if (!data.contains("linked")) {
                return;
            }
            if (!data.getBooleanOr("linked", false)) {
                tooltip.add(Component.translatable("status.antcolonies.missing_connection").withStyle(ChatFormatting.RED));
                return;
            }
            Identifier species = Identifier.tryParse(data.getStringOr("species", ""));
            tooltip.add((species == null ? Component.translatable("jade.antcolonies.decor.colony")
                    : Component.translatable("jade.antcolonies.decor.species", Tooltips.species(species))).withStyle(ChatFormatting.GRAY));
        }
    };

    static final Server MACHINE_DATA = new Server("machine") {
        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            if (accessor.getBlockEntity() instanceof GeneratorBlockEntity generator) {
                data.putInt("energy", generator.energy());
                data.putInt("capacity", GeneratorBlockEntity.capacity());
                data.putInt("output", generator.data().get(GeneratorBlockEntity.DATA_OUTPUT));
            } else if (accessor.getBlockEntity() instanceof GeneticLabBlockEntity lab) {
                var labData = lab.data();
                data.putInt("energy", labData.get(GeneticLabBlockEntity.DATA_ENERGY));
                data.putInt("capacity", GeneticLabBlockEntity.energyCapacity());
                GeneticLabBlockEntity.Operation operation = GeneticLabBlockEntity.Operation.byId(labData.get(GeneticLabBlockEntity.DATA_OPERATION));
                if (operation != GeneticLabBlockEntity.Operation.NONE) {
                    data.putString("operation", operation.name().toLowerCase(Locale.ROOT));
                    data.putInt("trait", labData.get(GeneticLabBlockEntity.DATA_TRAIT));
                    data.putString("subject", lab.workingOnKey(accessor.getLevel().registryAccess()));
                    int time = Math.max(1, labData.get(GeneticLabBlockEntity.DATA_TIME));
                    data.putInt("progress",
                            (int) Math.round(Math.clamp(labData.get(GeneticLabBlockEntity.DATA_PROGRESS) / (double) time, 0, 1) * 100));
                }
            } else if (accessor.getBlockEntity() instanceof CentrifugeBlockEntity centrifuge) {
                // What it is doing, and what its tank holds (Jade draws the FE bar itself).
                data.putInt("energy", centrifuge.energy());
                data.putInt("centrifuge", centrifuge.status().ordinal());
                var fluid = centrifuge.fluid();
                data.putInt("fluid", fluid.isEmpty() ? -1 : BuiltInRegistries.FLUID.getId(fluid.getFluid()));
                data.putInt("amount", fluid.getAmount());
                data.putInt("tank", centrifuge.tankCapacity());
                data.putInt("making", centrifuge.data().get(CentrifugeBlockEntity.DATA_MAKING));
            }
        }

    };

    static final Client MACHINE = new Client("machine") {
        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            CompoundTag data = accessor.getServerData();
            if (!data.contains("energy")) {
                return;
            }
            if (data.contains("centrifuge")) {
                // A Droplet Centrifuge: what it is doing, and its tank.
                var status = CentrifugeBlockEntity.Status.byId(data.getIntOr("centrifuge", 0));
                var making = CentrifugeBlockEntity.fluidById(data.getIntOr("making", -1));
                var held = CentrifugeBlockEntity.fluidById(data.getIntOr("fluid", -1));
                Component line = switch (status) {
                    case WORKING -> Component.translatable(status.translationKey(), making.getFluidType().getDescription());
                    case BLOCKED -> Component.translatable(status.translationKey(), held.getFluidType().getDescription());
                    default -> Component.translatable(status.translationKey());
                };
                tooltip.add(line.copy().withStyle(status == CentrifugeBlockEntity.Status.WORKING
                        ? ChatFormatting.GREEN
                        : status == CentrifugeBlockEntity.Status.IDLE ? ChatFormatting.GRAY
                        : ChatFormatting.GOLD));
                // (Jade draws the tank and the FE store itself, from the block's fluid and energy handlers.)
                return;
            }
            // Jade draws the energy bar itself (from the energy capability).
            int output = data.getIntOr("output", 0);
            if (output > 0) {
                tooltip.add(Component.translatable("gui.antcolonies.generator.making", output).withStyle(ChatFormatting.GREEN));
            }
            String operation = data.getStringOr("operation", "");
            if (!operation.isEmpty()) {
                Trait[] traits = Trait.values();
                int trait = Math.clamp(data.getIntOr("trait", 0), 0, traits.length - 1);
                // What it works on: a trait, or the species or gene the server names.
                String subject = data.getStringOr("subject", traits[trait].translationKey());
                tooltip.add(Component.translatable("gui.antcolonies.lab.working." + operation, Component.translatable(subject),
                        data.getIntOr("progress", 0)).withStyle(ChatFormatting.AQUA));
            }
        }
    };

    /** A wild ant: its species, caste and what the species is like (all known on the client: no server half). */
    static final IEntityComponentProvider WILD_ANT = new IEntityComponentProvider() {
        @Override
        public void appendTooltip(ITooltip tooltip, EntityAccessor accessor, IPluginConfig config) {
            if (!(accessor.getEntity() instanceof WildAnt ant)) {
                return;
            }
            tooltip.add(Tooltips.species(ant.species()).append(" · ")
                    .append(Component.translatable("caste.antcolonies." + ant.caste().getSerializedName())));
            if (ant.rank() != WildAnt.Rank.NORMAL) {
                tooltip.add(Component.translatable("jade.antcolonies.rank."
                        + ant.rank().name().toLowerCase(Locale.ROOT)).withStyle(ChatFormatting.GOLD));
            }
            CompanionData companion = Companions.get(ant);
            if (companion != null) {
                // A companion is somebody: its level and whose it is, not what its kind is good for.
                tooltip.add(Component.translatable("jade.antcolonies.companion", companion.level(),
                        companion.owner().map(CompanionData.Owner::name).orElse("?")).withStyle(ChatFormatting.GREEN));
                return;
            }
            Tooltips.speciesFacts(accessor.getLevel().registryAccess(), ant.species(), tooltip::add, false);
            tooltip.add(Component.translatable("jade.antcolonies.catch").withStyle(ChatFormatting.DARK_GRAY));
        }

        @Override
        public Identifier getUid() {
            return AntColonies.id("wild_ant");
        }
    };

    static final Server NEST_DATA = new Server("wild_nest") {
        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            if (accessor.getBlockEntity() instanceof HomeNestBlockEntity home) {
                data.putInt("inside", home.inside());
                data.putInt("out", home.out());
                int stored = 0;
                for (int slot = 0; slot < home.getContainerSize(); slot++) {
                    stored += home.getItem(slot).getCount();
                }
                data.putInt("stored", stored);
            } else if (accessor.getBlockEntity() instanceof WildNestBlockEntity wild && accessor.getLevel() instanceof ServerLevel level) {
                // A world nest answers for its own ants: a nest dweller may live in it.
                data.putString("species", wild.species(level).toString());
            }
            int recover = WildNestBlock.secondsToRecover(accessor.getLevel(), accessor.getPosition(), accessor.getBlockState());
            if (recover != 0) {
                data.putInt("recover", recover);
            }
        }
    };

    static final Client WILD_NEST = new Client("wild_nest") {
        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            if (!(accessor.getBlock() instanceof WildNestBlock nest)) {
                return;
            }
            CompoundTag data = accessor.getServerData();
            // The ants the server says the nest gives; the block's own until it has answered, and for a home nest.
            Identifier species = data.getString("species").map(Identifier::tryParse).orElse(nest.species());
            tooltip.add(Tooltips.species(species));
            Tooltips.speciesFacts(accessor.getLevel().registryAccess(), species, tooltip::add, false);
            if (data.contains("inside")) {
                tooltip.add(Component.translatable("jade.antcolonies.home_nest", data.getIntOr("inside", 0), data.getIntOr("out", 0))
                        .withStyle(ChatFormatting.GREEN));
                tooltip.add(Component.translatable("jade.antcolonies.home_nest.stored", data.getIntOr("stored", 0)).withStyle(ChatFormatting.GRAY));
            } else {
                tooltip.add(Component.translatable("jade.antcolonies.nest").withStyle(ChatFormatting.DARK_GRAY));
            }
            int recover = data.getIntOr("recover", 0);
            if (recover != 0) {
                tooltip.add((recover > 0 ? Component.translatable("message.antcolonies.nest.recovering_in", WildNestBlock.timer(recover))
                        : Component.translatable("message.antcolonies.nest.recovering")).withStyle(ChatFormatting.GOLD));
            }
        }
    };

    private ColonyProviders() {}

    /** The server half: writes the numbers Jade sends to the looking player. */
    abstract static class Server implements IServerDataProvider<BlockAccessor> {
        private final Identifier uid;

        Server(String name) {
            this.uid = AntColonies.id(name);
        }

        @Override
        public Identifier getUid() {
            return uid;
        }
    }

    /** The client half, under the same id: turns those numbers into tooltip lines. */
    abstract static class Client implements IBlockComponentProvider {
        private final Identifier uid;

        Client(String name) {
            this.uid = AntColonies.id(name);
        }

        @Override
        public Identifier getUid() {
            return uid;
        }
    }

    /**
     * Problems in red first, then notes in gold, "Working" in green (not shown for a Terrarium: its sites say it): the
     * Formicarium screen's order. Liquid Ants whose fluid is gone name the mod they need.
     */
    private static void statuses(ITooltip tooltip, int flags, boolean hideWorking, @Nullable Identifier species) {
        List<ColonyStatus> list = new ArrayList<>(ColonyStatus.of(flags));
        list.sort((a, b) -> Boolean.compare(b.problem(), a.problem()));
        for (ColonyStatus status : list) {
            if (hideWorking && status == ColonyStatus.WORKING) {
                continue;
            }
            MutableComponent line = Component.translatable(status.translationKey());
            LiquidKind kind = status == ColonyStatus.UNKNOWN_SPECIES && species != null ? LiquidKinds.bySpecies(species) : null;
            if (kind != null) {
                String mods = kind.sources().stream().map(source -> Component.translatable("mod.antcolonies." + source.mod()).getString())
                        .distinct().collect(Collectors.joining(" / "));
                line = Component.translatable("gui.antcolonies.liquid.missing", mods);
            }
            tooltip.add(line.withStyle(status.color()));
        }
    }

    private static String number(long value) {
        if (value >= 1_000_000) {
            return String.format(Locale.ROOT, "%.1fM", value / 1_000_000.0);
        }
        if (value >= 10_000) {
            return String.format(Locale.ROOT, "%.1fk", value / 1000.0);
        }
        return String.valueOf(value);
    }

    /** "Food: Send. Sending", or just "Food: Off". */
    private static Component connectorLine(String what, String mode, int modeId, int noteId) {
        MutableComponent line = Component.translatable("gui.antcolonies.connector." + what).append(": ")
                .append(Component.translatable("gui.antcolonies.connector." + what + "." + mode));
        ConnectorNote note = ConnectorNote.byId(noteId);
        if (modeId != 0 && note != ConnectorNote.OFF) {
            line.append(". ").append(Component.translatable(note.translationKey()));
        }
        return line.withStyle(note.tone() == ConnectorNote.Tone.PROBLEM ? ChatFormatting.RED
                : note.tone() == ConnectorNote.Tone.WAITING ? ChatFormatting.GOLD : ChatFormatting.AQUA);
    }

    private static String rate(double perMinute) {
        if (perMinute < 0.0005) {
            return "0"; // not "0.000"
        }
        return perMinute >= 100 ? String.format(Locale.ROOT, "%.0f", perMinute)
                : String.format(Locale.ROOT, perMinute >= 10 ? "%.1f" : perMinute >= 0.1 ? "%.2f" : "%.3f", perMinute);
    }
}
