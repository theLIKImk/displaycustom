package io.github.displaycustom.api;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.EquipmentSlot;

public final class CustomBlockInteractEvent extends PlayerEvent implements Cancellable {
    public enum Action { USE, START_MINING }

    private static final HandlerList HANDLERS = new HandlerList();
    private final CustomBlock block;
    private final Action action;
    private final EquipmentSlot hand;
    private boolean cancelled;

    public CustomBlockInteractEvent(Player player, CustomBlock block, Action action, EquipmentSlot hand) {
        super(player);
        this.block = block;
        this.action = action;
        this.hand = hand;
    }
    public CustomBlock getBlock() { return block; }
    public Action getAction() { return action; }
    public EquipmentSlot getHand() { return hand; }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean value) { cancelled = value; }
    @Override public HandlerList getHandlers() { return HANDLERS; }
    public static HandlerList getHandlerList() { return HANDLERS; }
}
