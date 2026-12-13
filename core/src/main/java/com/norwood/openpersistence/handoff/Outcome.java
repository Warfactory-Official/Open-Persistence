package com.norwood.openpersistence.handoff;

public sealed interface Outcome<B> {

    /** Owner gets {@code body}'s state; body already claimed. Main thread. */
    record Restore<B>(B body) implements Outcome<B> {
    }

    /** Owner offline; {@code body}'s estate disposed. Body already claimed. Main thread. */
    record Dispose<B>(B body) implements Outcome<B> {
    }

    /** Remove {@code body}; no item movement. */
    record Discard<B>(B body) implements Outcome<B> {
    }

    /** Owner online, body unclaimed: snapshot on the body thread, then {@link HandOff#returned} on main. */
    record Return<B>(B body) implements Outcome<B> {
    }

    record None<B>() implements Outcome<B> {
    }
}
