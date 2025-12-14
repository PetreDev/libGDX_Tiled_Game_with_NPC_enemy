package si.um.feri.temelko.npc;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Animation;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.Sprite;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Disposable;

/**
 * NPC Enemy entity with Pac-Man ghost-inspired AI.
 * <p>
 * Features:
 * - Multiple behavior states (CHASE, IDLE, COOLDOWN)
 * - A* pathfinding to hunt player
 * - Smooth tile-to-tile movement
 * - Sprite animation (idle/walk)
 * - Collision with player (deals damage)
 * - Debug visualization for pathfinding
 * <p>
 * Integration:
 * - Call update() every frame
 * - Call render() to draw the NPC
 * - Call checkPlayerCollision() to handle damage
 */
public class NpcEnemy implements Disposable {

    // ========================
    // CONFIGURATION (Tweakable)
    // ========================

    /** NPC movement speed in pixels per second */
    private float moveSpeed = 60f;

    /** Damage dealt to player on contact */
    private int contactDamage = 10;

    /** Cooldown between damage applications (seconds) */
    private float damageCooldown = 1.0f;

    /** Enable debug path visualization */
    private boolean debugPathEnabled = false;

    // ========================
    // STATE
    // ========================

    // Position and movement
    private final Vector2 position = new Vector2();
    private final Vector2 targetPosition = new Vector2();
    private boolean isMoving = false;
    private boolean facingRight = true;

    // Current tile position

    // Damage cooldown
    private float damageTimer = 0f;

    // Animation
    private float animationTime = 0f;
    private Texture[] idleTextures;
    private Texture[] runTextures;
    private Animation<TextureRegion> idleAnimation;
    private Animation<TextureRegion> runAnimation;
    private final Sprite sprite;

    // AI components
    private final TileMapHelper tileMapHelper;
    private final NpcAIController aiController;

    // Collision bounds
    private final Rectangle bounds = new Rectangle();

    /**
     * Creates a new NPC Enemy.
     *
     * @param tileMapHelper Helper for tile validation
     * @param startX Starting X position in pixels
     * @param startY Starting Y position in pixels
     */
    public NpcEnemy(TileMapHelper tileMapHelper, float startX, float startY) {
        this.tileMapHelper = tileMapHelper;
        Pathfinder pathfinder = new Pathfinder(tileMapHelper);
        this.aiController = new NpcAIController(pathfinder, tileMapHelper);

        // Initialize position
        position.set(startX, startY);
        targetPosition.set(startX, startY);
        tileMapHelper.worldToTileX(startX);
        tileMapHelper.worldToTileY(startY);

        // Load animations
        loadAnimations();

        // Initialize sprite
        sprite = new Sprite(idleAnimation.getKeyFrame(0));
        sprite.setPosition(position.x, position.y);

        // Set size based on tile size
        float width = tileMapHelper.getTileWidth() * 1.5f;
        float height = tileMapHelper.getTileHeight() * 1.5f;
        sprite.setSize(width, height);

        updateBounds();
    }

    /**
     * Loads NPC animations from big_demon sprites.
     */
    private void loadAnimations() {
        try {
            // Load idle animation (4 frames)
            idleTextures = new Texture[4];
            TextureRegion[] idleFrames = new TextureRegion[4];
            for (int i = 0; i < 4; i++) {
                idleTextures[i] = new Texture("characters/big_demon_idle_anim_f" + i + ".png");
                idleFrames[i] = new TextureRegion(idleTextures[i]);
            }
            idleAnimation = new Animation<>(0.2f, idleFrames);
            idleAnimation.setPlayMode(Animation.PlayMode.LOOP);

            // Load run animation (3 frames: f1, f2, f3 - note: no f0 for run)
            runTextures = new Texture[3];
            TextureRegion[] runFrames = new TextureRegion[3];
            for (int i = 0; i < 3; i++) {
                runTextures[i] = new Texture("characters/big_demon_run_anim_f" + (i + 1) + ".png");
                runFrames[i] = new TextureRegion(runTextures[i]);
            }
            runAnimation = new Animation<>(0.1f, runFrames);
            runAnimation.setPlayMode(Animation.PlayMode.LOOP);

        } catch (Exception e) {
            Gdx.app.error("NpcEnemy", "Failed to load animations: " + e.getMessage());
            // Fallback: create dummy textures
            createFallbackAnimations();
        }
    }

