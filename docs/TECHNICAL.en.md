# Display Custom technical reference

[简体中文](TECHNICAL.md) | English

Current server baseline is Display Custom 0.2.3, Paper 26.3, and Java 25. Model JSON versions v1–v15 are supported. This English reference combines the current runtime contract with a summary of the historical engineering notes. [Chinese reference with the full historical sections](TECHNICAL.md)

## Components

| File or subsystem | Responsibility |
| --- | --- |
| `DisplayCustomPlugin.java` | Lifecycle, commands, instances, player bindings, pose dispatch |
| `ModelFiles.java`, `Model.java` | Discovery, model parsing, protocol validation, pose and layer sampling |
| `PlayerAnimation.java`, `ItemAction.java`, `KineticCharge.java` | Player states, item selectors, spear phase timing |
| `SelfBodyVisibility.java`, `BoundEquipment.java` | Observer-specific vanilla player and equipment visibility |
| `SecondaryMotion.java`, `BoneCollision.java` | Springs, motion history, and contact resolution |
| `PersistentModels.java` | Persistent instances, player bindings, and debug preferences |
| `CustomBlocks.java`, `ActionMenus.java` | Block placement and movement, interaction events, menu state |
| `blockbench_plugin/`, `scripts/model/` | Bridge commands, project conversion, shared schema validation |

The model table maps file IDs to validated definitions. An active instance owns an origin, display entities, playback state, cached transforms, and optionally a player UUID. Player-bound and placed instances share the pose sampler. Each visible part is represented by a block, item, or text display. Groups and bones provide transforms only.

## Geometry and animation

Design coordinates use +Y up and +Z forward, with one unit per block. TRS fields are absolute local values. The renderer composes the local matrix with its ancestors. JOML and Three.js use the same XYZ Euler convention.

```text
part  = parent × T(position) × Rx × Ry × Rz × S(scale)
group = parent × T(position) × T(pivot) × Rx × Ry × Rz × S(scale) × T(-pivot)
```

The server offsets native BlockDisplay geometry from its corner to the authored center. ItemDisplay takes the resource model's anchor. The Minecraft client applies an additional Y rotation to item geometry, so resource and editor preview transforms need to account for it. Text can have distinct color, alpha, and alignment state. [Model schema and coordinate examples](AI_MODEL_SPEC.en.md#3-coordinates-and-transforms)

Clips use seconds. The server advances time in game ticks and the client interpolates display transforms between updates. Most channel values interpolate linearly per axis. Step interpolation holds until the next key. Text content and visibility are discrete. Sound events are dispatched when the playhead crosses their timestamps, including across loop boundaries. A non-looping animation can hold its final pose. Stopping returns to the base pose. A pose transition blends compatible transforms when changing clips.

The main thread prepares pose input and updates Bukkit entities. Numeric pose and physics work can run off-thread. Placed instances can be scheduled within a per-tick work budget. With distance-based display suspension configured, distant placements can drop their transient entities and recreate them when visible. Model size, bone hierarchy depth, and instance counts have no fixed plugin quota in 0.2.3.

## Player binding and pose layers

A bound model takes the player's position and horizontal body yaw. The outer head node uses relative gaze. Bones with an independent `look` apply their own limited gaze and lift using ancestor pose matrices with ancestor gaze removed. Sleeping uses the bed's facing and foot position.

The runtime selects a base clip by player state and overlays item actions and damage reactions. A parallel clip only affects keyed tracks. An exclusive clip drives the whole pose and fills untracked channels from the rest pose. An animation group resolves on each qualifying trigger using either sequence or random selection. See the model reference for state precedence, held-item sockets, item matching, and the spear's three-phase charge windows. [Runtime triggers](AI_MODEL_SPEC.en.md#10-player-binding-and-metadata)

`SelfBodyVisibility` modifies the invisibility flag seen by the owner for the selected self-view mode. Observers see the model and held-item displays, while the vanilla entity retains its hitbox. Real item behavior still uses the player's inventory. Nameplates estimate the model top from the transforms of currently visible parts and hide while the player is sneaking.

