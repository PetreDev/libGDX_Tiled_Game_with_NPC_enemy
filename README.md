# DungeonTilesGame

A dungeon crawler coin-collection game built with [libGDX](https://libgdx.com/). Navigate through a dungeon as a zombie, collect all coins while avoiding an intelligent demon enemy that hunts you using A\* pathfinding.

## Gameplay

| Feature             | Description                                     |
| ------------------- | ----------------------------------------------- |
| **Objective**       | Collect all coins before time runs out          |
| **Win Condition**   | Collect all coins in the level                  |
| **Lose Conditions** | Health reaches 0 OR time runs out (150 seconds) |

### Controls

| Key     | Action                          |
| ------- | ------------------------------- |
| W/A/S/D | Move player                     |
| R       | Restart game (after win/lose)   |
| ESC     | Exit game                       |
| 1-6     | Toggle layer visibility (debug) |

## Features

- **Tilemap-based levels** - Created with Tiled editor (`.tmx` files)
- **Animated characters** - Player (zombie) and enemy (demon) with idle/run animations
- **HUD** - Displays score, coins collected, timer, and health bar
- **Damage/Heal zones** - Special tiles that affect player health
- **Sound effects** - Collect, damage, and heal sounds
- **Smooth camera** - Camera follows the player with lerp smoothing

## NPC Enemy AI

The enemy demon features Pac-Man ghost-inspired AI with three behavior states:

| State        | Behavior                                          |
| ------------ | ------------------------------------------------- |
| **CHASE**    | Uses A\* pathfinding to hunt the player           |
| **IDLE**     | Wanders randomly around the map                   |
| **COOLDOWN** | Rests after chasing, giving player breathing room |

### Technical Highlights

- **A\* pathfinding** with Manhattan distance heuristic
- **Line-of-sight optimization** for close-range pursuits
- **Obstacle avoidance** - Avoids walls and damage tiles
- **State machine** with randomized durations for unpredictable behavior
- **Debug visualization** - Shows pathfinding in real-time

## How to Run

```bash
# Run the game
./gradlew lwjgl3:run

# Build executable JAR
./gradlew lwjgl3:jar
# JAR located at: lwjgl3/build/libs/
```

## Project Structure

```
├── core/                          # Main game logic
│   └── src/main/java/si/um/feri/temelko/
│       ├── DungeonTilesGame.java  # Main game class
│       └── npc/                   # NPC AI system
│           ├── NpcEnemy.java      # Enemy entity with animations
│           ├── NpcAIController.java # Behavior state machine
│           ├── Pathfinder.java    # A* pathfinding algorithm
│           ├── NpcState.java      # State enumeration
│           └── TileMapHelper.java # Tile utilities
├── assets/                        # Game assets
│   ├── maps/                      # Tiled map files
│   ├── characters/                # Sprite animations
│   └── sounds/                    # Audio files
└── lwjgl3/                        # Desktop launcher (LWJGL3)
```

## Technologies

- **libGDX** - Cross-platform game framework
- **Tiled** - Level editor for tilemap creation
- **Gradle** - Build system and dependency management

## Gradle Commands

| Command                | Description          |
| ---------------------- | -------------------- |
| `./gradlew lwjgl3:run` | Run the game         |
| `./gradlew lwjgl3:jar` | Build runnable JAR   |
| `./gradlew build`      | Build all modules    |
| `./gradlew clean`      | Remove build folders |

---

_Generated with [gdx-liftoff](https://github.com/libgdx/gdx-liftoff)_
