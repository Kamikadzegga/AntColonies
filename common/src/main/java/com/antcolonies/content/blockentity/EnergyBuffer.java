package com.antcolonies.content.blockentity;

import net.minecraftforge.energy.EnergyStorage;

/** NeoForge's SimpleEnergyHandler on Forge's EnergyStorage: the amount as an int, set, and a hook on every change. */
public class EnergyBuffer extends EnergyStorage {
    public EnergyBuffer(int capacity, int maxReceive, int maxExtract) {
        super(capacity, maxReceive, maxExtract);
    }

    public int getAmountAsInt() {
        return energy;
    }

    public int getCapacityAsInt() {
        return capacity;
    }

    public void set(int amount) {
        if (energy != amount) {
            int previous = energy;
            energy = amount;
            onEnergyChanged(previous);
        }
    }

    @Override
    public int receiveEnergy(int maxReceive, boolean simulate) {
        int previous = energy;
        int received = super.receiveEnergy(maxReceive, simulate);
        if (!simulate && received > 0) {
            onEnergyChanged(previous);
        }
        return received;
    }

    @Override
    public int extractEnergy(int maxExtract, boolean simulate) {
        int previous = energy;
        int extracted = super.extractEnergy(maxExtract, simulate);
        if (!simulate && extracted > 0) {
            onEnergyChanged(previous);
        }
        return extracted;
    }

    protected void onEnergyChanged(int previous) {}
}
