# 1MB Locator HUD CMI speed bridge

This is an isolated Java 25 bridge for Paper 26.2 and the `locatorhud:cmi_speed` plugin-message channel. It dispatches only a player's own canonical `cmi walkspeed` or `cmi flyspeed` command. An `APPLIED` result is sent only when Paper's authoritative walk/fly speed matches the requested preset on the following tick; command acceptance and chat text are never treated as delivery proof.

The bridge is fail-closed. Startup requires an explicitly configured server ID, non-negative client-pinned key ID, and external Ed25519 PKCS#8 private key. Signed snapshots and results bind a client nonce, random connection-scoped session ID, player UUID, server ID, positive per-session message sequence, capabilities, both movement-specific preset masks, authoritative current speed, and a short expiry. Clients reject replayed or rolled-back signed sequences. Sessions require increasing request IDs, are rate-limited, and are cleared on player quit, CMI disable, or bridge disable. Signed authority expires after fifteen seconds unless a valid heartbeat refreshes it. A signed `DENIED`, `UNAVAILABLE`, or `FAILED` result retires client authority until a newer valid snapshot grants it again.

Clients must separately require the exact `1moreblock.com` entry host and pin the intended key ID and Ed25519 public key. The signed server ID is a session-bound identity label, not a second client allowlist. Channel presence, DNS resolution, server brand, server ID text, and a server-selected key do not establish identity.

## Supported test stack

- Paper `26.2` stable build `112`
- Paper API `io.papermc.paper:paper-api:26.2.build.112-stable`
- Java `25`
- CMI `9.8.9.8`
- CMILib `1.5.9.9`

The build compiles only against Paper API. CMI and CMILib are separately licensed runtime inputs and must never be copied into this repository, declared as bundled dependencies, or included in the bridge JAR.

Build with the repository wrapper:

```bash
./gradlew -p bridge clean build
```

The output is under `bridge/build/libs/`.

## External key configuration

Provision the Ed25519 private key outside source control and the server's `plugins/` tree. The production plugin accepts unencrypted PKCS#8 DER or a PKCS#8 PEM `PRIVATE KEY` block. It never generates, embeds, copies, or persists a key; compatibility tests use only an ephemeral in-memory key pair.

The absolute key path comes from the first non-empty source:

1. JVM property `locatorhud.cmiSpeed.privateKeyFile`
2. environment variable `LOCATORHUD_CMI_SPEED_PRIVATE_KEY_FILE`
3. `private-key-file` in the generated plugin `config.yml`

Set `server-id` to a stable test identity label and `key-id` to the value pinned with the matching test public key. Do not put any private key material, live absolute path, or production configuration in this directory.

The loader resolves the real file and rejects symlinks, paths under a server, plugin, instance, source repository, source tree, or build-output tree, and group/world-readable files on POSIX systems. Keep the key in a dedicated external secrets directory with owner-only permissions such as `0600`.

## Clean test-instance setup

1. Create a fresh Paper 26.2 build 112 instance with a unique local port and no copied world, credentials, or production configuration.
2. Copy the bridge JAR plus the separately supplied CMI 9.8.9.8 and CMILib 1.5.9.9 JARs into that instance only.
3. Start and stop once to create plugin configuration, then set the test server ID, client-pinned key ID, and external PKCS#8 path.
4. Grant the test account the dedicated bridge permission and the live CMI permissions needed for its own speeds, using LuckPerms or any permission manager already selected for the test instance:

   ```text
   locatorhud.cmi-speed.use
   cmi.command.walkspeed
   cmi.command.flyspeed
   cmi.command.walkspeed.5
   cmi.command.flyspeed.5
   cmi.command.silent
   ```

   The `.5` range grants permit all three fixed presets. Without a numeric range grant, CMI's default maximum exposes only `1x`. `cmi.command.silent` is optional; without it, CMI may show normal feedback.
   LuckPerms is not a bridge runtime dependency.
5. Connect using the exact test client's pinned identity and verify walk and fly independently. Then verify the signed zero-capability state by removing the bridge permission, disabling CMI, and substituting an unsupported CMI version.

For the repository's isolated instance on `127.0.0.1:25947`, start a manual Fabric test client with:

```bash
./gradlew runClientCmiIntegration
```

Enter `1moreblock.com:25947` in that client's server list. The task applies `bridge/test-instance/locatorhud-cmi.hosts` only to the child Java process, so the production hostname gate and pinned signature checks remain unchanged; it does not edit the operating system hosts file or add a localhost bypass to the mod.

## Failure modes

- Missing/invalid server ID, key ID, key path, PKCS#8 data, or Ed25519 key: the bridge disables itself.
- CMI absent, disabled, or not in the `9.8.9.x` line: signed capabilities and preset masks are zero.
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
