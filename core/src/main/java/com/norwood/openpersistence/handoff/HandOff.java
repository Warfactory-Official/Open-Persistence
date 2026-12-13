package com.norwood.openpersistence.handoff;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Item-moving outcomes ({@link Outcome.Restore}, {@link Outcome.Dispose}) decided on the main thread only;
 * login/logout/spawn also main => one serial order vs owner presence. {@link #tick} safe on any body thread.
 * One body per owner: only the {@link Roster}'s current body resolves; stale ones are discarded.
 *
 * @param <B> body; {@code owner} may yield {@code null} (ownerless => discarded)
 */
public final class HandOff<B> {

    private final Set<UUID> online = ConcurrentHashMap.newKeySet();
    private final Function<B, UUID> owner;
    private final Function<B, UUID> id;
    private final Function<B, Claim> claim;
    private final Roster roster;

    public HandOff(Function<B, UUID> owner, Function<B, UUID> id, Function<B, Claim> claim, Roster roster) {
        this.owner = owner;
        this.id = id;
        this.claim = claim;
        this.roster = roster;
    }

    /** Main thread. */
    public void login(UUID owner) {
        online.add(owner);
    }

    /** Main thread. */
    public void logout(UUID owner) {
        online.remove(owner);
    }

    /** Main thread; {@code body} supersedes every earlier body of its owner. */
    public void spawned(B body) {
        roster.set(owner.apply(body), id.apply(body));
    }

    /** Body thread, every server tick. */
    public Outcome<B> tick(B body) {
        UUID uuid = owner.apply(body);
        if (uuid == null || claim.apply(body).taken() || !roster.isCurrent(uuid, id.apply(body))) {
            return new Outcome.Discard<>(body);
        }
        return online.contains(uuid) ? new Outcome.Return<>(body) : new Outcome.None<>();
    }

    /** Main thread, after {@link Outcome.Return}. */
    public Outcome<B> returned(B body) {
        UUID uuid = owner.apply(body);
        if (!online.contains(uuid) || !take(uuid, body)) {
            return new Outcome.None<>();
        }
        return new Outcome.Restore<>(body);
    }

    /** Main thread, after the body died. Owner online => live state wins, body changes lost. */
    public Outcome<B> died(B body) {
        UUID uuid = owner.apply(body);
        if (uuid == null || !take(uuid, body) || online.contains(uuid)) {
            return new Outcome.Discard<>(body);
        }
        return new Outcome.Dispose<>(body);
    }

    private boolean take(UUID uuid, B body) {
        UUID bodyId = id.apply(body);
        if (!roster.isCurrent(uuid, bodyId) || !claim.apply(body).take()) {
            return false;
        }
        roster.clear(uuid, bodyId);
        return true;
    }
}
