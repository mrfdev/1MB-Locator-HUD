# 1MB Locator HUD CMI speed bridge

Bridge `1.58.0` is a separate Paper 26.4.1 plugin for the optional `locatorhud:cmi_speed` channel. It dispatches only the player's own `cmi walkspeed` or `cmi flyspeed` command. Before dispatch, the latest unexpired signed grant and the player's live movement and permissions must agree on the requested preset. On the following tick, the bridge checks the session, dependencies, movement, permissions and Paper speed again. Only a matching readback can produce `APPLIED`.

Startup requires an explicitly configured server ID, non-negative client-pinned key ID, and external Ed25519 PKCS#8 private key. Signed snapshots and results bind a client nonce, random connection-scoped session ID, player UUID, server ID, positive per-session message sequence, capabilities, both movement-specific preset masks, authoritative current speed, and a short expiry. Clients reject replayed or rolled-back signed sequences. Sessions require increasing request IDs, are rate-limited, and end on player quit, channel unregistration, or disable of CMI, CMILib or the bridge. Signed authority expires after fifteen seconds unless refreshed. A signed `DENIED`, `UNAVAILABLE`, or `FAILED` result retires authority until a newer valid snapshot grants it again.

Clients must separately require the exact `1moreblock.com` entry host and pin the intended key ID and Ed25519 public key. The signed server ID is a session-bound identity label, not a second client allowlist. Channel presence, DNS resolution, server brand, server ID text, and a server-selected key do not establish identity.

## Supported test stack

- Paper `26.4.1` beta build `90`
- Paper API `io.papermc.paper:paper-api:26.4.1.build.90-beta`
- Oracle JDK `25` for Gradle and compilation, targeting Java 25 bytecode
- Oracle JDK `27` for automated tests and the isolated Paper server
- CMI `9.8.12.3`
- CMILib `1.6.1.6`

On 2026-12-26, Paper's download service listed build 90 as the latest 26.4.1 beta and listed no stable build. The build pins the exact API. Reassess the Paper build and rerun the isolated checks before production use.

Verified SHA-256 values:

- Paper server JAR: `4fe63c65668d856c61fb827bdeaaad4388b3ef42a5ee7be0b49bf7aebe0dc52d`
- Paper API JAR: `1f24b580f227d4d8fd4c5c80534b497ae8c3a45f2c750a110d0850a796f0b2b3`
- Paper API Gradle module: `3e35da1b58290c983152aabe58ca2859c74b4aa4161a21e4d706b4c7f80eda32`
- Paper API Maven POM: `7634869e0849450a1c20115910c1a2310ed4924b6794b8e3363bc4c4df6616b5`
- CMI JAR: `03eba86dfd510a82623bc80185393ac267d59a87d6db387ae2f0ef1d66a207e0`
- CMILib JAR: `2d052a075d7d432cebcf80d9969a546f4418cf94d8b1a9e652cccebc0d84fefb`

The Paper 26.4 migration notes move Bukkit and Spigot configuration into Paper's global and per-world files, but the bridge does not read or change those server settings. The exact build 90 API retains the supported Bukkit walk/fly speed accessors and plugin-message APIs used here. The isolated runtime check confirms that Paper accepts `api-version: '26.4.1'`. Older Paper versions are no longer active bridge targets.

