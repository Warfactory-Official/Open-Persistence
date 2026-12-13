package com.norwood.openpersistence.handoff;

import java.util.concurrent.atomic.AtomicBoolean;

/** Per-body; first {@link #take} wins. */
public final class Claim {

    private final AtomicBoolean taken = new AtomicBoolean();

    boolean take() {
        return taken.compareAndSet(false, true);
    }

    public boolean taken() {
        return taken.get();
    }
}
