package si.um.feri.temelko.npc;

import com.badlogic.gdx.utils.Array;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * A* Pathfinding implementation for NPC movement.
 * <p>
 * Pathfinding Logic:
 * - Uses A* algorithm with Manhattan distance heuristic
 * - Avoids walls and spike tiles (uses TileMapHelper for validation)
 * - Returns a list of tile coordinates from start to goal
 * - Supports 4-directional movement (no diagonals for tile-based game)
 * <p>
 * Performance Considerations:
 * - Path is cached and only recalculated when needed
 * - Maximum search depth prevents infinite loops on unreachable goals
 */
public class Pathfinder {

    private final TileMapHelper tileMapHelper;

    // Maximum nodes to explore before giving up (prevents freezing on large maps)
    private static final int MAX_SEARCH_NODES = 1000;

    // 4-directional movement offsets (no diagonals for grid-based movement)
    private static final int[][] DIRECTIONS = {
        {0, 1},   // Up
        {0, -1},  // Down
        {-1, 0},  // Left
        {1, 0}    // Right
    };

    /**
     * Represents a node in the pathfinding graph.
     */
    private static class PathNode {
        final int x, y;
        float gCost; // Cost from start to this node
        float hCost; // Heuristic cost from this node to goal
        PathNode parent;

        PathNode(int x, int y) {
            this.x = x;
            this.y = y;
            this.gCost = Float.MAX_VALUE;
            this.hCost = 0;
            this.parent = null;
        }

