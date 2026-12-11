package mapdesigner;

import java.util.Locale;

// keeps score and active play time for one run. gold is stored separately in TowerBoard.
final class RunStats {
    private double elapsed;
    private int score;
    private boolean practice;


    void advance(float seconds) {
        elapsed += seconds;
    }

    // each defeat adds ten leaderboard points.
    void defeatRobot() {
        score += 10;
    }

    // finishing a round adds a separate one-hundred-point bonus.
    void clearRound() {
        score += 100;
    }

    // mark the run if it used a debug shortcut, which keeps it off the leaderboard (no cheating! Oh wait, only I can access debug menu...)
    void markPractice() {
        practice = true;
    }

    boolean isPractice() {
        return practice;
    }

    int score() {
        return score;
    }

    int seconds() {
        return (int) elapsed;
    }

    // divide by sixty for minutes and take the remainder for seconds.
    static String clock(int seconds) {
        return String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60);
    }
}
