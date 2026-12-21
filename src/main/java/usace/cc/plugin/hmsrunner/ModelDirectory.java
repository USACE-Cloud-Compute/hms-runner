package usace.cc.plugin.hmsrunner;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Only isolated runs own their working directory. */
final class ModelDirectory implements AutoCloseable {
    private final Path source;
    private final Path work;
    private final boolean inPlace;
    private final Set<Path> aliases = new HashSet<>();
    private final Set<Path> outputs = new HashSet<>();
    private final Map<Path, BasicFileAttributes> templates = new HashMap<>();

    ModelDirectory(Path root, String name) throws IOException {
        this(root, name, null, null);
    }

    ModelDirectory(Path root, String name, String mountDir, String workingDir) throws IOException {
        if (name.isBlank() || name.equals(".") || name.equals("..")
                || name.contains("/") || name.contains("\\")) {
            throw new IllegalArgumentException("model-name must be a single directory name");
        }
        Path legacy = root.resolve(name);
        aliases.add(legacy);
        if (mountDir != null) {
            source = configuredPath(mountDir).toRealPath();
            if (!Files.isDirectory(source)) {
                throw new IOException("mount-dir must be an existing directory");
            }
            aliases.add(source);
        } else {
            // A working-dir alone requests SDK inputs only.
            source = workingDir == null ? legacy : null;
        }
        Path parent = workingDir == null ? Path.of(System.getProperty("java.io.tmpdir")).toRealPath()
                : configuredPath(workingDir);
        if (workingDir != null && source != null) {
            // Resolve existing ancestors before creating anything under a possible mount.
            Path ancestor = parent;
            while (ancestor.getParent() != null && Files.notExists(ancestor, LinkOption.NOFOLLOW_LINKS)) {
                ancestor = ancestor.getParent();
            }
            parent = ancestor.toRealPath().resolve(ancestor.relativize(parent));
            if (Files.exists(parent) && Files.isSameFile(source, parent)) {
                inPlace = true;
                work = source;
                return;
            }
            if (source.startsWith(parent)) {
                throw new IllegalArgumentException("working-dir cannot contain mount-dir");
            }
        }
        if (source != null && parent.startsWith(source)) {
            throw new IllegalArgumentException("Working directory cannot be inside the model source");
        }
        inPlace = false;
        work = Files.createTempDirectory(Files.createDirectories(parent), "hms-run-");
    }

    private Path configuredPath(String value) {
        Path path = Path.of(value).normalize();
        if (!path.isAbsolute() || path.getParent() == null) {
            throw new IllegalArgumentException("Model directories must be absolute, non-root paths");
        }
        aliases.add(path);
        return path;
    }

    boolean isInPlace() {
        return inPlace;
    }

    Path workingPath() {
        return work;
    }

    Path file(String name) {
        Path path = work.resolve(name).normalize();
        if (!path.startsWith(work) || path.equals(work) || Path.of(name).isAbsolute()) {
            throw new IllegalArgumentException("Expected a relative model file name");
        }
        return path;
    }

    String localPath(String value) {
        int prefixLength = 0;
        for (Path alias : aliases) {
            if (value.startsWith(alias + java.io.File.separator)) {
                prefixLength = Math.max(prefixLength, alias.toString().length() + 1);
            }
        }
        return prefixLength == 0 ? value : file(value.substring(prefixLength)).toString();
    }

    void declareOutput(String name) {
        outputs.add(file(name));
    }

    void copyMountedFiles() throws IOException {
        if (inPlace || source == null || Files.notExists(source, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        Files.walkFileTree(source, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attributes)
                    throws IOException {
                if (Files.isSameFile(dir, work)) {
                    throw new IOException("Working copy overlaps the mounted model");
                }
                Files.createDirectories(work.resolve(source.relativize(dir)));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path path, BasicFileAttributes attributes) throws IOException {
                if (!attributes.isRegularFile() || path.equals(source)) {
                    throw new IOException("Expected model directories and regular files only: " + path);
                }
                Path target = work.resolve(source.relativize(path));
                // An output from an earlier run must never seed this computation.
                if (!outputs.contains(target)) {
                    Files.copy(path, target);
                }
                return FileVisitResult.CONTINUE;
            }
        });
    }

    // Includes downloaded HDF templates and previous results from in-place runs.
    void recordTemplates() throws IOException {
        for (Path output : outputs) {
            if (Files.exists(output)) {
                templates.put(output, Files.readAttributes(output, BasicFileAttributes.class));
            }
        }
    }

    void verifyOutputs() throws IOException {
        for (Path output : outputs) {
            BasicFileAttributes current = Files.readAttributes(
                    output, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            BasicFileAttributes before = templates.get(output);
            if (!current.isRegularFile() || (before != null && before.size() == current.size()
                    && before.lastModifiedTime().equals(current.lastModifiedTime()))) {
                throw new IOException("Expected a new or updated model output: " + work.relativize(output));
            }
        }
    }

    @Override
    public void close() throws IOException {
        if (inPlace) {
            return;
        }
        Files.walkFileTree(work, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path path, BasicFileAttributes attributes) throws IOException {
                Files.delete(path);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path dir, IOException error) throws IOException {
                if (error != null) {
                    throw error;
                }
                Files.delete(dir);
                return FileVisitResult.CONTINUE;
            }
        });
    }
}
