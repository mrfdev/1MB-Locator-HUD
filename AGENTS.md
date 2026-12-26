# Locator HUD project instructions

## Scope

- The primary release artifact is the client-side 1MB Locator HUD Fabric mod. Its ordinary HUD remains server-independent and must work without a server-side component.
- Keep Locator HUD independent from the 1MB Mods staff client and its bridge, permissions, and protocols.
- The repository may contain the separately built optional 1MoreBlock CMI speed bridge under `bridge/`. Never bundle that Paper plugin, CMI, CMILib, server configuration, worlds, databases, or credentials in the Fabric JAR.
- The optional CMI controls must remain absent and inert unless the player enabled them, the exact original server entry is approved, and a fresh bridge session verifies against a client-pinned Ed25519 public key. Installing the Fabric mod on any other server must not advertise or activate the capability.

## Compatibility

- Target Minecraft 26.4.1, Java 25, Fabric Loader 0.20.1, and Fabric API 0.170.1+26.4.1 until an explicit upgrade is requested.
- Mod Menu is an optional compile/runtime integration and must not become a hard dependency.
- Prefer supported Fabric and Minecraft client APIs over mixins, reflection, or internals.
- Target only Paper 26.4.1 beta build 90 for the optional bridge. Pin `io.papermc.paper:paper-api:26.4.1.build.90-beta` and its checksums in the bridge build. Keep `api-version: '26.4.1'` in the plugin descriptor.
- Support exactly CMI 9.8.12.3 and require both CMI and CMILib to be enabled. CMILib 1.6.1.6 is the verified runtime dependency. Keep these targets until an explicit upgrade review is requested.

## Development

- Preserve the split main/client source sets.
- Keep formatting and layout calculations environment-neutral where practical and cover them with focused unit tests.
- Keep configuration backward compatible: new primitive switches need safe initializers, and new enum fields need validation fallbacks.
- Do not add telemetry, remote HTTP/socket calls, server-only data assumptions, or undiscovered-world information. The only custom client/server exchange allowed is the bounded `locatorhud:cmi_speed` plugin-message protocol documented by ADR 0001.
- Keep bridge signing private keys outside source control, build outputs, plugin directories, and test-instance copies. The Fabric client may contain only pinned public verification material.
- Preserve the version 1 bridge protocol, pinned identity, player UUID binding, strictly increasing signed sequences and request IDs, and per-player rate limits. Clear sessions on quit, channel unregistration or disable of the bridge, CMI or CMILib.
- Before dispatch, require an unexpired signed grant for the current movement type and preset. Recheck dependencies, permissions, exact numeric ranges and movement at dispatch and on the next tick. Report `APPLIED` only after a matching Paper speed readback. Missing, malformed, stale, replayed, rolled-back, denied or unacknowledged state must fail closed.
- Treat Minecraft's supported server-provided reduced-debug state as authoritative: suppress coordinate rows, the coordinate lens, coordinate copying, and target sampling/display while it is active. Do not add a client-side bypass without an explicit, reviewed change to this policy.
- Use `./scripts/gradle-oracle.sh clean build` before handing off a release JAR.
- Keep `README.md`, `CHANGELOG.md`, `gradle.properties`, and Fabric metadata versions aligned.
- Confirm the packaged JAR contains `fabric.mod.json` and `assets/locatorhud/icon.png`.
- Build and inspect the bridge separately with `./scripts/gradle-oracle.sh -p bridge clean build`. Keep proprietary CMI and CMILib JARs outside the repository and never use them as build dependencies.
- For bridge upgrades, verify dependency checksums with an empty Gradle cache and run the [isolated Paper checks](bridge/README.md#clean-test-instance-setup) on Oracle 27. Test startup, shutdown, signed walk and fly results, denials and revocation without changing the Fabric client's trust settings.

## Release identity

- Mod ID: `locatorhud`
- Archive name: `1MB-Locator-HUD-<version>.jar`
- Optional bridge archive: `1MB-Locator-HUD-CMI-Speed-Bridge-<version>.jar`
- Author shown to users: `mrfloris`
- License: All Rights Reserved
- Public repository: `https://github.com/mrfdev/1MB-Locator-HUD`

## Agent skills

### Issue tracker

Issues and specs are tracked in GitHub Issues for `mrfdev/1MB-Locator-HUD`. See `docs/agents/issue-tracker.md`.

### Domain docs

This is a single-context repository using an optional root `CONTEXT.md` and system-wide ADRs under `docs/adr/`. See `docs/agents/domain.md`.

## Oracle Java build and CI toolchains

- Use `scripts/gradle-oracle.sh` for builds: it resolves installed Oracle 25 for Gradle/compilation and Oracle 27 for tests, validates vendor/major, and disables additional toolchain downloads. Compilation retains Java 25 bytecode.
- GitHub Actions provisions Oracle majors `25` and `27` with `actions/setup-java`, passes its installation-path outputs through `ONE_MB_BUILD_JAVA_HOME` and `ONE_MB_TEST_JAVA_HOME`, and invokes the same launcher. Keep Java patch versions and installation folders out of workflow configuration.
- Unit/integration test tasks use Oracle 27. Where configured, production client smoke tasks also use Oracle 27. Preserve the project's artifact checks and release conditions when changing CI.