    /**
     * Creates fallback animations if loading fails.
     */
    private void createFallbackAnimations() {
        // Create simple colored texture as fallback
        idleTextures = new Texture[1];
        runTextures = new Texture[1];

        // Use libGDX logo as fallback
        try {
            Texture fallback = new Texture("libgdx.png");
            idleTextures[0] = fallback;
            runTextures[0] = fallback;

            TextureRegion[] idleFrames = {new TextureRegion(fallback)};
            TextureRegion[] runFrames = {new TextureRegion(fallback)};

            idleAnimation = new Animation<>(0.2f, idleFrames);
            runAnimation = new Animation<>(0.1f, runFrames);
        } catch (Exception e) {
            Gdx.app.error("NpcEnemy", "Even fallback texture failed: " + e.getMessage());
        }
    }

    /**
     * Updates the NPC every frame.
     *
     * @param delta Time since last frame
     * @param playerX Player X position in pixels
     * @param playerY Player Y position in pixels
     */
    public void update(float delta, float playerX, float playerY) {
        // Update animation time
        animationTime += delta;

        // Update damage cooldown
        damageTimer += delta;

        // Calculate tile positions
        int npcTileX = tileMapHelper.worldToTileX(position.x + sprite.getWidth() / 2f);
        int npcTileY = tileMapHelper.worldToTileY(position.y);
        int playerTileX = tileMapHelper.worldToTileX(playerX);
        int playerTileY = tileMapHelper.worldToTileY(playerY);

        // Update AI controller
        aiController.update(delta, npcTileX, npcTileY, playerTileX, playerTileY);

        // Handle movement
        updateMovement(delta);

        // Update sprite
        updateSprite();

        // Update bounds for collision
        updateBounds();
    }

    /**
     * Updates NPC movement toward path targets.
     */
    private void updateMovement(float delta) {
        // Get current speed modifier based on state
        float speedMod;
        /* Speed modifier for COOLDOWN state (0.0 to 1.0) */
        float cooldownSpeedModifier = 0.2f;
        /* Speed modifier for IDLE state (0.0 to 1.0) */
        float idleSpeedModifier = 0.6f;
        speedMod = switch (aiController.getCurrentState()) {
            case COOLDOWN -> cooldownSpeedModifier;
            case IDLE -> idleSpeedModifier;
            case CHASE -> 1.0f;
        };

        float currentSpeed = moveSpeed * speedMod;

        // Check if we need a new target
        if (!isMoving) {
            Pathfinder.PathPoint nextTarget = aiController.getNextMoveTarget();
            if (nextTarget != null) {
                // Set target position (center of target tile)
                tileMapHelper.tileToWorldX();
                float targetX;
                tileMapHelper.tileToWorldY();
                float targetY;

                // Adjust for sprite anchor point (bottom-left)
                targetX = nextTarget.tileX() * tileMapHelper.getTileWidth();
                targetY = nextTarget.tileY() * tileMapHelper.getTileHeight();

                targetPosition.set(targetX, targetY);
                isMoving = true;

                // Update facing direction
                if (targetX > position.x) {
                    facingRight = true;
                } else if (targetX < position.x) {
                    facingRight = false;
                }
            }
        }

        // Move toward target
        if (isMoving) {
            float dx = targetPosition.x - position.x;
            float dy = targetPosition.y - position.y;
            float distance = (float) Math.sqrt(dx * dx + dy * dy);

            if (distance < 2f) {
                // Reached target
                position.set(targetPosition);
                isMoving = false;

                // Update current tile
                tileMapHelper.worldToTileX(position.x + sprite.getWidth() / 2f);
                tileMapHelper.worldToTileY(position.y);

                // Notify AI controller
                aiController.onReachedPathTarget();
            } else {
                // Move toward target
                float moveX = (dx / distance) * currentSpeed * delta;
                float moveY = (dy / distance) * currentSpeed * delta;

                // Don't overshoot
                if (Math.abs(moveX) > Math.abs(dx)) moveX = dx;
                if (Math.abs(moveY) > Math.abs(dy)) moveY = dy;

                position.add(moveX, moveY);
            }
        }

        // Update sprite position
        sprite.setPosition(position.x, position.y);
    }

    /**
     * Updates sprite animation based on movement state.
     */
    private void updateSprite() {
        TextureRegion currentFrame;

        if (isMoving) {
            currentFrame = runAnimation.getKeyFrame(animationTime, true);
        } else {
            currentFrame = idleAnimation.getKeyFrame(animationTime, true);
        }

        // Store position and size
        float x = sprite.getX();
        float y = sprite.getY();
        float width = sprite.getWidth();
        float height = sprite.getHeight();

        // Update region
        sprite.setRegion(currentFrame);

        // Restore position and size
        sprite.setPosition(x, y);
        sprite.setSize(width, height);

        // Handle facing direction
        sprite.setFlip(!facingRight, false);
    }