        float fCost() {
            return gCost + hCost;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof PathNode other)) return false;
            return x == other.x && y == other.y;
        }

        @Override
        public int hashCode() {
            return x * 31 + y;
        }
    }

    /**
         * Represents a point in the path (tile coordinates).
         */
        public record PathPoint(int tileX, int tileY) {

        @Override
            public String toString() {
                return "(" + tileX + ", " + tileY + ")";
            }
        }

    /**
     * Creates a new Pathfinder.
     *
     * @param tileMapHelper Helper for tile validation (walls, spikes)
     */
    public Pathfinder(TileMapHelper tileMapHelper) {
        this.tileMapHelper = tileMapHelper;
    }

    /**
     * Calculates Manhattan distance between two points.
     * Used as heuristic for A* algorithm.
     *
     * @param x1 Start X
     * @param y1 Start Y
     * @param x2 End X
     * @param y2 End Y
     * @return Manhattan distance
     */
    private float manhattanDistance(int x1, int y1, int x2, int y2) {
        return Math.abs(x1 - x2) + Math.abs(y1 - y2);
    }

    /**
     * Finds a path from start tile to goal tile using A* algorithm.
     * <p>
     * Algorithm Steps:
     * 1. Start with the initial node in the open set
     * 2. Pick node with lowest f-cost from open set
     * 3. If goal reached, reconstruct path
     * 4. For each neighbor:
     *    - Skip if wall or spike
     *    - Calculate tentative g-cost
     *    - If better than existing, update and add to open set
     * 5. Repeat until goal found or open set empty
     *
     * @param startTileX Starting tile X coordinate
     * @param startTileY Starting tile Y coordinate
     * @param goalTileX Goal tile X coordinate
     * @param goalTileY Goal tile Y coordinate
     * @return Array of PathPoints from start to goal (empty if no path found)
     */
    public Array<PathPoint> findPath(int startTileX, int startTileY, int goalTileX, int goalTileY) {
        Array<PathPoint> path = new Array<>();

        // Validate start and goal positions
        if (!tileMapHelper.isSafeForNpc(startTileX, startTileY)) {
            // Start position is blocked - try to find nearest safe tile
            return path; // Empty path
        }

        if (!tileMapHelper.isSafeForNpc(goalTileX, goalTileY)) {
            // Goal is blocked - try to get as close as possible
            // Find the nearest safe tile to the goal
            PathPoint nearestSafe = findNearestSafeTile(goalTileX, goalTileY);
            if (nearestSafe != null) {
                goalTileX = nearestSafe.tileX;
                goalTileY = nearestSafe.tileY;
            } else {
                return path; // No reachable goal
            }
        }

        // A* algorithm implementation
        Map<String, PathNode> allNodes = new HashMap<>();
        Set<String> closedSet = new HashSet<>();

        // Priority queue ordered by f-cost
        PriorityQueue<PathNode> openSet = new PriorityQueue<>(
            Comparator.comparingDouble(PathNode::fCost)
        );

        // Initialize start node
        PathNode startNode = getOrCreateNode(allNodes, startTileX, startTileY);
        startNode.gCost = 0;
        startNode.hCost = manhattanDistance(startTileX, startTileY, goalTileX, goalTileY);
        openSet.add(startNode);

        int nodesExplored = 0;

        while (!openSet.isEmpty() && nodesExplored < MAX_SEARCH_NODES) {
            PathNode current = openSet.poll();
            String currentKey = nodeKey(current.x, current.y);

            // Skip if already processed
            if (closedSet.contains(currentKey)) {
                continue;
            }

            nodesExplored++;

            // Goal reached - reconstruct path
            if (current.x == goalTileX && current.y == goalTileY) {
                return reconstructPath(current);
            }

            closedSet.add(currentKey);

            // Explore neighbors
            for (int[] dir : DIRECTIONS) {
                int neighborX = current.x + dir[0];
                int neighborY = current.y + dir[1];
                String neighborKey = nodeKey(neighborX, neighborY);

                // Skip if already processed
                if (closedSet.contains(neighborKey)) {
                    continue;
                }

                // Skip if not safe (wall or spike)
                if (!tileMapHelper.isSafeForNpc(neighborX, neighborY)) {
                    continue;
                }

                PathNode neighbor = getOrCreateNode(allNodes, neighborX, neighborY);

                // Calculate tentative g-cost (1 for each step in 4-directional movement)
                float tentativeGCost = current.gCost + 1;

                // If this path is better than existing
                if (tentativeGCost < neighbor.gCost) {
                    neighbor.parent = current;
                    neighbor.gCost = tentativeGCost;
                    neighbor.hCost = manhattanDistance(neighborX, neighborY, goalTileX, goalTileY);

                    // Add to open set (may be duplicate, but PQ handles it)
                    openSet.add(neighbor);
                }
            }
        }

        // No path found
        return path;
    }

    /**
     * Finds the nearest safe tile to a given position.
     * Used when the goal is blocked (e.g., player standing on spike).
     *
     * @param tileX Target tile X
     * @param tileY Target tile Y
     * @return Nearest safe PathPoint, or null if none found
     */
    private PathPoint findNearestSafeTile(int tileX, int tileY) {
        // Search in expanding rings around the target
        for (int radius = 1; radius <= 5; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dy = -radius; dy <= radius; dy++) {
                    // Only check tiles on the ring edge
                    if (Math.abs(dx) == radius || Math.abs(dy) == radius) {
                        int checkX = tileX + dx;
                        int checkY = tileY + dy;
                        if (tileMapHelper.isSafeForNpc(checkX, checkY)) {
                            return new PathPoint(checkX, checkY);
                        }
                    }
                }
            }
        }
        return null;
    }

    /**
     * Gets or creates a PathNode for the given coordinates.
     */
    private PathNode getOrCreateNode(Map<String, PathNode> nodes, int x, int y) {
        String key = nodeKey(x, y);
        return nodes.computeIfAbsent(key, k -> new PathNode(x, y));
    }

    /**
     * Creates a unique key for a tile position.
     */
    private String nodeKey(int x, int y) {
        return x + "," + y;
    }

    /**
     * Reconstructs the path from goal to start by following parent pointers.
     */
    private Array<PathPoint> reconstructPath(PathNode goalNode) {
        Array<PathPoint> path = new Array<>();
        PathNode current = goalNode;

        // Build path backwards from goal to start
        while (current != null) {
            path.insert(0, new PathPoint(current.x, current.y)); // Insert at beginning
            current = current.parent;
        }

        return path;
    }

    /**
     * Checks if there's a direct line of sight between two tiles.
     * Useful for optimization - if clear LOS, no pathfinding needed.
     *
     * @param startX Start tile X
     * @param startY Start tile Y
     * @param endX End tile X
     * @param endY End tile Y
     * @return true if there's clear line of sight
     */
    public boolean hasLineOfSight(int startX, int startY, int endX, int endY) {
        // Bresenham's line algorithm
        int dx = Math.abs(endX - startX);
        int dy = Math.abs(endY - startY);
        int sx = startX < endX ? 1 : -1;
        int sy = startY < endY ? 1 : -1;
        int err = dx - dy;

        int x = startX;
        int y = startY;

        while (x != endX || y != endY) {
            // Skip start position
            if (x != startX || y != startY) {
                if (!tileMapHelper.isSafeForNpc(x, y)) {
                    return false;
                }
            }

            int e2 = 2 * err;
            if (e2 > -dy) {
                err -= dy;
                x += sx;
            }
            if (e2 < dx) {
                err += dx;
                y += sy;
            }
        }

        return true;
    }
}