## Swing, gravity, and contact

Pose sampling applies keyframes, independent gaze, gravity or front-hair drape, inertia, and contact. Corrections rotate around the bone pivot. The springs use the pivot's motion and orientation as inputs. Turn displacement uses the shortest angular delta across a full revolution. `fallResponse` reacts to downward speed. `gravity` and `frontDrape` can affect an otherwise still pose.

Collider groups provide local boxes. Their inverse transforms map configured probes into box-local space for contact tests. The solver samples the swing arc, stops the spring at contact, and attempts to recover from overlap within the angle limit. This is a probe-based approximation. [Field reference](AI_MODEL_SPEC.en.md#13-bone-swing-physics)

## Instance lifecycle and persistence

| Event | Runtime behavior |
| --- | --- |
| Spawn or bind | Create display entities from the model definition. Roll back entities created by a failed creation |
| Placement chunk unload | Remove active entities and retain the saved placement |
| World or chunk load | Restore eligible placements whose models are available |
| Player leaves, dies, or enters spectator mode | Clean up the active binding as required and retain the desired binding |
| Reconnect or respawn | Restore the saved binding when possible |
| Remove a placement or take off a model | Remove the relevant active and persistent data |
| Clear | Remove all placements and player binding records, including unloaded entries |
| Disable the plugin | Clean up transient entities and keep disk records for restoration |

The plugin stores data in `plugins/DisplayCustom/instances.json`. This file has its own schema version 1. The saved placement ID is an eight-digit lowercase hexadecimal string. Worlds and players use UUIDs.

```json
{
  "version": 1,
  "placed": {
    "a1b2c3d4": {
      "id": "a1b2c3d4",
      "model": "demo",
      "world": "00000000-0000-0000-0000-000000000001",
      "x": 12.25, "y": 64, "z": -8.75,
      "yaw": 90, "pitch": 0, "headYaw": 15, "headPitch": -10,
      "animation": "idle", "speed": 1, "playing": true
    }
  },
  "players": {"00000000-0000-0000-0000-000000000002":"demo"},
  "debug": {"playerStatus":false,"modelIdTag":false}
}
```

The optional `debug` object holds the two global toggles. Older data defaults both to off. Placement records refer to model IDs and save the base animation rather than live playback position. Restore restarts a saved playing clip from its beginning. Placed IDs persist while reconstructed player bindings receive fresh instance IDs. Writes use a same-directory temporary file and replace the destination, atomically when supported. A corrupted or unsupported file prevents startup without overwriting its contents. Back up the models and resource packs along with the state file.

## Custom blocks and action menus

A fixed block uses a barrier or a non-colliding interaction entity. A shulker base uses native collision. A sulfur cube with physics enabled can move or bounce. Movement updates displays and interaction positions, retains the instance ID, and persists the new location. Command and API moves save immediately. Physics and piston updates are saved in batches. A custom placement item can carry vanilla item components.

Chest menus page through available entries. Native dialogs expose the current level as a scrollable client view. Menus can trigger clips, hide or show nodes, and change outfits. Displayed state combines configured visibility with animation, equipment, and menu state. [Block movement test](examples/visibility-movement-test.en.md) · [Paper API](PLUGIN_API.en.md)

## Resources and build verification

Minecraft resolves item definitions, referenced models, and texture atlases through the enabled resource packs. The public v1.1 pack exposes the full RGB space under `display_custom:colors/rrggbb`. The plugin maps extended colors to a shared resource definition with per-item color data. Legacy color keys and aliases remain usable with the pack.

The GitHub workflow builds the Paper JAR and Blockbench extension. Maven checks Java behavior, and the bridge round-trip script compares model data and sampled matrices. The workspace also has editor tests and offline visual previews. In-game lighting, visibility, physics interactions, and client interpolation are checked separately. [Build commands](../README.en.md#build-from-source) · [Development history](DEV_HISTORY.en.md)
