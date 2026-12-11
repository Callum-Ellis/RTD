package mapdesigner;

import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.material.RenderState.BlendMode;
import com.jme3.math.ColorRGBA;
import com.jme3.math.FastMath;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.shape.Quad;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.IdentityHashMap;

// creates, draws, and updates every oil patch and flame. a trail tracks a robot, while a mud basin fills a connected area.
final class FireShooterSystem {
    // the oil has an ignition delay. the other timers control how long a basin burns and how quickly direct fire can hit again.
    private static final float OIL_TIME = 0.4f;
    private static final float BASIN_FIRE_TIME = 2f;
    private static final float DAMAGE_INTERVAL = 0.45f;
    private static final float HALF_TRAIL_WIDTH = 5f;
    private static final float TILE_SIZE = TileMap.TILE_SIZE;
    private static final Quad FIRE_QUAD = new Quad(1f, 1f);

    private final TileMap map;
    private final TowerBoard board;
    private final AssetManager assets;
    private final Node effects = new Node("Oil and fire");
    private final ArrayList<Burn> burns = new ArrayList<>();
    // count the fires covering each tile. a tile becomes buildable again when its count reaches zero.
    private final int[][] burningBasins;
    private final Geometry burnMarker;

    // set up the grid for burning ground
    FireShooterSystem(TileMap map, TowerBoard board, AssetManager assets, Node world) {
        this.map = map;
        this.board = board;
        this.assets = assets;
        burningBasins = new int[map.height()][map.width()];
        world.attachChild(effects);
        Material ember = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        ember.setColor("Color", new ColorRGBA(1f, 0.44f, 0.06f, 1f));
        burnMarker = new Geometry("Burning robot", FIRE_QUAD);
        burnMarker.setMaterial(ember);
        burnMarker.setLocalScale(4f, 4f, 1f);
        burnMarker.rotate(0f, 0f, FastMath.QUARTER_PI);
        burnMarker.setLocalTranslation(0f, 5f, 0.1f);
    }

    // the shop checks whether fire currently covers the target tile.
    boolean blocksPlacement(TileMap.Cell cell) {
        return burningBasins[cell.row()][cell.column()] > 0;
    }

    // choose the nearest robot in range that can take fire damage
    Spatial findTarget(FireShooterTower tower, Node enemies, float range, boolean lowGround) {
        Vector3f origin = tower.getLocalTranslation();
        if (lowGround && blocksPlacement(map.cellAtWorld(origin.x, origin.y))) {
            return null;
        }

        Spatial target = null;
        float best = range * range;
        for (Spatial enemy : enemies.getChildren()) {
            if (((EnemyUnit) enemy).isFireproof()) {
                continue;
            }
            float distance = distanceSquared(enemy.getLocalTranslation(), origin);
            if (distance <= best) {
                best = distance;
                target = enemy;
            }
        }
        return target;
    }

    private static float distanceSquared(Vector3f point, Vector3f origin) {
        float dx = point.x - origin.x;
        float dy = point.y - origin.y;
        return dx * dx + dy * dy;
    }

    // choose a fixed group of tile patches for a basin or one movable trail for an ordinary attack.
    Burn layOil(FireShooterTower tower, Spatial target, Tile tile) {
        Vector3f origin = tower.getLocalTranslation();
        Burn burn = new Burn(tower, tile, target);
        if (burn.basin) {
            makeBasin(burn, map.cellAtWorld(origin.x, origin.y));
        } else {
            Patch trail = new Patch(origin.x, origin.y, false);
            burn.patches.add(trail);
            aimTrail(burn, tower.fireRange());
        }
        burns.add(burn);
        return burn;
    }

