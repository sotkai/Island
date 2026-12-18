package dev.sotkai.island;

/** Decision table for the optional global icons mode. Never request permission on startup. */
final class BarPolicy {
    enum State {
        OFF, PAUSED, UNSUPPORTED, NO_BINDER, NO_PERMISSION, REQUESTING,
        CONNECTING, ACTIVE, FAILED
    }

    static State decide(boolean enabled, boolean running, boolean primaryUser, boolean available,
                        boolean permitted, boolean request, boolean pending, boolean active) {
        if (!enabled) return State.OFF;
        if (!running) return State.PAUSED;
        if (!primaryUser) return State.UNSUPPORTED;
        if (!available) return State.NO_BINDER;
        if (!permitted) return request || pending ? State.REQUESTING : State.NO_PERMISSION;
        return active ? State.ACTIVE : State.CONNECTING;
    }

    private BarPolicy() {}
}
