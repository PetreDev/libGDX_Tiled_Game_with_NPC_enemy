package si.um.feri.temelko;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Animation;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.Sprite;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.maps.MapLayer;
import com.badlogic.gdx.maps.MapObject;
import com.badlogic.gdx.maps.objects.RectangleMapObject;
import com.badlogic.gdx.maps.tiled.TiledMap;
import com.badlogic.gdx.maps.tiled.TiledMapTileLayer;
import com.badlogic.gdx.maps.tiled.TmxMapLoader;
import com.badlogic.gdx.maps.tiled.renderers.OrthogonalTiledMapRenderer;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Vector3;

import si.um.feri.temelko.npc.NpcEnemy;
import si.um.feri.temelko.npc.TileMapHelper;

public class DungeonTilesGame extends ApplicationAdapter {

    private static final String MAP_PATH = "maps/dungeon_map.tmx";
    private static final float PLAYER_SPEED = 125f;
    private static final float EFFECT_INTERVAL = 0.5f;
    private static final int MAX_HEALTH = 100;
    private static final int COLLECT_REWARD = 10;
    private static final float HEALTH_BAR_WIDTH = 30f;  // Smaller bar for above player
    private static final float HEALTH_BAR_HEIGHT = 4f;
    private static final float HEALTH_BAR_OFFSET_Y = 2f; // Distance above player

    // Viewport defines how much of the world the camera shows (in world units / pixels).
    // Make these smaller to "see less map" and follow the player more closely.
    private static final float VIEWPORT_WIDTH = 560f;
    private static final float VIEWPORT_HEIGHT = 420f;

    private OrthographicCamera camera;       // world camera (follows player)
    private OrthographicCamera cameraHUD;    // HUD camera (fixed to screen)
    private TiledMap tiledMap;
    private OrthogonalTiledMapRenderer mapRenderer;

    private TiledMapTileLayer backgroundLayer;
    private TiledMapTileLayer collectableLayer;
    private TiledMapTileLayer obstacleLayer;
    private TiledMapTileLayer entriesLayer;
    private TiledMapTileLayer damageTileLayer;
    private TiledMapTileLayer healTileLayer;

    private Array<RectangleMapObject> damageZones = new Array<>();
    private Array<RectangleMapObject> healZones = new Array<>();

    // Player textures for animations
    private Texture idleTexture;
    private Texture[] runTextures;
    private Animation<TextureRegion> idleAnimation;
    private Animation<TextureRegion> runAnimation;
    private float animationTime = 0f;
    private boolean isRunning = false;
    private boolean facingRight = true; // Track which direction player is facing

    private Sprite player;
    private final Rectangle playerBounds = new Rectangle();

    private Sound damageSound;
    private Sound collectSound;
    private Sound healSound;

    private BitmapFont font;
    private final GlyphLayout glyphLayout = new GlyphLayout();
    private ShapeRenderer shapeRenderer;

    private float tileWidth;
    private float tileHeight;
    private float mapWidthInPx;
    private float mapHeightInPx;

    private int health;
    private int score;

    private float damageTimer = EFFECT_INTERVAL;
    private float healTimer = EFFECT_INTERVAL;

    // ========================
    // WIN/LOSE GAME CONDITIONS
    // ========================
    private static final float GAME_TIME_LIMIT = 150f;  // Time limit in seconds (2 minutes)

    private enum GameState { PLAYING, WON, LOST }
    private GameState gameState = GameState.PLAYING;
    private float gameTimer = 0f;           // Time remaining
    private int totalCoins = 0;             // Total coins in the level
    private int coinsCollected = 0;         // Coins collected so far

    // ========================
    // NPC ENEMY CONFIGURATION
    // ========================
    private static final float NPC_SPEED = 75f;           // NPC movement speed (pixels/sec)
    private static final float NPC_CHASE_DURATION = 12f;  // Seconds in CHASE state (longer hunt!)
    private static final float NPC_IDLE_DURATION = 2f;    // Seconds in IDLE state (less wandering)
    private static final float NPC_COOLDOWN_DURATION = 1f;// Seconds in COOLDOWN state (shorter rest)
    private static final int NPC_CONTACT_DAMAGE = 15;     // Damage per hit
    private static final float NPC_DAMAGE_COOLDOWN = 1f;  // Seconds between damage
    private static final boolean NPC_DEBUG_PATH = true;  // Show pathfinding debug

