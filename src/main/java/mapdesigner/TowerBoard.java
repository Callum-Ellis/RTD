package mapdesigner;

import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;

import java.util.ArrayList;

// the grid decides which tiles are occupied, and the node draws the towers
final class TowerBoard {
    // build and upgrade prices are here so the shop and the actual purchase charge the same amount.
    private static final int CANNONBALL_COST = 150;
    private static final int CANNONBALL_UPGRADE_COST = 250;
    private static final int FIRE_SHOOTER_COST = 300;
    private static final int FIRE_SHOOTER_UPGRADE_COST = 550;
    private static final int CANNONBALL_TIER_THREE_COST = 565;
    private static final int FIRE_TIER_THREE_COST = 1240;
    // these are the three tower choices
    enum Type { CANNONBALL, FIRE, BUOY }

    private static final int BUOY_COST = 240;
    private static final int BUOY_UPGRADE_COST = 320;
    private static final int SELL_PERCENT = 60;

    // only the cannon's base price varies with difficulty.
    int buildCost(Type type) {
        return switch (type) {
            case CANNONBALL -> difficulty.price(CANNONBALL_COST);
            case FIRE -> FIRE_SHOOTER_COST;
            case BUOY -> BUOY_COST;
        };
    }

    // a tower pays for the next tier each time it upgrades.
    int upgradeCost(CannonballTower tower) {
        return priceForTier(tower, tower.tier() + 1);
    }

    // look up the price by tower family and the tier being bought.
    private int priceForTier(CannonballTower tower, int tier) {
        if (tower instanceof AttackBuoy) {
            return BUOY_UPGRADE_COST;
        }
        boolean fire = tower instanceof FireShooterTower;
        if (tier == 3) {
            return fire ? FIRE_TIER_THREE_COST : difficulty.price(CANNONBALL_TIER_THREE_COST);
        }
        return fire ? FIRE_SHOOTER_UPGRADE_COST : difficulty.price(CANNONBALL_UPGRADE_COST);
    }

    private final Difficulty difficulty;
    private final TileMap map;
    // this second grid stores one tower per occupied tile. seperate from tile grid
    private final CannonballTower[][] towers;
    private final Node towerSprites = new Node("Towers");
    private final Material towerMaterial;
    private final Material upgradedMaterial;
    private int money;
    private Material fireMaterial;
    private Material upgradedFireMaterial;
    private Material tierThreeCannonballMaterial;
    private Material tierThreeFireMaterial;
    private FireShooterSystem fire;
    private Material buoyMaterial;
    private Material upgradedBuoyMaterial;
    private Material activeArc;
    // keep the drawn arcs together
    private final Node electricity = new Node("Buoy electricity");
    private final ArrayList<AttackBuoy> buoys = new ArrayList<>();
    private final ArrayList<BuoyLink> links = new ArrayList<>();

    void enableBuoys(AssetManager assets, Material material) {
        buoyMaterial = material;
        upgradedBuoyMaterial = material.clone();
        upgradedBuoyMaterial.setColor("Color", new ColorRGBA(0.65f, 0.90f, 1f, 1f));
        activeArc = LightningArc.createMaterial(assets);
    }

    Material buoyMaterial() {
        return buoyMaterial;
    }
    private GameAudio audio;


    void setAudio(GameAudio audio) {
        this.audio = audio;
    }

    // the fire system calls this when oil becomes flame (FIYAHHH!!)
    void playIgnition() {
        if (audio != null) {
            audio.playFire();
        }
    }

    // create the system that owns the fire effects
    void enableFire(AssetManager assets, Node world, Material baseFireMaterial, Material tierTwoFireMaterial,
                    Material tierThreeFireMaterial) {
        fire = new FireShooterSystem(map, this, assets, world);
        fireMaterial = baseFireMaterial;
        upgradedFireMaterial = tierTwoFireMaterial;
        tierThreeCannonballMaterial = upgradedMaterial.clone();
        tierThreeCannonballMaterial.setColor("Color", new ColorRGBA(0.40f, 0.82f, 1f, 1f));
        this.tierThreeFireMaterial = tierThreeFireMaterial;
    }

    // the shop uses the first fire tower image on its card/pfp
    Material fireMaterial() {
        return fireMaterial;
    }

    // advance all oil patches, flames, burns and fire timers.
    void updateFire(float seconds, Node enemies) {
        fire.update(seconds, enemies);
    }

    // create the empty tower grid. starting gold covers one cannon on the selected difficulty.
    TowerBoard(TileMap map, Node world, Material towerMaterial, Material upgradedMaterial, Difficulty difficulty) {
        this.map = map;
        this.towerMaterial = towerMaterial;
        this.upgradedMaterial = upgradedMaterial;
        this.difficulty = difficulty;
        money = buildCost(Type.CANNONBALL);
        towers = new CannonballTower[map.height()][map.width()];
        world.attachChild(towerSprites);
        world.attachChild(electricity);
    }

    // the shop and HUD read the current gold balance
    int money() {
        return money;
    }

    // add kill rewards or round bonuses to the balance
    void addGold(int amount) {
        money += amount;
    }

    // look up a placed tower by column and row. a missing spot returns null.
    CannonballTower towerAt(TileMap.Cell cell) {
        if (cell == null || !map.contains(cell.column(), cell.row())) {
            return null;
        }
        return towers[cell.row()][cell.column()];
    }

