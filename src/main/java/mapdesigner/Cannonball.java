package mapdesigner;

import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.FastMath;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.shape.Quad;

import java.util.Arrays;

// controls one flying cannonball
final class Cannonball extends Node {
    static final double HILL_DAMAGE_MULTIPLIER = 1.2;
    // the engine measures distance in world units. multiplying by the tile size converts from tiles per second.
    private static final float SPEED = 9f * TileMap.TILE_SIZE;
    private static final float HILL_START_SPEED = 3f * TileMap.TILE_SIZE;
    private static final float HILL_TOP_SPEED = 20f * TileMap.TILE_SIZE;
    private static final float HILL_ACCELERATION = 50f * TileMap.TILE_SIZE;
    private static final float BALL_RADIUS = 6f;
    private static final float MUD_SPLASH_RADIUS = 1.5f * TileMap.TILE_SIZE;
    private static final float MUD_SLOW_SECONDS = 1.5f;
    private static final ColorRGBA MUD_TINT = new ColorRGBA(1f, 0.76f, 0.53f, 1f);
    private static final float SPRITE_SIZE = TileMap.TILE_SIZE * 1.5f;
    private static final float SPRITE_HALF_SIZE = SPRITE_SIZE / 2f;
    private static final float TRAIL_SPACING = TileMap.TILE_SIZE / 2f;
    private static final float ROLL_RADIUS = 5f;
    private final float directionX;
    private final float directionY;
    private final boolean onHill;
    private final boolean muddy;
    // tier two splashes nearby targets. tier three has a wider stronger shockwave and can hit one more robot.
    private static final float SPLASH_RADIUS = 1.25f * TileMap.TILE_SIZE;
    private static final double SPLASH_DAMAGE_MULTIPLIER = 0.70;
    private static final float SHOCKWAVE_RADIUS = 1.5f * TileMap.TILE_SIZE;
    private static final double SHOCKWAVE_DAMAGE_MULTIPLIER = 1.10;
    private static final int SPLASH_TARGETS = 3;
    private static final int SHOCKWAVE_TARGETS = 4;
    private final int tier;
    private final double damage;
    private final Node rollingSprite = new Node("Cannonball roll");
    private final Quaternion rollRotation = new Quaternion();
    private Geometry shadow;
    private Tile lastLandingSurface;
    private float speed;
    private float rollAngle;
    private float distanceToTrail;
    private float trailSide = 1f;

    // capture and keep the launching tile and tier. the ball keeps those effects even after it rolls onto different terrain.
    Cannonball(Material material, float x, float y, float directionX, float directionY, Tile terrain,
               double baseDamage, int tier) {
        super("Cannonball");
        this.directionX = directionX;
        this.directionY = directionY;
        this.tier = tier;
        onHill = terrain.isHill();
        lastLandingSurface = terrain;
        muddy = terrain.isLowGround();
        damage = onHill ? baseDamage * HILL_DAMAGE_MULTIPLIER : baseDamage;
        speed = onHill ? HILL_START_SPEED : SPEED;
        setLocalTranslation(x, y, 2.5f);

        // the image rotates under cannonball. collision checks use the projectile's ground position.
        Geometry sprite = new Geometry("Cannonball sprite", new Quad(SPRITE_SIZE, SPRITE_SIZE));
        if (tier == 3) {
            material = material.clone();
            material.setColor("Color", new ColorRGBA(0.56f, 0.88f, 1f, 1f));
        } else if (muddy) {
            material = material.clone();
            material.setColor("Color", MUD_TINT);
        }
        sprite.setMaterial(material);
        sprite.setLocalTranslation(-SPRITE_HALF_SIZE, -SPRITE_HALF_SIZE, 0f);
        sprite.setQueueBucket(RenderQueue.Bucket.Transparent);
        rollingSprite.attachChild(sprite);
        rollingSprite.setLocalTranslation(0f, terrain.cannonballLift(), 0f);
        attachChild(rollingSprite);
    }