    // NPC Enemy instance
    private NpcEnemy npcEnemy;

    @Override
    public void create() {
        // Cameras
        camera = new OrthographicCamera();
        camera.setToOrtho(false, VIEWPORT_WIDTH, VIEWPORT_HEIGHT);

        // HUD camera uses the same fixed viewport so HUD coordinates are easy to reason about.
        cameraHUD = new OrthographicCamera();
        cameraHUD.setToOrtho(false, VIEWPORT_WIDTH, VIEWPORT_HEIGHT);

        font = new BitmapFont();
        shapeRenderer = new ShapeRenderer();

        // Load player animations
        loadPlayerAnimations();
        player = new Sprite(idleAnimation.getKeyFrame(0));

        damageSound = safeLoadSound("sounds/damage.mp3");
        collectSound = safeLoadSound("sounds/collect.mp3");
        healSound = safeLoadSound("sounds/heal.mp3");

        loadMap();
        restartGame();
    }

    private Sound safeLoadSound(String path) {
        try {
            return Gdx.audio.newSound(Gdx.files.internal(path));
        } catch (Exception e) {
            Gdx.app.log("Sound", "Failed to load: " + path + " -> " + e.getMessage());
            return null;
        }
    }

    private void loadPlayerAnimations() {
        // Load idle texture (single frame)
        idleTexture = new Texture("characters/big_zombie_idle_anim_f0.png");
        TextureRegion[] idleFrames = new TextureRegion[1];
        idleFrames[0] = new TextureRegion(idleTexture);
        idleAnimation = new Animation<>(0.15f, idleFrames);

        // Load run textures (4 frames)
        runTextures = new Texture[4];
        TextureRegion[] runFrames = new TextureRegion[4];
        for (int i = 0; i < 4; i++) {
            runTextures[i] = new Texture("characters/big_zombie_run_anim_f" + i + ".png");
            runFrames[i] = new TextureRegion(runTextures[i]);
        }
        runAnimation = new Animation<>(0.1f, runFrames);
        runAnimation.setPlayMode(Animation.PlayMode.LOOP);
    }

    @Override
    public void render() {
        float delta = Gdx.graphics.getDeltaTime();
        ScreenUtils.clear(0f, 0f, 0f, 1f);

        handleConfigurationInput();

        // Only update game logic if still playing
        if (gameState == GameState.PLAYING) {
            // Update timer
            gameTimer -= delta;

            // Check lose condition: time ran out
            if (gameTimer <= 0) {
                gameTimer = 0;
                gameState = GameState.LOST;
            }
            // Check lose condition: health depleted
            else if (health <= 0) {
                gameState = GameState.LOST;
            }
            // Check win condition: all coins collected
            else if (coinsCollected >= totalCoins && totalCoins > 0) {
                gameState = GameState.WON;
            }
            else {
                // Normal gameplay
                handleMovement(delta);
                updateAnimation(delta);
                updatePlayerBounds();
                handleCollectables();
                handleDamageZones(delta);
                handleHealZones(delta);
                updateNpcEnemy(delta);
                updateCamera(delta);
            }
        } else {
            // Game ended - wait for restart input
            handleGameOverInput();
        }

        // Render tiled map with the world camera
        camera.update();
        mapRenderer.setView(camera);
        mapRenderer.render();

        // Draw world objects (player and NPC) using world camera projection
        mapRenderer.getBatch().setProjectionMatrix(camera.combined);
        mapRenderer.getBatch().begin();
        player.draw(mapRenderer.getBatch());
        // Draw NPC enemy
        if (npcEnemy != null) {
            npcEnemy.render(mapRenderer.getBatch());
        }
        mapRenderer.getBatch().end();

        // Draw NPC debug visualization (pathfinding)
        if (npcEnemy != null) {
            shapeRenderer.setProjectionMatrix(camera.combined);
            npcEnemy.renderDebug(shapeRenderer);
        }

        // Draw HUD using HUD camera (fixed to screen)
        mapRenderer.getBatch().setProjectionMatrix(cameraHUD.combined);
        mapRenderer.getBatch().begin();
        drawHudText();
        // Draw end game screen if game is over
        if (gameState != GameState.PLAYING) {
            drawEndGameText();
        }
        mapRenderer.getBatch().end();

        // Draw HUD health bar (fixed)
        drawHealthBar();
        // Draw timer bar
        drawTimerBar();
    }

