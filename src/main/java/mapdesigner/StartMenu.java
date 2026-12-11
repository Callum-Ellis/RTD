package mapdesigner;

import com.jme3.asset.AssetManager;
import com.jme3.font.BitmapFont;
import com.jme3.font.BitmapText;
import com.jme3.math.ColorRGBA;
import com.jme3.scene.Node;

// choose a difficulty, choose a map, then start the run.
final class StartMenu extends Node {

    private enum Page { HOME, DIFFICULTY, MAP }

    private static final float WIDTH = 680f;
    private static final float HEIGHT = 460f;
    private static final float BUTTON_WIDTH = 320f;

    private final UiButton first;
    private final UiButton second;
    private final UiButton back;
    private final UiButton leaderboard;
    private final BitmapText prompt;
    private Page page;
    private Difficulty selectedDifficulty;
    private float screenScale = 1f;

    // create the title, background, and buttons once. the same two main buttons get new labels on later pages.
    StartMenu(AssetManager assets, BitmapFont display, BitmapFont body) {
        super("Start menu");
        panel(assets, "Menu edge", UiTheme.SLATE, 0f, -8f, 0, WIDTH, HEIGHT);
        panel(assets, "Menu surface", UiTheme.DEEP, 0f, 0f, 1, WIDTH, HEIGHT);
        UiTheme.center(UiTheme.label(this, display, "PROXIMITAS", UiTheme.WHITE), WIDTH / 2f, 411f, 94f, 6f);
        UiTheme.center(UiTheme.label(this, display, "ROBOT REVOLUTION", UiTheme.CORAL),
                WIDTH / 2f, 313f, 34f, 6f);
        prompt = UiTheme.label(this, body, "", UiTheme.WHITE);

        first = new UiButton(this, assets, display, "New Game", UiTheme.GOLD, UiTheme.GOLD_HOVER);
        second = new UiButton(this, assets, body, "Quit", UiTheme.CORAL, UiTheme.ORANGE);
        leaderboard = new UiButton(this, assets, body, "Leaderboard", UiTheme.ORANGE, UiTheme.WHITE);
        float buttonLeft = (WIDTH - BUTTON_WIDTH) / 2f;
        leaderboard.layout(buttonLeft, 104f, 8f, BUTTON_WIDTH, 52f, 18f);
        back = new UiButton(this, assets, body, "Back", UiTheme.CORAL, UiTheme.WHITE);
        back.layout(buttonLeft, 48f, 8f, BUTTON_WIDTH, 43f, 18f);
        show(Page.HOME);
    }

    // place one of the decorative background shapes.
    private void panel(AssetManager assets, String name, ColorRGBA color, float x, float y,
                       float layer, float width, float height) {
        UiTheme.place(UiTheme.panel(this, name, assets, color), x, y, layer, width, height);
    }

    // center the whole menu in the window, scaling it down if there is not enough room.
    void layout(float width, float height) {
        screenScale = Math.min(1.15f, Math.min(width / (WIDTH + 48f), height / (HEIGHT + 48f)));
        setLocalScale(screenScale, screenScale, 1f);
        setLocalTranslation((width - WIDTH * screenScale) / 2f, (height - HEIGHT * screenScale) / 2f, 0f);
    }

    // choose the labels and actions for the page being shown and lay the buttons out under the title.
    private void show(Page page) {
        this.page = page;
        switch (page) {
            case HOME -> {
                prompt.setText("");
                first.style("New Game", UiTheme.GOLD, UiTheme.GOLD_HOVER, true);
                second.style("Quit", UiTheme.CORAL, UiTheme.ORANGE, true);
            }
            case DIFFICULTY -> {
                prompt.setText("Choose a difficulty");
                first.style("Easy  /  40 rounds", UiTheme.GOLD, UiTheme.GOLD_HOVER, true);
                second.style("Hard  /  60 rounds", UiTheme.ORANGE, UiTheme.CORAL, true);
            }
            // show the selected difficulty above the two map buttons.
            case MAP -> {
                prompt.setText(selectedDifficulty == Difficulty.EASY ? "Choose a map  /  Easy" : "Choose a map  /  Hard");
                first.style(MapLayout.RIVER.name, UiTheme.GOLD, UiTheme.GOLD_HOVER, true);
                second.style(MapLayout.PONDS.name, UiTheme.ORANGE, UiTheme.CORAL, true);
            }
        }
        UiTheme.center(prompt, WIDTH / 2f, 260f, 18f, 6f);
        float buttonLeft = (WIDTH - BUTTON_WIDTH) / 2f;
        first.layout(buttonLeft, 170f, 8f, BUTTON_WIDTH, 60f, 25f);
        boolean home = page == Page.HOME;
        second.layout(buttonLeft, home ? 48f : 104f, 8f, BUTTON_WIDTH, home ? 43f : 52f, home ? 18f : 21f);
        back.setVisible(!home);
        leaderboard.setVisible(home);
    }

    // convert the pointer from window pixels into coordinates inside the centered menu.
    void updateHover(float x, float y) {
        float localX = (x - getLocalTranslation().x) / screenScale;
        float localY = (y - getLocalTranslation().y) / screenScale;
        first.hover(localX, localY);
        second.hover(localX, localY);
        if (page == Page.HOME) {
            leaderboard.hover(localX, localY);
        } else {
            back.hover(localX, localY);
        }
    }

    // use the current page to decide what the clicked button means. Back moves one step toward the title.
    void click(float x, float y, Main game) {
        float localX = (x - getLocalTranslation().x) / screenScale;
        float localY = (y - getLocalTranslation().y) / screenScale;
        boolean firstClicked = first.contains(localX, localY);
        boolean secondClicked = second.contains(localX, localY);
        switch (page) {
            case HOME -> {
                if (firstClicked) {
                    show(Page.DIFFICULTY);
                } else if (secondClicked) {
                    game.stop();
                } else if (leaderboard.contains(localX, localY)) {
                    game.showLeaderboard();
                }
            }
            case DIFFICULTY -> {
                if (firstClicked || secondClicked) {
                    selectedDifficulty = firstClicked ? Difficulty.EASY : Difficulty.HARD;
                    show(Page.MAP);
                } else if (back.contains(localX, localY)) {
                    show(Page.HOME);
                }
            }
            case MAP -> {
                if (firstClicked || secondClicked) {
                    MapLayout layout = firstClicked ? MapLayout.RIVER : MapLayout.PONDS;
                    game.startGame(selectedDifficulty, layout, true);
                } else if (back.contains(localX, localY)) {
                    show(Page.DIFFICULTY);
                }
            }
        }
    }
}
