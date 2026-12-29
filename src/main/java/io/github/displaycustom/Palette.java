package io.github.displaycustom;

import org.bukkit.Color;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.meta.ItemMeta;

public final class Palette {
    private static final String PREFIX = "display_custom:colors/";
    private static final NamespacedKey RGB_MODEL = new NamespacedKey("display_custom", "colors/rgb");
    private Palette() {}
    public static String key(String hex) {
        if(hex==null || !hex.matches("#[0-9a-fA-F]{6}"))throw Messages.failure("error.model.legacy-color");
        StringBuilder key=new StringBuilder("display_custom:colors/");
        for(int i=1;i<7;i+=2)key.append(String.format("%02x",Math.round(Integer.parseInt(hex.substring(i,i+2),16)/17f)*17));
        return key.toString();
    }
    public static boolean validReference(String key) {
        if(!key.startsWith(PREFIX))return true;
        String code=key.substring(PREFIX.length());
        if(java.util.Set.of("white","black","light_gray","gray","brown","lime","magenta","light_blue","red","orange","yellow","green","cyan","blue","purple","pink").contains(code))return true;
        return code.matches("[0-9a-f]{6}");
    }

    static Integer dynamicColor(String key) {
        if (!key.startsWith(PREFIX)) return null;
        String code = key.substring(PREFIX.length());
        if (!code.matches("[0-9a-f]{6}") || code.charAt(0) == code.charAt(1)
            && code.charAt(2) == code.charAt(3) && code.charAt(4) == code.charAt(5)) return null;
        return Integer.parseInt(code, 16);
    }

    static void applyModel(ItemMeta meta, String key) {
        Integer rgb = dynamicColor(key);
        meta.setItemModel(rgb == null ? NamespacedKey.fromString(key) : RGB_MODEL);
        if (rgb != null) {
            var data = meta.getCustomModelDataComponent();
            var colors = new java.util.ArrayList<>(data.getColors());
            if (colors.isEmpty()) colors.add(Color.fromRGB(rgb));
            else colors.set(0, Color.fromRGB(rgb));
            data.setColors(colors);
            meta.setCustomModelDataComponent(data);
        }
    }
}
