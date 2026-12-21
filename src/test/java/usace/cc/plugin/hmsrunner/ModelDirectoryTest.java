package usace.cc.plugin.hmsrunner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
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
    void copiesExplicitMountWithOrWithoutCustomScratchSpace() throws IOException {
        Path source = Files.createDirectory(root.resolve("original"));
        Path project = Files.writeString(source.resolve("model.hms"), "original");
        Path scratch = Files.createDirectory(root.resolve("scratch"));
        Path keep = Files.writeString(scratch.resolve("keep"), "keep");
        for (String parent : new String[] {null, scratch.toString()}) {
            Path copy;
            try (ModelDirectory run = new ModelDirectory(root, "model", source.toString(), parent)) {
                assertFalse(run.isInPlace());
                run.copyMountedFiles();
                copy = run.workingPath();
                if (parent != null) {
                    assertEquals(scratch, copy.getParent());
                    assertEquals(run.file("model.hms").toString(),
                            run.localPath(scratch.resolve("model.hms").toString()));
                }
                assertEquals("original", Files.readString(run.file("model.hms")));
                Files.writeString(Path.of(run.localPath(project.toString())), "changed");
            }
            assertFalse(Files.exists(copy));
            assertEquals("original", Files.readString(project));
            assertEquals("keep", Files.readString(keep));
        }
    }

    @Test
    void workingDirectoryAloneStartsEmpty() throws IOException {
        Path legacy = Files.createDirectory(root.resolve("model"));
        Files.writeString(legacy.resolve("previous"), "old");
        Path scratch = root.resolve("new/scratch");
        try (ModelDirectory run = new ModelDirectory(root, "model", null, scratch.toString())) {
            run.copyMountedFiles();
            assertFalse(run.isInPlace());
            assertEquals(scratch, run.workingPath().getParent());
            assertFalse(Files.exists(run.file("previous")));
        }
        assertTrue(Files.isDirectory(scratch));
    }

    @Test
    void equivalentDirectoriesPersistChangesAndRejectUnchangedResults() throws IOException {
        Path source = Files.createDirectory(root.resolve("original"));
        Path result = Files.writeString(source.resolve("result"), "old");
        try (ModelDirectory run = new ModelDirectory(root, "model",
                source.toString(), source.resolve(".").toString())) {
            assertTrue(run.isInPlace());
            assertTrue(Files.isSameFile(source, run.workingPath()));
            run.declareOutput("result");
            run.copyMountedFiles();
            run.recordTemplates();
            assertThrows(IOException.class, run::verifyOutputs);
            Files.writeString(run.file("result"), "computed");
            run.verifyOutputs();
        }
        assertEquals("computed", Files.readString(result));
    }

    @Test
    void rejectsNestedPathsBeforeCreatingWorkingDirectory() throws IOException {
        Path source = Files.createDirectory(root.resolve("source"));
        Path nested = source.resolve("new/work");
        for (String work : new String[] {nested.toString(), root.toString(), "", "relative"}) {
            assertThrows(IllegalArgumentException.class,
                    () -> new ModelDirectory(root, "model", source.toString(), work));
        }
        assertFalse(Files.exists(nested));
        assertThrows(IOException.class, () -> new ModelDirectory(root, "model", nested.toString(), null));
    }

    @Test
    void runsWithoutCreatingAnAbsentMount() throws IOException {
        try (ModelDirectory run = new ModelDirectory(root, "White River")) {
            run.copyMountedFiles();
            assertTrue(Files.isDirectory(run.workingPath()));
            assertFalse(Files.exists(root.resolve("White River")));
        }
    }

    @Test
    void failedRunAndRetryLeaveMountedProjectAndDataIntact() throws IOException {
        Path model = Files.createDirectory(root.resolve("muncie"));
        Path project = Files.writeString(model.resolve("WhiteRiver_Muncie.hms"), "project");
        Path data = Files.createDirectory(model.resolve("data"));
        Path input = Files.writeString(data.resolve("gage.dss"), "observations");
        Path previous = Files.writeString(model.resolve("Dec2013.dss"), "previous");
        ModelDirectory first = new ModelDirectory(root, "muncie");
        assertThrows(InterruptedException.class, () -> {
            try (first) {
                first.declareOutput("Dec2013.dss");
                first.copyMountedFiles();
                Files.writeString(Path.of(first.localPath(project.toString())), "changed");
                Files.writeString(first.file("data/gage.dss"), "download");
                Files.writeString(first.file("Dec2013.dss"), "partial");
                throw new InterruptedException();
            }
        });
        assertFalse(Files.exists(first.workingPath()));
        try (ModelDirectory retry = new ModelDirectory(root, "muncie")) {
            assertNotEquals(first.workingPath(), retry.workingPath());
            retry.declareOutput("Dec2013.dss");
            retry.copyMountedFiles();
            retry.recordTemplates();
            assertEquals("project", Files.readString(retry.file("WhiteRiver_Muncie.hms")));
            assertEquals("observations", Files.readString(retry.file("data/gage.dss")));
            assertFalse(Files.exists(retry.file("Dec2013.dss")));
            assertThrows(IOException.class, retry::verifyOutputs);
            Files.writeString(retry.file("Dec2013.dss"), "new");
            retry.verifyOutputs();
        }
        assertEquals("project", Files.readString(project));
        assertEquals("observations", Files.readString(input));
        assertEquals("previous", Files.readString(previous));
    }

    @Test
    void checksEveryOutputIncludingDownloadedTemplatesBeforeTransfer() throws IOException {
        try (ModelDirectory run = new ModelDirectory(root, "muncie")) {
            run.declareOutput("first.dss");
            run.declareOutput("template.hdf");
            Path template = Files.writeString(run.file("template.hdf"), "template");
            run.recordTemplates();
            Files.writeString(run.file("first.dss"), "result");
            assertThrows(IOException.class, run::verifyOutputs);
            Files.writeString(template, "computed result");
            run.verifyOutputs();
        }
    }

    @Test
    void redirectsModelPathsOnly() throws IOException {
        try (ModelDirectory run = new ModelDirectory(root, "muncie")) {
            String other = root.resolve("muncie-other/result.dss").toString();
            assertEquals(other, run.localPath(other));
            assertEquals("remote/key", run.localPath("remote/key"));
            assertEquals(run.file("data/a.dss").toString(),
                    run.localPath(root.resolve("muncie/data/a.dss").toString()));
            assertThrows(IllegalArgumentException.class, () -> run.file("../outside"));
            assertThrows(IllegalArgumentException.class, () -> run.file(other));
        }
    }

    @Test
    void failsWithoutReplacingAnExistingFile() throws IOException {
        Path file = Files.writeString(root.resolve("muncie"), "keep");
        try (ModelDirectory run = new ModelDirectory(root, "muncie")) {
            assertThrows(IOException.class, run::copyMountedFiles);
        }
        assertEquals("keep", Files.readString(file));
    }

    @Test
    void rejectsInvalidModelNames() {
        for (String name : new String[] {"", " ", ".", "..", "/model", "a/b", "a\\b"}) {
            assertThrows(IllegalArgumentException.class, () -> new ModelDirectory(root, name));
        }
    }
}
