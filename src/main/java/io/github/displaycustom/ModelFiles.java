package io.github.displaycustom;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

/** Model IDs come from file names. Directories only organize files on disk. */
final class ModelFiles {
    private static final Pattern NAME = Pattern.compile("([a-z0-9_-]{1,48})\\.json");

    private ModelFiles() {}

    static Model read(Path file) throws IOException {
        try (var reader = Files.newBufferedReader(file)) {
            return Model.read(reader);
        }
    }

    static Map<String, List<Path>> scan(Path root) throws IOException {
        Map<String, List<Path>> byId = new TreeMap<>();
        try (var paths = Files.find(root, Integer.MAX_VALUE, (path, attributes) ->
                attributes.isRegularFile() && NAME.matcher(path.getFileName().toString()).matches())) {
            for (Path file : paths.sorted().toList()) {
                String name = file.getFileName().toString();
                String id = name.substring(0, name.length() - ".json".length());
                byId.computeIfAbsent(id, ignored -> new ArrayList<>()).add(file);
            }
        } catch (UncheckedIOException error) {
            throw error.getCause();
        }
        return byId;
    }
}
