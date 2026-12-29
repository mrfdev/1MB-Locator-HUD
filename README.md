# 1MB Locator HUD

1MB Locator HUD is a client-only Fabric mod for Minecraft Java Edition 26.4.1. It replaces coordinate-heavy F3 use with compact, configurable main and details panels. The ordinary HUD works in singleplayer and on any compatible server without a server plugin. A separate, default-off CMI speed capability is available only when the exact `1moreblock.com` entry proves itself through the signed 1MoreBlock bridge.

The mod was made for [1MoreBlock.com](https://www.1moreblock.com/), a public Java Edition survival Minecraft server. All location, direction, biome, target, visual, copying, and observed-speed features remain server-independent. On every non-1MoreBlock server, the optional CMI receiver is never installed and its controls remain absent and inert.

![Locator HUD icon](src/main/resources/assets/locatorhud/icon.png)

## Release status

- **Development build** 1.59.0 adds [searchable tabs, preset previews and editing controls](#screenshots) for Minecraft 26.4.1.
- **Current release:** [1MB Locator HUD 1.58.0 — Snapshot Public Beta 6](https://github.com/mrfdev/1MB-Locator-HUD/releases/tag/v1.58.0) for Minecraft 26.4.1.
- **Previous beta:** [1MB Locator HUD 1.55.0 — Snapshot Public Beta 5](https://github.com/mrfdev/1MB-Locator-HUD/releases/tag/v1.55.0) for Minecraft 26.2.

Beta 6 includes the FPS and settings layout options from the [26.3 development checkpoint](https://github.com/mrfdev/1MB-Locator-HUD/tree/snapshot-26.3-1.57.0). Please report problems through the [issue tracker](https://github.com/mrfdev/1MB-Locator-HUD/issues).

## Features

- Rounded whole-number XYZ, one- or two-decimal XYZ, containing-block XYZ, both coordinate rows, or neither.
- Optional Overworld–Nether coordinate lens that shows the approximate mathematical X/Z counterpart without claiming that a portal exists or a destination is safe.
- Optional friendly world/dimension name before or after the first coordinate row. When coordinates are hidden, the world name uses its own row.
- Three-state view direction: the default four-way cardinal name, an opt-in eight-way name with a compact signed-axis hint, or off. Compact yaw/pitch angles remain independently toggleable in whole, one-decimal, or two-decimal degrees.
- Optional FPS before the direction, before the first details row, or in its own draggable box beside details, with Off as the default.
- Optional biome, three-second biome-transition, smoothed three-dimensional movement-speed, and crosshair-target block, fluid, and entity rows with Friendly or API-accurate names.
- Optional, default-off CMI walk/fly multiplier controls for `1×`, `2.5×`, and `5×` on authenticated 1MoreBlock sessions. The row shows only server-permitted presets, accepts clicks only while Chat is open, and updates only from signed authoritative results.
- Optional auto-hide keeps empty target rows compact, while 0.5-second target linger prevents flicker over block edges.
- Independently visible and positioned main and details panels. Use the mouse or keyboard to position panels in the live editor. An unmodified details panel stacks vertically when both panels share a corner.
- Independent five-stop size sliders at 60%, 70%, 80%, 90%, and 100% for each panel. A default-off Accessibility switch adds 110%, 125%, and 150% choices while retaining screen-edge clamping.
- Independent minimum- and maximum-width controls for each panel, defaulting to automatic content sizing with optional 120–320 GUI-pixel base widths and final screen-edge clamping.
- Independent seven-stop background sliders at `OFF`, 7%, 24%, 55%, 72%, 88%, and 100%. `OFF` uses a compact backgroundless layout.
- Shared text and panel shadows plus nine color schemes: None (all white), Duo-tone, Ocean, Amethyst, Emerald, Ember, Frost, Rose, and Gold.
- **Biome-aware colors** under **General** can switch smoothly between underground, cold, warm and temperate themes. This option starts off and preserves your manual color choice.
- Explicit coordinate copying in Plain, namespaced Vanilla TP, or CMI `tppos` format. The remappable `F8` action writes locally to the clipboard and never runs or sends the copied text.
- Automatically respects Minecraft's server-provided reduced-debug state: coordinate rows, the coordinate lens, coordinate copying, and target sampling/display are unavailable while the server restricts them. Direction, biome, and locally observed speed remain available.
- Four editable presets with examples, one local Saved setup, and Undo and Revert while editing.
- Remappable global visibility (`F7` by default), coordinate-copy (`F8` by default), and configuration-screen (unbound by default) key mappings, plus optional Mod Menu integration. The **Layout** selector offers Grouped, Panels first, Section columns, Single column and Tabbed. Hover for one second for help. Accessibility mode adds keyboard and narrator guidance and explains why dependent controls are unavailable.
- Translation-backed configuration labels, option values, tooltips, confirmations, and key-binding text, with a complete English fallback and support for community locale files.
- Automatically saved, backward-compatible client configuration in `config/locator-hud.json`, with brief client-thread debouncing, visible failure/recovery notices, and bounded automatic retries that retain unsaved values in memory.

## Requirements

- Minecraft Java Edition 26.4.1
- Java 25
- [Fabric Loader 0.20.1 or newer](https://fabricmc.net/)
- [Fabric API 0.170.1+26.4.1 or a newer compatible 26.4.1 build](https://modrinth.com/mod/fabric-api/version/0.170.1%2B26.4.1)
- [Mod Menu 22.0.0-rc.3 for 26.4.1](https://modrinth.com/mod/modmenu/version/22.0.0-rc.3) is optional and currently a release candidate

## Installing Snapshot Public Beta 6 (Minecraft 26.4.1)

1. Close Minecraft and back up your worlds, settings and mods. Launcher profiles that share a game directory also share these files.
2. Install [Fabric Loader](https://fabricmc.net/use/installer/) 0.20.1 or newer for Minecraft 26.4.1.
3. Put [`1MB-Locator-HUD-1.58.0.jar`](https://github.com/mrfdev/1MB-Locator-HUD/releases/download/v1.58.0/1MB-Locator-HUD-1.58.0.jar) and [Fabric API for 26.4.1](https://modrinth.com/mod/fabric-api/version/0.170.1%2B26.4.1) in the profile's `mods/` folder. Move older versions and incompatible mods aside.
4. Optionally add [Mod Menu](https://modrinth.com/mod/modmenu/version/22.0.0-rc.3) to open settings from **Mods → 1MB Locator HUD → Configure**. You can also bind **Open Locator HUD settings** under **Controls → Key Binds**.
5. Launch the 26.4.1 Fabric profile and test in a new world. To roll back a shared directory, quit Minecraft, move the new JARs aside and restore the old mod set, including its Fabric API. Open pre-upgrade world copies with the older profile.

Only server operators install the [optional CMI speed bridge](bridge/README.md). It targets Paper 26.4.1 and works with the existing Beta 6 client.

## Installing Snapshot Public Beta 5 (Minecraft 26.2)

1. Install Fabric Loader for Minecraft 26.2.
2. Download [Fabric API](https://modrinth.com/mod/fabric-api) and [`1MB-Locator-HUD-1.55.0.jar`](https://github.com/mrfdev/1MB-Locator-HUD/releases/download/v1.55.0/1MB-Locator-HUD-1.55.0.jar).
3. Put both JAR files in the client instance's `mods/` folder.
4. Optionally add [Mod Menu](https://modrinth.com/mod/modmenu) for the in-game configuration screen.
5. Launch Minecraft with the Fabric profile.

## Verifying release downloads

Starting with Snapshot Public Beta 5, GitHub publishes the runtime JAR together with its `.sha256` file and GitHub/Sigstore build provenance. The release notes contain commands specialized for that version.

The checksum detects any byte change relative to the published digest:

```sh
# Linux
sha256sum --check 1MB-Locator-HUD-<version>.jar.sha256

# macOS
shasum -a 256 --check 1MB-Locator-HUD-<version>.jar.sha256
```

GitHub CLI can additionally verify that the exact JAR was attested by this repository's release workflow, from the expected release tag, on a GitHub-hosted runner:

```sh
gh attestation verify 1MB-Locator-HUD-<version>.jar \
  --repo mrfdev/1MB-Locator-HUD \
  --signer-workflow mrfdev/1MB-Locator-HUD/.github/workflows/release.yml \
  --source-ref refs/tags/v<version> \
  --deny-self-hosted-runners
```

Each release's specialized command also pins the source commit recorded by the attestation. An attestation proves artifact integrity and build provenance; it does not claim that the code is bug-free or replace source review and testing. See [RELEASING.md](RELEASING.md) for the guarded publishing process.

## Usage

Press `F7` in game to show or hide the entire HUD. Minecraft displays a short enabled/disabled confirmation, and the binding can be changed in the Controls screen under **Locator HUD**.

Press `F8` to copy your current coordinates using the configured **Copy format** and **Decimal precision**. The binding is remappable under **Locator HUD**. This action only updates the local clipboard and shows a confirmation; it never opens chat, runs the copied command, or sends it to the server. If the connected server enables reduced debug information, copying is refused and the existing clipboard is left unchanged.

To configure the mod without Mod Menu, assign **Open Locator HUD settings** in Minecraft's Controls screen under **Locator HUD**. It intentionally defaults to unbound to avoid conflicting with existing controls. The assigned key opens the same complete configuration screen from gameplay or another screen.

### Editing your HUD in 1.59.0

Open **Mods → 1MB Locator HUD → Configure** with Mod Menu, or use your settings key. The development build starts on **General** in the **Tabbed** layout. It remembers your last layout and tab across restarts. The search, filter and edit history last only until you close settings.

- **Find a setting.** Press `Ctrl+F` (`Command+F` on Mac) or choose **Search...** in another layout. Edit results in place. Try `ocean` for Colors, `larger` for accessibility and sizing, `main box width` for width limits, or `shortcut` to see your key bindings.
- **See what changed.** Select **Changed** to show HUD settings that differ from factory defaults across all tabs. Type to narrow that list. **Clear**, `Esc` or choosing a tab clears both filters. With no filters, `Esc` closes settings.
- **Try a preset.** Open **Setup** for descriptions, sample values and a named Apply button for each preset. Searching for `privacy` shows **Apply Privacy**. Reading an example leaves your HUD untouched.
- **Check the clipboard format.** Search `copy precision` or open **Location**. The fictional example follows Copy format and Decimal precision, including when you only show blocks or hide coordinates. Only your copy key writes to the clipboard.
- **Find a missing row.** If Minimal hid Details, open **Details** or **Targets** and use **Enable panel**. A separate message explains when a server restricts coordinates and targets. Your choices remain saved.

Changes appear immediately and save automatically. **Undo** reverses the last HUD edit. A preset, a slider drag or a visit to the placement editor counts as one edit. **Revert** restores the HUD from the start of this visit, even after an automatic save. Neither changes the current layout, tab or Saved setup. **Done** saves pending edits and returns to the previous screen. **Reset** asks for confirmation before restoring factory defaults.

### Positioning panels

Choose **Place panels** in **Panels** (or **Setup** in the other layouts). Drag an outline toward a corner to snap it, or use `Tab` and `Shift+Tab` to select the main, details or separate FPS panel. The selected frame shows its corner and offsets. Arrow keys move it by one GUI pixel. Hold `Shift` to move by five. Keyboard adjustments skip mouse snapping and keep the same screen and offset limits. Hidden or empty panels have labeled handles. **Reset positions** restores just the positions and docks FPS beside Details.

On narrow panels, the world name can shorten or move to its own line. Long XYZ, block and Nether lens rows wrap between axes. Each label stays with its complete signed value. A single axis can exceed the configured maximum width when it cannot fit on its own.

### Saving and recovery

If either configuration file cannot be written, Minecraft shows a local toast instead of leaving the problem only in the log. Live HUD changes remain active, and the mod retries the newest main settings every five seconds until they are stored. A failed **Save current setup** keeps and retries the exact snapshot requested at that moment on its own five-second schedule, even if live settings are edited or flushed afterward. Recovery is reported once. Files protected because they use a newer schema or could not be backed up are never retried or overwritten automatically; the unavailable Saved setup action explains that the file must be handled outside Minecraft before restarting.

The top-level **Accessibility** switch defaults to `OFF`. Turning it on exposes 110%, 125%, and 150% panel sizes, adds fuller keyboard/narrator usage guidance, and gives explicit reasons when a dependent setting is unavailable. It does not force a color palette or background. Turning it off returns any panel above 100% to Normal (100%); sizes from 60% through 100% are preserved.

### Optional 1MoreBlock CMI controls

The Details setting named **CMI** defaults to `OFF`. When enabled, Locator HUD considers the capability only for the exact original multiplayer entry `1moreblock.com` (optionally with a port). Before any controls appear, the server must advertise the dedicated channel and return a fresh Ed25519-signed session bound to this connection, the current player UUID, a strictly increasing message sequence, live permissions, supported presets, movement type, and a short expiry. A hostname, resolved address, MOTD, brand, command tree, chat message, or channel name is never enough by itself.

The row shows the signed `WALK` or `FLY` state and only the permitted `1×`, `2.5×`, and `5×` presets. Open Chat to click a preset. Before running the command as the player, the bridge checks that the signed preset and movement type still match the player's permissions and current movement. On the next tick it checks permissions and movement again and confirms the change only if Paper reports the requested speed.

The controls disappear if CMI or CMILib becomes unavailable, the CMI version is unsupported, or the player loses bridge access. Invalid signatures, malformed or replayed messages, sequence rollback, an expired heartbeat, channel unregistration, disconnects and transfers also clear access. After a denial or failed speed check, the controls stay hidden until a newer signed snapshot grants access again. The rest of Locator HUD continues to work normally.

### Server-restricted debug information

Some servers enable Minecraft's built-in reduced-debug state. Locator HUD reads the supported state already maintained on the local player and responds to changes while connected. While the restriction is active:

- decimal and containing-block coordinate rows are hidden;
- the Overworld–Nether coordinate lens is hidden;
- `F8` coordinate copying is refused without changing the existing clipboard; and
- block, fluid, and entity target sampling stops, any lingered target values are cleared, and their rows are hidden.

World name, view direction, view angles, FPS, biome information, biome transitions, locally observed movement speed, and visual settings remain available. The restriction never rewrites the player's configured choices; those choices automatically take effect again when full debug information is available. Enforcement is automatic and has no client-side override. Locator HUD does not inspect packets or add custom networking to implement it.

Without Mod Menu, the HUD and all three key mappings still work normally; assign **Open Locator HUD settings** once to retain direct in-game configuration access. Configuration is stored in `config/locator-hud.json`; the optional Saved setup uses `config/locator-hud-saved-setup.json`. Close the client before editing either file manually.

Existing unversioned and schema-1 configurations are migrated automatically to schema 2. If the main configuration is malformed, the original is preserved as a dated `.broken.json` backup before safe defaults are written. A malformed Saved setup is backed up and left unavailable until a new setup is saved. If a required backup cannot be created—or either file belongs to a newer schema—the protected file is not overwritten; the main configuration uses defaults in memory, while a protected Saved setup remains unavailable.

## Configuration reference

| Area | Setting | Default | Choices or behavior |
| --- | --- | --- | --- |
| Settings | Layout and tab | Tabbed, General | The client remembers the last layout and the last tab independently. Switching to another layout keeps your tab for the next time you use Tabbed. |
| Global | HUD | `ON` | Shows or hides the entire HUD. |
| Global | Accessibility | `OFF` | Adds 110%, 125%, and 150% size choices plus expanded keyboard/narrator guidance and disabled-control explanations. It never forces Colors or Background. Turning it off returns sizes above 100% to Normal (100%). |
| Global | Colors | Ocean | None (all white), Duo-tone, Ocean, Amethyst, Emerald, Ember, Frost, Rose, or Gold; shared by both panels. |
| Global | Biome-aware colors | `OFF` | Find this checkbox under **General** in Tabbed or beside Colors with the tooltip `aibo magic` in the other layouts. When checked, it uses only the current local biome and column height to select an existing underground, cold, warm, or temperate theme. A short delay and gradual blend prevent border flicker. Unchecking it immediately restores the saved Colors choice. |
| Global | Text shadow | `ON` | Shared by both panels. |
| Global | Panel shadow | `ON` | Shared by both panels and available when at least one enabled panel uses a non-`OFF` background. |
| Global | FPS | `OFF` | Off, Before direction (`FPS: 123` followed by a vertical divider and North), Before details (the same prefix before Biome or the first visible details row), or Separate panel. Inline FPS follows its panel's visibility switch and stays visible if its other values are hidden. The separate FPS box uses Details size/background, starts immediately left of details, and wraps above it if the pair is too wide. It also works with details disabled. |
| Global | Copy format | Plain | Plain produces `X … Y … Z … / World`; Vanilla TP produces `/minecraft:teleport @s …`; CMI `tppos` produces `/cmi tppos -p:<playername> … <world>`. All use Decimal precision. The command formats are copied templates only and require the relevant server command and permission. |
| Setup | Built-in preset | None applied | Each of Minimal, Explorer, Builder and Privacy has a named Apply button and a preview. Applying changes existing content, visibility, sizes, and backgrounds while retaining the manual Colors choice, biome-aware color override, panel positions and width limits, shadows, FPS, and Copy format. Every resulting setting remains editable. Privacy hides location rows in this HUD. It leaves the copy key, F3 and other mods alone. |
| Setup | Saved setup | Empty until saved | **Save current setup** writes one separate local slot. Replacing it and restoring it require confirmation. Restore replaces HUD settings and keeps your current layout and tab. A transient failure retains and retries the exact requested snapshot and reports both failure and recovery in game. |
| Setup | Place panels | Default corners, zero offsets | Drag or use the keyboard in the [placement editor](#positioning-panels). Dragging snaps to the nearest corner within 6 GUI pixels. Offsets are limited to ±64. FPS follows Details until moved independently. Normal gameplay remains non-interactive. |
| Setup | Reset | — | Requires confirmation before restoring factory defaults. It does not modify the Saved setup slot. |
| Main | Show main panel | `ON` | Independently shows or hides the main panel. |
| Main | Main position | Top / Left | Top / Left, Top / Right, Bottom / Left, or Bottom / Right. Choosing a corner here clears the main panel's fine offset; **Place panels** can add a small offset. |
| Main | Coordinate display | XYZ only | XYZ only, block XYZ only, XYZ plus block, or none. Coordinate rows are temporarily hidden when the server enables reduced debug information. |
| Main | Decimal precision | 1 decimal | `None` rounds XYZ to whole numbers. Choose 1 or 2 decimals for finer precision. This also controls the lens and clipboard, so it remains editable when XYZ is hidden. Block XYZ always shows the containing block. |
| Main | OW / Nether lens | `OFF` | In the vanilla Overworld, shows approximate corresponding Nether X/Z coordinates; in the vanilla Nether, shows approximate corresponding Overworld X/Z coordinates. Uses Decimal precision, does not locate portals or guarantee safety, and is hidden under server-provided reduced debug. |
| Main | World name | `ON (behind)` | `ON (in front)`, `ON (behind)`, or `OFF`. |
| Main | View direction | `ON` | `ON` shows the existing four-way cardinal name, `ON (with details)` adds eight-way directions and a compact signed-axis hint such as `Northeast [+X/-Z]`, and `OFF` hides it. |
| Main | View angles | `OFF` | Shows compact yaw and pitch values; when view direction is also enabled, they appear beside it. |
| Main | Angle decimals | `OFF` | Whole degrees when `OFF`, or 1 or 2 decimal places; available when view angles are on. |
| Main | Main size | Normal (100%) | Normally snaps to 60%, 70%, 80%, 90%, or 100%. Accessibility adds 110%, 125%, and 150%. |
| Main | Min / max width | Auto / Auto | Each bound can stay automatic or use 120, 160, 200, 240, 280, or 320 GUI pixels before Main size scaling. A crossing change moves the companion bound to the same value. Long names can shorten. XYZ values stay whole and wrap between axes when needed. |
| Main | Main background | Balanced (72%) | `OFF`, 7%, 24%, 55%, 72%, 88%, or 100%. |
| Details | Show details panel | `ON` | Independently enables the details/target panel. It does not render until at least one details row is visible. |
| Details | Details position | Top / Right | Top / Left, Top / Right, Bottom / Left, or Bottom / Right. Choosing a corner here clears the details panel's fine offset; **Place panels** can add a small offset. A zero-offset details panel automatically stacks when it shares the main panel's corner. |
| Details | Biome | `OFF` | Shows the biome at the player's current position. |
| Details | Biome change | `OFF` | Briefly shows `Previous → Current` for three seconds after the biome beneath the player changes. It uses only the current client-known biome and does not scan or retain discovery history. When the normal Biome row is enabled, the notice temporarily replaces its value. |
| Details | Movement speed | `OFF` | Shows locally observed three-dimensional movement in blocks per second, including ascent and descent, smoothed over half a second. It does not read or change CMI speed. |
| Details | CMI | `OFF` | Shows signed, server-permitted CMI walk/fly multiplier presets only on an authenticated connection entered as `1moreblock.com`. It remains absent on every other server and accepts preset clicks only while Chat is open. |
| Details | Target block, fluid, and entity | All `OFF` | Three independent crosshair-target rows. Empty enabled rows show an em dash unless auto-hide is on. Target sampling and rows are disabled under server-provided reduced debug. |
| Details | Target names | API accurate | `API accurate` shows the full stable namespaced identifier, such as `minecraft:oak_log`. `Friendly` uses Minecraft's localized player-facing name, such as `Oak Log`, with the identifier as a safe fallback. |
| Details | Auto-hide empty values | `OFF` | Hides empty block, fluid, and entity rows; does not hide an enabled biome row. Target linger may delay hiding briefly. If no rows remain visible, the entire details panel does not render. |
| Details | Target linger | `OFF` | Keeps each last non-empty target value visible for 0.5 seconds after the crosshair moves away. |
| Details | Details size | Compact (80%) | Normally snaps to 60%, 70%, 80%, 90%, or 100%. Accessibility adds 110%, 125%, and 150%. |
| Details | Min / max width | Auto / Auto | Uses the same automatic or 120–320 GUI-pixel base widths, crossing-bound repair, value shortening, intrinsic label floor, and final screen-space ceiling as the main panel. |
| Details | Details background | `OFF (minimal)` | `OFF`, 7%, 24%, 55%, 72%, 88%, or 100%. |

## Localization

The complete English fallback is [`src/client/resources/assets/locatorhud/lang/en_us.json`](src/client/resources/assets/locatorhud/lang/en_us.json). Every configuration label, option choice, tooltip, confirmation, key-binding label, and local status message uses a translation key; environment-neutral option types store only those keys and never depend on Minecraft text components.

Community translations can be contributed as `src/client/resources/assets/locatorhud/lang/<locale>.json`, using Minecraft's lowercase locale filename such as `de_de.json` or `nl_nl.json`. Copy the English file, translate JSON values only, and keep every key plus formatting placeholders such as `%s` and `%%` unchanged. A clean build rejects any production translation key that is missing from the English fallback.

## Screenshots

### Tabbed settings and search

These previews show the **1.59.0 development build** on Minecraft 26.4.1. Open **Panels** to adjust the main and details panels. Searching for `box` also brings in **Panel shadow** from **General**. You can edit settings directly in the results. Click a screenshot to enlarge it.

| Panels tab | Search results for `box` |
| :---: | :---: |
| [![Tabbed settings with Panels selected, showing placement, size, background and width controls for the main and details panels.](docs/images/locator-hud-tabbed-settings.png)](docs/images/locator-hud-tabbed-settings.png) | [![Search for box showing 15 matching controls grouped under General and Panels, including panel shadow and placement.](docs/images/locator-hud-settings-search.png)](docs/images/locator-hud-settings-search.png) |

| Presets and Saved setup | Copy format and precision |
| :---: | :---: |
| [![Setup tab with four named Apply buttons, descriptions and fictional examples.](docs/images/locator-hud-settings-presets.png)](docs/images/locator-hud-settings-presets.png) | [![Copy search showing the precision setting and a fictional CMI command preview.](docs/images/locator-hud-settings-copy.png)](docs/images/locator-hud-settings-copy.png) |

### Gameplay in Snapshot Public Beta 6

Both views show the same spot in Minecraft 26.4.1 with [Locator HUD 1.58.0 (Snapshot Public Beta 6)](https://github.com/mrfdev/1MB-Locator-HUD/releases/tag/v1.58.0). At X = 17.50, the rounded display shows 18, while the block containing the player has X = 17.

| Rounded coordinates, FPS and biome | Decimal, block and approximate Nether coordinates |
| :---: | :---: |
| [![Ember HUD showing rounded XYZ and view angles above separate FPS and Forest biome panels.](docs/images/locator-hud-main-and-biome-panels.png)](docs/images/locator-hud-main-and-biome-panels.png) | [![Ocean HUD showing decimal and block XYZ, estimated Nether X and Z, and a southwest heading. The biome panel is at the top right.](docs/images/locator-hud-coordinate-display-modes.png)](docs/images/locator-hud-coordinate-display-modes.png) |

The [earlier Grouped layout](docs/images/locator-hud-configuration-screen.png) remains available under **Layout**. Its preset and footer controls have changed in 1.59.0.

## Commands and networking

The ordinary HUD registers or executes no commands, performs no telemetry or remote calls, and requires no server-side setup. `F8` can place command-shaped text on the local clipboard only after an explicit key press and only when reduced debug permits coordinates; it never sends or executes that text. The namespaced Vanilla TP format requires a server that exposes namespaced vanilla commands and grants teleport permission. The CMI copy format follows the documented [`tppos`](https://www.zrips.net/cmi/commands/) order and permission model; its client-known dimension path may need editing when the server uses a different CMI world name.

The single networking exception is the optional `locatorhud:cmi_speed` plugin-message protocol described above. Its receiver is installed per connection only after the exact original 1MoreBlock entry passes the local prefilter. Every capability and result must then verify against the client-pinned public key. The separate Paper bridge is not bundled with the Fabric JAR, and proprietary CMI/CMILib JARs and the private signing key are never repository or release inputs.

## Building from source

The launcher uses the included Gradle wrapper. Install Oracle JDK 25 for compilation and Oracle JDK 27 for tests, then run the clean build.

```sh
./scripts/gradle-oracle.sh clean build
```

On macOS the script resolves each installed JDK with `java_home`. On other systems, set `ONE_MB_BUILD_JAVA_HOME` and `ONE_MB_TEST_JAVA_HOME` to the corresponding Oracle JDK homes before running the script in a POSIX shell. It verifies both major versions and vendors and disables JDK downloads. The runtime JAR targets Java 25.

The verified runtime JAR, source JAR, and runtime checksum are written to:

```text
build/libs/1MB-Locator-HUD-1.59.0.jar
build/libs/1MB-Locator-HUD-1.59.0-sources.jar
build/libs/1MB-Locator-HUD-1.59.0.jar.sha256
```

The clean build runs the unit-test suite, treats Java source warnings as errors, rejects server APIs, unaudited networking outside the narrowly allowlisted CMI client boundary, telemetry, custom command registration, and location logging, and verifies the runtime JAR's client-only metadata, dependency floors, icon, and translations. The Gradle distribution and resolved build dependencies are checksum-verified.

To build the optional Paper bridge separately, run the following command from the project root.

```sh
./scripts/gradle-oracle.sh -p bridge clean build
```

The build writes `bridge/build/libs/1MB-Locator-HUD-CMI-Speed-Bridge-1.58.0.jar`. It compiles against Paper API `26.4.1.build.90-beta`, verifies dependency checksums and checks that the JAR contains only bridge classes and required metadata.

The bridge was tested on Paper 26.4.1 beta build 90 with CMI 9.8.12.3 and CMILib 1.6.1.6. Server operators supply both licensed plugins separately. See the [bridge deployment guide](bridge/README.md) for checksums, signing key setup, permissions and verification results.

To run only the full unit-test suite:

```sh
./scripts/gradle-oracle.sh test
```

Two separate production-client smoke tests launch the built mod with Fabric API, exercise settings search, edit history, copy examples, keyboard placement, narrow coordinates and reduced-debug hints, and verify operation both without and with optional Mod Menu.

```sh
./scripts/gradle-oracle.sh runClientSmokeWithoutModMenu
./scripts/gradle-oracle.sh runClientSmokeWithModMenu
```

Performance and retention diagnostics are opt-in and are not part of the normal build or CI gates. To launch the production client without Mod Menu under a bounded Java 27 Flight Recorder profile, run:

```sh
./scripts/gradle-oracle.sh runClientProfile
```

Exercise the HUD in a representative world, including the desired worst-case settings, and close Minecraft normally to finish `build/profiles/locatorhud-client.jfr`. Shutdown can take a little longer because the diagnostic records paths from suspected retained objects to their garbage-collection roots. The task prints hot methods, sampled allocation sites, and memory-leak candidates when the client exits. Those candidates are useful for comparing repeated runs, but they are not proof of a leak by themselves.

For a repeatable configuration-screen stress run, use:

```sh
./scripts/gradle-oracle.sh runClientUiSoak
./scripts/gradle-oracle.sh runClientUiSoak -Plocatorhud.uiSoakIterations=1000
```

The first command performs 250 cycles by default; explicit values from 1 through 10,000 are accepted. Each cycle rebuilds accessibility-dependent controls, applies a rotating preset, opens and closes panel placement, closes the settings screen, and flushes persistence. Every closed settings and placement screen is tracked through a weak reference, and the task fails if any remain reachable after bounded full-GC attempts. The client runs under a 512 MiB heap ceiling; an out-of-memory failure exits immediately and writes `build/profiles/locatorhud-ui-soak-oom.hprof` for diagnosis. Its bounded JFR recording is written to `build/profiles/locatorhud-ui-soak.jfr`, and hot-method, allocation, and statistical retention views are printed on exit.

The regular GitHub Actions workflow compiles on Oracle 25 and runs the tests and both production-client variants on Oracle 27. A separate release-only workflow must run from an existing version tag on `main`; it repeats those gates, revalidates the remote tag, verifies and attests the exact runtime JAR through GitHub and Sigstore, uploads the JAR plus checksum to a draft release, byte-compares both draft assets, and only then publishes that verified draft. Every third-party action is pinned to an immutable commit, audited local actions are confined to `.github/actions`, and the clean build rejects mutable or dynamic action references.

## Project structure

- `src/main/java`: environment-neutral formatting, layout, option models, panel-content plans, width and drag-placement policies, reduced-debug disclosure policy, immutable HUD snapshots, sampling schedules, validated settings, configuration storage, save debounce/retry policy, and the bounded signed CMI protocol/session validator.
- `src/client/java`: Fabric client initialization, centralized key mappings and explicit user actions, tick-owned HUD sampling with read-only render snapshots, rendering and semantic hitbox tracking, crosshair targeting, the narrowly scoped CMI connection controller, the persistence-aware configuration mutation facade, and focused configuration/placement UI builders.
- `src/main/resources`: Fabric metadata and the mod icon.
- `src/client/resources`: client translations.
- `src/test/java`: unit tests for formatting, display modes, exhaustive row-plan matrices, geometry and drag-placement boundaries, responsive screen policy, visibility rules, sampling cadence, theme classification and blending, presets and Saved setup, discrete slider behavior, save debounce/retry transitions, configuration migration and recovery, plus deterministic long-run state churn.
- `src/test/resources`: versioned legacy-configuration fixtures used by migration tests.
- `src/gametest`: an isolated Fabric client-test mod used for production startup, focused configuration-screen smoke tests, and the opt-in UI soak; it is not packaged in the release JAR.
- [`bridge/`](bridge/README.md) contains the separately built Paper 26.4.1 CMI speed bridge and its deployment guide.
- `.github/workflows/ci.yml`: the pinned Java 25 build, policy, packaging, checksum, and production-client checks.
- `.github/workflows/release.yml`: the tag-bound build, smoke-test, GitHub/Sigstore attestation, and guarded GitHub release publisher.

## Project links

- [Public repository](https://github.com/mrfdev/1MB-Locator-HUD)
- [Published releases](https://github.com/mrfdev/1MB-Locator-HUD/releases)
- [Issue tracker](https://github.com/mrfdev/1MB-Locator-HUD/issues)
- [Changelog](CHANGELOG.md)
- [Roadmap](ROADMAP.md)
- [Migration record](MIGRATION.md)
- [Release procedure](RELEASING.md)

## License

Copyright © 2026 mrfloris. All rights reserved. See [LICENSE](LICENSE).

<sub>1MB Locator HUD was created by mrfloris and Codex.</sub>

### Oracle Java toolchains in CI

GitHub Actions installs the current Oracle JDK 25 and 27 releases using major-version selectors. Gradle and compilation use Oracle 25 with Java 25 bytecode; automated tests use Oracle 27. The workflows pass the action's resolved installation paths into `ONE_MB_BUILD_JAVA_HOME` and `ONE_MB_TEST_JAVA_HOME` and invoke `scripts/gradle-oracle.sh`, which disables additional JDK downloads. On this Mac, the same launcher discovers installed Oracle JDKs dynamically with `java_home`; patch updates need no path edits.
