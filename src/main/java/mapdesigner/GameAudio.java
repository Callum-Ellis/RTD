package mapdesigner;

import com.jme3.asset.AssetManager;
import com.jme3.audio.AudioData;
import com.jme3.audio.AudioNode;

// loads and plays the game's sound effects. each AudioNode holds one sound and how loudly to play it.
final class GameAudio {
    private final AudioNode placement;
    private final AudioNode cannon;
    private final AudioNode fire;
    private final AudioNode victory;
    private final AudioNode defeat;
    private float cannonCooldown;
    private float fireCooldown;

    GameAudio(AssetManager assets) {
        placement = load(assets, "tower_placed", 0.48f);
        cannon = load(assets, "cannon_volley", 0.24f);
        fire = load(assets, "fire_ignite", 0.32f);
        victory = load(assets, "victory", 0.65f);
        defeat = load(assets, "game_over", 0.65f);
    }

    // load a short sound into memory and play it at a fixed volume across the map.
    private static AudioNode load(AssetManager assets, String name, float volume) {
        var sound = new AudioNode(assets, "audio/" + name + ".wav", AudioData.DataType.Buffer);
        sound.setPositional(false);
        sound.setReverbEnabled(false);
        sound.setVolume(volume);
        return sound;
    }

    // stops sound pile up.
    void update(float seconds) {
        cannonCooldown = Math.max(0f, cannonCooldown - seconds);
        fireCooldown = Math.max(0f, fireCooldown - seconds);
    }

    // play a short confirmation when a tower is successfully built.
    void playPlacement() {
        placement.playInstance();
    }

    // leave space between volley sounds when several towers fire together.
    void playCannon() {
        if (cannonCooldown == 0f) {
            cannonCooldown = 0.22f;
            cannon.playInstance();
        }
    }

    // use the same spacing idea for fire
    void playFire() {
        if (fireCooldown == 0f) {
            fireCooldown = 0.18f;
            fire.playInstance();
        }
    }

    // choose one sound for a victory and another for a defeat.
    void playResult(boolean won) {
        (won ? victory : defeat).play();
    }

    // stop any result sound and reset both timers when opening a new screen or starting over.
    void reset() {
        victory.stop();
        defeat.stop();
        cannonCooldown = 0f;
        fireCooldown = 0f;
    }
}
