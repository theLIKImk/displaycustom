package io.github.displaycustom;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.command.CommandSender;

final class CommandHelp {
    record Entry(String command, String key) {
        String root() { return command.split(" ", 2)[0]; }
    }

    record Section(String id, List<Entry> entries) {
        Section(String id, Entry... entries) { this(id, List.of(entries)); }
    }

    private static final List<Section> SECTIONS = List.of(
        new Section("info", new Entry("help", "help"), new Entry("version", "version"),
            new Entry("about", "about"), new Entry("list", "list"), new Entry("modelinfo", "modelinfo"),
            new Entry("pack", "pack")),
        new Section("player", new Entry("ui playerModelList", "ui"), new Entry("use", "use"),
            new Entry("takeoff", "takeoff"), new Entry("showmemodel", "showmemodel"), new Entry("menu", "menu")),
        new Section("models", new Entry("spawn", "spawn"), new Entry("play", "play"), new Entry("stop", "stop"),
            new Entry("remove", "remove")),
        new Section("blocks", new Entry("block setblock", "setblock"), new Entry("block move", "move"),
            new Entry("block give", "give")),
        new Section("admin", new Entry("debug playerstatus", "playerstatus"),
            new Entry("debug modelIDTag", "modelidtag"), new Entry("reload", "reload"), new Entry("clear", "clear")));

    static final List<String> COMMANDS = SECTIONS.stream().flatMap(section -> section.entries.stream())
        .map(Entry::root).distinct().toList();

    private CommandHelp() {}

    private static List<Section> visibleSections(CommandSender sender) {
        return SECTIONS.stream()
            .map(section -> new Section(section.id, section.entries.stream()
                .filter(entry -> DisplayCustomPlugin.allowed(sender, entry.root())).toList()))
            .filter(section -> !section.entries.isEmpty()).toList();
    }

    static List<String> categories(CommandSender sender) {
        return visibleSections(sender).stream().map(Section::id).toList();
    }

    static void show(DisplayCustomPlugin plugin, CommandSender sender, String category) {
        var sections = visibleSections(sender);
        if (category != null && sections.stream().noneMatch(section -> section.id.equals(category))) {
            throw Messages.failure("help.category.invalid", String.join(", ", categories(sender)));
        }
        sender.sendMessage(title(plugin.msg(sender, "help.title", plugin.msg(sender, "plugin.name"))));
        if (category == null) {
            var shortcuts = Component.text(plugin.msg(sender, "help.category.label") + "  ", NamedTextColor.GRAY);
            for (Section section : sections) {
                shortcuts = shortcuts.append(Component.text("[" + section.id + "] ", NamedTextColor.AQUA)
                    .clickEvent(ClickEvent.runCommand("/dc help " + section.id)));
            }
            sender.sendMessage(shortcuts);
        }
        for (Section section : sections) {
            if (category != null && !section.id.equals(category)) continue;
            sender.sendMessage(Component.text(plugin.msg(sender, "help.category." + section.id), NamedTextColor.GOLD)
                .decorate(TextDecoration.BOLD));
            for (Entry entry : section.entries) {
                String key = "help.entry." + entry.key;
                String command = "/dc " + entry.command;
                String arguments = plugin.msg(sender, key + ".args");
                if (entry.key.equals("use") && DisplayCustomPlugin.canUseOthers(sender)) {
                    arguments += " " + plugin.msg(sender, key + ".other");
                }
                sender.sendMessage(Component.text("  " + command, NamedTextColor.AQUA)
                    .append(Component.text(arguments.isEmpty() ? "" : " " + arguments, NamedTextColor.WHITE))
                    .append(Component.text("  ·  " + plugin.msg(sender, key + ".description"), NamedTextColor.GRAY))
                    .clickEvent(ClickEvent.suggestCommand(command + " ")));
            }
        }
    }

    static Component title(String text) {
        return Component.text(text, NamedTextColor.GOLD).decorate(TextDecoration.BOLD);
    }
}
