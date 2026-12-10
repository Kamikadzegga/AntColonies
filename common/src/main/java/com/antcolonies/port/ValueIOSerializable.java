package com.antcolonies.port;

/** 1.20.1 stand-in for NeoForge's ValueIOSerializable. */
public interface ValueIOSerializable {
    void serialize(ValueOutput output);

    void deserialize(ValueInput input);
}