    // keep chasing the same robot while it is in range. switch to another if it escapes (skill issue) or is destroyed.
    private boolean trackTarget(Burn burn, Node enemies) {
        if (burn.source.getParent() == null) {
            return false;
        }
        float range = burn.source.fireRange();
        Vector3f origin = burn.source.getLocalTranslation();
        if (burn.target == null || burn.target.getParent() != enemies
                || distanceSquared(burn.target.getLocalTranslation(), origin) > range * range) {
            burn.target = findTarget(burn.source, enemies, range, false);
        }
        if (burn.target == null) {
            return false;
        }

        burn.updateStrength();
        aimTrail(burn, range);
        return true;
    }

    // turn the flame toward the target. upraded towers make the strip wider
    private void aimTrail(Burn burn, float range) {
        float width = HALF_TRAIL_WIDTH * switch (burn.source.tier()) {
            case 2 -> 2.7f;
            case 3 -> 3.5f;
            default -> 2f;
        };
        burn.patches.getFirst().aimAt(burn.target.getLocalTranslation(), range, width);
    }

    // spread oil from tile to neighboring mud tile. it can reach an adjacent path, but it cannot spread farther through the path.
    private void makeBasin(Burn burn, TileMap.Cell source) {
        // only dirt connects one part of the basin to another. paths touch fire but do not spread it
        int[][] neighbors = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        boolean[][] visited = new boolean[map.height()][map.width()];
        // a queue holds places still to visit. the visited grid keeps the same tile from getting added twice.
        ArrayDeque<TileMap.Cell> queue = new ArrayDeque<>();
        queue.add(source);
        visited[source.row()][source.column()] = true;
        while (!queue.isEmpty()) {
            TileMap.Cell cell = queue.remove();
            Tile tile = map.tileAt(cell.column(), cell.row());
            Patch patch = new Patch(cell.column() * TILE_SIZE, map.worldY(cell.row()), true);
            burn.patches.add(patch);
            if (tile.isPath()) {
                continue;
            }
            burn.basinCells.add(cell);
            for (int[] step : neighbors) {
                int column = cell.column() + step[0];
                int row = cell.row() + step[1];
                Tile neighbor = map.tileAt(column, row);
                if ((neighbor.isLowGround() || neighbor == Tile.PATH) && !visited[row][column]) {
                    visited[row][column] = true;
                    queue.add(new TileMap.Cell(column, row));
                }
            }
        }
    }

    // advance existing burns on the robots, then update the oil and flames that are still on the map.
    void update(float seconds, Node enemies) {
        // burn timers follow the robots, even after the basin goes out
        for (int i = enemies.getQuantity() - 1; i >= 0; i--) {
            ((EnemyUnit) enemies.getChild(i)).updateBasinBurn(seconds);
        }
        for (int i = burns.size() - 1; i >= 0; i--) {
            Burn burn = burns.get(i);
            burn.time += seconds;
            if (!burn.basin && !trackTarget(burn, enemies)) {
                end(burn);
                burns.remove(i);
                continue;
            }
            // oil turns into fire only after its ignition timer has elapsed.
            if (!burn.lit) {
                if (burn.time < OIL_TIME) {
                    continue;
                }
                ignite(burn);
            }

            // basin fires have a time limit. a movable trail stops when its tower loses all eligible targets.
            if (burn.basin && burn.time >= OIL_TIME + BASIN_FIRE_TIME) {
                end(burn);
                burns.remove(i);
                continue;
            }
            for (Patch patch : burn.patches) {
                patch.flameColor.g = 0.38f + 0.12f * (float) Math.sin(burn.time * 25f + patch.x);
                patch.visual.getMaterial().setColor("Color", patch.flameColor);
                if (burn.surge && patch.surgeCore == null) {
                    patch.visual.setName("Fire surge");
                    patch.addSurgeCore();
                }
                patch.animateSurge(burn.time);
                affectEnemies(patch, burn, enemies);
            }
            // aim at the next robot immediately, then apply its damage on the next update
            if (!burn.basin && burn.target.getParent() != enemies) {
                if (trackTarget(burn, enemies)) {
                    burn.patches.getFirst().animateSurge(burn.time);
                } else {
                    end(burn);
                    burns.remove(i);
                }
            }
        }
    }

