package io.github.displaycustom;

import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.UUID;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class CustomBlockTest {
    @Test void placedBlockMetadataSurvivesRestart(@TempDir Path directory) throws Exception {
        var file = directory.resolve("instances.json");
        var metadata = new PersistentModels.BlockPlacement(true, 45, 100, "[minecraft:damage=0]", "sulfur_cube", true);
        assertFalse(metadata.barrier());
        assertTrue(new PersistentModels.BlockPlacement(true, 45, 100, null).barrier());
        var value = new PersistentModels.Placed("a123b456", "block_example", UUID.randomUUID(), -2.5, 64, .5,
            45, 0, 0, 0, "activate", 1, true, metadata);
        var before = new PersistentModels(file);
        before.placed.put(value.id(), value);
        before.save();
        var after = new PersistentModels(file);
        after.load();
        assertEquals(value, after.placed.get(value.id()));
    }

    @Test void movementBasesRequireVersion15AndAcceptBothEntityTypes() {
        String json = """
            {"version":15,"name":"mobile","block":{"movementBase":"BASE"},
             "parts":[{"id":"shell","position":[0,0,0],"rotation":[0,0,0],"scale":[1,1,1]}]}
            """;
        for (String base : java.util.List.of("shulker", "sulfur_cube"))
            assertEquals(base, Model.read(new StringReader(json.replace("BASE", base))).block().movementBase());
        assertThrows(IllegalArgumentException.class, () -> Model.read(new StringReader(json.replace("BASE", "slime"))));
        assertThrows(IllegalArgumentException.class, () -> Model.read(new StringReader(json.replace("BASE", "shulker").replace(":15", ":14"))));
        String physics = json.replace("\"movementBase\"", "\"sulfurPhysics\":true,\"movementBase\"");
        assertTrue(Model.read(new StringReader(physics.replace("BASE", "sulfur_cube"))).block().hasSulfurPhysics());
        assertThrows(IllegalArgumentException.class, () -> Model.read(new StringReader(physics.replace("BASE", "shulker"))));
    }

    @Test void mobBasesCannotBeMinedWithSpearsAndShulkerUsesNativeCollision() {
        var shulker = new PersistentModels.BlockPlacement(true, 35, 8, null, "shulker");
        var fixed = new PersistentModels.BlockPlacement(true, 35, 8, null, "sulfur_cube");
        var bouncing = new PersistentModels.BlockPlacement(true, 35, 8, null, "sulfur_cube", true);
        assertFalse(shulker.barrier());
        assertTrue(shulker.nativeShulker());
        assertTrue(shulker.followsMob());
        assertTrue(shulker.legacyShulkerSupport());
        assertFalse(new PersistentModels.BlockPlacement(false, 35, 8, null, "shulker").nativeShulker());
        assertFalse(bouncing.barrier());
        assertFalse(fixed.followsMob());
        assertTrue(bouncing.followsMob());
        assertEquals(CustomBlocks.HitAction.IGNORE, CustomBlocks.hitAction(shulker, true, false));
        assertEquals(CustomBlocks.HitAction.IGNORE, CustomBlocks.hitAction(shulker, true, true));
        assertEquals(CustomBlocks.HitAction.MINE, CustomBlocks.hitAction(shulker, false, false));
        assertEquals(CustomBlocks.HitAction.IGNORE, CustomBlocks.hitAction(fixed, true, false));
        assertEquals(CustomBlocks.HitAction.PUSH, CustomBlocks.hitAction(bouncing, true, true));
        assertEquals(CustomBlocks.HitAction.PUSH, CustomBlocks.hitAction(bouncing, false, false));
        assertEquals(CustomBlocks.HitAction.MINE, CustomBlocks.hitAction(bouncing, false, true));
    }

    @Test void legacyShulkerSupportIsMigratedOnlyOnce(@TempDir Path directory) throws Exception {
        var file = directory.resolve("instances.json");
        var block = new PersistentModels.BlockPlacement(true, 35, 8, null, "shulker");
        var old = new PersistentModels.Placed("a123b456", "example", UUID.randomUUID(), .5, 64, .5,
            0, 0, 0, 0, null, 1, false, block);
        var migrated = old.withNativeSupport();
        assertTrue(old.block().legacyShulkerSupport());
        assertFalse(migrated.block().legacyShulkerSupport());
        assertSame(migrated, migrated.withNativeSupport());
        var store = new PersistentModels(file);
        store.placed.put(migrated.id(), migrated);
        store.save();
        var loaded = new PersistentModels(file);
        loaded.load();
        assertEquals(migrated, loaded.placed.get(old.id()));
    }

    @Test void blockModelsPermitLargeGeometryAndResourcePackContainsTheirItem() throws Exception {
        String text;
        try (var file = getClass().getResourceAsStream("/models/block_example.json")) {
            text = new String(file.readAllBytes(), StandardCharsets.UTF_8);
        }
        var model = Model.read(new StringReader(text.replace("[1,0.44,1]", "[70,0.44,70]")));
        assertEquals(70, model.parts().getFirst().scale()[0]);
        assertEquals(30, model.block().miningTicks());
        assertThrows(IllegalArgumentException.class, () -> Model.read(new StringReader(text.replace("\"version\": 13", "\"version\": 12"))));
        assertThrows(IllegalArgumentException.class, () -> Model.read(new StringReader(text.replace("display_custom:block_items/example", "other:block_items/example"))));
        var paths = new java.util.HashSet<String>();
        try (var zip = new ZipInputStream(getClass().getResourceAsStream("/resourcepacks/display-custom-block-items.zip"))) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) paths.add(entry.getName());
        }
        assertTrue(paths.contains("assets/display_custom/items/block_items/example.json"));
        assertTrue(paths.contains("assets/display_custom/models/block_items/example.json"));
        assertTrue(paths.contains("assets/display_custom/textures/item/block_items/example.png"));
    }

    @Test void facingAndBlastResistanceUseConfiguredInputs() {
        assertEquals(new CustomBlocks.Facing(28, -17), CustomBlocks.facing("auto", 28, -17));
        assertEquals(new CustomBlocks.Facing(-90, 0), CustomBlocks.facing("east", 0, 0));
        assertTrue(CustomBlocks.blastBreaks(4, 2, 1));
        assertFalse(CustomBlocks.blastBreaks(4, 2, 12));
        assertFalse(CustomBlocks.blastBreaks(4, 8, 0));
    }
}
