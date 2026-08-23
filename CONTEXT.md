# Locator HUD

Locator HUD presents client-known location and environment information, with one narrowly scoped 1MoreBlock capability that remains absent unless the connected server proves its identity and authority.

## Language

**Approved entry host**:
An exact multiplayer hostname that is eligible to begin 1MoreBlock capability negotiation. It is a contact prefilter, not server identity proof.
_Avoid_: Trusted host, verified server

**Bridge session**:
A short-lived, signed grant bound to one connection, authenticated player, server identity, and capability snapshot.
_Avoid_: Connection, login, channel presence

**CMI speed capability**:
The server-granted ability to view and request one of the supported CMI walk or fly multipliers through Locator HUD.
_Avoid_: CMI detection, speed command access

**Acknowledged multiplier**:
The normalized walk or fly value read back from the authenticated player by the server after a CMI request. Client-observed blocks per second is not an acknowledged multiplier.
_Avoid_: Movement speed, requested speed
