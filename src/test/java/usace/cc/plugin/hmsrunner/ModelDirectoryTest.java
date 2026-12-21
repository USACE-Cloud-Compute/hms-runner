package usace.cc.plugin.hmsrunner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ModelDirectoryTest {
    @TempDir Path root;

    @Test
    void createsMissingModelDirectory() throws IOException {
        Path model = ModelDirectory.prepare(root, "White River");
        assertEquals(root.resolve("White River"), model);
        assertTrue(Files.isDirectory(model));
    }

    @Test
    void repeatedStartupPreservesMountedProjectAndNestedFiles() throws IOException {
        Path model = Files.createDirectory(root.resolve("muncie"));
        Path project = Files.writeString(model.resolve("WhiteRiver_Muncie.hms"), "project");
        Path data = Files.createDirectory(model.resolve("data"));
        Path input = Files.writeString(data.resolve("gage.dss"), "observations");

        for (int run = 0; run < 2; run++) {
            assertEquals(model, ModelDirectory.prepare(root, "muncie"));
            assertEquals("project", Files.readString(project));
            assertEquals("observations", Files.readString(input));
        }
    }

    @Test
    void failsWithoutReplacingAnExistingFile() throws IOException {
        Path file = Files.writeString(root.resolve("muncie"), "keep");
        assertThrows(IOException.class, () -> ModelDirectory.prepare(root, "muncie"));
        assertEquals("keep", Files.readString(file));
    }

    @Test
    void rejectsInvalidModelNames() {
        for (String name : new String[] {"", " ", ".", "..", "/model", "a/b", "a\\b"}) {
            assertThrows(IllegalArgumentException.class, () -> ModelDirectory.prepare(root, name));
        }
    }
}