    // start drawing flames, play the sound, and mark basin tiles as unavailable for new towers.
    private void ignite(Burn burn) {
        burn.lit = true;
        burn.updateStrength();
        if (board != null) {
            board.playIgnition();
        }
        for (Patch patch : burn.patches) {
            patch.visual.setName(burn.surge ? "Fire surge" : "Fire");
            patch.visual.getMaterial().setColor("Color", new ColorRGBA(1f, 0.37f, 0.04f, 0.78f));
        }
        for (TileMap.Cell cell : burn.basinCells) {
            burningBasins[cell.row()][cell.column()]++;
        }
    }

    // a basin starts a burn that can follow the robot. a trail deals damage on contact and waits between repeated hits.
    private void affectEnemies(Patch patch, Burn burn, Node enemies) {
        // work backwards because a robot can leave the node when it takes damage
        for (int i = enemies.getQuantity() - 1; i >= 0; i--) {
            EnemyUnit enemy = (EnemyUnit) enemies.getChild(i);
            if (enemy.isFireproof() || !patch.touches(enemy)) {
                continue;
            }
            if (burn.basin) {
                enemy.igniteFromBasin(burn.basinDamage, burnMarker);
            } else if (burn.time >= burn.nextDamageTime.getOrDefault(enemy, 0f)) {
                enemy.takeDamage(burn.damage);
                if (enemy.getParent() == enemies) {
                    burn.nextDamageTime.put(enemy, burn.time + DAMAGE_INTERVAL);
                } else {
                    burn.nextDamageTime.remove(enemy);
                }
            }
        }
    }

    private void end(Burn burn) {
        for (Patch patch : burn.patches) {
            patch.remove();
        }
        if (burn.lit) {
            for (TileMap.Cell cell : burn.basinCells) {
                burningBasins[cell.row()][cell.column()]--;
            }
        }
        burn.active = false;
    }

    // one firing cycle remembers its tower, its target or basin, and the time until each target can take another hit.
    static final class Burn {
        private final FireShooterTower source;
        private final boolean basin;
        private final Tile terrain;
        private boolean surge;
        private double damage;
        private int basinDamage;
        private final ArrayList<Patch> patches = new ArrayList<>();
        private final ArrayList<TileMap.Cell> basinCells = new ArrayList<>();
        private final IdentityHashMap<EnemyUnit, Float> nextDamageTime = new IdentityHashMap<>();
        private Spatial target;
        private float time;
        private boolean lit;
        private boolean active = true;

        Burn(FireShooterTower source, Tile terrain, Spatial target) {
            this.source = source;
            this.terrain = terrain;
            this.target = target;
            basin = terrain.isLowGround();
            updateStrength();
        }

        // basin damage is damage per tick. a trail uses the usual tower damage and the hill bonus when applicable.
        void updateStrength() {
            surge = source.tier() == 3;
            if (basin) {
                basinDamage = switch (source.tier()) {
                    case 2 -> 3;
                    case 3 -> 4;
                    default -> 1;
                };
            } else {
                damage = source.baseDamage() * (terrain.isHill() ? Cannonball.HILL_DAMAGE_MULTIPLIER : 1.0);
            }
        }

        boolean active() {
            return active;
        }
    }

    // one drawn patch of oil or flame. it also knows the shape used to test contact with a robot.
    private final class Patch {
        private final Geometry visual;
        private Geometry surgeCore;
        private final ColorRGBA coreColor = new ColorRGBA(1f, 0.8f, 0.18f, 0.85f);
        private final ColorRGBA flameColor = new ColorRGBA(1f, 0.37f, 0.04f, 0.78f);
        private final float x;
        private final float y;
        private float length = TILE_SIZE;
        private float width = TILE_SIZE;
        private float cos = 1f;
        private float sin;
        private final Quaternion rotation = new Quaternion();
        private final boolean tilePatch;

