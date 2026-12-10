package com.antcolonies.content.blockentity;

import com.antcolonies.content.block.ComparatorSource;
import com.antcolonies.content.block.GeneratorBlock;
import com.antcolonies.core.config.AntConfig;
import com.antcolonies.content.menu.GeneratorMenu;
import com.antcolonies.core.registry.ModBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.FuelValues;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.energy.SimpleEnergyHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jspecify.annotations.Nullable;

/** The Generator: burns furnace fuel into FE and gives it to every neighbour that takes energy. */
public class GeneratorBlockEntity extends BaseContainerBlockEntity implements WorldlyContainer, ComparatorSource {
    @Override
    public int comparatorSignal() {
        return ComparatorSource.fill(energy.getAmountAsInt(), energy.getCapacityAsInt());
    }

    public static int capacity() {
        return AntConfig.get(AntConfig.GENERATOR_CAPACITY);
    }

    public static final int DATA_ENERGY = 0;
    public static final int DATA_BURN = 1;
    public static final int DATA_BURN_TOTAL = 2;
    public static final int DATA_OUTPUT = 3;
    public static final int DATA_COUNT = 4;
    private static final int[] SLOTS = {0};

    private NonNullList<ItemStack> items = NonNullList.withSize(1, ItemStack.EMPTY);
    private final SimpleEnergyHandler energy = new SimpleEnergyHandler(capacity(), 0, Integer.MAX_VALUE) {
        @Override
        protected void onEnergyChanged(int previous) {
            GeneratorBlockEntity.this.setChanged();
        }
    };
    private int burn;
    private int burnTotal;
    /** FE made in the last tick: shown in the GUI. */
    private int output;
    /**
     * The item last found to be no fuel here, and the server's fuel table it was asked against (a new one after /reload):
     * one item per Generator, replaced when another lies in the slot.
     */
    private ItemStack notFuel = ItemStack.EMPTY;
    private @Nullable FuelValues notFuelIn;
    private final BlockCapabilityCache<EnergyHandler, Direction>[] neighbours = createCacheArray();

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int id) {
            return switch (id) {
                case DATA_ENERGY -> energy.getAmountAsInt();
                case DATA_BURN -> burn;
                case DATA_BURN_TOTAL -> burnTotal;
                case DATA_OUTPUT -> output;
                default -> 0;
            };
        }

        @Override
        public void set(int id, int value) {
        }

        @Override
        public int getCount() {
            return DATA_COUNT;
        }
    };

    public GeneratorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.GENERATOR.get(), pos, state);
    }

    @SuppressWarnings("unchecked")
    private static BlockCapabilityCache<EnergyHandler, Direction>[] createCacheArray() {
        return new BlockCapabilityCache[Direction.values().length];
    }

    public ContainerData data() {
        return data;
    }

    /** The FE output: other mods' cables may pull from it; nothing can be put in. */
    public EnergyHandler energyHandler() {
        return energy;
    }

    public int energy() {
        return energy.getAmountAsInt();
    }

    /** Ticks one item of this fuel burns for here (as long as in a furnace), 0 if it isn't fuel. */
    public int burnDuration(ServerLevel level, ItemStack stack) {
        return stack.isEmpty() ? 0 : stack.getBurnTime(null, level.fuelValues());
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, GeneratorBlockEntity generator) {
        if (level instanceof ServerLevel serverLevel) {
            generator.tick(serverLevel, pos, state);
        }
    }

    private void tick(ServerLevel level, BlockPos pos, BlockState state) {
        int rate = AntConfig.get(AntConfig.GENERATOR_OUTPUT);
        // A redstone signal turns the Generator off: it keeps its fuel and its burn time, and still gives out what it holds.
        boolean room = energy.getAmountAsInt() + rate <= energy.getCapacityAsInt() && !level.hasNeighborSignal(pos);
        output = 0;
        if (burn <= 0 && room) {
            ItemStack fuel = items.get(0);
            // What is known to be no fuel is not asked again: each ask fires an event, every tick for an empty bucket left there.
            boolean knownNoFuel = notFuelIn == level.fuelValues() && ItemStack.isSameItemSameComponents(fuel, notFuel);
            int duration = fuel.isEmpty() || knownNoFuel ? 0 : burnDuration(level, fuel);
            if (duration > 0) {
                burn = duration;
                burnTotal = duration;
                consumeFuel(level, pos, fuel);
            } else if (!fuel.isEmpty() && !knownNoFuel) {
                notFuel = fuel.copyWithCount(1);
                notFuelIn = level.fuelValues();
            }
        }
        if (burn > 0 && room) {
            burn--;
            output = rate;
            energy.set(energy.getAmountAsInt() + rate);
        }
        push(level, pos);
        boolean lit = burn > 0;
        if (state.getValue(GeneratorBlock.LIT) != lit) {
            level.setBlock(pos, state.setValue(GeneratorBlock.LIT, lit), Block.UPDATE_ALL);
        }
    }

    /** Uses up one item, leaving what a furnace would leave (a lava bucket leaves its bucket). */
    private void consumeFuel(ServerLevel level, BlockPos pos, ItemStack fuel) {
        ItemStackTemplate remainder = fuel.getCraftingRemainder();
        fuel.shrink(1);
        if (remainder != null) {
            if (fuel.isEmpty()) {
                items.set(0, remainder.create());
            } else {
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), remainder.create());
            }
        }
        setChanged();
    }

    private void push(ServerLevel level, BlockPos pos) {
        int budget = Math.min(energy.getAmountAsInt(), AntConfig.get(AntConfig.GENERATOR_PUSH));
        for (Direction side : Direction.values()) {
            if (budget <= 0) {
                break;
            }
            BlockCapabilityCache<EnergyHandler, Direction> cache = neighbours[side.ordinal()];
            if (cache == null) {
                cache = BlockCapabilityCache.create(Capabilities.Energy.BLOCK, level, pos.relative(side), side.getOpposite());
                neighbours[side.ordinal()] = cache;
            }
            EnergyHandler target = cache.getCapability();
            if (target == null) {
                continue;
            }
            try (Transaction transaction = Transaction.openRoot()) {
                int given = target.insert(budget, transaction);
                if (given > 0) {
                    transaction.commit();
                    budget -= given;
                    energy.set(energy.getAmountAsInt() - given);
                }
            }
        }
    }

    // --- Container ---

    @Override
    protected NonNullList<ItemStack> getItems() {
        return items;
    }

    @Override
    protected void setItems(NonNullList<ItemStack> items) {
        this.items = items;
    }

    @Override
    public int getContainerSize() {
        return 1;
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return level != null && stack.getBurnTime(null, level.fuelValues()) > 0;
    }

    @Override
    public int[] getSlotsForFace(Direction side) {
        return SLOTS;
    }

    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction side) {
        return canPlaceItem(slot, stack);
    }

    /** Only what fuel leaves behind (an empty bucket) can be taken out by hoppers. */
    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
        return level == null || stack.getBurnTime(null, level.fuelValues()) <= 0;
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("block.antcolonies.generator");
    }

    @Override
    protected AbstractContainerMenu createMenu(int containerId, Inventory inventory) {
        return new GeneratorMenu(containerId, inventory, this);
    }

    /** Its place, for the client's screen: written on every opening (a spectator's and a machine's too). */
    @Override
    public void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buffer) {
        buffer.writeBlockPos(worldPosition);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        items = NonNullList.withSize(1, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(input, items);
        energy.set(Math.clamp(input.getIntOr("energy", 0), 0, energy.getCapacityAsInt()));
        burn = input.getIntOr("burn", 0);
        burnTotal = input.getIntOr("burn_total", 0);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        ContainerHelper.saveAllItems(output, items);
        output.putInt("energy", energy.getAmountAsInt());
        output.putInt("burn", burn);
        output.putInt("burn_total", burnTotal);
    }
}
