import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Rewrites 26.1.2 Java sources for 1.20.1 (moved imports, the port shims, fixed renames); safe to run twice. */
public final class Port1201 {
    // --- Imports: 26.1.2 class -> 1.20.1 class ---
    static final Map<String, String> IMPORTS = new LinkedHashMap<>();

    static {
        String[] pairs = {
            // The shims in com.antcolonies.port.
            "net.minecraft.resources.Identifier", "net.minecraft.resources.ResourceLocation",
            "net.minecraft.network.codec.StreamCodec", "com.antcolonies.port.StreamCodec",
            "net.minecraft.network.codec.ByteBufCodecs", "com.antcolonies.port.ByteBufCodecs",
            "net.minecraft.network.RegistryFriendlyByteBuf", "com.antcolonies.port.RegistryFriendlyByteBuf",
            "net.minecraft.network.protocol.common.custom.CustomPacketPayload", "com.antcolonies.port.CustomPacketPayload",
            "net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent", "com.antcolonies.port.RegisterPayloadHandlersEvent",
            "net.neoforged.neoforge.network.handling.IPayloadContext", "com.antcolonies.port.IPayloadContext",
            "net.neoforged.neoforge.network.PacketDistributor", "com.antcolonies.port.PacketDistributor",
            "net.neoforged.neoforge.client.network.ClientPacketDistributor", "com.antcolonies.port.ClientPacketDistributor",
            "net.minecraft.world.level.storage.ValueInput", "com.antcolonies.port.ValueInput",
            "net.minecraft.world.level.storage.ValueOutput", "com.antcolonies.port.ValueOutput",
            "net.neoforged.neoforge.common.util.ValueIOSerializable", "com.antcolonies.port.ValueIOSerializable",
            "net.neoforged.neoforge.registries.DeferredRegister", "com.antcolonies.port.DeferredRegister",
            "net.neoforged.neoforge.registries.DeferredHolder", "com.antcolonies.port.DeferredHolder",
            "net.neoforged.neoforge.registries.DeferredItem", "com.antcolonies.port.DeferredItem",
            "net.neoforged.neoforge.registries.DeferredBlock", "com.antcolonies.port.DeferredBlock",
            "net.minecraft.core.component.DataComponentType", "com.antcolonies.port.DataComponentType",
            "net.minecraft.core.component.DataComponents", "com.antcolonies.port.DataComponents",
            "net.minecraft.world.item.component.CustomData", "com.antcolonies.port.CustomData",
            "net.minecraft.util.ARGB", "com.antcolonies.port.ARGB",
            "net.minecraft.core.particles.ColorParticleOption", "com.antcolonies.port.ColorParticleOption",
            "net.minecraft.world.item.equipment.ArmorType", "net.minecraft.world.item.ArmorItem",
            "net.minecraft.world.level.block.TransparentBlock", "net.minecraft.world.level.block.GlassBlock",
            "net.neoforged.neoforge.common.extensions.IMenuTypeExtension", "com.antcolonies.port.IMenuTypeExtension",
            "net.minecraft.util.LightCoordsUtil", "com.antcolonies.port.LightCoordsUtil",
            "net.minecraft.world.entity.EntitySpawnReason", "net.minecraft.world.entity.MobSpawnType",
            // Renamed in Forge.
            "net.neoforged.neoforge.common.ModConfigSpec", "net.minecraftforge.common.ForgeConfigSpec",
            "net.neoforged.neoforge.common.NeoForge", "net.minecraftforge.common.MinecraftForge",
            "net.neoforged.fml.common.EventBusSubscriber", "net.minecraftforge.fml.common.Mod",
            // Same class, other package (found by name on the 1.20.1 class path).
            "net.minecraft.advancements.criterion.ContextAwarePredicate", "net.minecraft.advancements.critereon.ContextAwarePredicate",
            "net.minecraft.advancements.criterion.EntityPredicate", "net.minecraft.advancements.critereon.EntityPredicate",
            "net.minecraft.advancements.criterion.MinMaxBounds", "net.minecraft.advancements.critereon.MinMaxBounds",
            "net.minecraft.advancements.criterion.SimpleCriterionTrigger", "net.minecraft.advancements.critereon.SimpleCriterionTrigger",
            "net.minecraft.client.renderer.block.BlockAndTintGetter", "net.minecraft.world.level.BlockAndTintGetter",
            "net.minecraft.client.renderer.rendertype.RenderType", "net.minecraft.client.renderer.RenderType",
            "net.minecraft.client.resources.model.geometry.BakedQuad", "net.minecraft.client.renderer.block.model.BakedQuad",
            "net.minecraft.client.resources.model.sprite.Material", "net.minecraft.client.resources.model.Material",
            "net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket", "net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket",
            "net.minecraft.network.protocol.common.ClientboundKeepAlivePacket", "net.minecraft.network.protocol.game.ClientboundKeepAlivePacket",
            "net.minecraft.network.protocol.common.ServerboundKeepAlivePacket", "net.minecraft.network.protocol.game.ServerboundKeepAlivePacket",
            "net.minecraft.util.Util", "net.minecraft.Util",
            "net.minecraft.world.entity.animal.golem.IronGolem", "net.minecraft.world.entity.animal.IronGolem",
            "net.minecraft.world.entity.animal.sheep.Sheep", "net.minecraft.world.entity.animal.Sheep",
            "net.minecraft.world.entity.projectile.arrow.AbstractArrow", "net.minecraft.world.entity.projectile.AbstractArrow",
            "net.minecraft.world.entity.projectile.arrow.Arrow", "net.minecraft.world.entity.projectile.Arrow",
            "net.minecraft.world.entity.projectile.arrow.ThrownTrident", "net.minecraft.world.entity.projectile.ThrownTrident",
            "net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball", "net.minecraft.world.entity.projectile.Snowball",
            "net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile", "net.minecraft.world.entity.projectile.ThrowableItemProjectile",
            "net.minecraft.world.item.equipment.ArmorMaterial", "net.minecraft.world.item.ArmorMaterial",
            "net.minecraft.world.level.chunk.status.ChunkStatus", "net.minecraft.world.level.chunk.ChunkStatus",
            "net.minecraft.world.level.gamerules.GameRules", "net.minecraft.world.level.GameRules",
            "net.neoforged.api.distmarker.Dist", "net.minecraftforge.api.distmarker.Dist",
            "net.neoforged.bus.api.EventPriority", "net.minecraftforge.eventbus.api.EventPriority",
            "net.neoforged.bus.api.IEventBus", "net.minecraftforge.eventbus.api.IEventBus",
            "net.neoforged.bus.api.SubscribeEvent", "net.minecraftforge.eventbus.api.SubscribeEvent",
            "net.neoforged.fml.ModContainer", "net.minecraftforge.fml.ModContainer",
            "net.neoforged.fml.ModList", "net.minecraftforge.fml.ModList",
            "net.neoforged.fml.common.Mod", "net.minecraftforge.fml.common.Mod",
            "net.neoforged.fml.config.ModConfig", "net.minecraftforge.fml.config.ModConfig",
            "net.neoforged.fml.event.config.ModConfigEvent", "net.minecraftforge.fml.event.config.ModConfigEvent",
            "net.neoforged.fml.loading.FMLEnvironment", "net.minecraftforge.fml.loading.FMLEnvironment",
            "net.neoforged.fml.loading.FMLPaths", "net.minecraftforge.fml.loading.FMLPaths",
            "net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent", "net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent",
            "net.neoforged.neoforge.client.event.ClientChatReceivedEvent", "net.minecraftforge.client.event.ClientChatReceivedEvent",
            "net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent", "net.minecraftforge.client.event.ClientPlayerNetworkEvent",
            "net.neoforged.neoforge.client.event.EntityRenderersEvent", "net.minecraftforge.client.event.EntityRenderersEvent",
            "net.neoforged.neoforge.client.event.RegisterColorHandlersEvent", "net.minecraftforge.client.event.RegisterColorHandlersEvent",
            "net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent", "net.minecraftforge.client.event.RegisterParticleProvidersEvent",
            "net.neoforged.neoforge.client.extensions.common.IClientItemExtensions", "net.minecraftforge.client.extensions.common.IClientItemExtensions",
            "net.neoforged.neoforge.common.Tags", "net.minecraftforge.common.Tags",
            "net.neoforged.neoforge.common.conditions.ICondition", "net.minecraftforge.common.crafting.conditions.ICondition",
            "net.neoforged.neoforge.common.util.FakePlayer", "net.minecraftforge.common.util.FakePlayer",
            "net.neoforged.neoforge.common.util.FakePlayerFactory", "net.minecraftforge.common.util.FakePlayerFactory",
            "net.neoforged.neoforge.common.world.BiomeModifier", "net.minecraftforge.common.world.BiomeModifier",
            "net.neoforged.neoforge.entity.PartEntity", "net.minecraftforge.entity.PartEntity",
            "net.neoforged.neoforge.event.AddPackFindersEvent", "net.minecraftforge.event.AddPackFindersEvent",
            "net.neoforged.neoforge.event.OnDatapackSyncEvent", "net.minecraftforge.event.OnDatapackSyncEvent",
            "net.neoforged.neoforge.event.RegisterGameTestsEvent", "net.minecraftforge.event.RegisterGameTestsEvent",
            "net.neoforged.neoforge.event.TagsUpdatedEvent", "net.minecraftforge.event.TagsUpdatedEvent",
            "net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent", "net.minecraftforge.event.entity.EntityAttributeCreationEvent",
            "net.neoforged.neoforge.event.entity.EntityJoinLevelEvent", "net.minecraftforge.event.entity.EntityJoinLevelEvent",
            "net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent", "net.minecraftforge.event.entity.EntityLeaveLevelEvent",
            "net.neoforged.neoforge.event.entity.EntityMobGriefingEvent", "net.minecraftforge.event.entity.EntityMobGriefingEvent",
            "net.neoforged.neoforge.event.entity.ProjectileImpactEvent", "net.minecraftforge.event.entity.ProjectileImpactEvent",
            "net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent", "net.minecraftforge.event.entity.living.LivingChangeTargetEvent",
            "net.neoforged.neoforge.event.entity.living.LivingDamageEvent", "net.minecraftforge.event.entity.living.LivingDamageEvent",
            "net.neoforged.neoforge.event.entity.living.LivingDeathEvent", "net.minecraftforge.event.entity.living.LivingDeathEvent",
            "net.neoforged.neoforge.event.entity.living.LivingDropsEvent", "net.minecraftforge.event.entity.living.LivingDropsEvent",
            "net.neoforged.neoforge.event.entity.living.MobEffectEvent", "net.minecraftforge.event.entity.living.MobEffectEvent",
            "net.neoforged.neoforge.event.entity.player.ItemTooltipEvent", "net.minecraftforge.event.entity.player.ItemTooltipEvent",
            "net.neoforged.neoforge.event.entity.player.PlayerEvent", "net.minecraftforge.event.entity.player.PlayerEvent",
            "net.neoforged.neoforge.event.entity.player.PlayerInteractEvent", "net.minecraftforge.event.entity.player.PlayerInteractEvent",
            "net.neoforged.neoforge.event.level.LevelEvent", "net.minecraftforge.event.level.LevelEvent",
            "net.neoforged.neoforge.event.server.ServerStoppedEvent", "net.minecraftforge.event.server.ServerStoppedEvent",
            "net.neoforged.neoforge.event.server.ServerStoppingEvent", "net.minecraftforge.event.server.ServerStoppingEvent",
            "net.neoforged.neoforge.fluids.FluidStack", "net.minecraftforge.fluids.FluidStack",
            "net.neoforged.neoforge.network.connection.ConnectionType", "net.minecraftforge.network.ConnectionType",
            "net.neoforged.neoforge.network.registration.NetworkRegistry", "net.minecraftforge.network.NetworkRegistry",
            "net.neoforged.neoforge.registries.DataPackRegistryEvent", "net.minecraftforge.registries.DataPackRegistryEvent",
            "net.neoforged.neoforge.registries.RegisterEvent", "net.minecraftforge.registries.RegisterEvent",
            "net.neoforged.neoforge.transfer.fluid.FluidUtil", "net.minecraftforge.fluids.FluidUtil",
        };
        for (int i = 0; i < pairs.length; i += 2) {
            IMPORTS.put(pairs[i], pairs[i + 1]);
        }
    }

