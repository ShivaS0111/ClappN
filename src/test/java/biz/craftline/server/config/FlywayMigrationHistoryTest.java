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
    private static final int[] APPLIED_CHECKSUMS = {
            -1510528678, -2125374435, 1787231170, 2045618932, 877366326, -1222800961,
            780012621, 1317836527, 1295943206, -1497628880, -548500995, 1767546886,
            814137461, -569182269, -536845262, -668720154, -520665515, -306650756,
            1155668468, 1441562451, -99336753, -822526824, 706677712, -1400048154,
            603436600, 1390778790, -1759132911, -1246802542, 926636729, -1098211283,
            -1710797987, 915919566
    };

    @Test
    void preservesAppliedMigrationChecksumsAndSequentialVersions() throws Exception {
        var migrations = new java.util.TreeMap<Integer, Path>();
        try (var entries = Files.list(Path.of("src/main/resources/db/migration"))) {
            for (Path file : entries.filter(path -> path.toString().endsWith(".sql")).toList()) {
                var name = VERSIONED.matcher(file.getFileName().toString());
                assertTrue(name.matches(), "Unexpected migration filename: " + file);
                int version = Integer.parseInt(name.group(1));
                assertNull(migrations.put(version, file), "Duplicate migration version " + version);
            }
        }
        assertTrue(migrations.size() >= APPLIED_CHECKSUMS.length, "Applied migrations were removed");
        int version = 1;
        for (var entry : migrations.entrySet()) {
            assertEquals(version, entry.getKey().intValue(), "Missing migration version " + version);
            if (version <= APPLIED_CHECKSUMS.length) {
                assertEquals(APPLIED_CHECKSUMS[version - 1], checksum(Files.readAllLines(entry.getValue())),
                        "Applied migration changed. Add a forward migration instead: " + entry.getValue());
            }
            version++;
        }
    }

    private static int checksum(List<String> lines) {
        CRC32 crc = new CRC32();
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (i == 0 && line.startsWith("\uFEFF")) line = line.substring(1);
            crc.update(line.getBytes(StandardCharsets.UTF_8));
        }
        return (int) crc.getValue();
    }
}