    // return the first reason a tower cannot be placed. an empty message means the spot is valid.
    String placementProblem(TileMap.Cell cell, Type type) {
        if (cell == null || !map.contains(cell.column(), cell.row())) {
            return "Drop on the map";
        }
        if (fire != null && fire.blocksPlacement(cell)) {
            return "Basin on fire";
        }
        // check the terrain and existing tower before checking the price.
        Tile tile = map.tileAt(cell.column(), cell.row());
        if (type == Type.BUOY && tile != Tile.WATER) {
            return "Buoys need water";
        }
        if (tile.isPath()) {
            return "Path blocked";
        }
        if (tile == Tile.EMPTY) {
            return "Empty tile";
        }
        if (towerAt(cell) != null) {
            return "Tile occupied";
        }
        int cost = buildCost(type);
        if (money < cost) {
            return "Need $" + cost;
        }
        return "";
    }

    // use the same placement check as the preview before creating a tower and charging gold.
    String place(TileMap.Cell cell, Type type) {
        String problem = placementProblem(cell, type);
        if (!problem.isEmpty()) {
            return problem;
        }

        int row = cell.row();
        int column = cell.column();
        Tile terrain = map.tileAt(column, row);
        float x = map.centerX(column);
        float y = map.centerY(row);
        // each family has its own attack behavior, but all share the same tower grid and selection behavior.
        CannonballTower tower = switch (type) {
            case CANNONBALL -> new CannonballTower(towerMaterial, x, y, terrain, difficulty);
            case FIRE -> new FireShooterTower(fireMaterial, x, y, terrain, difficulty, fire);
            case BUOY -> new AttackBuoy(buoyMaterial, x, y, difficulty);
        };
        // a new buoy makes one link to each existing buoy close enough for its arc.
        if (tower instanceof AttackBuoy buoy) {
            for (AttackBuoy other : buoys) {
                if (other.getLocalTranslation().distanceSquared(buoy.getLocalTranslation())
                        <= AttackBuoy.RANGE * AttackBuoy.RANGE) {
                    BuoyLink link = new BuoyLink(other, buoy, activeArc);
                    links.add(link);
                    electricity.attachChild(link);
                }
            }
            buoys.add(buoy);
        }
        towerSprites.attachChild(tower);
        towers[row][column] = tower;
        money -= buildCost(type);
        return "";
    }

    boolean canUpgrade(CannonballTower tower) {
        return tower.tier() < (tower instanceof AttackBuoy ? 2 : 3);
    }

    // require an existing tower, an available tier, and enough gold before changing art and stats
    boolean upgrade(TileMap.Cell cell) {
        CannonballTower tower = towerAt(cell);
        if (tower == null || !canUpgrade(tower) || money < upgradeCost(tower)) {
            return false;
        }
        int cost = upgradeCost(tower);
        boolean fire = tower instanceof FireShooterTower;
        if (tower instanceof AttackBuoy) {
            tower.upgrade(upgradedBuoyMaterial);
        } else if (tower.tier() == 2) {
            tower.upgrade(fire ? tierThreeFireMaterial : tierThreeCannonballMaterial);
        } else {
            tower.upgrade(fire ? upgradedFireMaterial : upgradedMaterial);
        }
        money -= cost;
        return true;
    }

    // refund sixty percent of the original price plus all tiers already bought.
    int sellValue(CannonballTower tower) {
        int paid = tower instanceof AttackBuoy ? BUOY_COST
                : buildCost(tower instanceof FireShooterTower ? Type.FIRE : Type.CANNONBALL);
        for (int tier = 2; tier <= tower.tier(); tier++) {
            paid += priceForTier(tower, tier);
        }
        return paid * SELL_PERCENT / 100;
    }

    // remove the tower and return its refund to the player.
    boolean sell(TileMap.Cell cell) {
        CannonballTower tower = towerAt(cell);
        if (tower == null) {
            return false;
        }
        removeTower(cell);
        money += sellValue(tower);
        return true;
    }

    // clear both the tower and its grid spot. a removed buoy also takes its links with it.
    void removeTower(TileMap.Cell cell) {
        CannonballTower tower = towerAt(cell);
        if (tower != null) {
            tower.removeFromParent();
            towers[cell.row()][cell.column()] = null;
            if (tower instanceof AttackBuoy buoy) {
                buoys.remove(buoy);
                links.removeIf(link -> {
                    if (!link.connects(buoy)) {
                        return false;
                    }
                    link.removeFromParent();
                    return true;
                });
            }
        }
    }

    // each pair applies its own cooldown and checks for Roombas crossing its line.
    void updateBuoys(float seconds, Node enemies) {
        for (BuoyLink link : links) {
            link.shockRobots(seconds, enemies);
        }
    }

    // give each tower a chance to attack
    void updateFiring(float seconds, Node enemies, Node shots, Material cannonballMaterial) {
        int before = shots.getQuantity();
        for (Spatial sprite : towerSprites.getChildren()) {
            CannonballTower tower = (CannonballTower) sprite;
            tower.updateFiring(seconds, enemies, shots, cannonballMaterial);
        }
        if (audio != null && shots.getQuantity() > before) {
            audio.playCannon();
        }
    }
}
