package mapdesigner;

import com.jme3.scene.Geometry;
import com.jme3.scene.Node;


final class EnemyUnit extends Node {
    private static final double HEALTH_EPSILON = 0.000000001;
    private final Runnable onDefeat;
    // the collision rectangle uses half its width and height measured from the center
    record Hitbox(float halfWidth, float halfHeight, float yOffset) {
        static final Hitbox POINT = new Hitbox(0f, 0f, 0f);
    }

    private final Hitbox hitbox;
    private final boolean fireproof;
    private final boolean roomba;
    private double health;
    private int burnDamage;
    private int burnTicksLeft;
    private double secondsUntilBurnTick;
    private Geometry burnMarker;

    // a constructor prepares a new object. this one makes a healthy, wealthy, vivacious little robot and stores the action to run when it is defeated.
    EnemyUnit(double health, Runnable onDefeat, Hitbox hitbox, boolean fireproof, boolean roomba) {
        super("Enemy");
        if (health < 1) {
            throw new IllegalArgumentException("Enemy health must be positive");
        }
        this.health = health;
        this.onDefeat = onDefeat;
        this.hitbox = hitbox;
        this.fireproof = fireproof;
        this.roomba = roomba;
    }

    // attacks read this shape to check whether they touched the robot.
    Hitbox hitbox() {
        return hitbox;
    }

    // the electric arcs affect regular Roombas, including the fireproof red ones.
    boolean isRoomba() {
        return roomba;
    }

    // the fire system uses this flag to skip robots that cannot burn.
    boolean isFireproof() {
        return fireproof;
    }


    void igniteFromBasin(int damage, Geometry markerTemplate) {

        if (damage < burnDamage) {
            return;
        }
        if (burnTicksLeft == 0) {
            secondsUntilBurnTick = 1;
            burnMarker = markerTemplate.clone(false);
            attachChild(burnMarker);
        }
        burnDamage = damage;
        burnTicksLeft = 2;
    }

    // count down to each damage tick. this runs even when a burning robot has left the lowland/fireland
    void updateBasinBurn(float seconds) {
        if (burnTicksLeft == 0) {
            return;
        }
        secondsUntilBurnTick -= seconds;

        while (burnTicksLeft > 0 && secondsUntilBurnTick <= 0) {
            secondsUntilBurnTick += 1;
            burnTicksLeft--;
            takeDamage(burnDamage);
            if (getParent() == null || burnTicksLeft == 0) {
                burnTicksLeft = 0;
                burnDamage = 0;
                burnMarker.removeFromParent();
                burnMarker = null;
            }
        }
    }

    // apply any stun bonus, then subtract the damage. pay the reward only when the defeated robot is first removed.
    void takeDamage(double damage) {
        if (roomba) {
            EnemyPathFollower movement = getControl(EnemyPathFollower.class);
            if (movement != null) {
                damage *= movement.stunnedDamageMultiplier();
            }
        }
        health -= damage;
        // treat tiny rounding differences from fractional damage as zero
        if (health <= HEALTH_EPSILON && removeFromParent()) {
            onDefeat.run();
        }
    }
}