        Patch(float x, float y, boolean tilePatch) {
            this.x = x;
            this.y = y;
            this.tilePatch = tilePatch;

            Material material = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
            material.setColor("Color", new ColorRGBA(0.19f, 0.15f, 0.06f, 0.82f));
            material.getAdditionalRenderState().setBlendMode(BlendMode.Alpha);
            material.getAdditionalRenderState().setDepthWrite(false);
            visual = new Geometry("Oil", FIRE_QUAD);
            visual.setMaterial(material);
            visual.setQueueBucket(RenderQueue.Bucket.Translucent);
            visual.setLocalTranslation(x, y, 1.2f);
            visual.setLocalScale(length, width, 1f);
            effects.attachChild(visual);
        }

        // turn the long edge to face the target and move it so the tower sits at the center of the near edge.
        void aimAt(Vector3f target, float range, float trailWidth) {
            length = range;
            width = trailWidth;
            float angle = (float) Math.atan2(target.y - y, target.x - x);
            cos = (float) Math.cos(angle);
            sin = (float) Math.sin(angle);
            rotation.fromAngleNormalAxis(angle, Vector3f.UNIT_Z);
            visual.setLocalRotation(rotation);
            visual.setLocalScale(length, width, 1f);
            // center the flame on the line from the tower to the target
            visual.setLocalTranslation(x + sin * width / 2f, y - cos * width / 2f, 1.2f);
        }

        void addSurgeCore() {
            Material material = visual.getMaterial().clone();
            material.setColor("Color", coreColor);
            surgeCore = new Geometry("Fire surge core", FIRE_QUAD);
            surgeCore.setMaterial(material);
            surgeCore.setQueueBucket(RenderQueue.Bucket.Translucent);
            effects.attachChild(surgeCore);
        }

        void animateSurge(float time) {
            if (surgeCore != null) {
                float flicker = (float) Math.sin(time * 33f + x + y);
                Vector3f corner = visual.getLocalTranslation();
                surgeCore.setLocalRotation(visual.getLocalRotation());
                surgeCore.setLocalTranslation(corner.x + cos * length * 0.05f - sin * width * 0.29f,
                        corner.y + sin * length * 0.05f + cos * width * 0.29f, corner.z + 0.015f);
                surgeCore.setLocalScale(length * 0.9f, width * 0.42f * (1f + 0.22f * flicker), 1f);
                coreColor.a = 0.72f + 0.19f * flicker;
                surgeCore.getMaterial().setColor("Color", coreColor);
            }
        }

        void remove() {
            visual.removeFromParent();
            if (surgeCore != null) {
                surgeCore.removeFromParent();
            }
        }

        // a stationary tile uses a straight box check. for an angled trail, compare both shapes along their edges.
        boolean touches(EnemyUnit enemy) {
            Vector3f position = enemy.getLocalTranslation();
            EnemyUnit.Hitbox box = enemy.hitbox();
            float dx = position.x - x;
            float dy = position.y + box.yOffset() - y;
            float halfWidth = width / 2f;
            float halfLength = length / 2f;
            float along = dx * cos + dy * sin;
            float across = -dx * sin + dy * cos;
            if (tilePatch) {
                return along + box.halfWidth() >= 0f && along - box.halfWidth() < length
                        && across + box.halfHeight() >= 0f && across - box.halfHeight() < width;
            }

            // compare the two rectangles along the trailss axises and the mapss axises
            float absCos = Math.abs(cos);
            float absSin = Math.abs(sin);
            return Math.abs(along - halfLength) <= halfLength + box.halfWidth() * absCos + box.halfHeight() * absSin
                    && Math.abs(across) <= halfWidth + box.halfWidth() * absSin + box.halfHeight() * absCos
                    && Math.abs(dx - halfLength * cos) <= box.halfWidth() + halfLength * absCos + halfWidth * absSin
                    && Math.abs(dy - halfLength * sin) <= box.halfHeight() + halfLength * absSin + halfWidth * absCos;
        }
    }
}
