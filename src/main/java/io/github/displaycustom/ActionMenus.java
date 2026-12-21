package io.github.displaycustom;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.object.ObjectContents;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

final class ActionMenus implements Listener {
    private static final int CHEST_PAGE_SIZE = 45;
    private static final ClickCallback.Options CALLBACK = ClickCallback.Options.builder().lifetime(Duration.ofMinutes(5)).build();

    record Target(String id, Model model, Object identity) {}
    private record Level(Component title, List<ModelActionMenu.Text> description, List<ModelActionMenu.Entry> entries) {}
    private record Page(Level level, int index, Page parent) {}
    private record Session(Target target, Page page, boolean dialog) {}

    private static final class Chest implements InventoryHolder {
        final Session session;
        final Map<Integer, Runnable> buttons = new HashMap<>();
        final Inventory inventory;

        Chest(Session session, Component title) {
            this.session = session;
            inventory = Bukkit.createInventory(this, 54, title);
        }

        @Override public Inventory getInventory() { return inventory; }
    }

    private final DisplayCustomPlugin plugin;
    private final Map<UUID, Session> sessions = new HashMap<>();

    ActionMenus(DisplayCustomPlugin plugin) { this.plugin = plugin; }

    void open(Player player, Target target, String mode) {
        var menu = target.model.actionMenu();
        boolean dialog = "dialog".equals(mode == null ? menu.mode() : mode);
        show(player, new Session(target, new Page(new Level(menu.title().component(), menu.description(), menu.entries()), 0, null), dialog));
    }

    private void show(Player player, Session session) {
        sessions.put(player.getUniqueId(), session);
        if (session.dialog) showDialog(player, session);
        else showChest(player, session);
    }

    private void navigate(Player player, Session session, Page page) {
        show(player, new Session(session.target, page, session.dialog));
    }

    private Runnable select(Player player, Session session, ModelActionMenu.Entry entry) {
        if (entry.entries() != null) {
            boolean active = plugin.menuState(session.target, entry.when());
            var level = new Level(entry.label(active).component(), entry.description(active), entry.entries());
            return () -> navigate(player, session, new Page(level, 0, session.page));
        }
        return () -> {
            close(player, session);
            plugin.runMenuEvents(player, session.target, entry.events());
        };
    }

    private void close(Player player, Session session) {
        sessions.remove(player.getUniqueId(), session);
        if (session.dialog) player.closeDialog();
        else player.closeInventory();
    }

