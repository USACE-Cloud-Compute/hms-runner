package usace.cc.plugin.hmsrunner;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

final class ModelDirectory {
    private ModelDirectory() {}

    static Path prepare(Path root, String name) throws IOException {
        if (name.isBlank() || name.equals(".") || name.equals("..")
                || name.contains("/") || name.contains("\\")) {
            throw new IllegalArgumentException("model-name must be a single directory name");
        }
        Path directory = root.resolve(name);
        // A bind mount can contain the user's only copy of the project.
        if (Files.isSymbolicLink(directory)) {
            throw new IOException("model directory cannot be a symbolic link");
        }
        return Files.createDirectories(directory);
    }
}
