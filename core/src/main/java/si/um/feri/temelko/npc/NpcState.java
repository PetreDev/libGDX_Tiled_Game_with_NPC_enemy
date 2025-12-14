package si.um.feri.temelko.npc;

/**
 * Enumeration of possible NPC behavior states, inspired by Pac-Man ghost AI.
 * <p>
 * State Transitions:
 * - CHASE: Actively hunts the player using pathfinding (default aggressive mode)
 * - IDLE: Wanders randomly or patrols, not aggressively pursuing player
 * - COOLDOWN: Rests after chasing, moves slowly or stands still
 * <p>
 * Transitions are time-based with randomization for unpredictable behavior.
 */
public enum NpcState {

    /**
     * CHASE state: NPC actively hunts the player.
     * - Uses A* pathfinding to find optimal route to player
     * - Recalculates path periodically (not every frame)
     * - Avoids walls and spike tiles
     */
    CHASE,

    /**
     * IDLE state: NPC wanders or patrols randomly.
     * - Does NOT aggressively chase the player
     * - Picks random walkable tiles to move toward
     * - Still obeys collision rules
     */
    IDLE,

    /**
     * COOLDOWN state: NPC rests after chasing.
     * - Stands still or moves very slowly
     * - Triggered after chasing for extended time
     * - Gives player breathing room
     */
    COOLDOWN
}
