package biz.craftline.server.config;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.zip.CRC32;

import static org.junit.jupiter.api.Assertions.*;

class FlywayMigrationHistoryTest {
    private static final Pattern VERSIONED = Pattern.compile("V([1-9][0-9]*)__.+\\.sql");

    @Test
    void preservesSequentialPostgresMigrationVersions() throws Exception {
        var migrations = new java.util.TreeMap<Integer, Path>();
        try (var entries = Files.list(Path.of("src/main/resources/db/migration"))) {
            for (Path file : entries.filter(path -> path.toString().endsWith(".sql")).toList()) {
                var name = VERSIONED.matcher(file.getFileName().toString());
                assertTrue(name.matches(), "Unexpected migration filename: " + file);
                int version = Integer.parseInt(name.group(1));
                assertNull(migrations.put(version, file), "Duplicate migration version " + version);
            }
        }
        assertEquals(3, migrations.size(), "PostgreSQL bootstrap should contain V1 schema, V2 triggers and V3 config seed");
        int version = 1;
        for (var entry : migrations.entrySet()) {
            assertEquals(version, entry.getKey().intValue(), "Missing migration version " + version);
            assertTrue(Files.size(entry.getValue()) > 0, "Empty migration: " + entry.getValue());
            version++;
        }
        String baseline = Files.readString(migrations.get(1));
        assertTrue(baseline.contains("CREATE TABLE \"user\""), "Baseline must quote the reserved user table");
        assertTrue(baseline.contains("CREATE EXTENSION IF NOT EXISTS pgcrypto"), "Baseline must enable pgcrypto");
        String seed = Files.readString(migrations.get(3));
        assertTrue(seed.contains("INSERT INTO \"business_type\""), "Config seed must include business types");
        assertTrue(seed.contains("INSERT INTO \"role_permission\""), "Config seed must include role permissions");
        assertFalse(seed.contains("INSERT INTO \"business\""), "Config seed must not import businesses");
        assertFalse(seed.contains("INSERT INTO \"user\""), "Config seed must not import users");
    }
}
