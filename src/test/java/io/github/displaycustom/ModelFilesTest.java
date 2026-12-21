package io.github.displaycustom;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ModelFilesTest {
    @Test void discoversNestedModelsAndGroupsSameIdAcrossDirectories(@TempDir Path root) throws Exception {
        Path direct = Files.writeString(root.resolve("top.json"), "{}");
        Path category = Files.createDirectories(root.resolve("角色").resolve("范例"));
        Path nested = Files.writeString(category.resolve("creeper_girl.json"), "{}");
        Path duplicate = Files.writeString(category.resolve("top.json"), "{}");
        Files.writeString(category.resolve("Preview.JSON"), "{}");
        Files.createDirectory(root.resolve("folder.json"));

        var files = ModelFiles.scan(root);
        assertEquals(Set.of("top", "creeper_girl"), files.keySet());
        assertEquals(List.of(nested), files.get("creeper_girl"));
        assertEquals(Set.of(direct, duplicate), Set.copyOf(files.get("top")));
    }
}
