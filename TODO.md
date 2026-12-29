# Locator HUD TODO

## First task

- [x] Implement all seven usability improvements for 1.59.0, update the documentation and run the tests.
  - [x] Explain missing rows in settings. Offer to enable a disabled panel and explain server restrictions without changing them.
  - [x] Improve settings search with choice names, common synonyms and a filter for changes from defaults.
  - [x] Describe each preset, preview the result before applying and name the preset on its Apply button.
  - [x] Let players undo the last change or revert to the setup they opened. Keep the separate Saved setup intact.
  - [x] Keep XYZ values intact on narrow panels. Shorten or move the world name first, then wrap whole coordinate groups as needed.
  - [x] Show a fictional example for every copy format and let players edit precision even when the XYZ row is hidden.
  - [x] Support keyboard placement. Tab between panels, move by 1 or 5 pixels with arrows or Shift+arrows, and show offsets.
  - [x] Update the README and changelog. Run the clean build, unit tests and both client smoke tests.

Verified on 28 December 2026 with a clean build, 223 passing unit tests, Minecraft 26.4.1 client tests with and without Mod Menu, and 250 UI soak cycles. See [the user guide](README.md#editing-your-hud-in-1590) and [the changelog](CHANGELOG.md). Version 1.59.0 remains in development.

## Follow-up ideas

- [ ] Reset one settings section at a time and mark individual non-default values.
- [ ] Support resetting a single panel position and show temporary alignment guides while dragging.
- [ ] Show a dismissible first-run tip once with the player's actual key bindings and directions to settings.
- [ ] Add Dutch translations (`nl_nl.json`).
- [ ] Let players pin favorite settings to General.
- [ ] Explore optional per-panel colors that inherit the shared theme by default.
- [ ] Explore panel outlines or background blur where supported.
- [ ] Add a visual quick-start guide near the top of the README.
- [ ] Add screenshot regression coverage for different GUI scales and window sizes.