    // --- Text rules: applied in order to the code ---
    record Rule(Pattern pattern, String replacement, String needsImport) {}

    static final List<Rule> RULES = new ArrayList<>();

    static void rule(String regex, String replacement, String needsImport) {
        RULES.add(new Rule(Pattern.compile(regex), replacement, needsImport));
    }

    static {
        // Identifier is ResourceLocation, with constructors for the newer static factories.
        rule("\\bIdentifier\\.(fromNamespaceAndPath|withDefaultNamespace|parse)\\(", "new ResourceLocation(", null);
        rule("\\bIdentifier::parse\\b", "ResourceLocation::new", null);
        rule("\\bIdentifier\\.STREAM_CODEC\\b", "ByteBufCodecs.IDENTIFIER", "com.antcolonies.port.ByteBufCodecs");
        rule("\\bIdentifier\\b", "ResourceLocation", null);
        // Vanilla stream codecs 1.20.1 lacks.
        rule("\\bBlockPos\\.STREAM_CODEC\\b", "ByteBufCodecs.BLOCK_POS", "com.antcolonies.port.ByteBufCodecs");
        rule("\\bUUIDUtil\\.STREAM_CODEC\\b", "ByteBufCodecs.UUID", "com.antcolonies.port.ByteBufCodecs");
        rule("\\bDyeColor\\.STREAM_CODEC\\b", "ByteBufCodecs.DYE_COLOR", "com.antcolonies.port.ByteBufCodecs");
        rule("\\bComponentSerialization\\.STREAM_CODEC\\b", "ByteBufCodecs.COMPONENT", "com.antcolonies.port.ByteBufCodecs");
        rule("\\bItemStack\\.(OPTIONAL_)?STREAM_CODEC\\b", "ByteBufCodecs.ITEM_STACK", "com.antcolonies.port.ByteBufCodecs");
        // Forge names.
        rule("\\bModConfigSpec\\b", "ForgeConfigSpec", null);
        rule("\\bNeoForge\\.EVENT_BUS\\b", "MinecraftForge.EVENT_BUS", null);
        rule("@EventBusSubscriber\\b", "@Mod.EventBusSubscriber", null);
        // Same thing, older name.
        rule("\\bArmorType\\b", "ArmorItem.Type", null);
        // 1.20.1 block items already use the block's name.
        rule(",\\s*p -> p\\.useBlockDescriptionPrefix\\(\\)", "", null);
        rule("\\bTransparentBlock\\b", "GlassBlock", null);
        // Door and trapdoor take their properties first.
        rule("new (DoorBlock|TrapDoorBlock)\\((BlockSetType\\.\\w+), (\\w+)\\)", "new $1($3, $2)", null);
        rule("\\.identifier\\(\\)", ".location()", null);
        rule("\\.isSameItemSameComponents\\(", ".isSameItemSameTags(", null);
        rule("\\bItemStack\\.OPTIONAL_CODEC\\b", "ItemStack.CODEC", null);
        rule("\\bEntitySpawnReason\\.SPAWN_ITEM_USE\\b", "MobSpawnType.SPAWN_EGG", null);
        rule("\\bEntitySpawnReason\\b", "MobSpawnType", null);
        // ChunkGenerator keeps getMinY() on 1.20.1 (NetherAnthill); the level height accessor does not.
        rule("(?<!generator)\\.getMinY\\(\\)", ".getMinBuildHeight()", null);
        // Java 21's Math.clamp; Mth.clamp has the same overloads for the mod's uses.
        rule("\\bMath\\.clamp\\(", "Mth.clamp(", "net.minecraft.util.Mth");
        // DFU 6's optionalFieldOf already ignores a bad value.
        rule("\\.lenientOptionalFieldOf\\(", ".optionalFieldOf(", null);
        // Entity attachments: mob.getData(TYPE) -> Attachments.get(mob, TYPE).
        rule("(?<![\\w.])([a-z]\\w*(?:\\.\\w+\\([^()]*\\))*)\\.getData\\((ModAttachments\\.[A-Z_]+)\\)", "Attachments.get($1, $2)",
                "com.antcolonies.port.Attachments");
        rule("(?<![\\w.])([a-z]\\w*(?:\\.\\w+\\([^()]*\\))*)\\.getExistingDataOrNull\\((ModAttachments\\.[A-Z_]+)\\)",
                "Attachments.getExistingOrNull($1, $2)", "com.antcolonies.port.Attachments");
        rule("(?<![\\w.])([a-z]\\w*(?:\\.\\w+\\([^()]*\\))*)\\.(setData|hasData|removeData)\\((ModAttachments\\.[A-Z_]+)",
                "Attachments.$2($1, $3", "com.antcolonies.port.Attachments");
        rule("Attachments\\.setData\\(", "Attachments.set(", null);
        rule("Attachments\\.hasData\\(", "Attachments.has(", null);
        rule("Attachments\\.removeData\\(", "Attachments.remove(", null);
        // player.openMenu(provider) -> Menus.open(player, provider); the provider's data writer is Menus.ClientSideData.
        rule("(?<![\\w.])([a-z]\\w*)\\.openMenu\\(", "Menus.open($1, ", "com.antcolonies.port.Menus");
        // 1.20.1's tooltip method fills a list: the shared body keeps its Consumer, made from the list.
        rule("(?m)^([ \\t]*)public void appendHoverText\\(ItemStack stack, TooltipContext context, TooltipDisplay display, "
                + "Consumer<Component> tooltip,\\s*TooltipFlag flag\\) \\{",
                "$1public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {\n"
                        + "$1    Consumer<Component> tooltip = lines::add;", "net.minecraft.world.level.Level");
        rule("super\\.appendHoverText\\(stack, context, display, tooltip, flag\\)", "super.appendHoverText(stack, level, lines, flag)", null);
        // Item data: stack.get(TYPE) -> ItemData.get(stack, TYPE) for plain receivers and simple call chains.
        rule("(?<![\\w.])([a-z]\\w*(?:\\.\\w+\\([^()]*\\))*)\\.(get|set|has|remove|getOrDefault|update)\\("
                + "((?:Mod)?DataComponents\\.[A-Z_]+(?:\\.get\\(\\))?)", "ItemData.$2($1, $3", "com.antcolonies.port.ItemData");
        // Block entities that save through ValueInput/ValueOutput get the shim base that bridges 1.20.1's CompoundTag calls.
        rule("(class \\w+ extends )BlockEntity\\b(?=[^{]*\\{[\\s\\S]*void (loadAdditional\\(ValueInput|saveAdditional\\(ValueOutput))",
                "$1PortBlockEntity", "com.antcolonies.port.PortBlockEntity");
    }