    /**
     * Updates collision bounds.
     */
    private void updateBounds() {
        // Use a smaller collision box (feet area) similar to player
        float collisionWidth = sprite.getWidth() * 0.6f;
        float collisionHeight = sprite.getHeight() * 0.4f;
        float offsetX = (sprite.getWidth() - collisionWidth) / 2f;

        bounds.set(
            position.x + offsetX,
            position.y,
            collisionWidth,
            collisionHeight
        );
    }

    /**
     * Checks collision with player and applies damage.
     *
     * @param playerBounds Player collision rectangle
     * @return Damage dealt (0 if no collision or on cooldown)
     */
    public int checkPlayerCollision(Rectangle playerBounds) {
        if (bounds.overlaps(playerBounds)) {
            // Check damage cooldown
            if (damageTimer >= damageCooldown) {
                damageTimer = 0f;
                return contactDamage;
            }
        }
        return 0;
    }

    /**
     * Renders the NPC.
     *
     * @param batch SpriteBatch to draw with
     */
    public void render(Batch batch) {
        sprite.draw(batch);
    }

    /**
     * Renders debug visualization for pathfinding.
     * Call this with ShapeRenderer after batch.end().
     *
     * @param shapeRenderer ShapeRenderer for debug drawing
     */
    public void renderDebug(ShapeRenderer shapeRenderer) {
        if (!debugPathEnabled) return;

        Array<Pathfinder.PathPoint> path = aiController.getCurrentPath();
        int pathIndex = aiController.getCurrentPathIndex();

        if (path.isEmpty()) return;

        shapeRenderer.begin(ShapeRenderer.ShapeType.Line);

        // Draw path
        for (int i = 0; i < path.size; i++) {
            Pathfinder.PathPoint point = path.get(i);
            float x = point.tileX() * tileMapHelper.getTileWidth();
            float y = point.tileY() * tileMapHelper.getTileHeight();

            if (i < pathIndex) {
                // Already visited - gray
                shapeRenderer.setColor(Color.GRAY);
            } else if (i == pathIndex) {
                // Current target - green
                shapeRenderer.setColor(Color.GREEN);
            } else {
                // Future path - yellow
                shapeRenderer.setColor(Color.YELLOW);
            }

            // Draw tile outline
            shapeRenderer.rect(x, y, tileMapHelper.getTileWidth(), tileMapHelper.getTileHeight());

            // Draw line to next point
            if (i < path.size - 1) {
                Pathfinder.PathPoint next = path.get(i + 1);
                float nextX = next.tileX() * tileMapHelper.getTileWidth() + tileMapHelper.getTileWidth() / 2f;
                float nextY = next.tileY() * tileMapHelper.getTileHeight() + tileMapHelper.getTileHeight() / 2f;
                shapeRenderer.line(
                    x + tileMapHelper.getTileWidth() / 2f,
                    y + tileMapHelper.getTileHeight() / 2f,
                    nextX, nextY
                );
            }
        }

        // Draw NPC state indicator
        float indicatorX = position.x + sprite.getWidth() / 2f;
        float indicatorY = position.y + sprite.getHeight() + 5f;

        switch (aiController.getCurrentState()) {
            case CHASE:
                shapeRenderer.setColor(Color.RED);
                break;
            case IDLE:
                shapeRenderer.setColor(Color.BLUE);
                break;
            case COOLDOWN:
                shapeRenderer.setColor(Color.CYAN);
                break;
        }

        shapeRenderer.circle(indicatorX, indicatorY, 4f);

        shapeRenderer.end();
    }

    // ========================
    // GETTERS
    // ========================

    // ========================
    // CONFIGURATION SETTERS
    // ========================

    /** Sets movement speed in pixels per second */
    public void setMoveSpeed(float speed) { this.moveSpeed = speed; }

    /** Sets contact damage amount */
    public void setContactDamage(int damage) { this.contactDamage = damage; }

    /** Sets damage cooldown in seconds */
    public void setDamageCooldown(float cooldown) { this.damageCooldown = cooldown; }

    /** Enables/disables debug path visualization */
    public void setDebugPathEnabled(boolean enabled) { this.debugPathEnabled = enabled; }

    /** Sets chase duration */
    public void setChaseDuration(float duration) { aiController.setChaseDuration(duration); }

    /** Sets idle duration */
    public void setIdleDuration(float duration) { aiController.setIdleDuration(duration); }

    /** Sets cooldown duration */
    public void setCooldownDuration(float duration) { aiController.setCooldownDuration(duration); }

    @Override
    public void dispose() {
        if (idleTextures != null) {
            for (Texture tex : idleTextures) {
                if (tex != null) tex.dispose();
            }
        }
        if (runTextures != null) {
            for (Texture tex : runTextures) {
                if (tex != null) tex.dispose();
            }
        }
    }
}
