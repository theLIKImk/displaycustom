# Display Custom

[简体中文](README.md) | English

![Model showcase](image/img3.png)

Display Custom combines Minecraft block, item, and text display entities into animated models. It supports player bindings, persistent placements, custom blocks, and model action menus. Players can join with a vanilla client and enable the resource packs required by the models.

> [!IMPORTANT]
> Use models in accordance with the Minecraft EULA and the rights attached to the assets. Server owners are responsible for the content they make visible to players. [Minecraft EULA](https://www.minecraft.net/en-us/eula)

> [!NOTE]
> Much of this project was generated with AI. Large numbers of display entities can affect server tick time.

## Installation

1. Run Paper 26.3 with Java 25. The project also lists Purpur as a supported server family.
2. Stop the server, place the Display Custom JAR in `plugins/`, and start the server. [Latest release](https://github.com/theLIKImk/displaycustom/releases/latest)
3. Put model JSON files in `plugins/DisplayCustom/models/` and run `/dc reload`. Enable any model-specific resource packs in Minecraft.
4. Run `/dc help` to see available commands. Try `/dc spawn pelican_bicycle` or use `/dc use whale_girl` to bind a model to your player.

![Model bound to a player](image/img1.png)

## Documentation

| Topic | Guide |
| --- | --- |
| Setup, commands, permissions, and troubleshooting | [Developer and server guide](docs/DEV_GUIDE.en.md) |
| JSON model fields and examples | [Model JSON reference](docs/AI_MODEL_SPEC.en.md) |
| Importing, rigging, and animation in Blockbench | [Blockbench Bridge](docs/blockbench-bridge.en.md) · [Model and animation tags](docs/MODEL_TAGS.en.md) |
| Integration with other Paper plugins | [Paper API](docs/PLUGIN_API.en.md) |
| Runtime, transforms, and storage | [Technical reference](docs/TECHNICAL.en.md) |
| Release history and model changes | [Development history](docs/DEV_HISTORY.en.md) |
| Test models and historical tooling | [Moving blocks and visibility](docs/examples/visibility-movement-test.en.md) · [Blender bridge](docs/blender-bridge.en.md) |

## Models and resource packs

Display Custom 0.2.3 reads model JSON v1–v15. The v1.1 color pack supports all 16,777,216 RGB values through keys such as `display_custom:colors/123abc`, with compatibility for legacy keys and named colors. [Model library](https://github.com/theLIKImk/displaycustom-models) · [Color resource pack](https://github.com/theLIKImk/displaycustom/releases/tag/assets)

The bundled Creeper Girl model demonstrates action menus. Enable `creeper_girl-resourcepack.zip`, run `/dc use creeper_girl`, then open `/dc menu`. Chest menus are paginated. Native dialogs use client-side scrolling. [Example pack](https://github.com/theLIKImk/displaycustom/releases/tag/v0.2)

## Build from source

Use JDK 25, Maven 3.9+, Node.js 22+, and Python 3. Download the GGUI API JAR to the repository root. [GGUI 0.0.2](https://github.com/theLIKImk/displaycustom-ggui/releases/tag/v0.0.2)

```sh
npm ci --prefix scripts
node scripts/build-resource-pack.mjs
python scripts/build-color-pack.py --output src/main/resources/resourcepacks/display-custom-colors-1.1.zip
mvn -B -ntp install:install-file -Dfile=display-custom-ggui-0.0.2.jar -DgroupId=io.github.displaycustom -DartifactId=display-custom-ggui -Dversion=0.0.2 -Dpackaging=jar -DgeneratePom=true
mvn -B -ntp clean package
node scripts/test-blockbench-bridge.mjs
node scripts/build-blockbench-plugin.mjs
```

The Paper JAR is written to `target/display-custom-0.2.3.jar`. Use `mvn install` when another local project needs to compile against the API. Load `release/display_custom_bridge.js` from the Blockbench plugin manager.

GitHub Actions builds pushes and pull requests targeting `main`. It can also run manually. Successful runs provide the `paper-plugin` and `blockbench-plugin` artifacts. [Build workflow](https://github.com/theLIKImk/displaycustom/actions/workflows/build.yml)
