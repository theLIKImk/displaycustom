package io.github.displaycustom;

import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import io.github.displaycustom.api.CustomBlock;
import io.github.displaycustom.api.CustomBlockInteractEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageAbortEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

final class CustomBlocks implements Listener {
    private record Position(UUID world, int x, int y, int z) {
        static Position at(Location location) {
            return new Position(location.getWorld().getUID(), location.getBlockX(), location.getBlockY(), location.getBlockZ());
        }
    }
    private record Mining(String id, long start) {}
    record Facing(float yaw, float pitch) {}

    private final DisplayCustomPlugin plugin;
    private final PersistentModels storage;
    private final NamespacedKey modelKey;
    private final NamespacedKey componentsKey;
    private final Map<Position, String> positions = new HashMap<>();
    private final Map<String, Interaction> hitboxes = new HashMap<>();
    private final Map<UUID, String> hitboxIds = new HashMap<>();
    private final Map<UUID, Mining> mining = new HashMap<>();
    private final Map<Entity, Float> blastStrength = new WeakHashMap<>();
    private BlockBreakEvent simulatedBreak;
    private long tick;

    CustomBlocks(DisplayCustomPlugin plugin, PersistentModels storage) {
        this.plugin = plugin;
        this.storage = storage;
        modelKey = new NamespacedKey(plugin, "custom_block");
        componentsKey = new NamespacedKey(plugin, "custom_block_components");
        for (var saved : storage.placed.values()) if (saved.block() != null) {
            positions.put(position(saved), saved.id());
        }
    }

    private static Position position(PersistentModels.Placed saved) {
        return new Position(saved.world(), (int)Math.floor(saved.x()), (int)Math.floor(saved.y()), (int)Math.floor(saved.z()));
    }

    private PersistentModels.Placed saved(String id) {
        var value = storage.placed.get(id);
        return value != null && value.block() != null ? value : null;
    }

    private CustomBlock describe(PersistentModels.Placed saved) {
        var position = position(saved);
        var data = saved.block();
        return new CustomBlock(saved.id(), saved.model(), saved.world(), position.x, position.y, position.z,
            saved.yaw(), saved.pitch(), data.collision(), data.breakTicks(), data.blastResistance());
    }

    Optional<CustomBlock> at(Location location) {
        return location == null || !location.isWorldLoaded() ? Optional.empty() : find(positions.get(Position.at(location)));
    }

    Optional<CustomBlock> find(String id) {
        return Optional.ofNullable(saved(id)).map(this::describe);
    }

    List<CustomBlock> list() {
        return storage.placed.values().stream().filter(placed -> placed.block() != null).map(this::describe).toList();
    }

    private Model blockModel(String id) {
        var model = plugin.requireModel(id);
        if (model.block() == null) throw Messages.failure("error.block.type");
        return model;
    }

    private static String componentPatch(String components) {
        if (components == null || components.isBlank()) return null;
        String patch = components.trim();
        if (patch.length() > 8192 || !patch.startsWith("[") || !patch.endsWith("]"))
            throw Messages.failure("error.block.components");
        return patch;
    }

    ItemStack item(String modelId, int amount, String components) {
        Model model = blockModel(modelId);
        var definition = model.block();
        String patch = componentPatch(components);
        var material = Material.valueOf(definition.carrier());
        ItemStack stack = patch == null ? new ItemStack(material) : Bukkit.getItemFactory().createItemStack(material.getKey() + patch);
        if (amount < 1 || amount > stack.getMaxStackSize()) throw Messages.failure("error.block.amount", stack.getMaxStackSize());
        stack.setAmount(amount);
        stack.editMeta(meta -> {
            if (!meta.hasDisplayName()) {
                String name = model.info() == null || model.info().name() == null ? model.name() : model.info().name();
                meta.displayName(Component.text(name));
            }
            meta.setItemModel(NamespacedKey.fromString(definition.icon()));
            var data = meta.getPersistentDataContainer();
            data.set(modelKey, PersistentDataType.STRING, modelId);
            if (patch == null) data.remove(componentsKey);
            else data.set(componentsKey, PersistentDataType.STRING, patch);
        });
        return stack;
    }