    // update flight speed, find the earliest robot along this step, then move to that point or use the whole step.
    void updateFlight(float seconds, Node enemies, TileMap map, CannonballEffects effects) {
        // hill shots accelerate until the cap, then travel at a constant speed
        float accelerationTime = 0f;
        if (onHill) {
            accelerationTime = Math.min(seconds, (HILL_TOP_SPEED - speed) / HILL_ACCELERATION);
        }
        // hill shots can reach top speed partway through a frame. calculate the accelerating distance and the constant-speed distance separately.
        float updatedSpeed = Math.min(HILL_TOP_SPEED, speed + HILL_ACCELERATION * accelerationTime);
        float accelerationDistance = (speed + updatedSpeed) * accelerationTime / 2f;
        float step = accelerationDistance + updatedSpeed * (seconds - accelerationTime);
        Vector3f start = getLocalTranslation();
        EnemyUnit firstHit = null;
        float firstDistance = step;

        // check the whole segment traveled this frame so a fast shot can't skip over a roomba
        for (Spatial child : enemies.getChildren()) {
            EnemyUnit enemy = (EnemyUnit) child;
            float distance = contactDistance(start, enemy);
            if (distance <= firstDistance) {
                firstDistance = distance;
                firstHit = enemy;
            }
        }

        if (firstDistance > 0f) {
            rollAcrossGround(start, firstDistance, map, effects);
            move(directionX * firstDistance, directionY * firstDistance, 0f);
        }
        drawAtGroundHeight(map, effects);
        // deal the direct hit once, add any nearby effects, and remove the ball.
        if (firstHit != null) {
            firstHit.takeDamage(damage);
            if (tier >= 2) {
                blastNearby(enemies, effects, firstHit);
            }
            if (muddy) {
                splashMud(enemies);
                Vector3f impact = getLocalTranslation();
                effects.mudSplash(impact.x, impact.y);
            }
            removeFromParent();
            return;
        }

        speed = updatedSpeed;
        if (isOffMap(map)) {
            removeFromParent();
        }
    }

    // leave ground marks at fixed distance intervals and rotate the picture to look like it is rolling.
    private void rollAcrossGround(Vector3f start, float distance, TileMap map, CannonballEffects effects) {
        // space marks by distance so shots leave the same trail at different frame rates
        while (distanceToTrail < distance) {
            float x = start.x + directionX * distanceToTrail;
            float y = start.y + directionY * distanceToTrail;
            Tile surface = map.tileAtWorld(x, y);
            // the roll finishes its drop about half a tile beyond the edge
            //mimics depth probably
            float halfTile = TileMap.TILE_SIZE / 2f;
            Tile landingSurface = map.tileAtWorld(x - directionX * halfTile, y - directionY * halfTile);
            if (landingSurface.cannonballLift() < lastLandingSurface.cannonballLift()) {
                effects.hillLanding(landingSurface, x, y, directionX, directionY);
            }
            lastLandingSurface = landingSurface;
            if (surface != Tile.WATER) {
                x += directionY * trailSide * 2.5f;
                y -= directionX * trailSide * 2.5f;
            }
            effects.trail(surface, x, y, directionX, directionY);
            trailSide = -trailSide;
            distanceToTrail += TRAIL_SPACING;
        }
        distanceToTrail -= distance;

        float travelSign = Math.signum(directionX != 0f ? directionX : directionY);
        float turn = -travelSign * distance / ROLL_RADIUS;
        rollAngle = (rollAngle + turn) % FastMath.TWO_PI;
        rollRotation.fromAngleNormalAxis(rollAngle, Vector3f.UNIT_Z);
        rollingSprite.setLocalRotation(rollRotation);
    }

