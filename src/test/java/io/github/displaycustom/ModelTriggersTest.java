package io.github.displaycustom;

import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ModelTriggersTest {
    private static String example() throws Exception {
        return Files.readString(Path.of("docs/examples/equipment_variants.json"));
    }

    @Test void selectsOneAnimationPerTriggerAndKeepsSequencePerInstance() throws Exception {
        var model = Model.read(new StringReader(example()));
        var groups = model.animationGroups();
        var first = new AnimationVariants();
        var second = new AnimationVariants();
        assertEquals("atk1", ItemAction.select(model,"use","IRON_SWORD",null));
        assertTrue(model.playableAnimations().containsKey("attack"));
        assertEquals("atk1", first.choose(groups,"atk1",count -> fail("Expected sequential choice")));
        assertEquals("atk2", first.choose(groups,"attack",count -> fail("Expected sequential choice")));
        assertEquals("atk1", second.choose(groups,"atk1",count -> fail("Expected sequential choice")));
        assertEquals("atk3", first.choose(groups,"atk1",count -> fail("Expected sequential choice")));
        assertEquals("atk1", first.choose(groups,"atk1",count -> fail("Expected sequential choice")));
        assertEquals("idle", first.choose(groups,"idle",count -> fail("Expected unchanged clip")));
    }

    @Test void randomChoicesAllowConsecutiveRepeats() {
        var choices = new AnimationVariants();
        var groups = Map.of("attack",new AnimationVariants.Group("atk1","random",List.of("atk1","atk2","atk3")));
        var drawn = List.of(0,2,1,1,1,0).iterator();
        var played = new ArrayList<String>();
        while (drawn.hasNext()) played.add(choices.choose(groups,"atk1",count -> {
            assertEquals(3,count);
            return drawn.next();
        }));
        assertEquals(List.of("atk1","atk3","atk2","atk2","atk2","atk1"),played);
    }

    @Test void matchesPhysicalSlotsAndKeepsUnconfiguredItems() throws Exception {
        var model = Model.read(new StringReader(example()));
        var rules = new ArrayList<>(model.equipmentAppearance());
        assertEquals("BLAZE_ROD", EquipmentAppearance.best(rules,"left",false,"IRON_SWORD",null).item().material());
        assertNull(EquipmentAppearance.best(rules,"right",false,"IRON_SWORD",null));
        assertNull(EquipmentAppearance.best(rules,"chest",false,"DIAMOND_CHESTPLATE",null));
        assertEquals(List.of("jetpack"), EquipmentAppearance.best(rules,"chest",false,"ELYTRA",null).show());
        assertEquals(List.of("shirt"), EquipmentAppearance.best(rules,"chest",false,"IRON_CHESTPLATE",null).hide());
        var custom = new EquipmentAppearance("left","using",List.of("test:staff"),null,List.of("shirt"),null);
        rules.add(custom);
        assertSame(custom,EquipmentAppearance.best(rules,"left",true,"IRON_SWORD","test:staff"));
        assertEquals("BLAZE_ROD",EquipmentAppearance.best(rules,"left",false,"IRON_SWORD","test:staff").item().material());
    }

    @Test void rejectsOldVersionAndBrokenReferences() throws Exception {
        String example = example();
        assertThrows(IllegalArgumentException.class,() -> Model.read(new StringReader(example.replace("\"version\": 14","\"version\": 13"))));
        assertThrows(IllegalArgumentException.class,() -> Model.read(new StringReader(example.replace("\"atk3\"]","\"missing\"]"))));
        assertThrows(IllegalArgumentException.class,() -> Model.read(new StringReader(example.replace("\"jetpack\"]","\"unknown\"]"))));
    }
}
