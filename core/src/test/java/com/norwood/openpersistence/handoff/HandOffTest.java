package com.norwood.openpersistence.handoff;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class HandOffTest {

    record Body(UUID owner, UUID id, Claim claim) {
        Body(UUID owner) {
            this(owner, UUID.randomUUID(), new Claim());
        }
    }

    @TempDir
    static Path dir;

    private final Path file = dir.resolve(UUID.randomUUID() + "/roster.txt");
    private final HandOff<Body> handOff = new HandOff<>(Body::owner, Body::id, Body::claim, Roster.open(file));
    private final UUID owner = UUID.randomUUID();
    private final Body body = spawn(owner);

    private Body spawn(UUID owner) {
        Body spawned = new Body(owner);
        handOff.spawned(spawned);
        return spawned;
    }

    @Test
    void ownerOfflineBodyIdles() {
        assertInstanceOf(Outcome.None.class, handOff.tick(body));
    }

    @Test
    void rejoinRestoresOnceThenDiscards() {
        handOff.login(owner);
        assertInstanceOf(Outcome.Return.class, handOff.tick(body));
        assertInstanceOf(Outcome.Restore.class, handOff.returned(body));
        assertInstanceOf(Outcome.None.class, handOff.returned(body));
        assertInstanceOf(Outcome.Discard.class, handOff.tick(body));
    }

    @Test
    void logoutBeforeMainHopCancelsRestore() {
        handOff.login(owner);
        assertInstanceOf(Outcome.Return.class, handOff.tick(body));
        handOff.logout(owner);
        assertInstanceOf(Outcome.None.class, handOff.returned(body));
        assertInstanceOf(Outcome.None.class, handOff.tick(body));
    }

    @Test
    void killWhileOwnerOfflineDisposesOnce() {
        assertInstanceOf(Outcome.Dispose.class, handOff.died(body));
        assertInstanceOf(Outcome.Discard.class, handOff.died(body));
    }

    @Test
    void killWhileOwnerOnlineKeepsLiveState() {
        handOff.login(owner);
        assertInstanceOf(Outcome.Discard.class, handOff.died(body));
        assertInstanceOf(Outcome.None.class, handOff.returned(body));
    }

    @Test
    void deathBeforeRestoreHopBlocksRestore() {
        handOff.login(owner);
        assertInstanceOf(Outcome.Return.class, handOff.tick(body));
        assertInstanceOf(Outcome.Discard.class, handOff.died(body));
        assertInstanceOf(Outcome.None.class, handOff.returned(body));
    }

    @Test
    void restoreBeforeDeathBlocksDispose() {
        handOff.login(owner);
        handOff.returned(body);
        handOff.logout(owner);
        assertInstanceOf(Outcome.Discard.class, handOff.died(body));
    }

    /** Rejoin while the body's chunk is unloaded, log out again: the unseen first body is superseded. */
    @Test
    void relogWhileBodyUnloadedSupersedesIt() {
        handOff.login(owner);
        handOff.logout(owner);
        Body second = spawn(owner);
        assertInstanceOf(Outcome.Discard.class, handOff.tick(body));
        assertInstanceOf(Outcome.Discard.class, handOff.died(body));
        assertInstanceOf(Outcome.Dispose.class, handOff.died(second));
    }

    @Test
    void supersededBodyNeverRestores() {
        Body second = spawn(owner);
        handOff.login(owner);
        assertInstanceOf(Outcome.Discard.class, handOff.tick(body));
        assertInstanceOf(Outcome.None.class, handOff.returned(body));
        assertInstanceOf(Outcome.Restore.class, handOff.returned(second));
    }

    @Test
    void unregisteredBodyDiscarded() {
        Body unknown = new Body(owner);
        assertInstanceOf(Outcome.Discard.class, handOff.tick(unknown));
        assertInstanceOf(Outcome.Discard.class, handOff.died(unknown));
    }

    @Test
    void restartKeepsCurrentBody() throws IOException {
        Body other = spawn(UUID.randomUUID());
        HandOff<Body> afterRestart = new HandOff<>(Body::owner, Body::id, Body::claim, Roster.open(file));
        assertInstanceOf(Outcome.Dispose.class, afterRestart.died(body));
        assertEquals(List.of(other.owner() + " " + other.id()), Files.readAllLines(file));
        HandOff<Body> afterSecondRestart = new HandOff<>(Body::owner, Body::id, Body::claim, Roster.open(file));
        assertInstanceOf(Outcome.Discard.class, afterSecondRestart.tick(body));
        assertInstanceOf(Outcome.None.class, afterSecondRestart.tick(other));
    }

    @Test
    void ownerlessBodyDiscarded() {
        Body orphan = new Body(null);
        assertInstanceOf(Outcome.Discard.class, handOff.tick(orphan));
        assertInstanceOf(Outcome.Discard.class, handOff.died(orphan));
    }
}
