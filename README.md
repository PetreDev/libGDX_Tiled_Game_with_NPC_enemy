# DungeonTilesGame

A dungeon crawler coin-collection game built with [libGDX](https://libgdx.com/). Navigate through a dungeon as a zombie, collect all coins while avoiding an intelligent demon enemy that hunts you using A\* pathfinding.

---

## Table of Contents

1. [Gameplay Overview](#gameplay-overview)
2. [Controls](#controls)
3. [Game Features](#game-features)
4. [NPC Enemy System (Complete Documentation)](#npc-enemy-system-complete-documentation)
   - [Architecture Overview](#architecture-overview)
   - [NpcState Enum](#1-npcstate-enum)
   - [TileMapHelper](#2-tilemaphelper)
   - [Pathfinder (A\* Algorithm)](#3-pathfinder-a-algorithm)
   - [NpcAIController](#4-npcaicontroller)
   - [NpcEnemy](#5-npcenemy)
   - [Integration with Main Game](#integration-with-main-game)
5. [Project Structure](#project-structure)
6. [How to Run](#how-to-run)
7. [Configuration & Tweaking](#configuration--tweaking)
8. [Technologies](#technologies)

---

## Gameplay Overview

| Feature             | Description                                                 |
| ------------------- | ----------------------------------------------------------- |
| **Objective**       | Collect all coins before time runs out                      |
| **Win Condition**   | Collect all coins in the level                              |
| **Lose Conditions** | Health reaches 0 OR time runs out (150 seconds)             |
| **Enemy**           | A demon NPC that actively hunts you using smart pathfinding |

---

## Controls

| Key     | Action                               |
| ------- | ------------------------------------ |
| W/A/S/D | Move player (up/left/down/right)     |
| R       | Restart game (after win/lose)        |
| ESC     | Exit game                            |
| 1-6     | Toggle layer visibility (debug mode) |

### Layer Toggle Keys (Debug)

| Key | Layer         |
| --- | ------------- |
| 1   | Background    |
| 2   | Collectables  |
| 3   | Obstacles     |
| 4   | Entries/Doors |
| 5   | Damage tiles  |
| 6   | Heal tiles    |

---

## Game Features

### Core Mechanics

- **Tilemap-based levels** - Created with Tiled editor (`.tmx` files)
- **Animated characters** - Player (zombie) and enemy (demon) with idle/run animations
- **Collision system** - Uses smaller "feet" hitbox for smoother movement around obstacles
- **Damage/Heal zones** - Special tiles and object zones that affect player health over time
- **Collectables** - Coins scattered throughout the dungeon

### Visual Features

- **HUD Display** - Shows score, coins collected (X/Total), timer (MM:SS format), health bar
- **Health bar above player** - Follows player in world space
- **Timer bar** - Color-coded (green → yellow → red as time decreases)
- **Smooth camera** - Camera follows player with lerp interpolation

### Audio

- **Damage sound** - Plays when player takes damage
- **Collect sound** - Plays when collecting coins
- **Heal sound** - Plays when healing on heal zones

---

## NPC Enemy System (Complete Documentation)

The NPC enemy system is a sophisticated AI implementation inspired by **Pac-Man ghost behavior**. It consists of 5 interconnected classes that work together to create an intelligent, challenging enemy.

### Architecture Overview

```
┌─────────────────────────────────────────────────────────────────┐
│                        DungeonTilesGame                         │
│                      (Main Game Class)                          │
│  - Creates NpcEnemy with TileMapHelper                          │
│  - Calls npcEnemy.update() every frame                          │
│  - Calls npcEnemy.checkPlayerCollision() for damage             │
└─────────────────────────────────────────────────────────────────┘
                                │
                                ▼
┌─────────────────────────────────────────────────────────────────┐
│                          NpcEnemy                               │
│                    (Main NPC Entity Class)                      │
│  - Manages position, sprite, animations                         │
│  - Handles smooth tile-to-tile movement                         │
│  - Renders sprite and debug visualization                       │
│  - Delegates AI decisions to NpcAIController                    │
└─────────────────────────────────────────────────────────────────┘
                                │
                    ┌───────────┴───────────┐
                    ▼                       ▼
┌───────────────────────────┐   ┌───────────────────────────────┐
│      NpcAIController      │   │        TileMapHelper          │
│   (Behavior State Machine)│   │   (Tile Query Utilities)      │
│  - Manages CHASE/IDLE/    │   │  - isWall(x, y)               │
│    COOLDOWN states        │   │  - isSpike(x, y)              │
│  - Controls state timing  │   │  - isSafeForNpc(x, y)         │
│  - Requests paths from    │   │  - worldToTile conversions    │
│    Pathfinder             │   │  - Reads tile layers          │
└───────────────────────────┘   └───────────────────────────────┘
            │
            ▼
┌───────────────────────────┐   ┌───────────────────────────────┐
│        Pathfinder         │   │          NpcState             │
│    (A* Algorithm)         │   │     (State Enumeration)       │
│  - findPath(start, goal)  │   │  - CHASE                      │
│  - hasLineOfSight()       │   │  - IDLE                       │
│  - Uses TileMapHelper     │   │  - COOLDOWN                   │
│    for obstacle detection │   │                               │
└───────────────────────────┘   └───────────────────────────────┘
```

---

### 1. NpcState Enum

**File:** `core/src/main/java/si/um/feri/temelko/npc/NpcState.java`

A simple enumeration defining the three possible behavior states for the NPC enemy.

```java
public enum NpcState {
    CHASE,      // Actively hunts the player using pathfinding
    IDLE,       // Wanders randomly, not pursuing player
    COOLDOWN    // Rests after chasing, minimal/no movement
}
```

#### State Descriptions

| State        | Behavior                                                                                                             | Speed Modifier |
| ------------ | -------------------------------------------------------------------------------------------------------------------- | -------------- |
| **CHASE**    | Uses A\* pathfinding to find optimal route to player. Recalculates path every 0.5s or when player moves to new tile. | 100%           |
| **IDLE**     | Picks random walkable tiles within 5-tile radius and wanders toward them. Does NOT aggressively chase player.        | 60%            |
| **COOLDOWN** | Stands still or moves very slowly. Path is cleared. Gives player breathing room.                                     | 20%            |

#### State Transition Cycle

```
   ┌──────────────────────────────────────────┐
   │                                          │
   ▼                                          │
CHASE ──(after chaseDuration)──► COOLDOWN ────┤
                                    │         │
                    (after cooldownDuration)  │
                                    │         │
                                    ▼         │
                                  IDLE ───────┘
                           (after idleDuration)
```

---

### 2. TileMapHelper

**File:** `core/src/main/java/si/um/feri/temelko/npc/TileMapHelper.java`

A utility class that provides tile-based queries for the pathfinding system. It determines which tiles are walkable, which are obstacles, and which are hazardous.

#### Constructor

```java
public TileMapHelper(
    TiledMapTileLayer obstacleLayer,   // Wall/obstacle tiles
    TiledMapTileLayer damageLayer,     // Spike/damage tiles
    TiledMapTileLayer entriesLayer,    // Door/entry tiles
    float tileWidth,                   // Tile width in pixels
    float tileHeight                   // Tile height in pixels
)
```

#### Key Methods

| Method                       | Parameters       | Returns   | Description                                                        |
| ---------------------------- | ---------------- | --------- | ------------------------------------------------------------------ |
| `isWall(tileX, tileY)`       | Tile coordinates | `boolean` | Returns `true` if tile is blocked (wall/obstacle)                  |
| `isSpike(tileX, tileY)`      | Tile coordinates | `boolean` | Returns `true` if tile contains damage spikes                      |
| `isSafeForNpc(tileX, tileY)` | Tile coordinates | `boolean` | Returns `true` if tile is safe to walk on (not wall AND not spike) |
| `worldToTileX(worldX)`       | World X position | `int`     | Converts pixel X to tile X coordinate                              |
| `worldToTileY(worldY)`       | World Y position | `int`     | Converts pixel Y to tile Y coordinate                              |
| `getTileWidth()`             | -                | `float`   | Returns tile width in pixels                                       |
| `getTileHeight()`            | -                | `float`   | Returns tile height in pixels                                      |

#### Tile Collision Rules

```
1. Out of bounds           → Blocked (treated as wall)
2. Entry/door layer tile   → Always passable
3. Obstacle layer tile     → Blocked UNLESS it's a door tile ID
4. Spike tile in damage    → Passable but hazardous (NPC avoids)
   layer
5. Empty tile              → Passable
```

#### Special Tile IDs (from dungeon tileset)

| Tile Type                | Tile IDs           |
| ------------------------ | ------------------ |
| **Spike tiles**          | 387, 388, 389, 661 |
| **Door tiles (range 1)** | 449-456            |
| **Door tiles (range 2)** | 481-489            |
| **Door tiles (range 3)** | 513-521            |

---

### 3. Pathfinder (A\* Algorithm)

**File:** `core/src/main/java/si/um/feri/temelko/npc/Pathfinder.java`

A complete implementation of the **A\* (A-star) pathfinding algorithm** optimized for tile-based games.

#### Algorithm Overview

A\* is a best-first search algorithm that finds the shortest path between two points by combining:

- **g-cost**: Actual cost from start to current node
- **h-cost**: Estimated cost from current node to goal (heuristic)
- **f-cost**: Total estimated cost (g + h)

```
f(n) = g(n) + h(n)

where:
  g(n) = distance from start to node n
  h(n) = heuristic estimate from n to goal (Manhattan distance)
```

#### Heuristic: Manhattan Distance

The pathfinder uses **Manhattan distance** as its heuristic, which is optimal for grid-based movement with no diagonals:

```java
private float manhattanDistance(int x1, int y1, int x2, int y2) {
    return Math.abs(x1 - x2) + Math.abs(y1 - y2);
}
```

#### Movement Directions

The pathfinder supports **4-directional movement** only (no diagonals):

```java
private static final int[][] DIRECTIONS = {
    {0, 1},   // Up
    {0, -1},  // Down
    {-1, 0},  // Left
    {1, 0}    // Right
};
```

#### Key Methods

| Method                                       | Description                                                                          |
| -------------------------------------------- | ------------------------------------------------------------------------------------ |
| `findPath(startX, startY, goalX, goalY)`     | Returns `Array<PathPoint>` from start to goal using A\*                              |
| `hasLineOfSight(startX, startY, endX, endY)` | Returns `true` if direct path exists (no obstacles) using Bresenham's line algorithm |

#### PathPoint Record

```java
public record PathPoint(int tileX, int tileY) {
    @Override
    public String toString() {
        return "(" + tileX + ", " + tileY + ")";
    }
}
```

#### Algorithm Implementation Details

```
A* ALGORITHM STEPS:
═══════════════════

1. Initialize:
   - Create open set (priority queue by f-cost)
   - Create closed set (already processed nodes)
   - Add start node with g=0, h=manhattan(start, goal)

2. Main Loop (while open set not empty):
   a. Pop node with lowest f-cost from open set
   b. If it's the goal → reconstruct and return path
   c. Add to closed set
   d. For each neighbor (4 directions):
      - Skip if in closed set
      - Skip if not safe (wall or spike)
      - Calculate tentative g-cost = current.g + 1
      - If better than neighbor's existing g-cost:
        • Update neighbor's parent, g, h costs
        • Add neighbor to open set

3. If open set empty → No path found

4. Path Reconstruction:
   - Start from goal node
   - Follow parent pointers back to start
   - Reverse the path
```

#### Performance Safeguards

| Feature                 | Value                | Purpose                                       |
| ----------------------- | -------------------- | --------------------------------------------- |
| `MAX_SEARCH_NODES`      | 1000                 | Prevents infinite loops on large/complex maps |
| `findNearestSafeTile()` | 5-tile radius search | Handles blocked goal positions                |

#### Line of Sight (LOS) Check

Uses **Bresenham's line algorithm** for efficient LOS checking:

```java
public boolean hasLineOfSight(int startX, int startY, int endX, int endY) {
    // Bresenham's line algorithm
    // Returns false if ANY tile along the line is blocked
}
```

This is used for optimization: if the NPC has direct LOS to the player within 3 tiles, it skips full pathfinding and moves directly.

---

### 4. NpcAIController

**File:** `core/src/main/java/si/um/feri/temelko/npc/NpcAIController.java`

The **brain** of the NPC enemy. Manages behavior states, state transitions, and pathfinding decisions.

#### Constructor

```java
public NpcAIController(Pathfinder pathfinder, TileMapHelper tileMapHelper)
```

#### Configuration Parameters

| Parameter            | Default | Description                                |
| -------------------- | ------- | ------------------------------------------ |
| `chaseDuration`      | 5.0s    | Base time spent in CHASE state             |
| `idleDuration`       | 3.0s    | Base time spent in IDLE state              |
| `cooldownDuration`   | 2.0s    | Base time spent in COOLDOWN state          |
| `pathRecalcInterval` | 0.5s    | How often to recalculate path during CHASE |
| `durationRandomness` | ±30%    | Random variation applied to all durations  |

#### State-Specific Behaviors

##### CHASE State

```java
private void updateChase(int npcTileX, int npcTileY, int playerTileX, int playerTileY) {
    // Recalculate path if:
    // - Timer exceeded pathRecalcInterval (0.5s)
    // - Player moved to different tile
    // - Current path is empty

    // Optimization: If close (≤3 tiles) AND has line of sight:
    //   → Direct pursuit (skip A* pathfinding)
    // Otherwise:
    //   → Full A* pathfinding
}
```

##### IDLE State

```java
private void updateIdle(int npcTileX, int npcTileY) {
    // Pick random walkable tile within 5-tile radius
    // Calculate path to wander target
    // Move toward it casually
}
```

##### COOLDOWN State

```java
private void updateCooldown() {
    // Clear all paths
    // NPC stands still
    // Gives player breathing room
}
```

#### Key Methods

| Method                                        | Parameters             | Returns               | Description                                 |
| --------------------------------------------- | ---------------------- | --------------------- | ------------------------------------------- |
| `update(delta, npcX, npcY, playerX, playerY)` | Delta time + positions | `void`                | Main update loop, call every frame          |
| `getNextMoveTarget()`                         | -                      | `PathPoint` or `null` | Gets next tile to move toward               |
| `onReachedPathTarget()`                       | -                      | `void`                | Called when NPC reaches current target tile |
| `getCurrentState()`                           | -                      | `NpcState`            | Returns current behavior state              |
| `getCurrentPath()`                            | -                      | `Array<PathPoint>`    | Returns current path for debug rendering    |
| `getCurrentPathIndex()`                       | -                      | `int`                 | Returns progress through current path       |

#### Duration Randomization

To make NPC behavior unpredictable, all state durations are randomized:

```java
float randomFactor = 1.0f + MathUtils.random(-0.3f, 0.3f);  // ±30%
currentStateDuration = baseDuration * randomFactor;
```

This means:

- Chase duration 5s → Actual: 3.5s to 6.5s
- Idle duration 3s → Actual: 2.1s to 3.9s
- Cooldown duration 2s → Actual: 1.4s to 2.6s

---

### 5. NpcEnemy

**File:** `core/src/main/java/si/um/feri/temelko/npc/NpcEnemy.java`

The **main NPC entity class** that brings everything together. Manages the physical representation, movement, animations, and collision detection.

#### Constructor

```java
public NpcEnemy(TileMapHelper tileMapHelper, float startX, float startY)
```

Creates a new NPC enemy at the specified position. Internally creates:

- A `Pathfinder` using the provided `TileMapHelper`
- An `NpcAIController` using the pathfinder
- Sprite with animations loaded from `big_demon_*` textures

#### Configuration Parameters

| Parameter          | Default | Setter Method                  | Description                      |
| ------------------ | ------- | ------------------------------ | -------------------------------- |
| `moveSpeed`        | 60 px/s | `setMoveSpeed(float)`          | Base movement speed              |
| `contactDamage`    | 10      | `setContactDamage(int)`        | Damage dealt on player contact   |
| `damageCooldown`   | 1.0s    | `setDamageCooldown(float)`     | Time between damage applications |
| `debugPathEnabled` | false   | `setDebugPathEnabled(boolean)` | Show pathfinding visualization   |

#### Speed Modifiers by State

The actual movement speed is calculated as:

```java
float currentSpeed = moveSpeed * speedModifier;
```

| State    | Speed Modifier | Effective Speed (default) |
| -------- | -------------- | ------------------------- |
| CHASE    | 1.0 (100%)     | 60 px/s                   |
| IDLE     | 0.6 (60%)      | 36 px/s                   |
| COOLDOWN | 0.2 (20%)      | 12 px/s                   |

#### Animation System

| Animation | Frames   | Frame Duration | Source Files                    |
| --------- | -------- | -------------- | ------------------------------- |
| Idle      | 4 frames | 0.2s each      | `big_demon_idle_anim_f0-f3.png` |
| Run       | 3 frames | 0.1s each      | `big_demon_run_anim_f1-f3.png`  |

The sprite automatically:

- Plays idle animation when stationary
- Plays run animation when moving
- Flips horizontally based on movement direction

#### Movement System

The NPC uses **smooth tile-to-tile movement**:

```
1. AI Controller provides next target tile
2. Convert tile to world position
3. Move toward target at currentSpeed * delta
4. When within 2 pixels of target:
   - Snap to exact position
   - Notify AI controller (onReachedPathTarget)
   - Request next target
```

#### Collision Detection

Uses a **reduced collision box** (feet area) for better gameplay feel:

```java
float collisionWidth = sprite.getWidth() * 0.6f;   // 60% of sprite width
float collisionHeight = sprite.getHeight() * 0.4f; // 40% of sprite height
```

The `checkPlayerCollision(Rectangle playerBounds)` method:

1. Checks if NPC bounds overlap player bounds
2. If overlapping AND damage cooldown has elapsed:
   - Reset damage timer
   - Return contact damage value
3. Otherwise return 0

#### Key Methods

| Method                            | Parameters         | Returns | Description                              |
| --------------------------------- | ------------------ | ------- | ---------------------------------------- |
| `update(delta, playerX, playerY)` | Delta + player pos | `void`  | Update AI, movement, animation           |
| `render(Batch batch)`             | SpriteBatch        | `void`  | Draw the NPC sprite                      |
| `renderDebug(ShapeRenderer)`      | ShapeRenderer      | `void`  | Draw pathfinding visualization           |
| `checkPlayerCollision(Rectangle)` | Player bounds      | `int`   | Returns damage if collision, 0 otherwise |
| `dispose()`                       | -                  | `void`  | Clean up textures                        |

#### Debug Visualization

When `debugPathEnabled = true`, the NPC renders:

| Element          | Color   | Meaning                    |
| ---------------- | ------- | -------------------------- |
| Tile outline     | Gray    | Already visited path point |
| Tile outline     | Green   | Current target tile        |
| Tile outline     | Yellow  | Future path points         |
| Lines            | Various | Path connections           |
| Circle above NPC | Red     | CHASE state                |
| Circle above NPC | Blue    | IDLE state                 |
| Circle above NPC | Cyan    | COOLDOWN state             |

---

### Integration with Main Game

**File:** `core/src/main/java/si/um/feri/temelko/DungeonTilesGame.java`

#### NPC Configuration Constants

```java
private static final float NPC_SPEED = 75f;           // Movement speed
private static final float NPC_CHASE_DURATION = 12f;  // Seconds in CHASE
private static final float NPC_IDLE_DURATION = 2f;    // Seconds in IDLE
private static final float NPC_COOLDOWN_DURATION = 1f;// Seconds in COOLDOWN
private static final int NPC_CONTACT_DAMAGE = 15;     // Damage per hit
private static final float NPC_DAMAGE_COOLDOWN = 1f;  // Between damage
private static final boolean NPC_DEBUG_PATH = true;   // Debug rendering
```

#### Initialization (`initializeNpcEnemy()`)

```java
private void initializeNpcEnemy() {
    // 1. Create TileMapHelper with map layers
    TileMapHelper tileMapHelperNpc = new TileMapHelper(
        obstacleLayer, damageTileLayer, entriesLayer,
        tileWidth, tileHeight
    );

    // 2. Calculate spawn position (75% width, 60% height of map)
    float npcSpawnX = mapWidthInPx * 0.75f;
    float npcSpawnY = mapHeightInPx * 0.6f;

    // 3. Find nearest safe tile if spawn is blocked
    // (searches in expanding rings up to 10 tiles)

    // 4. Create NpcEnemy
    npcEnemy = new NpcEnemy(tileMapHelperNpc, npcSpawnX, npcSpawnY);

    // 5. Apply configuration
    npcEnemy.setMoveSpeed(NPC_SPEED);
    npcEnemy.setChaseDuration(NPC_CHASE_DURATION);
    // ... etc
}
```

#### Update Loop (`updateNpcEnemy()`)

```java
private void updateNpcEnemy(float delta) {
    if (npcEnemy == null) return;

    // Update NPC with player position
    float playerCenterX = player.getX() + player.getWidth() / 2f;
    float playerCenterY = player.getY();
    npcEnemy.update(delta, playerCenterX, playerCenterY);

    // Check collision and apply damage
    int damage = npcEnemy.checkPlayerCollision(playerBounds);
    if (damage > 0) {
        applyDamage(damage);
    }
}
```

#### Render Loop

```java
// In render():

// 1. Draw NPC sprite (world camera)
mapRenderer.getBatch().setProjectionMatrix(camera.combined);
mapRenderer.getBatch().begin();
npcEnemy.render(mapRenderer.getBatch());
mapRenderer.getBatch().end();

// 2. Draw debug visualization (world camera)
shapeRenderer.setProjectionMatrix(camera.combined);
npcEnemy.renderDebug(shapeRenderer);
```

---

## Project Structure

```
Task_5/
├── core/                                    # Main game logic
│   ├── build.gradle
│   └── src/main/java/si/um/feri/temelko/
│       ├── DungeonTilesGame.java           # Main game class (920 lines)
│       │   - Game loop, rendering, input
│       │   - Player movement & collision
│       │   - Tilemap handling
│       │   - Win/lose conditions
│       │   - NPC integration
│       │
│       └── npc/                            # NPC AI System
│           ├── NpcState.java               # State enum (39 lines)
│           │   - CHASE, IDLE, COOLDOWN
│           │
│           ├── TileMapHelper.java          # Tile utilities (236 lines)
│           │   - Tile collision queries
│           │   - World/tile coordinate conversion
│           │   - Obstacle/spike detection
│           │
│           ├── Pathfinder.java             # A* algorithm (320 lines)
│           │   - A* pathfinding implementation
│           │   - Manhattan distance heuristic
│           │   - Line of sight checking
│           │
│           ├── NpcAIController.java        # AI brain (330 lines)
│           │   - State machine logic
│           │   - Pathfinding decisions
│           │   - Wander behavior
│           │
│           └── NpcEnemy.java               # NPC entity (464 lines)
│               - Sprite & animation
│               - Movement handling
│               - Collision detection
│               - Debug rendering
│
├── lwjgl3/                                 # Desktop launcher
│   ├── build.gradle
│   └── src/main/java/.../lwjgl3/
│       ├── Lwjgl3Launcher.java            # Main entry point
│       └── StartupHelper.java             # Platform compatibility
│
├── assets/                                # Game assets
│   ├── maps/
│   │   ├── dungeon_map.tmx               # Main level (Tiled format)
│   │   └── tilesets/
│   │       ├── 0x72_DungeonTilesetII_v1.7.png
│   │       └── dungeon_tiles.tsx
│   │
│   ├── characters/
│   │   ├── big_zombie_*.png              # Player sprites
│   │   └── big_demon_*.png               # NPC enemy sprites
│   │
│   ├── sounds/
│   │   ├── damage.mp3
│   │   ├── collect.mp3
│   │   └── heal.mp3
│   │
│   └── libgdx.png                        # Fallback texture
│
├── gradle/                               # Gradle wrapper
├── build.gradle                          # Root build config
├── settings.gradle                       # Project settings
├── gradle.properties                     # Gradle properties
├── gradlew                               # Unix build script
├── gradlew.bat                           # Windows build script
└── README.md                             # This file
```

---

## How to Run

### Prerequisites

- **Java 17+** (JDK)
- **Gradle** (or use included wrapper)

### Run the Game

```bash
# Windows
gradlew.bat lwjgl3:run

# Linux/macOS
./gradlew lwjgl3:run
```

### Build Executable JAR

```bash
# Windows
gradlew.bat lwjgl3:jar

# Linux/macOS
./gradlew lwjgl3:jar
```

The JAR will be located at: `lwjgl3/build/libs/`

### All Gradle Commands

| Command                | Description              |
| ---------------------- | ------------------------ |
| `./gradlew lwjgl3:run` | Run the game             |
| `./gradlew lwjgl3:jar` | Build runnable JAR       |
| `./gradlew build`      | Build all modules        |
| `./gradlew clean`      | Remove build folders     |
| `./gradlew tasks`      | List all available tasks |

---

## Configuration & Tweaking

### Adjusting NPC Difficulty

In `DungeonTilesGame.java`, modify these constants:

```java
// Make NPC faster/slower
private static final float NPC_SPEED = 75f;  // pixels per second

// Adjust state durations
private static final float NPC_CHASE_DURATION = 12f;   // longer = more aggressive
private static final float NPC_IDLE_DURATION = 2f;     // longer = more passive
private static final float NPC_COOLDOWN_DURATION = 1f; // longer = easier game

// Adjust damage
private static final int NPC_CONTACT_DAMAGE = 15;      // damage per hit
private static final float NPC_DAMAGE_COOLDOWN = 1f;   // seconds between hits

// Debug visualization
private static final boolean NPC_DEBUG_PATH = true;    // show pathfinding
```

### Difficulty Presets

| Preset        | Speed | Chase | Idle | Cooldown | Damage |
| ------------- | ----- | ----- | ---- | -------- | ------ |
| **Easy**      | 50    | 8s    | 4s   | 3s       | 10     |
| **Normal**    | 75    | 12s   | 2s   | 1s       | 15     |
| **Hard**      | 100   | 15s   | 1s   | 0.5s     | 20     |
| **Nightmare** | 120   | 20s   | 0.5s | 0.3s     | 25     |

### Game Balance Settings

In `DungeonTilesGame.java`:

```java
private static final float PLAYER_SPEED = 125f;      // Player movement speed
private static final float GAME_TIME_LIMIT = 150f;   // Time limit in seconds
private static final int MAX_HEALTH = 100;           // Player max health
private static final int COLLECT_REWARD = 10;        // Score per coin
```

---

## Technologies

| Technology                              | Purpose                       | Version |
| --------------------------------------- | ----------------------------- | ------- |
| **[libGDX](https://libgdx.com/)**       | Cross-platform game framework | 1.12.x  |
| **[LWJGL3](https://www.lwjgl.org/)**    | Desktop OpenGL/Audio backend  | 3.x     |
| **[Tiled](https://www.mapeditor.org/)** | Level editor for tilemaps     | 1.x     |
| **Gradle**                              | Build system                  | 8.x     |
| **Java**                                | Programming language          | 17+     |

### Tileset Credit

Dungeon tileset by [0x72](https://0x72.itch.io/dungeontileset-ii) (DungeonTilesetII v1.7)

---

## Summary: How the NPC System Works

1. **Initialization**: `DungeonTilesGame` creates a `TileMapHelper` from the tilemap layers, then creates an `NpcEnemy` which internally creates a `Pathfinder` and `NpcAIController`.

2. **Every Frame**:

   - `DungeonTilesGame.updateNpcEnemy()` calls `npcEnemy.update(delta, playerX, playerY)`
   - `NpcEnemy` calculates tile positions and calls `aiController.update()`
   - `NpcAIController` manages state transitions and decides movement targets
   - If in CHASE state, it uses `Pathfinder.findPath()` to calculate route to player
   - `NpcEnemy` smoothly moves toward the next path target
   - Collision is checked with `checkPlayerCollision()` and damage applied

3. **State Cycle**:

   - CHASE (12s): Hunt player using A\* pathfinding
   - COOLDOWN (1s): Rest, stand still
   - IDLE (2s): Wander randomly
   - Repeat...

4. **Pathfinding**:
   - A\* algorithm with Manhattan distance heuristic
   - Avoids walls and spike tiles
   - Optimizes with line-of-sight checks for close pursuit
   - Maximum 1000 nodes searched to prevent freezing

---

_Generated with [gdx-liftoff](https://github.com/libgdx/gdx-liftoff)_
