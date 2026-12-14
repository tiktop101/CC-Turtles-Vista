# CCTurtles-Vista (Forge 1.20.1 port)

Addon that lets a CC: Tweaked turtle **equip a Vista viewfinder camera** and act as a
moving Vista camera: its live feed can be shown on any Vista TV, and its aim
is controlled from Lua. Port of `../visturtle` (NeoForge 1.21.1) to Vista 3.1.3 /
CC: Tweaked 1.20.1 APIs (serialiser upgrades, NBT upgrade data, BroadcastManager mixin).

Requires: Minecraft 1.20.1, Forge 47.x, CC: Tweaked >= 1.116.0, Vista 1.20-3.1.3+, Moonlight Lib 1.20-2.16.19+.

## Using it

1. Craft a turtle with a viewfinder in the same row (`turtle + vista:viewfinder`) —
   the usual CC turtle-upgrade recipe — or just put a viewfinder item straight into
   the turtle's upgrade slot (GUI) / inventory and equip it:
   ```lua
   turtle.select(1)          -- slot holding a vista:viewfinder item
   turtle.equipRight()       -- or equipLeft()
   ```
2. Link a TV: put a **hollow cassette** in the turtle, then from Lua stamp it with
   this camera's feed id (or skip Lua and read the id with `getFeedId()`):
   ```lua
   local cam = peripheral.wrap("right")
   cam.linkCassette()        -- stamps the selected slot's hollow cassette
   ```
   Take the cassette out of the turtle and insert it into a powered Vista TV or
   TV. The TV now shows the turtle's camera feed.
3. Drive around and pan/zoom from Lua (see API below). Unequip the camera and the
   feed goes away; re-equip the same viewfinder item and the same feed id (and aim,
   zoom and lens) comes back.

The camera sits on top of the turtle and looks along the turtle's nose by default;
yaw/pitch are offsets from turtle facing, so the view pans along as the turtle turns.
Note: Vista 1.20.1 has no extra-chunk loading for cameras, so the feed only
renders terrain in chunks already loaded around the turtle.

## Lua API — peripheral `vista_turtle_camera` (wrap "left"/"right")

| Method | Returns | Notes |
|---|---|---|
| `getFeedId()` | string | feed UUID; same id the linked cassette carries |
| `linkCassette([slot])` | bool | stamp hollow cassette in turtle slot (default: selected). false if that slot has no hollow cassette |
| `getYaw()` / `setYaw(deg)` | float / – | absolute compass yaw of the camera |
| `getLocalYaw()` / `setLocalYaw(deg)` | float / – | yaw offset from turtle facing (-180..180, 360° pan wraps) |
| `getPitch()` / `setPitch(deg)` | float / – | -90..90, clamped (negative = up) |
| `getZoom()` / `setZoom(n)` | int / – | 1..44, clamped |
| `isLocked()` / `setLocked(bool)` | bool / – | mirrors Vista's lock flag |
| `getLens()` | string | registry id of equipped lens item, `""` if none |
| `setLens([slot])` | bool | equip lens from turtle slot (must be a valid viewfinder lens); no arg removes it (returned to inventory) |
| `getPosition()` | x, y, z | turtle block position |
| `getDirection()` | string | "north"/"south"/"east"/"west" |

Aim changes are smoothed by Vista's orientation rig (like a real camera panning),
and are persisted with the camera, so they survive restarts and turtle break/place.
The feed id also works with the companion `vistacc` mod's `useFeed()` if you want
the picture on CC monitors instead of / as well as a TV (vistacc would need its own 1.20.1 port).

## Building

```bash
./gradlew build        # Java 17 (system default is fine)
# -> build/libs/CCTurtles-Vista-1.0.0.jar
```

The build compiles against `libs/vista-1.20-3.1.3-forge.jar` (Vista 1.20.1 release
jar, deobfuscated via `fg.deobf` from mavenLocal — run `./install-local-deps.sh`
once per machine first). Vista 1.20.1 resolves feeds by block position
only, so feed resolution hooks `BroadcastManager.getBroadcast` with a mixin and a
detached viewfinder instance is blockpos/yaw-synced to the turtle every tick
(see `CameraManager`).

Note: `./gradlew runServer` currently dies inside Vista's own mixins
(`BlockStateBaseMixin`: "No refMap loaded") — Vista's release jar ships no refmap
and its mixin targets are baked SRG names, which don't apply in ForgeGradle's
official-named dev runtime. This is an upstream Vista packaging quirk, not this
mod: in a production Forge install (SRG names everywhere) both jars apply cleanly.
The built jar is reobfuscated (SRG) by ForgeGradle as usual.

Example program: `examples/turtle_camera.lua`.
