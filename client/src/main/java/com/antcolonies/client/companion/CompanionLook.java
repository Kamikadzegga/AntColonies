package com.antcolonies.client.companion;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.antcolonies.client.model.CostumeParts;
import com.antcolonies.companion.CompanionData;
import com.antcolonies.companion.CompanionForms;
import com.antcolonies.companion.Equipment;
import com.antcolonies.companion.Personality;
import com.antcolonies.companion.item.CompanionArmorItem;
import com.antcolonies.companion.item.CompanionHatItem;
import com.antcolonies.content.item.ChitinGear;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import org.jspecify.annotations.Nullable;

/**
 * How one companion is drawn this frame, over its species' own look.
 *
 * @param layers what it wears, from the skin outwards
 * @param hat    whether something sits on its head
 * @param marks  its veteran's marks, 0 to 4
 * @param cart   the cart it pulls, or null
 * @param wings  the wings it wears, or null
 * @param idle   what it does with its time just now (null: nothing), and how far into it it is, 0 to 1
 */
public record CompanionLook(CompanionData data, List<Wear> layers, List<String> wears, boolean hat, int marks,
                            @Nullable Cart cart, @Nullable Wings wings, Personality.@Nullable Idle idle, float idleAmount, float ownerYaw) {
    /** Levels from one step of marks to the next. */
    private static final int LEVELS_PER_MARK = 10;
    private static final int MAX_MARKS = 4;
    /** An idle act takes the first part of every such stretch of ticks. */
    private static final float IDLE_PERIOD = 120;
    private static final float IDLE_LENGTH = 60;
    /** The texture of the light round a halo. */
    private static final String HALO_GLOW_TEXTURE = "halo_glow";

    /** One thing worn: its parts on the model and its texture's name. */
    public record Wear(String parts, String texture) {}

    /** The cart this frame: how far it swings out, its tilt, its wheels' turn (radians) and how it shakes (units). */
    public record Cart(float yaw, float pitch, float roll, float rattle) {}

    /** The wings this frame: how far out they are, 0 folded to 1 spread, and where in a beat they are (radians). */
    public record Wings(float spread, float beat) {}

    /** What is in its equipment slot, or null. */
    public @Nullable Equipment equipment() {
        return data.equipment();
    }

    public boolean sad() {
        return data.hasForm(CompanionForms.BINDLE);
    }

    public boolean jumping() {
        return data.hasForm(CompanionForms.JUMPING);
    }

    /** What a companion wears, made once per form, hat and plates (it is asked for every frame). */
    private record Dress(List<Wear> layers, List<String> wears, boolean hat) {}

    /** The keys of {@link #DRESSES}: the form's id (or null) and the hat's and plates' items. */
    private record DressKey(@Nullable ResourceLocation form, Item hat, Item armor) {}

    /** Bounded by forms x hats x plates; cleared on logout (AntColoniesClient). Used from the client thread and game tests. */
    private static final Map<DressKey, Dress> DRESSES = new ConcurrentHashMap<>();

    public static void clearCache() {
        DRESSES.clear();
    }

    /** A companion's look at this moment. */
    public static CompanionLook of(Mob mob, CompanionData data, float partialTicks) {
        Dress dress = DRESSES.computeIfAbsent(new DressKey(data.form().orElse(null), data.gear().hat().getItem(), data.gear().armor().getItem()),
                CompanionLook::dress);
        List<Wear> layers = dress.layers();
        boolean hat = dress.hat();
        float time = mob.tickCount + partialTicks;
        int seed = data.id().hashCode();
        int stretch = (int) Math.floor((time + (seed & 0xFF)) / IDLE_PERIOD);
        float into = (time + (seed & 0xFF)) - stretch * IDLE_PERIOD;
        Personality.Idle idle = null;
        float amount = 0;
        if (into < IDLE_LENGTH) {
            idle = data.personality().idle(roll(seed, stretch));
            amount = into / IDLE_LENGTH;
        }
        return new CompanionLook(data, layers, dress.wears(), hat,
                Math.min(MAX_MARKS, data.level() / LEVELS_PER_MARK), data.hasCart() ? CartMotion.of(mob, partialTicks) : null,
                data.has(Equipment.WINGS) ? WingMotion.of(mob, partialTicks) : null, idle, amount,
                OwnerGaze.yaw(mob, data, partialTicks));
    }

    private static Dress dress(DressKey key) {
        List<Wear> layers = new ArrayList<>();
        ResourceLocation form = key.form();
        if (form != null && (form.equals(CompanionForms.BINDLE) || form.equals(CompanionForms.JUMPING))) {
            layers.add(new Wear("wear_" + form.getPath(), form.getPath()));
        }
        CompanionHatItem worn = key.hat() instanceof CompanionHatItem item ? item : null;
        boolean hat = worn != null && !worn.hat().getPath().equals("backpack");
        if (key.armor() instanceof CompanionArmorItem plates) {
            layers.add(new Wear(CostumeParts.PLATES, "plates_" + tierName(plates.tier())));
            if (!hat) {
                // A hat is worn in the helm's place.
                layers.add(new Wear(CostumeParts.HELM, "helm_" + tierName(plates.tier())));
            }
        }
        if (worn != null) {
            layers.add(new Wear("wear_" + worn.hat().getPath(), worn.hat().getPath()));
            if (layers.get(layers.size() - 1).parts().equals(CostumeParts.HALO)) {
                layers.add(new Wear(CostumeParts.HALO_GLOW, HALO_GLOW_TEXTURE));
            }
        }
        return new Dress(List.copyOf(layers), layers.stream().map(Wear::parts).toList(), hat);
    }

    private static String tierName(ChitinGear.Tier tier) {
        return tier.name().toLowerCase(Locale.ROOT);
    }

    /** A number from 0 to 1 that is the same for the same ant and stretch of time. */
    private static float roll(int seed, int stretch) {
        int h = seed * 31 + stretch * 0x9E3779B9;
        h ^= h >>> 15;
        h *= 0x85EBCA6B;
        h ^= h >>> 13;
        return (h & 0xFFFF) / 65536.0F;
    }
}
