# Frontier server-only optimization follow-up, 2026-12-23

This is a dedicated-server overlay on the released Frontier 1.11.26 build 38, and a continuation of `pack/server-only-release-20261223.json`. It does not modify the player pack index, signed desktop/Android stable pointers, or any installable vendor artifact. No existing mod is retired.

## Install from original publishers
Use the official URLs in `pack/server-only-optimization-20261223.json`; check exact size and SHA-256 before staging. Do not copy the candidate jars into the client pack. Keep the existing 161 top-level mod files and add only the two listed (163 total). Never change online-mode or authentication.

## Portable config changes
Apply only the semantic changes identified by the TOML section/key and expected old value in the manifest, relative to the dedicated server root. Preserve every other key, comments, file formatting and local values. Missing keys, unexpected old values or duplicate keys must halt the apply; do not overwrite whole config files from a different machine. Sable tracking range changes 320.0 to 192.0, Zombie Awareness AI loop 10 to 15, and WATUT chooses its old simple GUI visual. These are explicit scalability/visual tradeoffs, not universal gameplay-neutral changes.

## Verification and rollback
Stop gracefully, back up world/dimensions, configs and existing jars, verify the backup, then verify the exact staging hashes. Boot with online-mode=true, check native readiness, loaded original mods, economy/backend health and two status queries. Compare actual player performance under equivalent load before claiming server gains. To revert, stop gracefully, remove only the two added verified jars and restore exactly the three config settings from the verified backup; never restore an old account database over newer accepted transactions.

In an isolated exact 161-JAR synthetic pack on Java 21, adding FerriteCore 7.0.3 reduced median RSS 4267.5 to 3788.7 MiB during the same cold 16-chunk load, and 3574.3 to 3441.2 MiB on empty warmup. Both runs recovered to 20 TPS. A separate exact 163-JAR native boot with Create Kinetic Capacity Optimization 1.1.0-beta.1 and FerriteCore reached ready, emitted PREPARED and ACTIVE with Simulated compatibility, and exited cleanly. Two exact upstream spout fixtures each produced 12 redstone after 32 seconds in both control and candidate; mechanical-crafter fixtures produced no output in either, so that functionality is not validated. No isolated whole-server speedup is attributable to the kinetic beta. These are limited synthetic tests on cloud hardware, no actual player/load guarantee.

Create Advanced Optimization 1.7 is deliberately excluded: it failed native boot because its required SpoutBlockEntityMixin redirect collided with existing Create: Constellation (createtree); no removal of an existing mod was approved.

The operator's local-only Spark diagnostic route and user-owned source are retained separately; not required for this overlay, not publicly uploaded. No live logs, private configurations, world data, credentials, or diagnostic command interfaces are included.
