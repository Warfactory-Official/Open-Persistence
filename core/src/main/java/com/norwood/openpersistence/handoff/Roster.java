package com.norwood.openpersistence.handoff;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Owner -> current body id; any other body of that owner is stale. Reads any thread; writes main thread only,
 * each persisted before returning (atomic replace). Line format: {@code <owner> <body>}.
 */
public final class Roster {

    private final Map<UUID, UUID> current = new ConcurrentHashMap<>();
    private final Path file;

    private Roster(Path file) {
        this.file = file;
    }

    public static Roster open(Path file) {
        Roster roster = new Roster(file);
        try {
            if (Files.exists(file)) {
                for (String line : Files.readAllLines(file)) {
                    String[] ids = line.split(" ");
                    roster.current.put(UUID.fromString(ids[0]), UUID.fromString(ids[1]));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return roster;
    }

    boolean isCurrent(UUID owner, UUID body) {
        return body.equals(current.get(owner));
    }

    void set(UUID owner, UUID body) {
        current.put(owner, body);
        write();
    }

    void clear(UUID owner, UUID body) {
        if (current.remove(owner, body)) {
            write();
        }
    }

    private void write() {
        List<String> lines = new ArrayList<>(current.size());
        current.forEach((owner, body) -> lines.add(owner + " " + body));
        try {
            Files.createDirectories(file.getParent());
            Path tmp = Files.createTempFile(file.getParent(), file.getFileName().toString(), ".tmp");
            Files.write(tmp, lines);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
