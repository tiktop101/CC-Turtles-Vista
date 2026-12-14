# CC:Turtles Vista

Put a Vista camera on a CC: Tweaked turtle and watch its live view on a Vista TV or projector. You aim the camera from Lua.

## What it adds

- **A turtle upgrade.** A turtle can equip a Vista **viewfinder** as a camera upgrade.
- **A Lua peripheral**, `vista_turtle_camera`, for controlling the camera.
- **A moving camera feed.** The feed follows the turtle as it drives around, and Vista's chunk loading follows it while a TV is watching.

## How it works

1. **Equip the camera.** Craft a turtle with a viewfinder (`turtle + vista:viewfinder`), or put a viewfinder in the turtle's inventory and run `turtle.equipRight()` or `turtle.equipLeft()`.
2. **Link a TV.** Put a **hollow cassette** in the turtle and run `peripheral.wrap("right").linkCassette()`. This stamps the cassette with the camera's feed ID. Take it out and insert it into a powered Vista TV or projector to see the feed.
3. **Drive and aim.** The camera sits on top of the turtle and looks the way it faces. Yaw and pitch are offsets from the turtle's facing, so the view turns when the turtle turns. Pans are smoothed like a real camera.

Settings are saved with the camera, so aim, zoom and lens survive restarts and breaking and re-placing the turtle. If you unequip the camera and re-equip the same viewfinder, you get the same feed ID back.

## Lua API

Peripheral type: `vista_turtle_camera` (wrap `"left"` or `"right"`)

| Method | What it does |
|---|---|
| `getFeedId()` | Returns the feed's UUID |
| `linkCassette([slot])` | Stamps a hollow cassette with this camera's feed |
| `setYaw(deg)` / `getYaw()` | Absolute compass direction |
| `setLocalYaw(deg)` / `getLocalYaw()` | Direction relative to the turtle (-180 to 180) |
| `setPitch(deg)` / `getPitch()` | Up/down, -90 to 90 (negative looks up) |
| `setZoom(n)` / `getZoom()` | Zoom level, 1 to 44 |
| `setLocked(bool)` / `isLocked()` | Vista's lock flag |
| `setLens([slot])` / `getLens()` | Equip or remove a viewfinder lens |
| `getPosition()` / `getDirection()` | The turtle's block position and facing |

**Example:**
```lua
local cam = peripheral.wrap("right")
cam.linkCassette()
cam.setZoom(4)
cam.setLocalYaw(90)   -- look right
turtle.forward()
```

The feed ID also works with the companion `vistacc` mod's `useFeed()`, if you want the picture on CC monitors as well.

## Supported versions

| Minecraft | Loader |
|---|---|
| 1.21.1 | NeoForge |
| 1.20.1 | Forge |

**Requires:** CC: Tweaked, Vista, and Moonlight Lib, using the versions that match your Minecraft version. On 1.21.1 that means CC: Tweaked 1.120.2 or newer and Moonlight Lib 1.21.1-3.7.2 or newer.
