package com.antcolonies.port;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.RegistryObject;

/** 1.20.1 stand-in for NeoForge's DeferredRegister, over Forge's own. */
public class DeferredRegister<T> {
    protected final net.minecraftforge.registries.DeferredRegister<T> forge;
    private final String namespace;
    private final List<DeferredHolder<T, ? extends T>> entries = new ArrayList<>();

    protected DeferredRegister(ResourceKey<? extends Registry<T>> registry, String namespace) {
        this.forge = net.minecraftforge.registries.DeferredRegister.create(registry, namespace);
        this.namespace = namespace;
    }

    public static <T> DeferredRegister<T> create(ResourceKey<? extends Registry<T>> registry, String namespace) {
        return new DeferredRegister<>(registry, namespace);
    }

    public static Items createItems(String namespace) {
        return new Items(namespace);
    }

    public static Blocks createBlocks(String namespace) {
        return new Blocks(namespace);
    }

    public static Entities createEntities(String namespace) {
        return new Entities(namespace);
    }

    public static DataComponents createDataComponents(String namespace) {
        return new DataComponents(namespace);
    }

    public <I extends T> DeferredHolder<T, I> register(String name, Supplier<? extends I> supplier) {
        return add(new DeferredHolder<>(forge.register(name, supplier)));
    }

    public <I extends T> DeferredHolder<T, I> register(String name, Function<ResourceLocation, ? extends I> factory) {
        ResourceLocation id = new ResourceLocation(namespace, name);
        return register(name, () -> factory.apply(id));
    }

    protected <H extends DeferredHolder<T, ? extends T>> H add(H holder) {
        entries.add(holder);
        return holder;
    }

    public Collection<DeferredHolder<T, ? extends T>> getEntries() {
        return Collections.unmodifiableList(entries);
    }

    public String getNamespace() {
        return namespace;
    }

    public void register(IEventBus bus) {
        forge.register(bus);
    }

    /** NeoForge's item register: the factory gets the item's properties. */
    public static class Items extends DeferredRegister<Item> {
        protected Items(String namespace) {
            super(Registries.ITEM, namespace);
        }

        public <I extends Item> DeferredItem<I> registerItem(String name, Function<Item.Properties, ? extends I> factory,
                                                            UnaryOperator<Item.Properties> properties) {
            RegistryObject<I> object = forge.register(name, () -> factory.apply(properties.apply(new Item.Properties())));
            return add(new DeferredItem<>(object));
        }

        public <I extends Item> DeferredItem<I> registerItem(String name, Function<Item.Properties, ? extends I> factory) {
            return registerItem(name, factory, UnaryOperator.identity());
        }

        public DeferredItem<Item> registerSimpleItem(String name, UnaryOperator<Item.Properties> properties) {
            return registerItem(name, Item::new, properties);
        }

        public DeferredItem<Item> registerSimpleItem(String name) {
            return registerItem(name, Item::new);
        }

        public DeferredItem<BlockItem> registerSimpleBlockItem(DeferredHolder<Block, ?> block, UnaryOperator<Item.Properties> properties) {
            return registerItem(block.getId().getPath(), p -> new BlockItem(block.get(), p), properties);
        }

        public DeferredItem<BlockItem> registerSimpleBlockItem(DeferredHolder<Block, ?> block) {
            return registerSimpleBlockItem(block, UnaryOperator.identity());
        }
    }

    /** NeoForge's block register: the factory gets the block's properties. */
    public static class Blocks extends DeferredRegister<Block> {
        protected Blocks(String namespace) {
            super(Registries.BLOCK, namespace);
        }

        public <B extends Block> DeferredBlock<B> registerBlock(String name, Function<BlockBehaviour.Properties, ? extends B> factory,
                                                               UnaryOperator<BlockBehaviour.Properties> properties) {
            RegistryObject<B> object = forge.register(name, () -> factory.apply(properties.apply(BlockBehaviour.Properties.of())));
            return add(new DeferredBlock<>(object));
        }

        public <B extends Block> DeferredBlock<B> registerBlock(String name, Function<BlockBehaviour.Properties, ? extends B> factory) {
            return registerBlock(name, factory, UnaryOperator.identity());
        }

        public DeferredBlock<Block> registerSimpleBlock(String name, UnaryOperator<BlockBehaviour.Properties> properties) {
            return registerBlock(name, Block::new, properties);
        }
    }

    /** NeoForge's entity type register: the builder step gets the type's builder. */
    public static class Entities extends DeferredRegister<EntityType<?>> {
        protected Entities(String namespace) {
            super(Registries.ENTITY_TYPE, namespace);
        }

        public <E extends Entity> DeferredHolder<EntityType<?>, EntityType<E>> registerEntityType(String name, EntityType.EntityFactory<E> factory,
                                                                                               MobCategory category,
                                                                                               UnaryOperator<EntityType.Builder<E>> builder) {
            return register(name, () -> builder.apply(EntityType.Builder.of(factory, category)).build(getNamespace() + ":" + name));
        }
    }

    /** Item data types: 1.20.1 has no registry for them, so they are plain objects kept in the stack's NBT. */
    public static final class DataComponents {
        private final String namespace;

        DataComponents(String namespace) {
            this.namespace = namespace;
        }

        public <D> Supplier<DataComponentType<D>> registerComponentType(String name, UnaryOperator<DataComponentType.Builder<D>> builder) {
            DataComponentType<D> type = builder.apply(DataComponentType.builder(new ResourceLocation(namespace, name))).build();
            return () -> type;
        }

        public void register(IEventBus bus) {}
    }
}
