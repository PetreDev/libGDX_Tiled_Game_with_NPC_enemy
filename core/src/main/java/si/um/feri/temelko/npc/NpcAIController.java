package si.um.feri.temelko.npc;

import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.Array;

/**
 * AI Controller for NPC enemy behavior.
 * Manages state transitions, pathfinding, and movement decisions.
 * <p>
 * Behavior Overview (Pac-Man Ghost-inspired):
 * - CHASE: Uses pathfinding to hunt player, recalculates path periodically
 * - IDLE: Wanders randomly, picks random walkable tiles
 * - COOLDOWN: Rests after chasing, minimal movement
 * <p>
 * State Transitions:
 * - CHASE -> COOLDOWN: After chasing for chaseDuration
 * - COOLDOWN -> IDLE: After resting for cooldownDuration
 * - IDLE -> CHASE: After wandering for idleDuration
 * <p>
 * Randomization is added to durations for unpredictable behavior.
 */
public class NpcAIController {

    // ========================
    // CONFIGURATION (Tweakable)
    // ========================

    /** Base duration for CHASE state (seconds) */
    private float chaseDuration = 5.0f;

    /** Base duration for IDLE state (seconds) */
    private float idleDuration = 3.0f;

    /** Base duration for COOLDOWN state (seconds) */
    private float cooldownDuration = 2.0f;

    /** Path recalculation interval during CHASE (seconds) */
    private final float pathRecalcInterval = 0.5f;

    // ========================
    // STATE
    // ========================

    private NpcState currentState = NpcState.IDLE;
    private float stateTimer = 0f;
    private float currentStateDuration = 0f;
    private float pathRecalcTimer = 0f;

    // Current path and progress
    private Array<Pathfinder.PathPoint> currentPath = new Array<>();
    private int currentPathIndex = 0;

    // Random wander target for IDLE state
    private int wanderTargetX = -1;
    private int wanderTargetY = -1;

    // Dependencies
    private final Pathfinder pathfinder;
    private final TileMapHelper tileMapHelper;

    // Player position tracking (for path recalc optimization)
    private int lastPlayerTileX = -1;
    private int lastPlayerTileY = -1;

    /**
     * Creates a new NPC AI Controller.
     *
     * @param pathfinder Pathfinding component
     * @param tileMapHelper Tile validation helper
     */
    public NpcAIController(Pathfinder pathfinder, TileMapHelper tileMapHelper) {
        this.pathfinder = pathfinder;
        this.tileMapHelper = tileMapHelper;

        // Start in IDLE state with randomized duration
        switchToState(NpcState.IDLE);
    }

    /**
     * Updates the AI controller.
     * Call this every frame with delta time.
     *
     * @param delta Time since last frame
     * @param npcTileX Current NPC tile X
     * @param npcTileY Current NPC tile Y
     * @param playerTileX Player tile X
     * @param playerTileY Player tile Y
     */
    public void update(float delta, int npcTileX, int npcTileY, int playerTileX, int playerTileY) {
        stateTimer += delta;
        pathRecalcTimer += delta;

        // Check for state transition
        if (stateTimer >= currentStateDuration) {
            transitionToNextState();
        }

        // State-specific behavior
        switch (currentState) {
            case CHASE:
                updateChase(npcTileX, npcTileY, playerTileX, playerTileY);
                break;
            case IDLE:
                updateIdle(npcTileX, npcTileY);
                break;
            case COOLDOWN:
                updateCooldown();
                break;
        }
    }

    /**
     * Updates CHASE state behavior.
     * - Recalculates path to player periodically
     * - Uses pathfinding to navigate
     */
    private void updateChase(int npcTileX, int npcTileY, int playerTileX, int playerTileY) {
        boolean playerMoved = (playerTileX != lastPlayerTileX || playerTileY != lastPlayerTileY);
        boolean needsRecalc = pathRecalcTimer >= pathRecalcInterval || playerMoved || currentPath.isEmpty();

        if (needsRecalc) {
            pathRecalcTimer = 0f;
            lastPlayerTileX = playerTileX;
            lastPlayerTileY = playerTileY;

            // Calculate distance to player
            int distanceToPlayer = Math.abs(npcTileX - playerTileX) + Math.abs(npcTileY - playerTileY);

            // If close enough and has line of sight, go direct
            int directPursuitDistance = 3;
            if (distanceToPlayer <= directPursuitDistance &&
                pathfinder.hasLineOfSight(npcTileX, npcTileY, playerTileX, playerTileY)) {
                // Direct path - just add player position
                currentPath.clear();
                currentPath.add(new Pathfinder.PathPoint(playerTileX, playerTileY));
                currentPathIndex = 0;
            } else {
                // Full pathfinding
                currentPath = pathfinder.findPath(npcTileX, npcTileY, playerTileX, playerTileY);
                currentPathIndex = 0;

                // Skip first point if it's our current position
                if (currentPath.size > 0 &&
                    currentPath.get(0).tileX() == npcTileX &&
                    currentPath.get(0).tileY() == npcTileY) {
                    currentPathIndex = 1;
                }
            }
        }
    }

