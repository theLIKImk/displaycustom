package io.github.displaycustom;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

final class EquippedAppearance {
    private static final Map<String, EquipmentSlot> ARMOR_SLOTS = Map.of("head", EquipmentSlot.HEAD,
        "chest", EquipmentSlot.CHEST, "legs", EquipmentSlot.LEGS, "feet", EquipmentSlot.FEET);

    private record Parts(List<String> show, List<String> hide) {}
    private record Selection(Material material, String itemModel, boolean using) {}

    private final Map<String, List<EquipmentAppearance>> rules = new HashMap<>();
    private final Map<EquipmentAppearance, Parts> parts = new HashMap<>();
    private final Map<EquipmentAppearance, ItemStack> replacements = new HashMap<>();
    private final Map<EquipmentSlot, Selection> previous = new EnumMap<>(EquipmentSlot.class);
    private final Map<String, EquipmentAppearance> active = new HashMap<>();
    private final Set<String> defaultHidden = new HashSet<>();
    private final Set<String> hidden = new HashSet<>();
    private Boolean leftMain;

    EquippedAppearance(Model model) {
        for (var rule : model.equipmentAppearance()) {
            var targets = new Parts(expand(model, rule.show()), expand(model, rule.hide()));
            parts.put(rule, targets);
            defaultHidden.addAll(targets.show());
            if (rule.item() != null) {
                var replacement = new ItemStack(Material.matchMaterial(rule.item().material()));
                if (rule.item().itemModel() != null)
                    replacement.editMeta(meta -> meta.setItemModel(NamespacedKey.fromString(rule.item().itemModel())));
                replacements.put(rule, replacement);
            }
        }
        model.equipmentAppearance().stream().map(EquipmentAppearance::slot).distinct().forEach(slot ->
            rules.put(slot, model.equipmentAppearance().stream().filter(rule -> rule.slot().equals(slot)).toList()));
        hidden.addAll(defaultHidden);
    }

    private static List<String> expand(Model model, List<String> ids) {
        return ids == null ? List.of() : ids.stream()
            .flatMap(id -> DisplayCustomPlugin.menuParts(model, id).stream()).distinct().toList();
    }

    boolean update(Player player, boolean mainIsLeft, String using) {
        boolean handChanged = leftMain == null || leftMain != mainIsLeft;
        leftMain = mainIsLeft;
        boolean changed = false;
        for (var entry : rules.entrySet()) {
            String slot = entry.getKey();
            EquipmentSlot source = ARMOR_SLOTS.get(slot);
            if (source == null)
                source = slot.equals("left") == mainIsLeft ? EquipmentSlot.HAND : EquipmentSlot.OFF_HAND;
            ItemStack stack = player.getInventory().getItem(source);
            var current = new Selection(stack.getType(), DisplayCustomPlugin.itemModel(stack), slot.equals(using));
            if (current.equals(previous.put(source, current)) && !handChanged) continue;
            var rule = current.material().isAir() ? null
                : EquipmentAppearance.best(entry.getValue(), slot, current.using(), current.material().name(), current.itemModel());
            var old = rule == null ? active.remove(slot) : active.put(slot, rule);
            changed |= !java.util.Objects.equals(old, rule);
        }
        if (changed) {
            hidden.clear();
            hidden.addAll(defaultHidden);
            for (var rule : active.values()) hidden.removeAll(parts.get(rule).show());
            for (var rule : active.values()) hidden.addAll(parts.get(rule).hide());
        }
        return changed;
    }

    boolean hidden(String part) { return hidden.contains(part); }
    boolean replacesChest() { return active.containsKey("chest"); }
    ItemStack item(String hand) {
        var rule = active.get(hand);
        return rule == null ? null : replacements.get(rule);
    }
}