    // draw the sprite above the ground where needed and adjust the shadow to show how high it is.
    private void drawAtGroundHeight(TileMap map, CannonballEffects effects) {
        Vector3f position = getLocalTranslation();
        float left = centerBefore(position.x);
        float below = centerBefore(position.y);
        float right = left + TileMap.TILE_SIZE;
        float above = below + TileMap.TILE_SIZE;
        // blend neighboring heights on both axes so diagonal shots roll smoothly across corners
        float lowerLift = slopeLift(position.x - left, map.tileAtWorld(left, below).cannonballLift(),
                map.tileAtWorld(right, below).cannonballLift());
        float upperLift = slopeLift(position.x - left, map.tileAtWorld(left, above).cannonballLift(),
                map.tileAtWorld(right, above).cannonballLift());
        float lift = slopeLift(position.y - below, lowerLift, upperLift);
        rollingSprite.setLocalTranslation(0f, lift, 0f);

        if (shadow == null) {
            shadow = effects.makeShadow();
            attachChild(shadow);
        }
        shadow.setLocalScale(8f + lift * 0.2f, 3f + lift * 0.08f, 1f);
    }

    // find the tile center at or below this coordinate for when blending neighboring heights.
    private static float centerBefore(float coordinate) {
        float halfTile = TileMap.TILE_SIZE / 2f;
        return (float) Math.floor((coordinate - halfTile) / TileMap.TILE_SIZE) * TileMap.TILE_SIZE + halfTile;
    }

    // smooth the change between two neighboring tile heights so the picture does not jump
    private static float slopeLift(float distanceFromCenter, float before, float after) {
        float progress = distanceFromCenter / TileMap.TILE_SIZE;
        // slowly switch in and out so the change in height looks like rolling down a slope.
        //think of it like the lerp node from UE5
        float blend = progress * progress * (3f - 2f * progress);
        return before + (after - before) * blend;
    }

    // find the closest eligible robots within the splash circle. the robot already hit directly is excluded.
    private void blastNearby(Node enemies, CannonballEffects effects, EnemyUnit directHit) {
        Vector3f center = getLocalTranslation();
        float radius = tier == 3 ? SHOCKWAVE_RADIUS : SPLASH_RADIUS;
        int limit = tier == 3 ? SHOCKWAVE_TARGETS : SPLASH_TARGETS;
        if (tier == 3) {
            effects.shockwave(center.x, center.y, radius);
        } else {
            effects.splashWave(center.x, center.y, radius);
        }
        EnemyUnit[] targets = new EnemyUnit[limit];
        float[] distances = new float[limit];
        Arrays.fill(distances, Float.POSITIVE_INFINITY);
        // Keep the closest targets first so spawn order does not decide who gets hit.
        for (Spatial child : enemies.getChildren()) {
            EnemyUnit enemy = (EnemyUnit) child;
            if (enemy == directHit) {
                continue;
            }
            Vector3f position = enemy.getLocalTranslation();
            float dx = position.x - center.x;
            float dy = position.y - center.y;
            // if this robot is close enough, put into small list and shift targets
            float distance = dx * dx + dy * dy;
            if (distance > radius * radius || distance >= distances[limit - 1]) {
                continue;
            }
            int slot = limit - 1;
            while (slot > 0 && distance < distances[slot - 1]) {
                distances[slot] = distances[slot - 1];
                targets[slot] = targets[slot - 1];
                slot--;
            }
            distances[slot] = distance;
            targets[slot] = enemy;
        }
        // only after choosing all targets do we deal damage, since a defeated robot is removed from the enemy group.
        double splashDamage = damage * (tier == 3 ? SHOCKWAVE_DAMAGE_MULTIPLIER : SPLASH_DAMAGE_MULTIPLIER);
        for (EnemyUnit target : targets) {
            if (target != null) {
                target.takeDamage(splashDamage);
            }
        }
    }

