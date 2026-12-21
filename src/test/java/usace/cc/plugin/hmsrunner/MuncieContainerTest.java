package usace.cc.plugin.hmsrunner;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

/** Run on the Docker host with -Dhms.image=<production image>. */
@EnabledIfSystemProperty(named = "hms.image", matches = ".+")
class MuncieContainerTest {
    private static final Path FIXTURE = Path.of("testdata", "muncie").toAbsolutePath();
    @TempDir Path temp;
    private Path store;
    private ObjectNode payload;

    @BeforeEach
    void copyFixture() throws IOException {
        store = temp.resolve("store");
        Path source = FIXTURE.resolve("hms");
        try (var files = Files.walk(source)) {
            for (Path file : files.toList()) {
                Files.copy(file, store.resolve(source.relativize(file)));
            }
        }
        Files.deleteIfExists(store.resolve("Dec2013_output.dss"));
        payload = (ObjectNode) new ObjectMapper().readTree(FIXTURE.resolve("mnt-payload/payload").toFile());
    }

    @Test
    void unknownAction() throws Exception {
        ((ObjectNode) payload.at("/actions/0")).put("type", "unknown");
        run(2);
    }

    @Test
    void missingInput() throws Exception {
        Files.delete(store.resolve("Dec_2013.control"));
        run(3);
    }

    @Test
    void missingModelOutput() throws Exception {
        ((ObjectNode) payload.at("/outputs/0")).put("name", "unproduced.dss");
        run(1);
    }

    @Test
    void failedUpload() throws Exception {
        // A regular file cannot be the parent directory of the upload.
        ((ObjectNode) payload.at("/outputs/0/paths")).put("default", "Dec_2013.control/invalid.dss");
        run(1);
    }

    @Test
    void successfulSimulation() throws Exception {
        run(0);
    }

    private void run(int expected) throws Exception {
        Path config = Files.createDirectory(temp.resolve("mnt-payload"));
        Files.writeString(config.resolve("payload"), payload.toString());
        Path log = temp.resolve("run.log");
        Process process = new ProcessBuilder("docker", "run", "--rm", "--network", "none",
                "--env-file", FIXTURE.resolve(".env-mnt").toString(),
                "-v", config + ":/model/mnt-payload:ro", "-v", store + ":/mount",
                System.getProperty("hms.image"))
                .redirectErrorStream(true).redirectOutput(log.toFile()).start();
        int actual = process.waitFor();
        String text = Files.readString(log);
        assertEquals(expected, actual, text);
        assertFalse(text.contains("Cannot find proj.db"), text);
        if (expected == 0 || expected == 1) {
            assertTrue(text.contains("Simulation run completed for "), text);
        }
        Path output = store.resolve("Dec2013_output.dss");
        if (expected == 0) {
            assertTrue(Files.isRegularFile(output) && Files.size(output) > 0, text);
        } else {
            assertTrue(text.contains("HMS Runner failed (") && text.contains("exit code " + expected), text);
            assertFalse(Files.exists(output), text);
        }
    }
}
