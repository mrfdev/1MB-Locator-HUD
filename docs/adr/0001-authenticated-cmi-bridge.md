---
status: accepted
---

# Authenticate the optional 1MoreBlock CMI bridge

Locator HUD will keep its ordinary HUD server-independent, but its optional CMI speed capability will require both an exact approved entry host and a fresh Ed25519-signed Paper bridge session. Hostnames, DNS results, server branding, command trees, chat text, and plugin-channel presence are insufficient identity or acknowledgement; the bridge must revalidate CMI readiness and player permissions for every request. It may report `ALREADY_ACTIVE` after a live same-value preflight, but may report `APPLIED` only after reading the requested Bukkit speed back on the following tick.

## Considered options

A hostname-only gate was rejected because a saved address is useful for avoiding contact with unrelated servers but cannot authenticate the endpoint. Reusing the staff-only 1MB Mods bridge was rejected to keep Locator HUD independently installable and independently permissioned.

## Consequences

The production client pins only public verification material, while private signing material stays outside source control, build outputs, plugin artifacts, and test-instance copies. Every signed snapshot and result consumes a strictly increasing connection-session sequence so a captured grant cannot roll back a newer revocation. The receiver is installed per connection only for the exact approved original entry, all grants are short lived, and disconnect, transfer, unregister, malformed data, replay, rollback, expiry, incompatibility, denial, or failed readback clears the capability. A test instance may use the deployment identity through an external owner-only key path, but production code contains no localhost override or alternate test trust anchor.