    static final Pattern IMPORT = Pattern.compile("^import (static )?([\\w.]+)(\\.\\*)?;", Pattern.MULTILINE);

    public static void main(String[] args) throws IOException {
        int changed = 0;
        for (String arg : args) {
            List<Path> files;
            try (Stream<Path> walk = Files.walk(Path.of(arg))) {
                files = walk.filter(p -> p.toString().endsWith(".java") && !p.toString().replace('\\', '/').contains("com/antcolonies/port/")).toList();
            }
            for (Path file : files) {
                String before = Files.readString(file, StandardCharsets.UTF_8);
                String after = convert(before);
                if (!after.equals(before)) {
                    Files.writeString(file, after, StandardCharsets.UTF_8);
                    changed++;
                }
            }
        }
        System.out.println("Port1201: " + changed + " files changed");
    }

    static String convert(String source) {
        // Imports first, so the text rules see the 1.20.1 names.
        Matcher m = IMPORT.matcher(source);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String name = m.group(2);
            String mapped = map(name);
            m.appendReplacement(out, Matcher.quoteReplacement("import " + (m.group(1) == null ? "" : m.group(1)) + mapped
                    + (m.group(3) == null ? "" : m.group(3)) + ";"));
        }
        m.appendTail(out);
        String text = out.toString();
        TreeSet<String> needed = new TreeSet<>();
        for (Rule rule : RULES) {
            Matcher r = rule.pattern().matcher(text);
            if (r.find()) {
                text = r.replaceAll(rule.replacement());
                if (rule.needsImport() != null) {
                    needed.add(rule.needsImport());
                }
            }
        }
        // player.sendOverlayMessage(text) -> player.displayClientMessage(text, true)
        text = rewriteCall(text, ".sendOverlayMessage(", ".displayClientMessage(", ", true", "");
        // new BlockEntityType<>(factory, blocks) -> BlockEntityType.Builder.of(factory, blocks).build(null)
        text = rewriteCall(text, "new BlockEntityType<>(", "BlockEntityType.Builder.of(", "", ".build(null)");
        if (text.contains("List<Component> lines, TooltipFlag flag")) {
            needed.add("java.util.List");
            needed.add("org.jspecify.annotations.Nullable");
        }
        return dropUnused(dedupeImports(addImports(text, needed)));
    }

    /** Renames a call, adds an argument after its last one and text after it (finds the closing parenthesis). */
    static String rewriteCall(String text, String call, String renamed, String extra, String after) {
        StringBuilder out = new StringBuilder();
        int from = 0;
        for (int at = text.indexOf(call); at >= 0; at = text.indexOf(call, from)) {
            int depth = 1;
            int i = at + call.length();
            while (i < text.length() && depth > 0) {
                char c = text.charAt(i);
                if (c == '(') {
                    depth++;
                } else if (c == ')') {
                    depth--;
                }
                i++;
            }
            out.append(text, from, at).append(renamed).append(text, at + call.length(), i - 1).append(extra).append(')').append(after);
            from = i;
        }
        return out.append(text.substring(from)).toString();
    }

    static String map(String name) {
        if (IMPORTS.containsKey(name)) {
            return IMPORTS.get(name);
        }
        // Static imports and nested classes: map the longest known owner.
        for (int dot = name.lastIndexOf('.'); dot > 0; dot = name.lastIndexOf('.', dot - 1)) {
            String owner = name.substring(0, dot);
            if (IMPORTS.containsKey(owner)) {
                return IMPORTS.get(owner) + name.substring(dot);
            }
        }
        return name;
    }

    /** Adds each import after the last one it sorts after (in its own top package if it has one there). */
    static String addImports(String text, TreeSet<String> needed) {
        String own = text.replaceFirst("(?s)^.*?package ([\\w.]+);.*$", "$1");
        for (String name : needed) {
            String simple = name.substring(name.lastIndexOf('.') + 1);
            if (text.contains("import " + name + ";") || name.equals(own + "." + simple)) {
                continue;
            }
            String top = name.substring(0, name.indexOf('.') + 1);
            int insertAt = -1;
            int anyBefore = -1;
            int first = -1;
            Matcher m = IMPORT.matcher(text);
            while (m.find()) {
                if (first < 0) {
                    first = m.start();
                }
                String existing = m.group(2);
                if (m.group(1) == null && existing.compareTo(name) < 0) {
                    anyBefore = m.end() + 1;
                    if (existing.startsWith(top)) {
                        insertAt = m.end() + 1;
                    }
                }
            }
            String line = "import " + name + ";\n";
            if (insertAt < 0) {
                insertAt = anyBefore;
            }
            if (insertAt >= 0) {
                text = text.substring(0, insertAt) + line + text.substring(insertAt);
            } else if (first >= 0) {
                text = text.substring(0, first) + line + text.substring(first);
            } else {
                text = text.replaceFirst("(package [\\w.]+;\\n)", "$1\n" + Matcher.quoteReplacement(line));
            }
        }
        return text;
    }

    /** Imports of newer-only classes that the rules above can leave unused. */
    static final List<String> DROP_IF_UNUSED = List.of("net.minecraft.world.item.component.TooltipDisplay",
            "net.minecraft.world.item.Item.TooltipContext");

    static String dropUnused(String text) {
        for (String name : DROP_IF_UNUSED) {
            String line = "import " + name + ";\n";
            String simple = name.substring(name.lastIndexOf('.') + 1);
            if (text.contains(line) && !Pattern.compile("\\b" + simple + "\\b").matcher(text.replace(line, "")).find()) {
                text = text.replace(line, "");
            }
        }
        return text;
    }

    /** Two old imports can become the same one (two Deferred types mapped onto one shim); keep the first. */
    static String dedupeImports(String text) {
        Matcher m = IMPORT.matcher(text);
        Set<String> seen = new HashSet<>();
        StringBuilder out = new StringBuilder();
        int last = 0;
        while (m.find()) {
            if (!seen.add(m.group())) {
                int end = m.end();
                if (end < text.length() && text.charAt(end) == '\n') {
                    end++;
                }
                out.append(text, last, m.start());
                last = end;
            }
        }
        out.append(text.substring(last));
        return out.toString();
    }
}