    /**
     * Updates IDLE state behavior.
     * - Picks random walkable tiles to wander toward
     * - Does not aggressively chase player
     */
    private void updateIdle(int npcTileX, int npcTileY) {
        // Check if we need a new wander target
        boolean needsNewTarget = wanderTargetX < 0 || wanderTargetY < 0;
        boolean reachedTarget = (npcTileX == wanderTargetX && npcTileY == wanderTargetY);
        boolean pathEmpty = currentPath.isEmpty() || currentPathIndex >= currentPath.size;

        if (needsNewTarget || reachedTarget || pathEmpty) {
            // Pick a random nearby walkable tile
            pickRandomWanderTarget(npcTileX, npcTileY);

            // Calculate path to wander target
            if (wanderTargetX >= 0 && wanderTargetY >= 0) {
                currentPath = pathfinder.findPath(npcTileX, npcTileY, wanderTargetX, wanderTargetY);
                currentPathIndex = 0;

                // Skip first point if it's our current position
                if (currentPath.size > 0 &&
                    currentPath.get(0).tileX() == npcTileX &&
                    currentPath.get(0).tileY() == npcTileY) {
                    currentPathIndex = 1;
                }
            }
        }
    }

    /**
     * Updates COOLDOWN state behavior.
     * - NPC rests, minimal movement
     */
    private void updateCooldown() {
        // In cooldown, NPC stays still or moves very slowly
        // Clear path to stop movement
        currentPath.clear();
        currentPathIndex = 0;
    }

    /**
     * Picks a random walkable tile within wander range.
     */
    private void pickRandomWanderTarget(int npcTileX, int npcTileY) {
        int wanderRange = 5; // Tiles to wander from current position
        int attempts = 10;

        for (int i = 0; i < attempts; i++) {
            int offsetX = MathUtils.random(-wanderRange, wanderRange);
            int offsetY = MathUtils.random(-wanderRange, wanderRange);
            int targetX = npcTileX + offsetX;
            int targetY = npcTileY + offsetY;

            if (tileMapHelper.isSafeForNpc(targetX, targetY)) {
                wanderTargetX = targetX;
                wanderTargetY = targetY;
                return;
            }
        }

        // Couldn't find valid target, stay in place
        wanderTargetX = npcTileX;
        wanderTargetY = npcTileY;
    }

    /**
     * Transitions to the next state in the cycle.
     * <p>
     * State Cycle:
     * CHASE -> COOLDOWN -> IDLE -> CHASE -> ...
     */
    private void transitionToNextState() {
        switch (currentState) {
            case CHASE:
                switchToState(NpcState.COOLDOWN);
                break;
            case COOLDOWN:
                switchToState(NpcState.IDLE);
                break;
            case IDLE:
                switchToState(NpcState.CHASE);
                break;
        }
    }

    /**
     * Switches to a new state with randomized duration.
     */
    private void switchToState(NpcState newState) {
        currentState = newState;
        stateTimer = 0f;
        pathRecalcTimer = pathRecalcInterval; // Force path recalc on state change

        // Clear path on state change
        currentPath.clear();
        currentPathIndex = 0;
        wanderTargetX = -1;
        wanderTargetY = -1;

        // Calculate duration with randomization
        float baseDuration = switch (newState) {
            case CHASE -> chaseDuration;
            case IDLE -> idleDuration;
            case COOLDOWN -> cooldownDuration;
        };

        // Add randomization: duration * (1 +/- randomness)
        float durationRandomness = 0.3f;
        float randomFactor = 1.0f + MathUtils.random(-durationRandomness, durationRandomness);
        currentStateDuration = baseDuration * randomFactor;
    }

    /**
     * Gets the next tile to move toward.
     *
     * @return Next PathPoint to move toward, or null if no movement needed
     */
    public Pathfinder.PathPoint getNextMoveTarget() {
        if (currentState == NpcState.COOLDOWN) {
            return null; // No movement in cooldown
        }

        if (currentPath.isEmpty() || currentPathIndex >= currentPath.size) {
            return null;
        }

        return currentPath.get(currentPathIndex);
    }

    /**
     * Called when NPC reaches the current path target.
     * Advances to next point in path.
     */
    public void onReachedPathTarget() {
        currentPathIndex++;
    }

    /**
     * Gets the current AI state.
     */
    public NpcState getCurrentState() {
        return currentState;
    }

    /**
     * Gets the current path for debug visualization.
     */
    public Array<Pathfinder.PathPoint> getCurrentPath() {
        return currentPath;
    }

    /**
     * Gets the current path index.
     */
    public int getCurrentPathIndex() {
        return currentPathIndex;
    }

    // ========================
    // CONFIGURATION SETTERS
    // ========================

    /** Sets chase duration in seconds */
    public void setChaseDuration(float duration) {
        this.chaseDuration = duration;
    }

    /** Sets idle duration in seconds */
    public void setIdleDuration(float duration) {
        this.idleDuration = duration;
    }

    /** Sets cooldown duration in seconds */
    public void setCooldownDuration(float duration) {
        this.cooldownDuration = duration;
    }

}
