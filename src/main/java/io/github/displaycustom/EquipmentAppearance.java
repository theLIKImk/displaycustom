package io.github.displaycustom;

import java.util.List;
import java.util.Set;

record EquipmentAppearance(String slot, String state, List<String> items, Visual item, List<String> show, List<String> hide) {
    private static final Set<String> SLOTS = Set.of("left", "right", "head", "chest", "legs", "feet");

    record Visual(String material, String itemModel) {}

    boolean hand() { return "left".equals(slot) || "right".equals(slot); }
    boolean usingOnly() { return "using".equals(state); }

    void validate(Set<String> nodeIds, Set<String> heldHands) {
        if (slot == null || !SLOTS.contains(slot)
            || state != null && !"equipped".equals(state) && (!"using".equals(state) || !hand())
            || items == null || items.isEmpty() || items.size() > 64 || items.stream().anyMatch(value -> !ItemAction.validSelector(value))
            || show != null && !nodeIds.containsAll(show) || hide != null && !nodeIds.containsAll(hide)
            || item == null && (show == null || show.isEmpty()) && (hide == null || hide.isEmpty())
            || item != null && (!hand() || !heldHands.contains(slot) || item.material == null || !item.material.matches("[A-Z0-9_]+")
                || item.itemModel != null && !item.itemModel.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))) {
            throw Messages.failure("error.model.equipment-appearance");
        }
    }

    static EquipmentAppearance best(List<EquipmentAppearance> rules, String slot, boolean using, String material, String modelId) {
        EquipmentAppearance chosen = null;
        int best = 0;
        for (var rule : rules) {
            if (!rule.slot.equals(slot) || rule.usingOnly() && !using) continue;
            for (String selector : rule.items) {
                int specificity = ItemAction.rank(selector, material, modelId);
                int score = specificity == 0 ? 0 : specificity * 2 + (rule.usingOnly() ? 1 : 0);
                if (score > best) {
                    chosen = rule;
                    best = score;
                }
            }
        }
        return chosen;
    }
}