    CustomBlock place(String modelId, Location location, String components) {
        Model model = blockModel(modelId);
        if (location == null || !location.isWorldLoaded()) throw Messages.failure("error.block.site");
        location.checkFinite();
        var key = Position.at(location);
        var world = location.getWorld();
        if (key.y < world.getMinHeight() || key.y >= world.getMaxHeight() || !world.isChunkLoaded(key.x >> 4, key.z >> 4)
            || !world.getWorldBorder().isInside(location) || positions.containsKey(key)) throw Messages.failure("error.block.site");
        Block anchor = world.getBlockAt(key.x, key.y, key.z);
        if (!anchor.getType().isAir()) throw Messages.failure("error.block.site");
        var definition = model.block();
        var data = new PersistentModels.BlockPlacement(definition.collidable(), definition.miningTicks(),
            definition.resistance(), componentPatch(components));
        Location origin = new Location(world, key.x + .5, key.y, key.z + .5, location.getYaw(), location.getPitch());
        String id = plugin.addCustomBlock(model, origin, data);
        positions.put(key, id);
        try {
            if (data.collision()) anchor.setType(Material.BARRIER, false);
            activate(saved(id), origin);
        } catch (RuntimeException error) {
            remove(id);
            throw error;
        }
        return describe(saved(id));
    }

    void activate(PersistentModels.Placed saved, Location origin) {
        if (saved.block().collision()) {
            Block anchor = origin.getBlock();
            if (anchor.getType().isAir()) anchor.setType(Material.BARRIER, false);
            return;
        }
        Interaction current = hitboxes.get(saved.id());
        if (current != null && current.isValid()) return;
        discardHitbox(saved.id());
        var hitbox = origin.getWorld().spawn(origin, Interaction.class, entity -> {
            entity.setInteractionWidth(1);
            entity.setInteractionHeight(1);
            entity.setResponsive(true);
            entity.setPersistent(false);
        });
        hitboxes.put(saved.id(), hitbox);
        hitboxIds.put(hitbox.getUniqueId(), saved.id());
    }

    private void discardHitbox(String id) {
        Interaction entity = hitboxes.remove(id);
        if (entity == null) return;
        hitboxIds.remove(entity.getUniqueId());
        entity.remove();
    }

    boolean remove(String id) {
        var saved = saved(id);
        if (saved == null) return false;
        var at = position(saved);
        var world = plugin.getServer().getWorld(at.world);
        if (saved.block().collision() && world == null) throw Messages.failure("error.block.world");
        Block anchor = saved.block().collision() ? world.getBlockAt(at.x, at.y, at.z) : null;
        boolean hadBarrier = anchor != null && anchor.getType() == Material.BARRIER;
        if (hadBarrier) anchor.setType(Material.AIR, false);
        storage.placed.remove(id);
        try { plugin.saveState(); }
        catch (RuntimeException error) {
            storage.placed.put(id, saved);
            if (hadBarrier) anchor.setType(Material.BARRIER, false);
            throw error;
        }
        positions.remove(at, id);
        discardHitbox(id);
        plugin.removeInstance(id);
        return true;
    }

    void clear() {
        var ids = List.copyOf(positions.values());
        for (String id : ids) {
            var value = saved(id);
            if (value.block().collision() && plugin.getServer().getWorld(value.world()) == null)
                throw Messages.failure("error.block.world");
        }
        ids.forEach(this::remove);
    }