    private void dispatch(Player player, Session session, Runnable action) {
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (!player.isOnline() || sessions.get(player.getUniqueId()) != session) return;
            if (!plugin.canUseMenu(player, session.target)) {
                close(player, session);
                player.sendMessage(plugin.menuMessage(player, "error.menu.target"));
                return;
            }
            action.run();
        });
    }

    private void showChest(Player player, Session session) {
        Page page = session.page;
        int size = chestPageSize(session);
        var chest = new Chest(session, page.level.title);
        List<ModelActionMenu.Entry> entries = entries(page, size);
        for (int slot = 0; slot < entries.size(); slot++) {
            var entry = entries.get(slot);
            boolean active = plugin.menuState(session.target, entry.when());
            chestButton(chest, slot, entry.appearance().item(), entry.label(active).component(),
                description(entry.description(active)), select(player, session, entry));
        }
        if (page.index > 0) chestNav(player, chest, 45, Material.ARROW, "menu.previous",
            () -> navigate(player, session, new Page(page.level, page.index - 1, page.parent)));
        if (page.parent != null) chestNav(player, chest, 47, Material.OAK_DOOR, "menu.back",
            () -> navigate(player, session, page.parent));
        if (page.index + 1 < pages(page, size)) chestNav(player, chest, 53, Material.ARROW, "menu.next",
            () -> navigate(player, session, new Page(page.level, page.index + 1, page.parent)));
        chestButton(chest, 49, new ItemStack(Material.BOOK), pageLabel(player, page, size),
            description(page.level.description), null);
        chestNav(player, chest, 51, Material.BARRIER, "menu.close", () -> close(player, session));
        player.openInventory(chest.inventory);
    }

    private void chestNav(Player player, Chest chest, int slot, Material material, String key, Runnable action) {
        chestButton(chest, slot, new ItemStack(material), plugin.menuMessage(player, key), List.of(), action);
    }

    private static void chestButton(Chest chest, int slot, ItemStack item, Component label, List<Component> lore, Runnable action) {
        item.editMeta(meta -> {
            meta.displayName(label);
            meta.lore(lore);
            meta.addItemFlags(org.bukkit.inventory.ItemFlag.HIDE_ATTRIBUTES);
        });
        chest.inventory.setItem(slot, item);
        if (action != null) chest.buttons.put(slot, action);
    }

    private void showDialog(Player player, Session session) {
        Page page = session.page;
        var buttons = new ArrayList<ActionButton>();
        if (page.parent != null) buttons.add(dialogNav(player, session, "menu.back", () -> navigate(player, session, page.parent)));
        for (var entry : page.level.entries) {
            boolean active = plugin.menuState(session.target, entry.when());
            Component tooltip = Component.join(net.kyori.adventure.text.JoinConfiguration.newlines(), description(entry.description(active)));
            buttons.add(dialogButton(player, session, withIcon(entry, active), tooltip, select(player, session, entry)));
        }
        List<DialogBody> body = new ArrayList<>();
        for (Component line : description(page.level.description)) body.add(DialogBody.plainMessage(line));
        player.showDialog(Dialog.create(factory -> factory.empty()
            .base(DialogBase.builder(page.level.title).body(body).build())
            .type(DialogType.multiAction(buttons, dialogNav(player, session, "menu.close", () -> close(player, session)), 1))));
    }

    private ActionButton dialogNav(Player player, Session session, String key, Runnable action) {
        return dialogButton(player, session, plugin.menuMessage(player, key), null, action);
    }

    private ActionButton dialogButton(Player player, Session session, Component label, Component tooltip, Runnable action) {
        return ActionButton.create(label, tooltip, 240, DialogAction.customClick((view, audience) -> {
            if (audience instanceof Player clicked && clicked.getUniqueId().equals(player.getUniqueId()))
                dispatch(clicked, session, action);
        }, CALLBACK));
    }

    private static Component withIcon(ModelActionMenu.Entry entry, boolean active) {
        var icon = entry.appearance();
        var material = icon.type();
        boolean block = material.isBlock() && icon.sprite() == null;
        var atlas = Key.key(icon.atlas() != null ? icon.atlas() : block ? "minecraft:blocks" : "minecraft:items");
        var sprite = Key.key(icon.sprite() != null ? icon.sprite()
            : "minecraft:" + (block ? "block/" : "item/") + material.name().toLowerCase(Locale.ROOT));
        return Component.object(ObjectContents.sprite(atlas, sprite)).append(Component.space()).append(entry.label(active).component());
    }

    private Component pageLabel(Player player, Page page, int size) {
        return plugin.menuMessage(player, "menu.page", page.index + 1, pages(page, size)).color(NamedTextColor.GRAY);
    }

    private static int pages(Page page, int size) { return (page.level.entries.size() + size - 1) / size; }

    private static int chestPageSize(Session session) {
        Integer size = session.target.model.actionMenu().pageSize();
        return size == null ? CHEST_PAGE_SIZE : size;
    }

    private static List<ModelActionMenu.Entry> entries(Page page, int size) {
        return page.level.entries.subList(page.index * size, Math.min((page.index + 1) * size, page.level.entries.size()));
    }

    private static List<Component> description(List<ModelActionMenu.Text> lines) {
        return lines == null ? List.of() : lines.stream().map(ModelActionMenu.Text::component).toList();
    }

    @EventHandler void click(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Chest chest)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || !event.getClick().isLeftClick()) return;
        Runnable button = chest.buttons.get(event.getRawSlot());
        if (button != null) dispatch(player, chest.session, button);
    }

    @EventHandler void drag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Chest) event.setCancelled(true);
    }

    @EventHandler void closed(InventoryCloseEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Chest chest)
            sessions.remove(event.getPlayer().getUniqueId(), chest.session);
    }

    @EventHandler void quit(PlayerQuitEvent event) { sessions.remove(event.getPlayer().getUniqueId()); }
}
