package io.github.displaycustom;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntUnaryOperator;

final class AnimationVariants {
    record Group(String trigger, String mode, List<String> animations) {}

    private final Map<String, Integer> sequence = new HashMap<>();

    static void validate(Map<String, Group> groups, Map<String, Model.Animation> clips) {
        Set<String> triggers = new HashSet<>();
        for (var entry : groups.entrySet()) {
            String id = entry.getKey();
            Group group = entry.getValue();
            if (!id.matches("[a-z][a-z0-9_-]{0,47}") || Set.of("constructor", "prototype").contains(id) || group == null
                || group.mode == null || !Set.of("random", "sequence").contains(group.mode)
                || group.animations == null || group.animations.isEmpty() || group.animations.size() > 64
                || group.animations.stream().anyMatch(name -> name == null || clips == null || !clips.containsKey(name))
                || group.trigger != null && (clips == null || !clips.containsKey(group.trigger) || !triggers.add(group.trigger)
                    || groups.containsKey(group.trigger) && !id.equals(group.trigger))
                || clips != null && clips.containsKey(id) && !id.equals(group.trigger)) {
                throw Messages.failure("error.model.animation-group");
            }
            if (group.trigger != null && clips.get(group.trigger).isHurt()
                && group.animations.stream().anyMatch(name -> clips.get(name).loop()))
                throw Messages.failure("error.model.animation-group");
        }
    }

    String choose(Map<String, Group> groups, String requested, IntUnaryOperator random) {
        if (groups == null || requested == null) return requested;
        Group group = groups.get(requested);
        String key = requested;
        if (group == null) {
            for (var entry : groups.entrySet()) if (requested.equals(entry.getValue().trigger)) {
                key = entry.getKey();
                group = entry.getValue();
                break;
            }
        }
        if (group == null) return requested;
        int count = group.animations.size();
        if (group.mode.equals("random")) return group.animations.get(random.applyAsInt(count));
        int index = sequence.getOrDefault(key, 0) % count;
        sequence.put(key, (index + 1) % count);
        return group.animations.get(index);
    }

    void copyFrom(AnimationVariants previous) { sequence.putAll(previous.sequence); }
}
