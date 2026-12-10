package com.antcolonies.core.registry;

import com.antcolonies.AntColonies;
import com.antcolonies.colony.genetics.Genetics;
import com.antcolonies.colony.liquid.LiquidKinds;
import com.antcolonies.content.item.AntSample;
import com.antcolonies.content.item.GuardData;
import com.antcolonies.content.item.TweezersItem;
import com.antcolonies.colony.species.Caste;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import com.antcolonies.port.DeferredHolder;
import com.antcolonies.port.DeferredRegister;
import com.antcolonies.port.ItemData;

/** The mod's tab: every item, then a wild Queen and a tube of workers of each species (made from the loaded data). */
public final class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, AntColonies.MODID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN = CREATIVE_MODE_TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.antcolonies"))
            .withTabsBefore(CreativeModeTabs.SPAWN_EGGS)
            .icon(() -> ModItems.ANT_HEAD.get().getDefaultInstance())
            .displayItems((parameters, output) -> {
                ModItems.ITEMS.getEntries().forEach(item -> {
                    if (item.get() != ModItems.ANT_TEST_TUBE.get() && item.get() != ModItems.QUEEN_TEST_TUBE.get()
                            && item.get() != ModItems.GENETIC_SAMPLE.get() && item.get() != ModItems.GUARD_ANT.get()
                            && item.get() != ModItems.ANT_HEAD.get()) {
                        output.accept(item.get());
                    }
                });
                // The droplets of every fluid that exists in this game.
                LiquidKinds.droplets().forEach(output::accept);
                ItemStack guard = new ItemStack(ModItems.GUARD_ANT.get());
                ItemData.set(guard, ModDataComponents.GUARD.get(),
                        new GuardData(ModRegistries.COMMON, 5, -1));
                output.accept(guard);
                // A fixed seed, so the tab shows the same Queens every time.
                RandomSource random = RandomSource.create(42);
                parameters.holders().lookup(ModRegistries.SPECIES).ifPresent(lookup -> lookup.listElements().forEach(species -> {
                    output.accept(TweezersItem.queenTube(Genetics.wildQueen(species.key().location(), random)));
                    output.accept(TweezersItem.antTube(new AntSample(species.key().location(), Caste.WORKER, AntSample.pinch())));
                }));
            })
            .build());

    private ModCreativeTabs() {}
}
