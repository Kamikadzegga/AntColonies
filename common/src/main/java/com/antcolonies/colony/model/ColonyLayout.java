package com.antcolonies.colony.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.BlockPos;

/**
 * A colony's build as its last scan found it, in a fixed order so allocation never depends on the scan order.
 *
 * @param contested chambers exactly as near to another colony, which join neither
 * @param overLimit touching chambers left out over the colony's limit
 * @param decor     the decorative blocks that joined (DecorKind): only their look follows the colony, nothing here counts them
 */
public record ColonyLayout(Map<StructureKind, List<BlockPos>> structures, List<BlockPos> contested, int overLimit, List<BlockPos> decor) {
    public static final ColonyLayout EMPTY = new ColonyLayout(new EnumMap<>(StructureKind.class), List.of(), 0, List.of());

    public List<BlockPos> of(StructureKind kind) {
        return structures.getOrDefault(kind, Collections.emptyList());
    }

    public int count(StructureKind kind) {
        return of(kind).size();
    }

    /** Whether this colony has the chamber of this kind at {@code pos}. */
    public boolean holds(StructureKind kind, BlockPos pos) {
        return of(kind).contains(pos);
    }

    public boolean has(StructureKind kind) {
        return !of(kind).isEmpty();
    }

    /** Every chamber (not the decorative blocks). */
    public List<BlockPos> all() {
        List<BlockPos> all = new ArrayList<>();
        structures.values().forEach(all::addAll);
        return all;
    }

    public int size() {
        return structures.values().stream().mapToInt(List::size).sum();
    }

    public int kinds() {
        return (int) structures.values().stream().filter(list -> !list.isEmpty()).count();
    }
}