    void close() {
        for (String id : List.copyOf(hitboxes.keySet())) discardHitbox(id);
        mining.clear();
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    void unload(ChunkUnloadEvent event) {
        for (var entry : List.copyOf(hitboxes.entrySet())) {
            var position = position(saved(entry.getKey()));
            if (position.world.equals(event.getWorld().getUID()) && position.x >> 4 == event.getChunk().getX()
                && position.z >> 4 == event.getChunk().getZ()) discardHitbox(entry.getKey());
        }
    }

    private String id(Block block) { return positions.get(Position.at(block.getLocation())); }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    void reserveAnchor(BlockPlaceEvent event) {
        if (id(event.getBlockPlaced()) != null) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    void interact(PlayerInteractEvent event) {
        if (event.getClickedBlock() == null || event.getHand() == null) return;
        Player player = event.getPlayer();
        Block clicked = event.getClickedBlock();
        String placed = id(clicked);
        if (event.getAction() == Action.LEFT_CLICK_BLOCK && isOwnedBarrier(clicked)) {
            startMining(player, placed);
            return;
        }
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        String itemModel = itemModel(event.getItem());
        if (placed != null && (itemModel == null || !player.isSneaking())) {
            event.setCancelled(true);
            if (event.getHand() == EquipmentSlot.HAND) use(player, placed, event.getHand());
        } else if (itemModel != null) {
            event.setCancelled(true);
            putFromHand(player, clicked, clicked.getRelative(event.getBlockFace()), event.getHand(), itemModel);
        }
    }

    private String itemModel(ItemStack item) {
        var meta = item == null ? null : item.getItemMeta();
        return meta == null ? null : meta.getPersistentDataContainer().get(modelKey, PersistentDataType.STRING);
    }

    private void putFromHand(Player player, Block clicked, Block anchor, EquipmentSlot hand, String modelId) {
        if (player.getGameMode() != GameMode.SURVIVAL && player.getGameMode() != GameMode.CREATIVE) return;
        if (!anchor.getType().isAir() || id(anchor) != null) return;
        ItemStack stack = player.getInventory().getItem(hand);
        if (!modelId.equals(itemModel(stack))) return;
        try {
            var model = blockModel(modelId);
            if (model.block().collidable() && !anchor.getWorld().getNearbyEntities(
                    BoundingBox.of(anchor).expand(-.001), entity -> entity instanceof org.bukkit.entity.LivingEntity).isEmpty())
                throw Messages.failure("error.block.site");
            var previous = anchor.getState();
            if (model.block().collidable()) anchor.setType(Material.BARRIER, false);
            var event = new BlockPlaceEvent(anchor, previous, clicked, stack.clone(), player, true, hand);
            try { Bukkit.getPluginManager().callEvent(event); }
            finally { if (model.block().collidable() && anchor.getType() == Material.BARRIER) previous.update(true, false); }
            if (event.isCancelled() || !event.canBuild() || !stack.equals(player.getInventory().getItem(hand))) return;
            var location = anchor.getLocation();
            location.setYaw(player.getYaw());
            String patch = stack.getItemMeta().getPersistentDataContainer().get(componentsKey, PersistentDataType.STRING);
            place(modelId, location, patch);
            if (player.getGameMode() != GameMode.CREATIVE) {
                stack.setAmount(stack.getAmount() - 1);
                player.getInventory().setItem(hand, stack);
            }
        } catch (IllegalArgumentException error) {
            player.sendMessage(plugin.menuMessage(player, "command.failed", plugin.blockError(player, error)));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    void useHitbox(PlayerInteractEntityEvent event) {
        String id = hitboxIds.get(event.getRightClicked().getUniqueId());
        if (id == null) return;
        event.setCancelled(true);
        if (event.getHand() == EquipmentSlot.HAND) use(event.getPlayer(), id, event.getHand());
    }

    private boolean interaction(Player player, PersistentModels.Placed placed, CustomBlockInteractEvent.Action action, EquipmentSlot hand) {
        if (placed == null || player.getGameMode() == GameMode.SPECTATOR) return false;
        var event = new CustomBlockInteractEvent(player, describe(placed), action, hand);
        Bukkit.getPluginManager().callEvent(event);
        return !event.isCancelled() && saved(placed.id()) != null;
    }

    private void use(Player player, String id, EquipmentSlot hand) {
        var placed = saved(id);
        if (!interaction(player, placed, CustomBlockInteractEvent.Action.USE, hand)) return;
        try {
            var definition = blockModel(placed.model()).block();
            if (definition.interactAnimation() != null) plugin.playCustomBlock(id, definition.interactAnimation(), 1);
        } catch (IllegalArgumentException error) {
            player.sendMessage(plugin.menuMessage(player, "command.failed", plugin.blockError(player, error)));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    void damage(BlockDamageEvent event) {
        String id = id(event.getBlock());
        if (id != null && isOwnedBarrier(event.getBlock())) startMining(event.getPlayer(), id);
    }

    @EventHandler
    void abort(BlockDamageAbortEvent event) { cancelMining(event.getPlayer(), id(event.getBlock())); }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    void breakBlock(BlockBreakEvent event) {
        if (event == simulatedBreak) return;
        String id = id(event.getBlock());
        if (id == null || !isOwnedBarrier(event.getBlock())) return;
        event.setCancelled(true);
        startMining(event.getPlayer(), id);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    void damageHitbox(EntityDamageByEntityEvent event) {
        String id = hitboxIds.get(event.getEntity().getUniqueId());
        if (id != null) {
            event.setCancelled(true);
            if (event.getDamager() instanceof Player player) startMining(player, id);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    void attackHitbox(PrePlayerAttackEntityEvent event) {
        String id = hitboxIds.get(event.getAttacked().getUniqueId());
        if (id == null) return;
        event.setCancelled(true);
        startMining(event.getPlayer(), id);
    }

    private void startMining(Player player, String id) {
        GameMode mode = player.getGameMode();
        if (mode != GameMode.SURVIVAL && mode != GameMode.CREATIVE) return;
        var existing = mining.get(player.getUniqueId());
        if (existing != null && existing.id.equals(id)) return;
        cancelMining(player, null);
        var placed = saved(id);
        if (interaction(player, placed, CustomBlockInteractEvent.Action.START_MINING, EquipmentSlot.HAND))
            mining.put(player.getUniqueId(), new Mining(id, tick));
    }

    private void cancelMining(Player player, String onlyId) {
        var entry = mining.get(player.getUniqueId());
        if (entry == null || onlyId != null && !entry.id.equals(onlyId)) return;
        mining.remove(player.getUniqueId());
        var placed = saved(entry.id());
        if (placed != null && placed.block().collision() && placed.world().equals(player.getWorld().getUID()))
            player.sendBlockDamage(location(placed), 0, player.getEntityId());
    }

    @EventHandler void quit(PlayerQuitEvent event) { mining.remove(event.getPlayer().getUniqueId()); }

    void tick() {
        tick++;
        for (UUID uuid : List.copyOf(mining.keySet())) {
            Player player = plugin.getServer().getPlayer(uuid);
            var entry = mining.get(uuid);
            var placed = saved(entry.id);
            if (player == null) { mining.remove(uuid); continue; }
            if (placed == null || player.isDead() || player.getGameMode() == GameMode.SPECTATOR
                || player.getGameMode() == GameMode.ADVENTURE || !targeted(player, placed)) {
                cancelMining(player, null);
                continue;
            }
            long elapsed = tick - entry.start;
            if (player.getGameMode() == GameMode.CREATIVE || elapsed >= placed.block().breakTicks()) {
                cancelMining(player, null);
                finishMining(player, placed);
            } else if (placed.block().collision()) {
                player.sendBlockDamage(location(placed), (float)elapsed / placed.block().breakTicks(), player.getEntityId());
            }
        }
    }

    private boolean targeted(Player player, PersistentModels.Placed placed) {
        if (!placed.world().equals(player.getWorld().getUID())) return false;
        Location eye = player.getEyeLocation();
        Vector direction = eye.getDirection();
        var range = player.getAttribute(Attribute.BLOCK_INTERACTION_RANGE);
        double reach = range == null ? 4.5 : range.getValue();
        var at = position(placed);
        var bounds = new BoundingBox(at.x, at.y, at.z, at.x + 1, at.y + 1, at.z + 1);
        var hit = bounds.rayTrace(eye.toVector(), direction, reach);
        if (hit == null) return false;
        double distance = hit.getHitPosition().distance(eye.toVector());
        var obstacle = eye.getWorld().rayTraceBlocks(eye, direction, distance + .001, FluidCollisionMode.NEVER, true);
        return obstacle == null || obstacle.getHitBlock() != null && placed.id().equals(id(obstacle.getHitBlock()));
    }

    private Location location(PersistentModels.Placed placed) {
        return new Location(plugin.getServer().getWorld(placed.world()), placed.x(), placed.y(), placed.z());
    }

    private void finishMining(Player player, PersistentModels.Placed placed) {
        Location location = location(placed);
        var event = new BlockBreakEvent(location.getBlock(), player);
        simulatedBreak = event;
        try { Bukkit.getPluginManager().callEvent(event); }
        finally { simulatedBreak = null; }
        if (event.isCancelled()) return;
        try {
            if (!remove(placed.id()) || !event.isDropItems() || player.getGameMode() == GameMode.CREATIVE) return;
            location.getWorld().dropItemNaturally(location.clone().add(0, .5, 0), item(placed.model(), 1, placed.block().components()));
        } catch (IllegalArgumentException error) {
            player.sendMessage(plugin.menuMessage(player, "command.failed", plugin.blockError(player, error)));
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    void prime(ExplosionPrimeEvent event) { blastStrength.put(event.getEntity(), event.getRadius()); }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    void keepBarriers(EntityExplodeEvent event) { event.blockList().removeIf(this::isOwnedBarrier); }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    void keepBarriers(BlockExplodeEvent event) { event.blockList().removeIf(this::isOwnedBarrier); }

    private boolean isOwnedBarrier(Block block) {
        var placed = saved(id(block));
        return placed != null && placed.block().collision() && block.getType() == Material.BARRIER;
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    void explode(EntityExplodeEvent event) {
        Float strength = blastStrength.remove(event.getEntity());
        if (event.getExplosionResult() == org.bukkit.ExplosionResult.KEEP) return;
        affectExplosion(event.getLocation(), strength == null ? 4 : strength);
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    void explode(BlockExplodeEvent event) {
        if (event.getExplosionResult() == org.bukkit.ExplosionResult.KEEP) return;
        affectExplosion(event.getExplodedBlockState().getLocation().add(.5, .5, .5), 5);
    }

    static boolean blastBreaks(double strength, double distance, double resistance) {
        return strength > distance * .75 + resistance * .3;
    }

    private void affectExplosion(Location source, double strength) {
        var broken = new ArrayList<String>();
        for (var entry : positions.entrySet()) {
            if (!entry.getKey().world.equals(source.getWorld().getUID())) continue;
            var placed = saved(entry.getValue());
            var target = location(placed).add(0, .5, 0).toVector().subtract(source.toVector());
            double distance = target.length();
            if (!blastBreaks(strength, distance, placed.block().blastResistance())) continue;
            var hit = distance == 0 ? null : source.getWorld().rayTraceBlocks(source, target.normalize(), distance,
                FluidCollisionMode.NEVER, true);
            if (hit == null || hit.getHitBlock() != null && placed.id().equals(id(hit.getHitBlock()))) broken.add(placed.id());
        }
        if (!broken.isEmpty()) plugin.getServer().getScheduler().runTask(plugin, () -> {
            for (String id : broken) {
                try { remove(id); }
                catch (IllegalArgumentException error) { plugin.getLogger().warning(error.getMessage()); }
            }
        });
    }

    void command(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) throw Messages.failure("error.block.player");
        if (args.length < 2) throw Messages.failure("error.block.syntax");
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "setblock" -> {
                if (args.length != 7) throw Messages.failure("error.block.syntax");
                var facing = facing(args[6], player.getYaw(), player.getPitch());
                try {
                    var location = new Location(player.getWorld(), coordinate(args[2], player.getLocation().getBlockX()),
                        coordinate(args[3], player.getLocation().getBlockY()), coordinate(args[4], player.getLocation().getBlockZ()),
                        facing.yaw(), facing.pitch());
                    var result = place(args[5], location, null);
                    player.sendMessage(plugin.menuMessage(player, "command.block.placed", result.modelId(), result.id()));
                } catch (NumberFormatException | ArithmeticException error) { throw Messages.failure("error.block.syntax"); }
            }
            case "give" -> {
                if (args.length < 4) throw Messages.failure("error.block.syntax");
                String quantity = String.join(" ", Arrays.copyOfRange(args, 3, args.length));
                int start = quantity.indexOf('[');
                int amount;
                try { amount = Integer.parseInt((start < 0 ? quantity : quantity.substring(0, start)).trim()); }
                catch (NumberFormatException error) { throw Messages.failure("error.block.syntax"); }
                var stack = item(args[2], 1, start < 0 ? null : quantity.substring(start));
                int maximum = stack.getMaxStackSize() * 36;
                if (amount < 1 || amount > maximum) throw Messages.failure("error.block.amount", maximum);
                for (int remaining = amount; remaining > 0; remaining -= stack.getMaxStackSize()) {
                    ItemStack batch = stack.clone();
                    batch.setAmount(Math.min(remaining, batch.getMaxStackSize()));
                    player.getInventory().addItem(batch).values()
                        .forEach(left -> player.getWorld().dropItemNaturally(player.getLocation(), left));
                }
                player.sendMessage(plugin.menuMessage(player, "command.block.given", amount, args[2]));
            }
            default -> throw Messages.failure("error.block.syntax");
        }
    }

    private static int coordinate(String value, int origin) {
        if (!value.startsWith("~")) return Integer.parseInt(value);
        return value.length() == 1 ? origin : Math.addExact(origin, Integer.parseInt(value.substring(1)));
    }

    static Facing facing(String facing, float yaw, float pitch) {
        return switch (facing.toLowerCase(Locale.ROOT)) {
            case "auto", "view" -> new Facing(yaw, pitch);
            case "north" -> new Facing(180, 0);
            case "south" -> new Facing(0, 0);
            case "west" -> new Facing(90, 0);
            case "east" -> new Facing(-90, 0);
            case "up" -> new Facing(yaw, -90);
            case "down" -> new Facing(yaw, 90);
            default -> {
                try {
                    float angle = Float.parseFloat(facing);
                    if (!Float.isFinite(angle)) throw new NumberFormatException();
                    yield new Facing(angle % 360, 0);
                } catch (NumberFormatException error) { throw Messages.failure("error.block.facing"); }
            }
        };
    }

    List<String> complete(String[] args) {
        List<String> choices = List.of();
        if (args.length == 2) choices = List.of("setblock", "give");
        if (args[1].equalsIgnoreCase("give")) {
            if (args.length == 3) choices = plugin.customBlockModelIds();
            if (args.length == 4) choices = List.of("1", "16", "64");
        }
        if (args[1].equalsIgnoreCase("setblock")) {
            if (args.length >= 3 && args.length <= 5) choices = List.of("~");
            if (args.length == 6) choices = plugin.customBlockModelIds();
            if (args.length == 7) choices = List.of("auto", "north", "south", "east", "west", "up", "down");
        }
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        return choices.stream().filter(value -> value.startsWith(prefix)).toList();
    }
}
