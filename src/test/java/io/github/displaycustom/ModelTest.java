package io.github.displaycustom;

import com.google.gson.Gson;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ModelTest {
    @Test void nestedActionMenuValidatesAnimationAndOutfitReferences() throws Exception {
        String source = java.nio.file.Files.readString(java.nio.file.Path.of("src/test/resources/fixtures/action_menu_demo.json"));
        var menu = Model.read(new java.io.StringReader(source)).actionMenu();
        assertEquals(3, menu.pageSize());
        assertEquals("dialog", menu.mode());
        assertEquals("play", menu.entries().getFirst().entries().get(1).entries().getFirst().events().getFirst().type());
        assertEquals(List.of("gold_coat"), menu.initiallyHidden());
        assertThrows(IllegalArgumentException.class, () -> Model.read(new java.io.StringReader(source.replace("\"version\": 12", "\"version\": 11"))));
        assertThrows(IllegalArgumentException.class, () -> Model.read(new java.io.StringReader(source.replace("\"animation\":\"dance\"", "\"animation\":\"missing\""))));
        assertThrows(IllegalArgumentException.class, () -> Model.read(new java.io.StringReader(source.replace("\"show\":[\"blue_coat\"]", "\"show\":[\"missing\"]"))));
    }
    private Model demo() {
        return new Gson().fromJson(new InputStreamReader(getClass().getResourceAsStream("/fixtures/demo.json"), StandardCharsets.UTF_8), Model.class).validate();
    }
    @Test void modelFixtureLoads() { assertEquals(10, demo().parts().size()); }
    @Test void acceptsModelsAbovePreviousPartAnimationAndFrameLimits() {
        var template = demo().parts().getFirst();
        var parts = new java.util.ArrayList<Model.Part>();
        var frames = new java.util.ArrayList<Model.Keyframe>();
        var sounds = new java.util.ArrayList<Model.SoundEvent>();
        var animations = new java.util.LinkedHashMap<String, Model.Animation>();
        for (int i = 0; i < 1_025; i++) {
            parts.add(new Model.Part("piece_" + i, template.material(), template.position(), template.rotation(),
                template.scale(), new float[]{0,0,0}, 0));
        }
        for (int i = 0; i < 4_100; i++) {
            frames.add(new Model.Keyframe(i / 100f, template.position(), template.rotation(), template.scale()));
            if (i < 130) sounds.add(new Model.SoundEvent(i / 100f, "test:cue", 1, 1));
        }
        for (int i = 0; i < 33; i++) {
            var track = i == 0 ? frames : List.of(frames.getFirst());
            animations.put("clip_" + i, new Model.Animation(42, false, Map.of("piece_0", track), i == 0 ? sounds : null));
        }
        var model = new Model(3, "large_model", parts, animations, null, new Model.Playback(List.copyOf(animations.keySet()))).validate();
        assertEquals(1025, model.parts().size());
        assertEquals(33, model.animations().size());
        assertEquals(4100, model.animations().get("clip_0").tracks().get("piece_0").size());
        assertEquals(130, model.animations().get("clip_0").sounds().size());
        assertEquals(33, model.playback().animations().size());
    }
    @Test void rejectsDuplicateIdsAndBrokenScales() {
        var p=demo().parts().getFirst();
        assertThrows(IllegalArgumentException.class,()->new Model(1,"demo",List.of(p,p)).validate());
        var bad=new Model.Part("bad","IRON_BLOCK",new float[]{0,0,0},new float[]{0,0,0},new float[]{0,1,1},new float[]{0,0,0},0);
        assertThrows(IllegalArgumentException.class,()->new Model(1,"demo",List.of(bad)).validate());
        assertThrows(IllegalArgumentException.class,()->new Model(1,"../escape",List.of(p)).validate());
    }
    @Test void combinedRotationKeepsCenterAndMatchesEditorReference() {
        var p=new Model.Part("box","IRON_BLOCK",new float[]{2,3,4},new float[]{30,45,60},new float[]{1,2,3},new float[]{0,0,0},0);
        var matrix=Model.matrix(p,0,false);
        var center=matrix.transformPosition(new Vector3f(.5f,.5f,.5f));
        assertEquals(2,center.x,1e-5);assertEquals(3,center.y,1e-5);assertEquals(4,center.z,1e-5);
        var corner=matrix.transformPosition(new Vector3f(0,0,0));
        assertEquals(1.3749355686193363,corner.x,1e-5);
        assertEquals(2.94011525419727,corner.y,1e-5);
        assertEquals(2.2376980185442363,corner.z,1e-5);
    }
    @Test void stoppingRestoresStaticPose() {
        var p=demo().parts().get(5);
        assertTrue(Model.matrix(p,0,false).equals(Model.matrix(p,100,false),1e-6f));
        assertFalse(Model.matrix(p,0,false).equals(Model.matrix(p,.3125,true),1e-6f));
    }
    @Test void itemGeometryUsesItsNativeCenterWithoutTheBlockCornerOffset() {
        var block=demo().parts().getFirst();
        var item=new Model.Part(block.id(),block.material(),block.position(),block.rotation(),block.scale(),block.swing(),block.phase(),"display_custom:test/body");
        new Model(1,"test",List.of(item)).validate();
        var blockCenter=Model.matrix(block,0,false).transformPosition(new Vector3f(.5f,.5f,.5f));
        var itemCenter=Model.matrix(item,0,false).transformPosition(new Vector3f(0,0,0));
        assertTrue(blockCenter.equals(itemCenter,1e-5f));
        var bad=new Model.Part(block.id(),block.material(),block.position(),block.rotation(),block.scale(),block.swing(),0,"display_custom:../escape");
        assertThrows(IllegalArgumentException.class,()->new Model(1,"test",List.of(bad)).validate());
    }
}
