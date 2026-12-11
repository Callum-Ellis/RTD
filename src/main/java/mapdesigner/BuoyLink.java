package mapdesigner;

import com.jme3.material.Material;
import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;

import java.util.ArrayList;
import java.util.HashSet;

// represents one electric arc between two buoys. it tracks which Roombas it caught and when it can fire again.
final class BuoyLink extends Node {
    // stun length and recharge length are separate. a stunned robot may still be stopped when the line respawns
    private static final float STUN_SECONDS = 1.5f;
    private static final float COOLDOWN_SECONDS = 1f;
    private static final int UPGRADED_SHOCK_DAMAGE = 4;
    private static final float WIDTH = 2f;
    private static final int SEGMENTS = 6;

    private final AttackBuoy first;
    private final AttackBuoy second;
    private final Vector3f[] points = new Vector3f[SEGMENTS + 1];
    private final ArrayList<EnemyUnit> stunned = new ArrayList<>(AttackBuoy.BASE_STUN_LIMIT);
    // A robot must leave this arc before it can be shocked by it again.
    private final HashSet<EnemyUnit> shockedOnContact = new HashSet<>();
    private final LightningArc lightning;
    private float cooldown;

    // build a zigzag between the two towers. the collision line stays mostly stable while the artwork flickers/switches quickly around it.
    BuoyLink(AttackBuoy first, AttackBuoy second, Material activeMaterial) {
        super("Electric arc");
        this.first = first;
        this.second = second;

        Vector3f start = first.getLocalTranslation();
        Vector3f end = second.getLocalTranslation();
        Vector3f across = new Vector3f(start.y - end.y, end.x - start.x, 0f).normalizeLocal();
        for (int i = 0; i <= SEGMENTS; i++) {
            float progress = i / (float) SEGMENTS;
            Vector3f point = new Vector3f().interpolateLocal(start, end, progress);
            if (i > 0 && i < SEGMENTS) {
                point.addLocal(across.mult(i % 2 == 0 ? 2.25f : -2.25f));
            }
            points[i] = point;
        }

        lightning = new LightningArc(start, end, activeMaterial);
        attachChild(lightning);
    }

    // use the tower objects themselves to decide whether this link should vanish when one is removed.
    boolean connects(AttackBuoy buoy) {
        return first == buoy || second == buoy;
    }

    // discard finished stuns, then shock only as many new robots as the available places allow.
    void shockRobots(float seconds, Node enemies) {
        cooldown = Math.max(0f, cooldown - seconds);
        int stunLimit = Math.max(first.stunLimit(), second.stunLimit());
        // either endpoint can grant the tier-two damage, extra vulnerability, and higher target limit for the pair.
        //means you only have to upgrade one buoy for effects
        boolean upgraded = stunLimit == AttackBuoy.UPGRADED_STUN_LIMIT;
        stunned.removeIf(robot -> robot.getParent() != enemies || !movement(robot).isStunned());
        shockedOnContact.removeIf(robot -> robot.getParent() != enemies || !touches(robot));
        if (cooldown == 0f && stunned.size() < stunLimit) {
            int before = stunned.size();
            for (Spatial target : enemies.getChildren()) {
                EnemyUnit robot = (EnemyUnit) target;
                // consider only regular Roombas that touch the arc and have not already been stunned for this crossing.
                if (robot.isRoomba() && !movement(robot).isStunned()
                        && !shockedOnContact.contains(robot) && touches(robot)) {
                    // apply four damage first so the shock itself does not get the bonus it is about to apply
                    if (upgraded) {
                        robot.takeDamage(UPGRADED_SHOCK_DAMAGE);
                    }
                    movement(robot).stun(STUN_SECONDS, upgraded ? 1.50 : 1.30);
                    stunned.add(robot);
                    shockedOnContact.add(robot);
                    if (stunned.size() == stunLimit) {
                        break;
                    }
                }
            }
            if (stunned.size() > before) {
                cooldown = COOLDOWN_SECONDS;
            }
        }

        // show and animate a ready arc. it is hidden while cooling down
        if (cooldown == 0f) {
            lightning.flicker(seconds);
            setCullHint(CullHint.Inherit);
        } else {
            setCullHint(CullHint.Always);
        }
    }

    // the robot's movement control holds its stun timer and damage multiplier.
    private static EnemyPathFollower movement(EnemyUnit robot) {
        return robot.getControl(EnemyPathFollower.class);
    }

    // check the robot's body against all segments of the bolt.
    private boolean touches(EnemyUnit robot) {
        Vector3f position = robot.getLocalTranslation();
        EnemyUnit.Hitbox hitbox = robot.hitbox();
        float x = position.x;
        float y = position.y + hitbox.yOffset();
        float halfWidth = hitbox.halfWidth() + WIDTH / 2f;
        float halfHeight = hitbox.halfHeight() + WIDTH / 2f;
        for (int i = 0; i < SEGMENTS; i++) {
            Vector3f a = points[i];
            Vector3f b = points[i + 1];
            if (x + halfWidth < Math.min(a.x, b.x) || x - halfWidth > Math.max(a.x, b.x)
                    || y + halfHeight < Math.min(a.y, b.y) || y - halfHeight > Math.max(a.y, b.y)) {
                continue;
            }

            float dx = b.x - a.x;
            float dy = b.y - a.y;
            if (Math.abs(dx * (y - a.y) - dy * (x - a.x))
                    <= Math.abs(dx) * halfHeight + Math.abs(dy) * halfWidth) {
                return true;
            }
        }
        return false;
    }
}
