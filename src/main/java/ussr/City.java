package ussr;

import net.minecraft.server.MinecraftServer;

/** Всё строительство через ванильные команды /fill и /setblock. Координаты относительно центра города. */
public class City {
    static final int[][] HOUSES = {{-16, 14}, {-3, 14}, {10, 14}, {-16, 29}, {-3, 29}, {10, 29}};

    final MinecraftServer server;
    final Data d;

    City(MinecraftServer server, Data d) { this.server = server; this.d = d; }

    void run(String cmd) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), cmd);
    }

    String at(int x, int y, int z) { return (d.ox + x) + " " + (d.oy + y) + " " + (d.oz + z); }

    void fill(int x1, int y1, int z1, int x2, int y2, int z2, String block) {
        run("fill " + at(x1, y1, z1) + " " + at(x2, y2, z2) + " " + block);
    }

    void set(int x, int y, int z, String block) { run("setblock " + at(x, y, z) + " " + block); }

    void sign(int x, int y, int z, String a, String b) { sign(x, y, z, a, b, 0); }

    void sign(int x, int y, int z, String a, String b, int rot) {
        set(x, y, z, "oak_sign[rotation=" + rot + "]{front_text:{messages:[\"" + a + "\",\"" + b + "\",\"\",\"\"]}}");
    }

    void build() {
        for (int y = 0; y <= 24; y += 3) fill(-45, y, -45, 45, Math.min(y + 2, 24), 45, "air");
        fill(-45, -3, -45, 45, -2, 45, "dirt");
        fill(-45, -1, -45, 45, -1, 45, "grass_block");
        fill(-2, -1, -14, 2, -1, 44, "stone_bricks");
        fill(-44, -1, 9, 44, -1, 11, "stone_bricks");
        kremlin();
        prison(-42, -26, -24, -6, "ГУЛАГ", "polished_deepslate");
        prison(-42, 16, -30, 28, "ТЮРЬМА", "stone_bricks");
        for (int i = 0; i < HOUSES.length; i++) house(i);
        cemetery();
        flag();
    }

    private void kremlin() {
        fill(-14, -1, -40, 14, -1, -14, "polished_andesite");
        fill(-14, 0, -40, 14, 5, -40, "bricks");
        fill(-14, 0, -14, 14, 5, -14, "bricks");
        fill(-14, 0, -40, -14, 5, -14, "bricks");
        fill(14, 0, -40, 14, 5, -14, "bricks");
        for (int x = -14; x <= 14; x += 2) { set(x, 6, -40, "bricks"); set(x, 6, -14, "bricks"); }
        tower(-14, -40, 11); tower(14, -40, 11); tower(-14, -14, 11); tower(14, -14, 11);
        tower(0, -14, 15);
        fill(-1, 0, -16, 1, 3, -12, "air");
        // дворец и трон
        fill(-8, 0, -36, 8, 7, -26, "red_terracotta hollow");
        fill(-9, 8, -37, 9, 8, -25, "green_terracotta");
        fill(-7, 0, -35, 7, 0, -27, "red_carpet");
        fill(-1, 0, -26, 1, 3, -26, "air");
        for (int x = -6; x <= 6; x += 4) fill(x, 2, -26, x, 4, -26, "glass");
        set(0, 0, -35, "gold_block"); set(0, 1, -35, "red_carpet");
        set(-4, 6, -31, "sea_lantern"); set(4, 6, -31, "sea_lantern");
        sign(2, 0, -12, "КРЕМЛЬ", "");
    }

    private void tower(int x, int z, int h) {
        fill(x - 2, 0, z - 2, x + 2, h, z + 2, "bricks hollow");
        fill(x - 2, h + 1, z - 2, x + 2, h + 1, z + 2, "green_terracotta");
        fill(x - 1, h + 2, z - 1, x + 1, h + 3, z + 1, "green_terracotta");
        fill(x, h + 4, z, x, h + 5, z, "gold_block");
        set(x, h + 6, z, "redstone_block");
    }

    private void prison(int x1, int z1, int x2, int z2, String name, String wall) {
        fill(x1, -1, z1, x2, -1, z2, wall);
        fill(x1, 0, z1, x2, 4, z1, wall);
        fill(x1, 0, z2, x2, 4, z2, wall);
        fill(x1, 0, z1, x1, 4, z2, wall);
        fill(x2, 0, z1, x2, 4, z2, wall);
        fill(x1, 5, z1, x2, 5, z2, "iron_bars");
        fill(x2, 1, z1 + 2, x2, 3, z2 - 2, "iron_bars");
        for (int x = x1 + 2; x < x2 - 1; x += 3) {
            fill(x, 0, z1 + 1, x, 0, z1 + 2, "hay_block");
            set(x, 0, z2 - 1, "lantern");
        }
        sign(x2 + 1, 0, (z1 + z2) / 2, name, "", 12);
    }

    private void house(int i) {
        int x = HOUSES[i][0], z = HOUSES[i][1];
        fill(x, -1, z, x + 7, -1, z + 7, "spruce_planks");
        fill(x, 0, z, x + 7, 3, z + 7, "oak_planks hollow");
        fill(x, -1, z, x + 7, -1, z + 7, "spruce_planks");
        fill(x + 1, 0, z + 1, x + 6, 0, z + 6, "air");
        fill(x, 4, z, x + 7, 4, z + 7, "spruce_planks");
        fill(x + 2, 1, z + 7, x + 2, 2, z + 7, "glass");
        fill(x + 5, 1, z + 7, x + 5, 2, z + 7, "glass");
        set(x + 3, 0, z, "oak_door[half=lower,facing=south] strict");
        set(x + 3, 1, z, "oak_door[half=upper,facing=south] strict");
        set(x + 1, 0, z + 6, "chest");
        set(x + 6, 0, z + 6, "crafting_table");
        set(x + 1, 2, z + 1, "torch");
        sign(x + 5, 0, z - 1, "Дом " + (i + 1), "100 рублей", 8);
    }

    private void cemetery() {
        fill(20, -1, 14, 43, -1, 43, "coarse_dirt");
        fill(20, 0, 14, 43, 0, 14, "cobblestone_wall");
        fill(20, 0, 43, 43, 0, 43, "cobblestone_wall");
        fill(20, 0, 14, 20, 0, 43, "cobblestone_wall");
        fill(43, 0, 14, 43, 0, 43, "cobblestone_wall");
        fill(20, 0, 27, 20, 0, 29, "air");
        sign(19, 0, 26, "КЛАДБИЩЕ", "");
    }

    void grave(String name) {
        int n = d.graves % 42; // 7 в ряду, 6 рядов
        int x = 23 + (n % 7) * 3, z = 18 + (n / 7) * 4;
        fill(x, 0, z - 1, x, 1, z - 1, "mossy_cobblestone");
        set(x, -1, z, "podzol");
        sign(x, 0, z, "Покойся", name);
        d.graves++;
    }

    void mausoleum(String name, String leader) {
        if (d.tombs == 0) {
            fill(20, -1, -34, 40, -1, -20, "polished_granite");
            fill(22, 0, -32, 38, 4, -22, "red_nether_bricks hollow");
            fill(23, 5, -31, 37, 5, -23, "polished_blackstone");
            fill(25, 6, -30, 35, 6, -24, "red_nether_bricks");
            fill(27, 7, -29, 33, 7, -25, "polished_blackstone");
            fill(29, 0, -22, 31, 2, -22, "air");
            set(23, 3, -23, "sea_lantern"); set(37, 3, -23, "sea_lantern");
            sign(32, 0, -21, "МАВЗОЛЕЙ", "");
        }
        int x = 24 + (d.tombs % 4) * 4;
        fill(x, 0, -30, x + 1, 0, -28, "polished_blackstone");
        fill(x, 1, -30, x + 1, 1, -28, "glass");
        sign(x, 0, -27, leader, name);
        d.tombs++;
    }

    private void flag() {
        fill(21, 0, -8, 21, 18, -8, "iron_block");
        set(21, 19, -8, "gold_block");
        fill(22, 7, -8, 37, 17, -8, "red_wool");
        String[] art = {
            "...YY...",
            ".YYYYY..",
            "YYY..YY.",
            ".Y.Y..Y.",
            "....Y.Y.",
            ".....YY.",
            "..YYYYY.",
            ".YY...YY"
        };
        for (int row = 0; row < art.length; row++)
            for (int col = 0; col < art[row].length(); col++)
                if (art[row].charAt(col) == 'Y') set(23 + col, 16 - row, -8, "yellow_wool");
    }
}
