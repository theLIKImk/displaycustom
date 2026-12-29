package io.github.displaycustom;

import static org.junit.jupiter.api.Assertions.*;

import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class PlayerModelListTest {
    @Test void sixCardsAndNavigationFitWithinGguiLayoutLimits() {
        var form = PlayerModelList.layout().build();
        var controls = form.getConfigurationSection("controls");
        assertNotNull(controls);
        assertEquals(24, controls.getKeys(false).size());
        for (String id : controls.getKeys(false)) {
            var control = controls.getConfigurationSection(id);
            assertNotNull(control);
            double x = control.getDouble("x"), y = control.getDouble("y");
            double width = control.getDouble("width"), height = control.getDouble("height");
            assertTrue(width >= .12 && height >= .08, id);
            assertTrue(Math.abs(x) + width / 2 <= 1.2, id);
            assertTrue(y - height / 2 >= -.75 && y + height / 2 <= .55, id);
        }
        assertEquals(1, PlayerModelList.pageCount(0));
        assertEquals(1, PlayerModelList.pageCount(6));
        assertEquals(2, PlayerModelList.pageCount(7));
    }

    @Test void thumbnailUsesBaseAppearanceAndSkipsHeldPlaceholders() throws Exception {
        var json = Files.readString(Path.of("docs/examples/equipment_variants.json"));
        var model = Model.read(new StringReader(json));
        var ids = new ModelThumbnail(model).parts().stream().map(part -> part.part().id()).toList();
        assertEquals(java.util.List.of("shirt", "head", "legs", "left_sleeve", "right_sleeve"), ids);
    }
}