    // muddy shots slow nearby robots, alongside whatever damage the shot does.
    private void splashMud(Node enemies) {
        Vector3f impact = getLocalTranslation();
        for (Spatial enemy : enemies.getChildren()) {
            Vector3f center = enemy.getLocalTranslation();
            float dx = center.x - impact.x;
            float dy = center.y - impact.y;
            if (dx * dx + dy * dy <= MUD_SPLASH_RADIUS * MUD_SPLASH_RADIUS) {
                EnemyPathFollower movement = enemy.getControl(EnemyPathFollower.class);
                if (movement != null) {
                    movement.applyMudSlow(MUD_SLOW_SECONDS);
                }
            }
        }
    }

    // wait until the whole picture has cleared the map before removing a shot that missed.
    private boolean isOffMap(TileMap map) {
        Vector3f position = getLocalTranslation();
        float mapWidth = map.width() * TileMap.TILE_SIZE;
        float mapHeight = map.height() * TileMap.TILE_SIZE;
        return position.x <= -SPRITE_HALF_SIZE || position.x >= mapWidth + SPRITE_HALF_SIZE
                || position.y <= -SPRITE_HALF_SIZE || position.y >= mapHeight + SPRITE_HALF_SIZE;
    }

    // find how far along the shot the ball meets the robot. check the flat sides and the rounded contact areas near its corners.
    private float contactDistance(Vector3f start, EnemyUnit enemy) {
        Vector3f origin = enemy.getLocalTranslation();
        EnemyUnit.Hitbox box = enemy.hitbox();
        float x = origin.x - start.x;
        float y = origin.y + box.yOffset() - start.y;
        if (box == EnemyUnit.Hitbox.POINT) {
            return circleContactDistance(x, y);
        }

        // the ball can touch a flat edge or wrap around a corner of the hitbox
        float width = box.halfWidth();
        float height = box.halfHeight();
        float closest = Math.min(rectangleContactDistance(x, y, width + BALL_RADIUS, height),
                rectangleContactDistance(x, y, width, height + BALL_RADIUS));
        for (int sideX = -1; sideX <= 1; sideX += 2) {
            for (int sideY = -1; sideY <= 1; sideY += 2) {
                closest = Math.min(closest, circleContactDistance(x + sideX * width, y + sideY * height));
            }
        }
        return closest;
    }

    // find where the traveled line enters and leaves each axis of a rectangle. it hits only when the two intervals overlap.
    private float rectangleContactDistance(float x, float y, float halfWidth, float halfHeight) {
        float horizontalEntry = axisEntry(x, halfWidth, directionX);
        float verticalEntry = axisEntry(y, halfHeight, directionY);
        float horizontalExit = -axisEntry(x, halfWidth, -directionX);
        float verticalExit = -axisEntry(y, halfHeight, -directionY);
        float entry = Math.max(0f, Math.max(horizontalEntry, verticalEntry));
        return entry <= Math.min(horizontalExit, verticalExit) ? entry : Float.POSITIVE_INFINITY;
    }

    // a shot parallel to a side can meet it only if it is already within that side's bounds.
    private static float axisEntry(float offset, float halfSize, float direction) {
        if (direction == 0f) {
            return Math.abs(offset) <= halfSize ? Float.NEGATIVE_INFINITY : Float.POSITIVE_INFINITY;
        }
        return (offset * Math.signum(direction) - halfSize) / Math.abs(direction);
    }

    // project the robot onto the shot's direction. the sideways distance tells us whether the shot passes through its contact circle.
    private float circleContactDistance(float horizontal, float vertical) {
        float alongShot = horizontal * directionX + vertical * directionY;
        float acrossShot = horizontal * directionY - vertical * directionX;

        // good ol' pythagoras gives the distance to the edge of the ball's contact circle
        float halfChordSquared = BALL_RADIUS * BALL_RADIUS - acrossShot * acrossShot;
        if (halfChordSquared < 0f) {
            return Float.POSITIVE_INFINITY;
        }
        float halfChord = (float) Math.sqrt(halfChordSquared);
        if (alongShot + halfChord < 0f) {
            return Float.POSITIVE_INFINITY;
        }
        return Math.max(0f, alongShot - halfChord);
    }

}
