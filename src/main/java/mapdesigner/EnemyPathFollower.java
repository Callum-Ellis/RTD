package mapdesigner;

import com.jme3.renderer.RenderManager;
import com.jme3.renderer.ViewPort;
import com.jme3.scene.Spatial;
import com.jme3.scene.control.AbstractControl;

// moves one object along an already validated route.
public final class EnemyPathFollower extends AbstractControl {
    private static final float MUD_SPEED_MULTIPLIER = 0.5f;

    private final EnemyPath path;
    private final Runnable onExit;
    private float tilesPerSecond;
    private float mudSlowTimeLeft;
    private float stunTimeLeft;
    private double stunDamageMultiplier;
    // remember the next turn and how far this object has traveled since the previous turn.
    private int nextPoint = 1;
    private double distanceAlongSegment;
    private boolean reachedExit;

    // take the route, speed in tiles per second, and action to run when the enemy reaches the exit.
    public EnemyPathFollower(EnemyPath path, float tilesPerSecond, Runnable onExit) {
        this.path = path;
        this.onExit = onExit;
        setSpeed(tilesPerSecond);
    }

    // screen positions are recalced from speed on each update. reject speeds that cannot move an enemy forward (my need to add override later)
    public void setSpeed(float tilesPerSecond) {
        if (!Float.isFinite(tilesPerSecond) || tilesPerSecond <= 0f) {
            throw new IllegalArgumentException("Enemy speed must be a positive number of tiles per second");
        }
        this.tilesPerSecond = tilesPerSecond;
    }

    // another mud hit can refresh the slowdown but a shorter effect cannot cut it short.
    void applyMudSlow(float seconds) {
        mudSlowTimeLeft = Math.max(mudSlowTimeLeft, seconds);
    }

    // a robot is stunned for as long as there is time left on the timer.
    boolean isStunned() {
        return stunTimeLeft > 0f;
    }

    // store both parts of the attack buoy effect(tm): the stop in movement and the extra damage the robot takes.
    void stun(float seconds, double damageMultiplier) {
        stunTimeLeft = seconds;
        stunDamageMultiplier = damageMultiplier;
    }

    // once the stun expires, the multiplier returns to one, which leaves damage at its normal amount.
    double stunnedDamageMultiplier() {
        return isStunned() ? stunDamageMultiplier : 1.0;
    }

    void resumeFrom(EnemyPathFollower previous) {
        // copy the route segment too, a split on the loop keeps the right lap
        nextPoint = previous.nextPoint;
        distanceAlongSegment = previous.distanceAlongSegment;
        placeOnSegment(path.point(nextPoint - 1), path.point(nextPoint));
    }

    // the engine gives the control its game object when it is attached. place that object at its current route position.
    @Override
    public void setSpatial(Spatial spatial) {
        super.setSpatial(spatial);
        if (spatial != null && !reachedExit) {
            placeOnSegment(path.point(nextPoint - 1), path.point(nextPoint));
        }
    }

    // advance using the elapsed time. stun takes away movement time and any mud overlap uses half speed.
    @Override
    protected void controlUpdate(float tpf) {
        if (reachedExit || tpf <= 0f) {
            return;
        }

        // if the mud wears off mid-frame, use full speed for the remaining time
        double slowedTime = Math.min(tpf, mudSlowTimeLeft);
        mudSlowTimeLeft -= (float) slowedTime;
        double stoppedTime = Math.min(tpf, stunTimeLeft);
        stunTimeLeft -= (float) stoppedTime;
        double movingTime = tpf - stoppedTime;
        double slowedMovement = Math.max(0, slowedTime - stoppedTime);
        double travelTime = movingTime - slowedMovement + slowedMovement * MUD_SPEED_MULTIPLIER;

        // use any distance left over after a turn on the next segment
        double distanceLeft = travelTime * tilesPerSecond * TileMap.TILE_SIZE;
        while (distanceLeft > 0 && nextPoint < path.size()) {
            EnemyPath.Point start = path.point(nextPoint - 1);
            EnemyPath.Point end = path.point(nextPoint);
            double distanceToTurn = length(start, end) - distanceAlongSegment;
            if (distanceLeft < distanceToTurn) {
                distanceAlongSegment += distanceLeft;
                placeOnSegment(start, end);
                return;
            }

            placeAt(end.x, end.y);
            distanceLeft -= distanceToTurn;
            distanceAlongSegment = 0;
            nextPoint++;
        }

        // reaching the last point removes the enemy and triggers the escape penalty once.
        if (nextPoint == path.size()) {
            reachedExit = true;
            spatial.removeFromParent();
            onExit.run();
        }
    }

    // find the fraction of the current segment already traveled and use it to place the sprite between the two turns.
    private void placeOnSegment(EnemyPath.Point start, EnemyPath.Point end) {
        double progress = distanceAlongSegment / length(start, end);
        float x = (float) (start.x + (end.x - start.x) * progress);
        float y = (float) (start.y + (end.y - start.y) * progress);
        placeAt(x, y);
    }

    // segments go straight across a row or column, so adding the two axis diffs gives the segment length.
    private static float length(EnemyPath.Point start, EnemyPath.Point end) {
        return Math.abs(end.x - start.x) + Math.abs(end.y - start.y);
    }

    // change the horizontal and vertical position while keeping drawing layer.
    private void placeAt(float x, float y) {
        spatial.setLocalTranslation(x, y, spatial.getLocalTranslation().z);
    }

    @Override
    protected void controlRender(RenderManager renderManager, ViewPort viewPort) {
    }
}