Upgrade sources: [Paper 26.4 migration notes](https://papermc.io/news/26-4/), [Paper downloads service guidance](https://docs.papermc.io/misc/downloads-service/), [Paper plugin project setup](https://docs.papermc.io/paper/dev/project-setup/), and [Paper 26.4.1 `Player` API](https://jd.papermc.io/paper/26.4.1/org/bukkit/entity/Player.html).

The build compiles only against Paper API. CMI and CMILib are separately licensed runtime inputs and must never be copied into this repository, declared as bundled dependencies, or included in the bridge JAR.

Run the repository launcher from the project root. It checks both installed Oracle JDKs and disables toolchain downloads. Use `ONE_MB_BUILD_JAVA_HOME` and `ONE_MB_TEST_JAVA_HOME` to select installations explicitly.

```bash
./scripts/gradle-oracle.sh -p bridge clean build
```

The runtime artifact is `bridge/build/libs/1MB-Locator-HUD-CMI-Speed-Bridge-1.58.0.jar`. The bridge tests compile the client codec and session verifier in the test source set only. The build verifies the packaged plugin descriptor and rejects bundled dependencies or client classes.

## External key configuration

Provision the Ed25519 private key outside source control and all server and build directories. The plugin accepts unencrypted PKCS#8 DER or a PKCS#8 PEM `PRIVATE KEY` block. It never generates, embeds, copies, or persists a key. Automated compatibility tests use an ephemeral in-memory key pair.

The absolute key path comes from the first non-empty source:

1. JVM property `locatorhud.cmiSpeed.privateKeyFile`
2. environment variable `LOCATORHUD_CMI_SPEED_PRIVATE_KEY_FILE`
3. `private-key-file` in the generated plugin `config.yml`

Set `server-id` to a stable test identity label and `key-id` to the value pinned with the matching test public key. Do not put any private key material, live absolute path, or production configuration in this directory.

The loader resolves the real file and rejects symlinks, paths under a server, plugin, instance, source repository, source tree, or build-output tree, and group/world-readable files on POSIX systems. Keep the key in a dedicated external secrets directory with owner-only permissions such as `0600`.

## Clean test-instance setup

1. Create a fresh Paper 26.4.1 beta build 90 instance with a unique local port and no copied world, credentials, or production configuration.
2. Verify the Paper server JAR checksum above, then copy the bridge JAR plus the separately supplied CMI 9.8.12.3 and CMILib 1.6.1.6 JARs into that instance only.
3. Use Oracle 27 to start and stop once to create plugin configuration. The blank default `server-id` disables the bridge before key loading. To test missing-key handling separately, set a valid test ID and key ID and leave all three key sources empty. Then configure the external PKCS#8 path.
4. Grant the test account the dedicated bridge permission and the live CMI permissions needed for its own speeds, using LuckPerms or any permission manager already selected for the test instance:

   ```text
   locatorhud.cmi-speed.use
   cmi.command.walkspeed
   cmi.command.flyspeed
   cmi.command.walkspeed.5
   cmi.command.flyspeed.5
   cmi.command.silent
   ```

   The `.5` range grants permit all three fixed presets. Without a numeric range grant or wildcard, CMI's default maximum exposes only `1x`. Numeric limits are exact. A grant of `2.49999` cannot enable `2.5x`. Non-finite limits grant no additional presets. Without the optional `cmi.command.silent` permission, CMI may show normal feedback.
   LuckPerms is not a bridge runtime dependency.
5. Connect using the exact test client's pinned identity and verify walk and fly independently. Then verify the signed zero-capability state by removing the bridge permission, disabling CMI, and substituting an unsupported CMI version.

For the repository's isolated instance on `127.0.0.1:25947`, start the manual Fabric client from the project root.

```bash
./scripts/gradle-oracle.sh runClientCmiIntegration
```

Enter `1moreblock.com:25947` in that client's server list. The task applies `bridge/test-instance/locatorhud-cmi.hosts` only to the child Java process. The released client still requires its pinned signing identity. An arbitrary test key will fail verification. Never copy a deployment key into the test instance or change client trust to run this check.

## Verification on Paper 26.4.1 build 90

The local test used a loopback-only server, a temporary external signing key and a headless test player. It exercised the unmodified `1.58.0` client JAR's session and codec with the matching temporary public key. The graphical Fabric client and the deployment signing identity were outside this check.

- Paper reported walk speed `0.5` and fly speed `0.25` for `2.5x`. Fly changes to `5x` and `1x` and a repeated `2.5x` request also passed.
- Removing access or lowering a range before confirmation returned `DENIED`. Changing movement or resetting the speed before confirmation returned `FAILED`. These results retire client authority. They do not undo a change already applied by CMI.
- Reconnects, channel unregistration, malformed requests, wrong sessions, replayed IDs, rapid requests and signed heartbeat recovery were checked. Missing CMI, CMI `9.8.12.2`, and loss of either runtime plugin yielded signed zero capabilities.
- Use a normal server restart for dependency changes. Forcibly disabling CMILib while CMI was still enabled triggered errors in CMI's own event handlers. The bridge revoked access immediately.

## Failure modes

- Missing/invalid server ID, key ID, key path, PKCS#8 data, or Ed25519 key: the bridge disables itself.
- Missing or disabled CMILib, or CMI absent, disabled, or outside `9.8.12.3`: signed capabilities and preset masks are zero. CMILib `1.6.1.6` is the tested dependency. The bridge checks its enabled state.
- A negative, non-finite or out-of-range Paper speed cannot be represented safely. The bridge sends zero capabilities, zero preset masks and a `0.0` placeholder for that player.
- Missing bridge, CMI command, or CMI range permission: unavailable presets are omitted and requests are denied.
- Malformed, oversized, wrong-version, replayed, non-monotonic, expired, or wrong-session client messages: no command is dispatched.
- The first request inside an active per-player rate-limit window returns signed `FAILED`; further increasing requests in that window are consumed and silently dropped before signing. Session renewal and reconnect do not reset an active window. While a command confirmation is pending, at most the first busy request receives a deferred signed `FAILED`; further busy requests are dropped. Command rejection, exceptions, or a failed one-tick readback return signed `FAILED`, never `APPLIED`. A preflight value that is already authoritative returns `ALREADY_ACTIVE` without dispatching CMI.
- Quit or plugin disable: all related session authority is discarded.

## Wire protocol version 1

All numeric fields are big-endian. Text uses an unsigned two-byte UTF-8 length and at most 64 bytes. Messages are at most 512 bytes.

- `1 HELLO`: type byte, protocol `int`, 32-byte nonce, client-version text.
- `2 SNAPSHOT`: type byte, signed identity, positive per-session sequence `long`, walk mask, fly mask, movement byte, current multiplier `double`, expiry `long`, 64-byte signature.
- `3 REQUEST`: type byte, protocol `int`, non-zero session ID `long`, positive request ID `long`, preset byte.
- `4 RESULT`: type byte, signed identity, positive per-session sequence `long`, request ID, status byte, movement byte, current multiplier, walk mask, fly mask, expiry, signature.

Signed identity is protocol, key ID, nonce, session ID, player UUID, server ID text, and capability mask. The sequence is shared by snapshots and results and must increase strictly within that signed session; gaps are valid, but replay or rollback invalidates client authority. Ed25519 signs the ASCII domain `LOCATORHUD-CMI-SPEED-V1`, then the message type byte, then every wire field except the signature. Capabilities are `READ = 1`, `SET = 2`; preset bits are `1x = 1`, `2.5x = 2`, `5x = 4`; movement is `WALK = 1`, `FLY = 2`; result status is `APPLIED = 1`, `DENIED = 2`, `UNAVAILABLE = 3`, `FAILED = 4`, `ALREADY_ACTIVE = 5`. Heartbeats are sent every five seconds and expire after fifteen seconds.
