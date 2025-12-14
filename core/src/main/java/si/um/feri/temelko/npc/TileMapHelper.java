package si.um.feri.temelko.npc;

import com.badlogic.gdx.maps.tiled.TiledMapTileLayer;

/**
 * Helper class for tile map validation and queries.
 * Centralizes all tile-related checks for NPC pathfinding and movement.
 * <p>
 * This class determines:
 * - Which tiles are walkable (not walls)
 * - Which tiles are hazardous (spikes/damage tiles)
 * - Which tiles are safe for NPC movement
 */
public class TileMapHelper {

    private final TiledMapTileLayer obstacleLayer;
    private final TiledMapTileLayer damageLayer;
    private final TiledMapTileLayer entriesLayer;

    private final float tileWidth;
    private final float tileHeight;
    private final int mapWidthInTiles;
    private final int mapHeightInTiles;

    // Damage/spike tile IDs from the tileset (based on dungeon_map.tmx analysis)
    // These are the tile IDs that represent spike hazards
    private static final int[] SPIKE_TILE_IDS = {387, 388, 389, 661};

    // Door tile ID ranges (passable tiles in obstacle layer)
    private static final int DOOR_RANGE_1_START = 449;
    private static final int DOOR_RANGE_1_END = 456;
    private static final int DOOR_RANGE_2_START = 481;
    private static final int DOOR_RANGE_2_END = 489;
    private static final int DOOR_RANGE_3_START = 513;
    private static final int DOOR_RANGE_3_END = 521;

    /**
     * Creates a new TileMapHelper.
     *
     * @param obstacleLayer The layer containing wall/obstacle tiles
     * @param damageLayer The layer containing damage/spike tiles
     * @param entriesLayer The layer containing door/entry tiles
     * @param tileWidth Width of each tile in pixels
     * @param tileHeight Height of each tile in pixels
     */
    public TileMapHelper(TiledMapTileLayer obstacleLayer, TiledMapTileLayer damageLayer,
                         TiledMapTileLayer entriesLayer, float tileWidth, float tileHeight) {
        this.obstacleLayer = obstacleLayer;
        this.damageLayer = damageLayer;
        this.entriesLayer = entriesLayer;
        this.tileWidth = tileWidth;
        this.tileHeight = tileHeight;

        // Derive map dimensions from obstacle layer (or any available layer)
        TiledMapTileLayer referenceLayer = obstacleLayer != null ? obstacleLayer :
                                           damageLayer != null ? damageLayer : entriesLayer;
        if (referenceLayer != null) {
            this.mapWidthInTiles = referenceLayer.getWidth();
            this.mapHeightInTiles = referenceLayer.getHeight();
        } else {
            this.mapWidthInTiles = 64;  // Default fallback
            this.mapHeightInTiles = 48;
        }
    }

    /**
     * Checks if a tile coordinate is within map bounds.
     *
     * @param tileX X coordinate in tile units
     * @param tileY Y coordinate in tile units
     * @return true if within bounds
     */
    public boolean isWithinBounds(int tileX, int tileY) {
        return tileX < 0 || tileY < 0 || tileX >= mapWidthInTiles || tileY >= mapHeightInTiles;
    }

    /**
     * Checks if a tile ID represents a door tile.
     * Door tiles are passable even though they appear in the obstacle layer.
     *
     * @param tileId The tile ID to check
     * @return true if it's a door tile
     */
    private boolean isDoorTile(int tileId) {
        return (tileId >= DOOR_RANGE_1_START && tileId <= DOOR_RANGE_1_END) ||
               (tileId >= DOOR_RANGE_2_START && tileId <= DOOR_RANGE_2_END) ||
               (tileId >= DOOR_RANGE_3_START && tileId <= DOOR_RANGE_3_END);
    }

    /**
     * Checks if a tile ID represents a spike/damage tile.
     *
     * @param tileId The tile ID to check
     * @return true if it's a spike tile
     */
    private boolean isSpikeTileId(int tileId) {
        for (int spikeId : SPIKE_TILE_IDS) {
            if (tileId == spikeId) return true;
        }
        return false;
    }

    /**
     * Checks if a tile contains a wall (is blocked for movement).
     * <p>
     * Collision Rules:
     * 1. Out of bounds = blocked
     * 2. Entry/door tiles = passable
     * 3. Obstacle tiles (except doors) = blocked
     *
     * @param tileX X coordinate in tile units
     * @param tileY Y coordinate in tile units
     * @return true if the tile is a wall/blocked
     */
    public boolean isWall(int tileX, int tileY) {
        if (isWithinBounds(tileX, tileY)) {
            return true; // Out of bounds is treated as wall
        }

        // Check entries layer first - door tiles are always passable
        if (entriesLayer != null) {
            TiledMapTileLayer.Cell entryCell = entriesLayer.getCell(tileX, tileY);
            if (entryCell != null) {
                return false; // Door/entry found, passable
            }
        }

        // Check obstacle layer
        if (obstacleLayer == null) {
            return false; // No obstacle layer, assume passable
        }

        TiledMapTileLayer.Cell obstacleCell = obstacleLayer.getCell(tileX, tileY);
        if (obstacleCell == null) {
            return false; // No obstacle, passable
        }

        // Check if obstacle is actually a door tile (passable)
        if (obstacleCell.getTile() != null) {
            int tileId = obstacleCell.getTile().getId();
            return !isDoorTile(tileId); // Door tile in obstacle layer, still passable
        }

        return true; // Regular obstacle, blocked
    }

    /**
     * Checks if a tile contains a spike/damage hazard.
     * NPCs should avoid these tiles during pathfinding.
     *
     * @param tileX X coordinate in tile units
     * @param tileY Y coordinate in tile units
     * @return true if the tile contains spikes
     */
    public boolean isSpike(int tileX, int tileY) {
        if (isWithinBounds(tileX, tileY)) {
            return false;
        }

        if (damageLayer == null) {
            return false;
        }

        TiledMapTileLayer.Cell damageCell = damageLayer.getCell(tileX, tileY);
        if (damageCell == null || damageCell.getTile() == null) {
            return false;
        }

        int tileId = damageCell.getTile().getId();
        return isSpikeTileId(tileId);
    }

    /**
     * Checks if a tile is safe for NPC movement.
     * A tile is safe if it's:
     * 1. Not a wall
     * 2. Not a spike/damage tile
     *
     * @param tileX X coordinate in tile units
     * @param tileY Y coordinate in tile units
     * @return true if the tile is safe for NPC movement
     */
    public boolean isSafeForNpc(int tileX, int tileY) {
        return !isWall(tileX, tileY) && !isSpike(tileX, tileY);
    }

    /**
     * Converts world X coordinate to tile X coordinate.
     *
     * @param worldX X position in pixels
     * @return X coordinate in tile units
     */
    public int worldToTileX(float worldX) {
        return (int) (worldX / tileWidth);
    }

    /**
     * Converts world Y coordinate to tile Y coordinate.
     *
     * @param worldY Y position in pixels
     * @return Y coordinate in tile units
     */
    public int worldToTileY(float worldY) {
        return (int) (worldY / tileHeight);
    }

    /**
     * Converts tile X coordinate to world X coordinate (center of tile).
     *
     */
    public void tileToWorldX() {
    }

    /**
     * Converts tile Y coordinate to world Y coordinate (center of tile).
     *
     */
    public void tileToWorldY() {
    }

    /**
     * Gets the tile width in pixels.
     */
    public float getTileWidth() {
        return tileWidth;
    }

    /**
     * Gets the tile height in pixels.
     */
    public float getTileHeight() {
        return tileHeight;
    }

}
