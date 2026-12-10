package com.antcolonies.port;

/** 1.20.1 stand-in for NeoForge's payload registration event; {@link Network#register} passes one to each payload. */
public final class RegisterPayloadHandlersEvent {
    public PayloadRegistrar registrar(String version) {
        return new PayloadRegistrar(version);
    }
}
