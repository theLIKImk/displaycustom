# Display Custom Paper API

[简体中文](PLUGIN_API.md) | English

Other Paper plugins obtain `io.github.displaycustom.api.DisplayCustomService` through Bukkit's `ServicesManager`. Display Custom registers the service when enabled and unregisters it when disabled. Call the API on the Paper main thread.

## Setup

Declare the dependency in the calling plugin's `plugin.yml`.

```yaml
depend: [DisplayCustom]
```

Build Display Custom with `mvn install` and reference it with `provided` scope.

```xml
<dependency>
  <groupId>io.github.displaycustom</groupId>
  <artifactId>display-custom</artifactId>
  <version>0.2.3</version>
  <scope>provided</scope>
</dependency>
```

## Spawn and control models

```java
import io.github.displaycustom.api.DisplayCustomService;

var service = getServer().getServicesManager().load(DisplayCustomService.class);
if (service == null) {
    throw new IllegalStateException("DisplayCustom service is unavailable");
}
String id = service.spawn("pelican_bicycle", location);
service.play(id, "ride", 1.0);
// service.stop(id);
// service.remove(id);
```

- `modelIds()` and `animationNames(modelId)` return read-only snapshots of loaded definitions. `animationNames` also includes animation group IDs. Pass a group ID to `play` or `playBlock` to select a clip using the model's group rules.
- `spawn(modelId, location)` uses the position and horizontal facing from `Location`. The two-argument call creates a temporary instance that is cleaned up on chunk unload or shutdown. Pass `true` as the third argument to persist the instance.
- `play`, `stop`, and `remove` take an instance ID. `remove` also accepts saved placements that are currently unloaded.
- The calling plugin is responsible for access checks. Player-facing `/dc` commands use their own permission checks.

## Bind players and manage custom blocks

```java
service.bindPlayer(player, "creeper_girl");
var boundModel = service.playerModel(player);
// service.unbindPlayer(player);

var blockModels = service.blockModelIds();
var block = service.setBlock("block_example", location);
String instanceId = block.id();
service.playBlock(instanceId, "activate", 1);
var item = service.blockItem("block_example", 1, null);
```

`blockAt(location)` looks up a block at grid coordinates. `block(instanceId)` looks up a persistent ID. `placedBlocks()` includes unloaded chunks. `removeBlock(instanceId)` removes the displays, the saved record, and any barrier belonging to that block.

For a block with a movement base, `moveBlock(instanceId, location)` accepts an empty cell in a loaded chunk in the same world. It keeps the instance ID and saves the new location and facing.

```java
@EventHandler
public void onCustomBlockUse(CustomBlockInteractEvent event) {
    if (event.getAction() == CustomBlockInteractEvent.Action.USE
            && event.getBlock().modelId().equals("block_example")) {
        service.playBlock(event.getBlock().id(), "activate", 1);
        event.setCancelled(true);
    }
}
```

Import `CustomBlockInteractEvent` from `io.github.displaycustom.api`. The event provides the player, hand, and block instance on the main thread. Cancel `USE` to suppress the configured right-click animation or `START_MINING` to prevent mining from starting. A completed break also fires Bukkit's `BlockBreakEvent`. Placement from an item fires `BlockPlaceEvent`.