    private void handleConfigurationInput() {
        if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) {
            Gdx.app.exit();
        }
        toggleLayerVisibility(Input.Keys.NUM_1, backgroundLayer);
        toggleLayerVisibility(Input.Keys.NUM_2, collectableLayer);
        toggleLayerVisibility(Input.Keys.NUM_3, obstacleLayer);
        toggleLayerVisibility(Input.Keys.NUM_4, entriesLayer);
        toggleLayerVisibility(Input.Keys.NUM_5, damageTileLayer);
        toggleLayerVisibility(Input.Keys.NUM_6, healTileLayer);
    }

    private void toggleLayerVisibility(int key, TiledMapTileLayer layer) {
        if (layer != null && Gdx.input.isKeyJustPressed(key)) {
            layer.setVisible(!layer.isVisible());
        }
    }

    private void handleMovement(float delta) {
        float moveX = 0f;
        float moveY = 0f;

        if (Gdx.input.isKeyPressed(Input.Keys.A)) moveX -= 1f;
        if (Gdx.input.isKeyPressed(Input.Keys.D)) moveX += 1f;
        if (Gdx.input.isKeyPressed(Input.Keys.W)) moveY += 1f;
        if (Gdx.input.isKeyPressed(Input.Keys.S)) moveY -= 1f;

        // Update running state and facing direction
        if (moveX != 0 || moveY != 0) {
            isRunning = true;
            // Update facing direction based on horizontal movement
            if (moveX > 0) {
                facingRight = true;
            } else if (moveX < 0) {
                facingRight = false;
            }
        } else {
            isRunning = false;
            return;
        }

        float magnitude = (float) Math.sqrt(moveX * moveX + moveY * moveY);
        moveX = (moveX / magnitude) * PLAYER_SPEED * delta;
        moveY = (moveY / magnitude) * PLAYER_SPEED * delta;

        attemptMove(moveX, moveY);
    }

    private void updateAnimation(float delta) {
        animationTime += delta;

        // Get the current animation frame based on state
        TextureRegion currentFrame;
        if (isRunning) {
            currentFrame = runAnimation.getKeyFrame(animationTime, true);
        } else {
            currentFrame = idleAnimation.getKeyFrame(animationTime, true);
        }

        // Store current position and size before updating the region
        float x = player.getX();
        float y = player.getY();
        float width = player.getWidth();
        float height = player.getHeight();

        // Update the sprite's texture region
        player.setRegion(currentFrame);

        // Restore position and size
        player.setPosition(x, y);
        player.setSize(width, height);

        // Flip sprite based on facing direction
        // By default sprites face right, so flip when facing left
        player.setFlip(!facingRight, false);
    }

    private void attemptMove(float moveX, float moveY) {
        // Move on X
        float newX = MathUtils.clamp(player.getX() + moveX, 0f, Math.max(0f, mapWidthInPx - player.getWidth()));
        if (collidesAt(newX, player.getY())) {
            player.setX(newX);
        }

        // Move on Y
        float newY = MathUtils.clamp(player.getY() + moveY, 0f, Math.max(0f, mapHeightInPx - player.getHeight()));
        if (collidesAt(player.getX(), newY)) {
            player.setY(newY);
        }
    }

    // Door tiles are in the range 449-521 in the tileset (door frames, openings, decorations)
    // Using range check to catch all door tile variations
    private boolean isDoorTile(int tileId) {
        // Door frame top row: 449-456
        // Door middle/opening: 481-489
        // Door bottom: 513-521
        return (tileId >= 449 && tileId <= 456) ||
               (tileId >= 481 && tileId <= 489) ||
               (tileId >= 513 && tileId <= 521);
    }

    private boolean isTilePassable(int tileX, int tileY) {
        // Check if position is within bounds
        if (tileX < 0 || tileY < 0 || tileX >= obstacleLayer.getWidth() || tileY >= obstacleLayer.getHeight()) {
            return false;
        }

        // Check entries layer FIRST - if there's ANY tile in entries layer, treat as passable
        // This treats doors like background - player can walk through them
        if (entriesLayer != null) {
            TiledMapTileLayer.Cell entryCell = entriesLayer.getCell(tileX, tileY);
            if (entryCell != null) {
                return true; // Door/entry tile found - always passable like background
            }
        }

        // Check obstacle layer
        TiledMapTileLayer.Cell obstacleCell = obstacleLayer.getCell(tileX, tileY);

        // If no obstacle, it's passable
        if (obstacleCell == null) {
            return true;
        }

        // Check if the obstacle is actually a door tile - doors are passable
        if (obstacleCell.getTile() != null) {
            int tileId = obstacleCell.getTile().getId();
            return isDoorTile(tileId); // It's a door tile, treat as passable
        }

        return false; // Regular obstacle, not passable
    }

    private boolean collidesAt(float x, float y) {
        if (obstacleLayer == null) return true; // no obstacle data, treat as free space

        // Use a smaller collision box (feet area) for better movement feel
        float collisionWidth = player.getWidth() * 0.6f;
        float collisionHeight = player.getHeight() * 0.3f;
        float offsetX = (player.getWidth() - collisionWidth) / 2f;

        // Calculate the four corners of the collision box at feet level
        float left = x + offsetX;
        float right = x + offsetX + collisionWidth;
        float top = y + collisionHeight;

        // Check all four corners of the collision box
        int tileLeftX = (int) (left / tileWidth);
        int tileRightX = (int) (right / tileWidth);
        int tileBottomY = (int) (y / tileHeight);
        int tileTopY = (int) (top / tileHeight);

        // Check all tiles the collision box overlaps
        for (int tileX = tileLeftX; tileX <= tileRightX; tileX++) {
            for (int tileY = tileBottomY; tileY <= tileTopY; tileY++) {
                if (!isTilePassable(tileX, tileY)) {
                    return false; // Collision detected
                }
            }
        }

        return true; // No collision
    }

    private void handleCollectables() {
        if (collectableLayer == null) return;

        // Use expanded player bounds for collecting - check all tiles the player overlaps
        // This provides much better collection feel than just checking center point
        float playerLeft = player.getX();
        float playerRight = player.getX() + player.getWidth();
        float playerBottom = player.getY();
        float playerTop = player.getY() + player.getHeight();

        // Calculate tile range that player overlaps
        int startTileX = Math.max(0, (int) (playerLeft / tileWidth));
        int endTileX = Math.min(collectableLayer.getWidth() - 1, (int) (playerRight / tileWidth));
        int startTileY = Math.max(0, (int) (playerBottom / tileHeight));
        int endTileY = Math.min(collectableLayer.getHeight() - 1, (int) (playerTop / tileHeight));

        // Check all tiles the player overlaps
        for (int tileX = startTileX; tileX <= endTileX; tileX++) {
            for (int tileY = startTileY; tileY <= endTileY; tileY++) {
                TiledMapTileLayer.Cell cell = collectableLayer.getCell(tileX, tileY);
                if (cell != null) {
                    collectableLayer.setCell(tileX, tileY, null);
                    score += COLLECT_REWARD;
                    coinsCollected++;  // Track coins for win condition
                    if (collectSound != null) collectSound.play();
                }
            }
        }
    }

    private void handleDamageZones(float delta) {
        damageTimer += delta;
        if (damageZones == null || damageZones.isEmpty()) return;

        Rectangle feetBounds = getFeetBounds();

        for (RectangleMapObject zone : damageZones) {
            if (feetBounds.overlaps(zone.getRectangle())) {
                if (damageTimer >= EFFECT_INTERVAL) {
                    int amount = getIntProperty(zone, "Damage");
                    applyDamage(amount);
                    damageTimer = 0f;
                }
                return;
            }
        }
    }

    private void handleHealZones(float delta) {
        healTimer += delta;
        if (healZones == null || healZones.isEmpty()) return;

        Rectangle feetBounds = getFeetBounds();

        for (RectangleMapObject zone : healZones) {
            if (feetBounds.overlaps(zone.getRectangle())) {
                if (healTimer >= EFFECT_INTERVAL) {
                    int amount = getIntProperty(zone, "Heal");
                    applyHeal(amount);
                    healTimer = 0f;
                }
                return;
            }
        }
    }

    /**
     * Updates the NPC enemy: AI, movement, and player collision.
     * The NPC uses A* pathfinding to chase the player and deals damage on contact.
     */
    private void updateNpcEnemy(float delta) {
        if (npcEnemy == null) return;

        // Update NPC with player position
        float playerCenterX = player.getX() + player.getWidth() / 2f;
        float playerCenterY = player.getY();
        npcEnemy.update(delta, playerCenterX, playerCenterY);

        // Check for player collision and apply damage
        int damage = npcEnemy.checkPlayerCollision(playerBounds);
        if (damage > 0) {
            applyDamage(damage);
        }
    }

    private Rectangle getFeetBounds() {
        // Create a small rectangle at the bottom of the player
        float width = player.getWidth() * 0.6f;
        float height = player.getHeight() * 0.2f;
        float x = player.getX() + (player.getWidth() - width) / 2f;
        float y = player.getY();
        return new Rectangle(x, y, width, height);
    }

    private void applyDamage(int amount) {
        if (health <= 0) return;
        health = Math.max(0, health - amount);
        if (damageSound != null) damageSound.play();
    }

    private void applyHeal(int amount) {
        if (health >= MAX_HEALTH) return;
        health = Math.min(MAX_HEALTH, health + amount);
        if (healSound != null) healSound.play();
    }

    private void handleGameOverInput() {
        if (Gdx.input.isKeyJustPressed(Input.Keys.R)) {
            restartGame();
        }
    }

    private void drawHudText() {
        float hudY = VIEWPORT_HEIGHT - 20f; // fixed to HUD top

        // Score
        font.draw(mapRenderer.getBatch(), "Score: " + score, 20f, hudY);

        // Coins collected / total
        String coinText = "Coins: " + coinsCollected + "/" + totalCoins;
        glyphLayout.setText(font, coinText);
        font.draw(mapRenderer.getBatch(), coinText, VIEWPORT_WIDTH / 2f - glyphLayout.width / 2f, hudY);

        // Timer (formatted as MM:SS)
        int seconds = (int) gameTimer;
        int mins = seconds / 60;
        int secs = seconds % 60;
        String timeText = String.format("Time: %d:%02d", mins, secs);

        // Color timer red when low on time
        if (gameTimer <= 15f) {
            font.setColor(Color.RED);
        } else if (gameTimer <= 30f) {
            font.setColor(Color.YELLOW);
        }
        glyphLayout.setText(font, timeText);
        font.draw(mapRenderer.getBatch(), timeText, VIEWPORT_WIDTH - glyphLayout.width - 20f, hudY);
        font.setColor(Color.WHITE); // Reset color
    }

    /**
     * Draws the end game screen (win or lose).
     */
    private void drawEndGameText() {
        String title;
        String subtitle;
        Color titleColor;

        if (gameState == GameState.WON) {
            title = "YOU WIN!";
            subtitle = "All coins collected! Score: " + score;
            titleColor = Color.GREEN;
        } else {
            title = "GAME OVER";
            if (health <= 0) {
                subtitle = "You were defeated!";
            } else {
                subtitle = "Time ran out!";
            }
            titleColor = Color.RED;
        }

        String hint = "Press R to restart";

        // Draw semi-transparent overlay effect by drawing title
        font.setColor(titleColor);
        glyphLayout.setText(font, title);
        float centerX = VIEWPORT_WIDTH / 2f - glyphLayout.width / 2f;
        float centerY = VIEWPORT_HEIGHT / 2f + glyphLayout.height;
        font.draw(mapRenderer.getBatch(), title, centerX, centerY);

        // Subtitle
        font.setColor(Color.WHITE);
        glyphLayout.setText(font, subtitle);
        centerX = VIEWPORT_WIDTH / 2f - glyphLayout.width / 2f;
        font.draw(mapRenderer.getBatch(), subtitle, centerX, centerY - 25f);

        // Hint
        font.setColor(Color.LIGHT_GRAY);
        glyphLayout.setText(font, hint);
        centerX = VIEWPORT_WIDTH / 2f - glyphLayout.width / 2f;
        font.draw(mapRenderer.getBatch(), hint, centerX, centerY - 50f);

        font.setColor(Color.WHITE); // Reset color
    }

    /**
     * Draws a timer bar at the top of the screen (below the timer text).
     */
    private void drawTimerBar() {
        shapeRenderer.setProjectionMatrix(cameraHUD.combined);
        shapeRenderer.begin(ShapeRenderer.ShapeType.Filled);

        float barWidth = 150f;
        float barHeight = 6f;
        float barX = VIEWPORT_WIDTH - barWidth - 20f;
        float barY = VIEWPORT_HEIGHT - 45f;  // Moved further down to avoid text overlap

        // Background
        shapeRenderer.setColor(Color.DARK_GRAY);
        shapeRenderer.rect(barX - 1f, barY - 1f, barWidth + 2f, barHeight + 2f);

        // Empty bar (red)
        shapeRenderer.setColor(Color.SCARLET);
        shapeRenderer.rect(barX, barY, barWidth, barHeight);

        // Remaining time (green to yellow to red)
        float ratio = gameTimer / GAME_TIME_LIMIT;
        if (ratio > 0.5f) {
            shapeRenderer.setColor(Color.GREEN);
        } else if (ratio > 0.25f) {
            shapeRenderer.setColor(Color.YELLOW);
        } else {
            shapeRenderer.setColor(Color.RED);
        }
        shapeRenderer.rect(barX, barY, barWidth * ratio, barHeight);

        shapeRenderer.end();
    }

    /**
     * Draws the health bar above the player character using world camera.
     */
    private void drawHealthBar() {
        // Use world camera so health bar follows the player
        shapeRenderer.setProjectionMatrix(camera.combined);
        shapeRenderer.begin(ShapeRenderer.ShapeType.Filled);

        // Position health bar centered above the player
        float barX = player.getX() + (player.getWidth() - HEALTH_BAR_WIDTH) / 2f;
        float barY = player.getY() + player.getHeight() + HEALTH_BAR_OFFSET_Y;

        // Draw background (dark border)
        shapeRenderer.setColor(Color.DARK_GRAY);
        shapeRenderer.rect(barX - 1f, barY - 1f, HEALTH_BAR_WIDTH + 2f, HEALTH_BAR_HEIGHT + 2f);

        // Draw empty health (red)
        shapeRenderer.setColor(Color.SCARLET);
        shapeRenderer.rect(barX, barY, HEALTH_BAR_WIDTH, HEALTH_BAR_HEIGHT);

        // Draw current health (green)
        float ratio = (float) health / MAX_HEALTH;
        shapeRenderer.setColor(Color.GREEN);
        shapeRenderer.rect(barX, barY, HEALTH_BAR_WIDTH * ratio, HEALTH_BAR_HEIGHT);

        shapeRenderer.end();
    }

    private void updatePlayerBounds() {
        playerBounds.set(player.getX(), player.getY(), player.getWidth(), player.getHeight());
    }
    private void updateCamera(float delta) {
        float playerCenterX = player.getX() + player.getWidth() / 2f;
        float playerCenterY = player.getY() + player.getHeight() / 2f;

        float halfViewportWidth = VIEWPORT_WIDTH / 2f;
        float halfViewportHeight = VIEWPORT_HEIGHT / 2f;

        float minCameraX = (mapWidthInPx > VIEWPORT_WIDTH) ? halfViewportWidth : mapWidthInPx / 2f;
        float maxCameraX = (mapWidthInPx > VIEWPORT_WIDTH) ? mapWidthInPx - halfViewportWidth : mapWidthInPx / 2f;

        float minCameraY = (mapHeightInPx > VIEWPORT_HEIGHT) ? halfViewportHeight : mapHeightInPx / 2f;
        float maxCameraY = (mapHeightInPx > VIEWPORT_HEIGHT) ? mapHeightInPx - halfViewportHeight : mapHeightInPx / 2f;

        float targetX = MathUtils.clamp(playerCenterX, minCameraX, maxCameraX);
        float targetY = MathUtils.clamp(playerCenterY, minCameraY, maxCameraY);

        Vector3 target = new Vector3(targetX, targetY, 0f);
        camera.position.lerp(target, MathUtils.clamp(5f * delta, 0f, 1f)); // smooth but responsive
    }

    private int getIntProperty(RectangleMapObject zone, String key) {
        if (zone == null || zone.getProperties() == null) return 5;
        if (!zone.getProperties().containsKey(key)) return 5;
        Object value = zone.getProperties().get(key);
        if (value instanceof Integer) return (Integer) value;
        if (value instanceof Float) return Math.round((Float) value);
        try {
            return Integer.parseInt(String.valueOf(value));
        } catch (Exception e) {
            return 5;
        }
    }

    private void restartGame() {
        // Reload map to restore collectables (coins)
        loadMap();

        health = MAX_HEALTH;
        score = 0;
        damageTimer = EFFECT_INTERVAL;
        healTimer = EFFECT_INTERVAL;
        animationTime = 0f;
        isRunning = false;
        facingRight = true;

        // Reset game state and timer
        gameState = GameState.PLAYING;
        gameTimer = GAME_TIME_LIMIT;
        coinsCollected = 0;

        // Count total coins in the level
        totalCoins = countTotalCoins();

        // Player size based on tile size (guard against zero tile sizes)
        float w = (tileWidth > 0) ? tileWidth * 1.5f : 32f;
        float h = (tileHeight > 0) ? tileHeight * 1.5f : 48f;
        player.setSize(w, h);
        float spawnX = 1024 / 2f - player.getWidth() / 2f - 32f;
        float spawnY = 70f;
        player.setPosition(spawnX, spawnY);

        updatePlayerBounds();

        // Initialize NPC Enemy
        initializeNpcEnemy();

        // Immediately place camera around the player
        float centerX = MathUtils.clamp(player.getX() + player.getWidth() / 2f,
            Math.min(VIEWPORT_WIDTH / 2f, mapWidthInPx / 2f),
            Math.max(mapWidthInPx - VIEWPORT_WIDTH / 2f, mapWidthInPx / 2f));
        float centerY = MathUtils.clamp(player.getY() + player.getHeight() / 2f,
            Math.min(VIEWPORT_HEIGHT / 2f, mapHeightInPx / 2f),
            Math.max(mapHeightInPx - VIEWPORT_HEIGHT / 2f, mapHeightInPx / 2f));
        camera.position.set(centerX, centerY, 0f);
        camera.update();
    }

    /**
     * Counts the total number of coin tiles in the collectables layer.
     */
    private int countTotalCoins() {
        if (collectableLayer == null) return 0;

        int count = 0;
        for (int x = 0; x < collectableLayer.getWidth(); x++) {
            for (int y = 0; y < collectableLayer.getHeight(); y++) {
                if (collectableLayer.getCell(x, y) != null) {
                    count++;
                }
            }
        }
        return count;
    }

    /**
     * Initializes the NPC Enemy with configured parameters.
     * NPC spawns in a different location from the player to give breathing room.
     */
    private void initializeNpcEnemy() {
        // Dispose previous NPC if exists
        if (npcEnemy != null) {
            npcEnemy.dispose();
        }

        // Create TileMapHelper for NPC pathfinding
        TileMapHelper tileMapHelperNpc = new TileMapHelper(
            obstacleLayer,
            damageTileLayer,
            entriesLayer,
            tileWidth,
            tileHeight
        );

        // Spawn NPC at a safe distance from player
        // Using upper-right area of the map as spawn point
        float npcSpawnX = mapWidthInPx * 0.75f;
        float npcSpawnY = mapHeightInPx * 0.6f;

        // Find a safe spawn tile
        int spawnTileX = (int)(npcSpawnX / tileWidth);
        int spawnTileY = (int)(npcSpawnY / tileHeight);

        // Search for nearby safe tile if spawn point is blocked
        for (int radius = 0; radius < 10; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dy = -radius; dy <= radius; dy++) {
                    int checkX = spawnTileX + dx;
                    int checkY = spawnTileY + dy;
                    if (tileMapHelperNpc.isSafeForNpc(checkX, checkY)) {
                        npcSpawnX = checkX * tileWidth;
                        npcSpawnY = checkY * tileHeight;
                        radius = 10; // Break all loops
                        dx = radius + 1;
                        dy = radius + 1;
                    }
                }
            }
        }

        // Create NPC Enemy
        npcEnemy = new NpcEnemy(tileMapHelperNpc, npcSpawnX, npcSpawnY);

        // Configure NPC parameters (easily tweakable)
        npcEnemy.setMoveSpeed(NPC_SPEED);
        npcEnemy.setChaseDuration(NPC_CHASE_DURATION);
        npcEnemy.setIdleDuration(NPC_IDLE_DURATION);
        npcEnemy.setCooldownDuration(NPC_COOLDOWN_DURATION);
        npcEnemy.setContactDamage(NPC_CONTACT_DAMAGE);
        npcEnemy.setDamageCooldown(NPC_DAMAGE_COOLDOWN);
        npcEnemy.setDebugPathEnabled(NPC_DEBUG_PATH);
    }

    /**
     * loadMap()
     * - disposes previous map & renderer properly
     * - finds tile/object layers safely
     * - computes map dimensions
     */
    private void loadMap() {
        if (mapRenderer != null) {
            try { mapRenderer.dispose(); } catch (Exception ignored) {}
            mapRenderer = null;
        }
        if (tiledMap != null) {
            try { tiledMap.dispose(); } catch (Exception ignored) {}
            tiledMap = null;
        }

        try {
            tiledMap = new TmxMapLoader().load(MAP_PATH);
        } catch (Exception e) {
            Gdx.app.error("Map", "Failed to load map: " + MAP_PATH + " -> " + e.getMessage());
            return;
        }

        mapRenderer = new OrthogonalTiledMapRenderer(tiledMap);

        backgroundLayer = findTileLayer("Background");
        collectableLayer = findTileLayer("Collectables");
        obstacleLayer = findTileLayer("Obstacles");
        entriesLayer = findTileLayer("Entries");
        damageTileLayer = findTileLayer("Damage");
        healTileLayer = findTileLayer("Heal");

        if (backgroundLayer == null) {
            Gdx.app.log("Map", "Warning: Background layer not found - continuing but visuals may be wrong.");
        }

        // If background layer not found we try to derive tile size from any tile layer
        TiledMapTileLayer reference = backgroundLayer != null ? backgroundLayer : collectableLayer != null ? collectableLayer : obstacleLayer;
        if (reference != null) {
            tileWidth = reference.getTileWidth();
            tileHeight = reference.getTileHeight();
            mapWidthInPx = reference.getWidth() * tileWidth;
            mapHeightInPx = reference.getHeight() * tileHeight;
        } else {
            // fallback defaults
            tileWidth = 32f;
            tileHeight = 32f;
            mapWidthInPx = VIEWPORT_WIDTH;
            mapHeightInPx = VIEWPORT_HEIGHT;
        }

        // Ensure cameras use expected viewport sizes (HUD is fixed)
        camera.setToOrtho(false, VIEWPORT_WIDTH, VIEWPORT_HEIGHT);
        camera.update();
        cameraHUD.setToOrtho(false, VIEWPORT_WIDTH, VIEWPORT_HEIGHT);
        cameraHUD.update();

        // Extract rectangle object layers (Damage & Heal)
        damageZones = extractRectangleLayer("Damage");
        healZones = extractRectangleLayer("Heal");
    }

    private TiledMapTileLayer findTileLayer(String name) {
        if (tiledMap == null) return null;
        for (MapLayer layer : tiledMap.getLayers()) {
            if (layer == null) continue;
            if (name.equals(layer.getName()) && layer instanceof TiledMapTileLayer) {
                return (TiledMapTileLayer) layer;
            }
        }
        return null;
    }

    private Array<RectangleMapObject> extractRectangleLayer(String name) {
        Array<RectangleMapObject> rectangles = new Array<>();
        if (tiledMap == null) return rectangles;
        for (MapLayer layer : tiledMap.getLayers()) {
            if (layer == null) continue;
            if (name.equals(layer.getName()) && !(layer instanceof TiledMapTileLayer)) {
                for (MapObject object : layer.getObjects()) {
                    if (object instanceof RectangleMapObject) {
                        rectangles.add((RectangleMapObject) object);
                    }
                }
            }
        }
        return rectangles;
    }

    @Override
    public void dispose() {
        if (tiledMap != null) try { tiledMap.dispose(); } catch (Exception ignored) {}
        if (mapRenderer != null) try { mapRenderer.dispose(); } catch (Exception ignored) {}
        if (idleTexture != null) try { idleTexture.dispose(); } catch (Exception ignored) {}
        if (runTextures != null) {
            for (Texture tex : runTextures) {
                if (tex != null) try { tex.dispose(); } catch (Exception ignored) {}
            }
        }
        if (damageSound != null) try { damageSound.dispose(); } catch (Exception ignored) {}
        if (collectSound != null) try { collectSound.dispose(); } catch (Exception ignored) {}
        if (healSound != null) try { healSound.dispose(); } catch (Exception ignored) {}
        if (font != null) try { font.dispose(); } catch (Exception ignored) {}
        if (shapeRenderer != null) try { shapeRenderer.dispose(); } catch (Exception ignored) {}
        // Dispose NPC enemy
        if (npcEnemy != null) try { npcEnemy.dispose(); } catch (Exception ignored) {}
    }
}
