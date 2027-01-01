package io.github.displaycustom;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;

record ModelActionMenu(String mode, Integer pageSize, Text title, List<Text> description, List<String> initiallyHidden, List<Entry> entries) {
    private static final String KEY_PATTERN = "[a-z0-9_.-]+:[a-z0-9_./-]+";

    record Text(String text, String color, Boolean bold, Boolean italic, Boolean underlined, Boolean strikethrough) {
        Component component() {
            var value = Component.text(text).decoration(TextDecoration.ITALIC, Boolean.TRUE.equals(italic));
            if (color != null) value = value.color(TextColor.fromHexString(color));
            if (Boolean.TRUE.equals(bold)) value = value.decorate(TextDecoration.BOLD);
            if (Boolean.TRUE.equals(underlined)) value = value.decorate(TextDecoration.UNDERLINED);
            if (Boolean.TRUE.equals(strikethrough)) value = value.decorate(TextDecoration.STRIKETHROUGH);
            return value;
        }
        void check() {
            if (text == null || text.length() > 256 || color != null && !color.matches("#[0-9a-fA-F]{6}")) invalid();
        }
    }

    record Icon(String material, String itemModel, Boolean glint, String sprite, String atlas) {
        static final Icon DEFAULT = new Icon("PAPER", null, null, null, null);

        Material type() {
            return Material.matchMaterial(material);
        }

        ItemStack item() {
            var item = new ItemStack(type());
            item.editMeta(meta -> {
                if (itemModel != null) meta.setItemModel(NamespacedKey.fromString(itemModel));
                if (glint != null) meta.setEnchantmentGlintOverride(glint);
            });
            return item;
        }

        void check() {
            if (material == null || !material.matches("[A-Z0-9_]+")) invalid();
            var type = type();
            if (type == null || type == Material.AIR || type == Material.CAVE_AIR || type == Material.VOID_AIR) invalid();
            for (String key : new String[]{itemModel, sprite, atlas}) {
                if (key != null && (key.length() > 128 || !key.matches(KEY_PATTERN))) invalid();
            }
        }
    }

    record Entry(Text label, List<Text> description, Icon icon, List<Entry> entries, List<Event> events,
                 Condition when, Text activeLabel, List<Text> activeDescription) {
        Icon appearance() { return icon == null ? Icon.DEFAULT : icon; }
        Text label(boolean active) { return active && activeLabel != null ? activeLabel : label; }
        List<Text> description(boolean active) { return active && activeDescription != null ? activeDescription : description; }
    }

    record Condition(String animation, String visible, Boolean modelVisible) {}
    record Event(String type, String animation, Double speed, String target, List<String> show, List<String> hide) {}

    void validateIconMaterials() {
        var levels = new ArrayDeque<List<Entry>>();
        levels.push(entries);
        while (!levels.isEmpty()) {
            for (Entry entry : levels.pop()) {
                if (!entry.appearance().type().isItem()) invalid();
                if (entry.entries != null) levels.push(entry.entries);
            }
        }
    }

    void validate(Set<String> targets, Map<String, Model.Animation> clips) {
        if (mode != null && !Set.of("chest", "dialog").contains(mode)) invalid();
        if (pageSize != null && (pageSize < 1 || pageSize > 45)) invalid();
        if (title == null) invalid();
        title.check();
        checkDescription(description);
        checkTargets(initiallyHidden, targets);
        if (entries == null) invalid();
        var levels = new ArrayDeque<List<Entry>>();
        levels.push(entries);
        while (!levels.isEmpty()) checkEntries(levels.pop(), targets, clips, levels);
    }

    private static void checkEntries(List<Entry> entries, Set<String> targets, Map<String, Model.Animation> clips,
                                     ArrayDeque<List<Entry>> levels) {
        if (entries.isEmpty()) invalid();
        for (Entry entry : entries) {
            if (entry == null || entry.label == null
                || (entry.entries == null) == (entry.events == null)) invalid();
            entry.label.check();
            checkDescription(entry.description);
            checkDescription(entry.activeDescription);
            if (entry.activeLabel != null) entry.activeLabel.check();
            if (entry.when != null) {
                var test = entry.when;
                if (test.animation == null && test.visible == null && test.modelVisible == null
                    || test.animation != null && (clips == null || !clips.containsKey(test.animation))
                    || test.visible != null && !targets.contains(test.visible)) invalid();
            } else if (entry.activeLabel != null || entry.activeDescription != null) invalid();
            if (entry.icon != null) entry.icon.check();
            if (entry.entries != null) levels.push(entry.entries);
            else {
                if (entry.events.isEmpty()) invalid();
                for (Event event : entry.events) checkEvent(event, targets, clips);
            }
        }
    }

    private static void checkEvent(Event event, Set<String> targets, Map<String, Model.Animation> clips) {
        if (event == null || event.type == null) invalid();
        switch (event.type) {
            case "play" -> {
                if (event.animation == null || clips == null || !clips.containsKey(event.animation)
                    || event.speed != null && (!Double.isFinite(event.speed) || event.speed < .05 || event.speed > 20)) invalid();
            }
            case "stop" -> {}
            case "show", "hide", "toggle" -> {
                if (event.target != null && !targets.contains(event.target)) invalid();
            }
            case "outfit" -> {
                checkTargets(event.show, targets);
                checkTargets(event.hide, targets);
                if ((event.show == null || event.show.isEmpty()) && (event.hide == null || event.hide.isEmpty())) invalid();
            }
            default -> invalid();
        }
    }

    private static void checkDescription(List<Text> lines) {
        if (lines == null) return;
        for (Text line : lines) {
            if (line == null) invalid();
            line.check();
        }
    }

    private static void checkTargets(List<String> ids, Set<String> targets) {
        if (ids == null) return;
        if (!targets.containsAll(ids) || ids.size() != new HashSet<>(ids).size()) invalid();
    }

    private static void invalid() { throw Messages.failure("error.menu.definition"); }
}
