package terra.client.art;

/**
 * Gebäude der Heimatbasis: Baustelle und vier Ausbaustufen. Der Bauplatz ist 80x48 Pixel groß und liegt am
 * unteren Bildrand in der Mitte, nach oben ragt das Dach darüber hinaus.
 */
final class Buildings {
    private static final Ramp WOOD = new Ramp(0x3f261d, 0x5c3826, 0x7d5130, 0x9f6f3e, 0xc0904f, 0xdcb36e);
    private static final Ramp PLASTER = new Ramp(0x8a7355, 0xb0976d, 0xd0b988, 0xe8d6a8, 0xf7ecc8);
    private static final Ramp SLATE = new Ramp(0x23333f, 0x324857, 0x466273, 0x638391, 0x8baab0);
    private static final Ramp CRIMSON = new Ramp(0x561d22, 0x7d2b2a, 0xa64232, 0xc8643e, 0xe59258);
    private static final Ramp TEAL = new Ramp(0x143f4a, 0x1d5c62, 0x2b7f7c, 0x4ba596, 0x84ccb0);
    private static final Ramp THATCH = new Ramp(0x6a4a24, 0x8d672e, 0xb38a3c, 0xd3ae54, 0xedd17e);
    private static final Ramp MOSSY = new Ramp(0x2a4a30, 0x3b6637, 0x55853f, 0x7ba54c, 0xa9c763);
    private static final Ramp IRON = new Ramp(0x2c3742, 0x46586a, 0x7289a0, 0xb4c6d2);
    private static final Ramp GOLD = new Ramp(0xa66c22, 0xd59a34, 0xf4c94f, 0xfff0a4);
    private static final int WINDOW = 0xffd873;
    private static final int WINDOW_BRIGHT = 0xfff3b4;
    private static final int DARK = 0x241b1c;

    /** Maße eines Hauses. Die Wand steht auf {@code bottom}, das Dach beginnt an {@code eave} und endet am First. */
    private record House(int left, int right, int ridge, int eave, int bottom) {
        int center() {
            return (left + right) / 2;
        }
    }

    private Buildings() {
    }

    /** @param stage 0 = Baustelle, 1 bis 4 = Ausbaustufe */
    static Canvas draw(String type, int width, int height, int stage) {
        Canvas canvas = new Canvas(width, height);
        if (stage == 0) {
            site(canvas, type);
        } else {
            switch (type) {
                case "forge" -> forge(canvas, stage);
                case "alchemist" -> alchemist(canvas, stage);
                case "storage" -> storage(canvas, stage);
                case "training" -> training(canvas, stage);
                case "trader" -> trader(canvas, stage);
                default -> throw new IllegalArgumentException("Unbekanntes Gebäude: " + type);
            }
        }
        canvas.outline(Ramp.OUTLINE);
        return canvas;
    }

    /** Größe und Platz im Bild wachsen mit der Stufe. */
    private static House house(int stage) {
        return switch (stage) {
            case 1 -> new House(20, 75, 34, 62, 92);
            case 2 -> new House(14, 81, 27, 60, 92);
            case 3 -> new House(10, 85, 20, 58, 92);
            default -> new House(9, 86, 14, 56, 92);
        };
    }

    private static void site(Canvas canvas, String type) {
        for (int x : new int[] {10, 84}) {
            for (int y : new int[] {48, 84}) {
                post(canvas, x, y, 9);
            }
        }
        rope(canvas, 12, 84, 51);
        rope(canvas, 12, 84, 87);
        for (int y = 53; y < 88; y++) {
            for (int x : new int[] {11, 85}) {
                if (y % 4 != 0) {
                    canvas.set(x, y, THATCH.tone(y % 2 == 0 ? 3 : 1));
                }
            }
        }
        // Gestapelte Bretter, Steine und ein Schild mit dem Zeichen des Gebäudes.
        for (int i = 0; i < 4; i++) {
            canvas.fill(18 + i % 2 * 2, 76 - i * 4, 26, 3, WOOD.tone(4 - i % 2));
            canvas.fill(18 + i % 2 * 2, 78 - i * 4, 26, 1, WOOD.tone(1));
            canvas.fill(42 + i % 2 * 2, 76 - i * 4, 2, 3, WOOD.tone(5));
        }
        int[][] stones = {{60, 73}, {67, 74}, {74, 73}, {63, 68}, {71, 68}, {67, 63}};
        for (int[] stone : stones) {
            canvas.fill(stone[0], stone[1], 7, 5, Ramp.STONE.tone(3));
            canvas.fill(stone[0], stone[1], 6, 1, Ramp.STONE.tone(5));
            canvas.fill(stone[0], stone[1] + 4, 7, 1, Ramp.STONE.tone(1));
        }
        canvas.fill(47, 66, 2, 18, WOOD.tone(2));
        canvas.fill(39, 54, 18, 14, WOOD.tone(1));
        canvas.fill(40, 55, 16, 12, WOOD.tone(4));
        sign(canvas, type, 48, 61);
    }

    private static void forge(Canvas canvas, int stage) {
        House house = house(stage);
        chimney(canvas, house.right() - 17, house.ridge() - 8, house.eave() - 8, 10);
        stoneWall(canvas, house);
        roof(canvas, house, stage < 4 ? SLATE : CRIMSON, stage);
        int center = house.center() - 6;
        arch(canvas, center, 91, 11, 21, DARK);
        // Glut der Esse hinter dem offenen Bogen.
        for (int y = 76; y < 92; y++) {
            for (int x = center - 9; x <= center + 9; x++) {
                double heat = 1.15 - Math.hypot((x - center) / 9.5, (y - 90) / 15.0) + (x * 7 + y * 5) % 4 * 0.05;
                if (canvas.get(x, y) == (0xff000000 | DARK) && heat > 0.15) {
                    canvas.set(x, y, heat > 0.95 ? 0xfff2a8 : heat > 0.68 ? 0xffb13d : heat > 0.42 ? 0xe5602a : 0x7d2a20);
                }
            }
        }
        anvil(canvas, house.right() - 14, 93);
        if (stage >= 2) {
            window(canvas, house.left() + 7, 68, 7, 8);
        }
        if (stage >= 3) {
            barrel(canvas, house.left() + 3, 94, IRON);
            window(canvas, house.right() - 13, 64, 7, 8);
        }
        hangingSign(canvas, "forge", center, house.eave() + 5);
        trim(canvas, house, stage);
    }

    private static void alchemist(Canvas canvas, int stage) {
        House house = house(stage);
        plasterWall(canvas, house);
        roof(canvas, house, stage == 1 ? MOSSY : TEAL, stage);
        door(canvas, house.center() - 12, 92, TEAL);
        // Regal mit bunten Flaschen im großen Fenster.
        int left = house.center() + 4;
        int width = stage == 1 ? 15 : 20;
        canvas.fill(left - 1, 66, width + 2, 16, WOOD.tone(1));
        canvas.fill(left, 67, width, 14, 0xf2c466);
        canvas.fill(left, 73, width, 1, WOOD.tone(2));
        int[] colors = {0xd8435a, 0x4f9fe0, 0x6ccb5b, 0xb06ae0, 0xf08a3c};
        for (int i = 0; i * 5 + 3 < width; i++) {
            bottle(canvas, left + 1 + i * 5, 72, colors[i % colors.length]);
            bottle(canvas, left + 1 + i * 5, 80, colors[(i + 2) % colors.length]);
        }
        pot(canvas, house.left() + 2, 94, 0xa593e6);
        if (stage >= 2) {
            pot(canvas, house.right() - 9, 94, 0xffdb4a);
            window(canvas, house.left() + 6, 68, 6, 8);
        }
        if (stage >= 3) {
            vine(canvas, house.left() + 1, house.eave() + 2, 20);
        }
        hangingSign(canvas, "alchemist", house.center() - 12, house.eave() + 5);
        trim(canvas, house, stage);
    }

    private static void storage(Canvas canvas, int stage) {
        House house = house(stage);
        plankWall(canvas, house);
        roof(canvas, house, stage == 1 ? THATCH : CRIMSON, stage);
        int half = stage == 1 ? 10 : 13;
        int center = house.center();
        canvas.fill(center - half - 1, 67, 2 * half + 2, 25, WOOD.tone(0));
        for (int side = 0; side < 2; side++) {
            int left = side == 0 ? center - half : center + 1;
            canvas.fill(left, 68, half - 1, 24, CRIMSON.tone(1));
            for (int i = 0; i < 24; i++) {
                int across = i * (half - 2) / 23;
                canvas.set(left + across, 68 + i, PLASTER.tone(3));
                canvas.set(left + half - 2 - across, 68 + i, PLASTER.tone(2));
            }
            canvas.fill(left, 68, half - 1, 1, PLASTER.tone(3));
            canvas.fill(left, 91, half - 1, 1, PLASTER.tone(1));
        }
        crate(canvas, house.left() + 1, 94, 10);
        if (stage >= 2) {
            barrel(canvas, house.right() - 10, 94, WOOD);
        }
        if (stage >= 3) {
            crate(canvas, house.left() + 3, 84, 8);
            barrel(canvas, house.right() - 19, 94, WOOD);
        }
        // Heuluke im Giebel.
        canvas.fill(center - 6, house.eave() - 17, 13, 11, WOOD.tone(1));
        canvas.fill(center - 5, house.eave() - 16, 11, 9, DARK);
        canvas.fill(center - 5, house.eave() - 10, 11, 3, THATCH.tone(3));
        trim(canvas, house, stage);
    }

    /** Offener Platz mit Zaun, Strohpuppen und Zielscheibe, ab Stufe 2 mit Unterstand. */
    private static void training(Canvas canvas, int stage) {
        for (int y = 46; y < 93; y++) {
            for (int x = 9; x < 87; x++) {
                int noise = Math.floorMod(x * 31 + y * 17 + x * y, 13);
                boolean edge = (x < 12 || x > 83 || y < 49 || y > 89) && noise < 6;
                if (!edge) {
                    canvas.set(x, y, Ramp.EARTH.tone(noise == 0 ? 2 : noise == 1 ? 5 : noise < 6 ? 3 : 4));
                }
            }
        }
        if (stage >= 2) {
            int top = stage == 2 ? 30 : stage == 3 ? 24 : 18;
            House shelter = new House(stage == 2 ? 20 : 12, stage == 2 ? 75 : 83, top, 48, 66);
            canvas.fill(shelter.left() + 2, 48, shelter.right() - shelter.left() - 3, 17, WOOD.tone(0));
            for (int x = shelter.left() + 4; x < shelter.right() - 3; x += 9) {
                weapon(canvas, x, 63, x % 2 == 0);
            }
            for (int x : new int[] {shelter.left() + 1, shelter.center(), shelter.right() - 3}) {
                canvas.fill(x, 46, 3, 21, WOOD.tone(3));
                canvas.fill(x + 2, 46, 1, 21, WOOD.tone(1));
            }
            roof(canvas, shelter, stage == 4 ? CRIMSON : SLATE, stage);
            trim(canvas, shelter, stage);
        } else {
            fence(canvas, 9, 86, 50);
        }
        target(canvas, 24, 76, stage >= 3 ? 9 : 7);
        dummy(canvas, 48, 90);
        if (stage >= 3) {
            dummy(canvas, 34, 91);
        }
        dummy(canvas, 68, 88);
        if (stage >= 3) {
            banner(canvas, 82, 66, 24, CRIMSON);
        }
        fence(canvas, 9, 30, 94);
        fence(canvas, 65, 86, 94);
    }

    private static void trader(Canvas canvas, int stage) {
        House house = house(stage);
        if (stage >= 2) {
            plasterWall(canvas, house);
            roof(canvas, house, stage == 2 ? THATCH : stage == 3 ? MOSSY : CRIMSON, stage);
        }
        int left = house.left() + (stage == 1 ? 0 : 5);
        int right = house.right() - (stage == 1 ? 0 : 5);
        int top = stage == 1 ? 50 : 62;
        if (stage == 1) {
            canvas.fill(left + 3, top + 6, right - left - 5, 24, WOOD.tone(0));
        }
        for (int x : new int[] {left + 1, right - 3}) {
            canvas.fill(x, top, 3, 92 - top, WOOD.tone(3));
            canvas.fill(x + 2, top, 1, 92 - top, WOOD.tone(1));
        }
        // Theke mit Waren.
        canvas.fill(left, 82, right - left + 1, 10, WOOD.tone(2));
        canvas.fill(left, 81, right - left + 1, 2, WOOD.tone(5));
        for (int x = left + 5; x < right; x += 6) {
            canvas.fill(x, 83, 1, 9, WOOD.tone(1));
        }
        int[] goods = {0xd8435a, 0xf4c94f, 0x6ccb5b, 0xf08a3c, 0x8fb7d8};
        for (int i = 0; left + 7 + i * 10 < right - 7; i++) {
            int x = left + 5 + i * 10;
            canvas.fill(x, 77, 8, 4, WOOD.tone(1));
            for (int item = 0; item < 3; item++) {
                canvas.fill(x + 1 + item * 2, 75 + item % 2, 2, 2, goods[i % goods.length]);
                canvas.set(x + 1 + item * 2, 75 + item % 2, 0xfff3d0);
            }
        }
        // Gestreifte Markise mit Bögen am Rand.
        for (int x = left - 3; x <= right + 3; x++) {
            boolean light = Math.floorDiv(x - left + 3, 6) % 2 == 0;
            int hang = Math.floorMod(x - left + 3, 6) % 5 == 0 ? 2 : 0;
            int end = top + 9 - hang;
            for (int y = top - 3; y <= end; y++) {
                int shade = y < top ? 4 : y > top + 6 ? 1 : 3;
                canvas.set(x, y, light ? PLASTER.tone(shade) : CRIMSON.tone(shade == 4 ? 4 : shade - 1));
            }
        }
        if (stage >= 2) {
            barrel(canvas, house.left() - 2, 94, WOOD);
        }
        if (stage >= 3) {
            crate(canvas, house.right() - 7, 94, 9);
        }
        if (stage >= 2) {
            trim(canvas, house, stage);
        }
    }

    private static void stoneWall(Canvas canvas, House house) {
        for (int y = house.eave() - 2; y <= house.bottom(); y++) {
            int row = Math.floorDiv(y, 5);
            for (int x = house.left() + 2; x <= house.right() - 2; x++) {
                int brick = Math.floorMod(x + row % 2 * 5, 10);
                int variety = Math.floorMod(Math.floorDiv(x + row % 2 * 5, 10) * 7 + row * 3, 3);
                int tone = Math.floorMod(y, 5) == 4 || brick == 9 ? 1 : Math.floorMod(y, 5) == 0 ? 4 : 2 + variety % 2;
                canvas.set(x, y, Ramp.STONE.tone(shade(house, x, y, tone)));
            }
        }
    }

    private static void plankWall(Canvas canvas, House house) {
        for (int y = house.eave() - 2; y <= house.bottom(); y++) {
            for (int x = house.left() + 2; x <= house.right() - 2; x++) {
                int plank = Math.floorDiv(x, 6);
                int tone = Math.floorMod(x, 6) == 5 ? 1 : 3 + plank % 2 - ((x * 3 + y * 7 + plank) % 11 == 0 ? 1 : 0);
                canvas.set(x, y, WOOD.tone(shade(house, x, y, tone)));
            }
        }
        foundation(canvas, house);
    }

    /** Heller Putz zwischen dunklen Balken. */
    private static void plasterWall(Canvas canvas, House house) {
        for (int y = house.eave() - 2; y <= house.bottom(); y++) {
            for (int x = house.left() + 2; x <= house.right() - 2; x++) {
                int tone = 3 - ((x * 13 + y * 7) % 17 == 0 ? 1 : 0);
                canvas.set(x, y, PLASTER.tone(shade(house, x, y, tone)));
            }
        }
        int span = house.right() - house.left() - 4;
        for (int i = 0; i <= 3; i++) {
            int x = house.left() + 2 + i * (span - 2) / 3;
            canvas.fill(x, house.eave(), 3, house.bottom() - house.eave(), WOOD.tone(1));
            canvas.fill(x, house.eave(), 1, house.bottom() - house.eave(), WOOD.tone(3));
        }
        canvas.fill(house.left() + 2, house.eave() + 3, span + 1, 2, WOOD.tone(1));
        foundation(canvas, house);
    }

    /** Dunkler unter dem Dachvorsprung und auf der Seite, die der Sonne abgewandt ist. */
    private static int shade(House house, int x, int y, int tone) {
        return Math.max(0, tone - (y < house.eave() + 4 ? 1 : 0) - (x > house.right() - 7 ? 1 : 0));
    }

    private static void foundation(Canvas canvas, House house) {
        for (int x = house.left() + 1; x <= house.right() - 1; x++) {
            boolean joint = Math.floorMod(x, 7) == 6;
            canvas.set(x, house.bottom() - 3, Ramp.STONE.tone(joint ? 2 : 5));
            canvas.set(x, house.bottom() - 2, Ramp.STONE.tone(joint ? 1 : 4));
            canvas.set(x, house.bottom() - 1, Ramp.STONE.tone(joint ? 1 : 3));
            canvas.set(x, house.bottom(), Ramp.STONE.tone(1));
        }
    }

    /** Schräges Dach mit versetzten Schindeln, oben schmaler als unten. */
    private static void roof(Canvas canvas, House house, Ramp ramp, int stage) {
        int height = house.eave() - house.ridge();
        for (int y = house.ridge(); y <= house.eave(); y++) {
            double down = (double) (y - house.ridge()) / height;
            int inset = (int) Math.round((1 - down) * 11) - 3;
            int row = (y - house.ridge()) / 4;
            int inRow = (y - house.ridge()) % 4;
            for (int x = house.left() + inset; x <= house.right() - inset; x++) {
                int tile = Math.floorMod(x + row % 2 * 3, 6);
                int variety = Math.floorMod(Math.floorDiv(x + row % 2 * 3, 6) * 5 + row * 7, 4);
                double light = 0.78 - down * 0.2 - (double) (x - house.left()) / (house.right() - house.left()) * 0.18
                        + variety * 0.05;
                if (inRow == 3 || tile == 5 && inRow > 0) {
                    light -= 0.27;
                } else if (inRow == 0) {
                    light += 0.12;
                }
                canvas.set(x, y, ramp.at(Math.clamp(light, 0, 0.99)));
            }
        }
        for (int x = house.left() + 9; x <= house.right() - 9; x++) {
            canvas.set(x, house.ridge() - 1, ramp.tone(4));
            canvas.set(x, house.ridge(), ramp.tone(x % 5 == 0 ? 1 : 3));
        }
        canvas.fill(house.left() - 2, house.eave() + 1, house.right() - house.left() + 5, 2, WOOD.tone(2));
        canvas.fill(house.left() - 2, house.eave() + 2, house.right() - house.left() + 5, 1, WOOD.tone(0));
        if (stage <= 2) {
            // Einfache Häuser tragen etwas Moos auf dem Dach.
            for (int i = 0; i < 7; i++) {
                canvas.fill(house.left() + 4 + i * 2 % 9, house.eave() - 9 + i, 4, 2, Ramp.MOSS.tone(2 + i % 3));
            }
        }
    }

    /** Die letzten beiden Ausbaustufen bekommen Verzierungen und Wimpel. */
    private static void trim(Canvas canvas, House house, int stage) {
        if (stage < 3) {
            return;
        }
        Ramp metal = stage == 4 ? GOLD : IRON;
        for (int x : new int[] {house.left() + 9, house.right() - 10}) {
            canvas.fill(x, house.ridge() - 6, 2, 6, metal.tone(1));
            canvas.fill(x - 1, house.ridge() - 8, 4, 3, metal.tone(3));
        }
        if (stage == 4) {
            canvas.fill(house.left() + 9, house.ridge() - 1, house.right() - house.left() - 17, 1, GOLD.tone(2));
            canvas.fill(house.left() - 2, house.eave() + 1, house.right() - house.left() + 5, 1, GOLD.tone(2));
            canvas.fill(house.left() - 2, house.eave() + 2, house.right() - house.left() + 5, 1, GOLD.tone(0));
            for (int i = 0; i < 8; i++) {
                int drop = i % 2 == 0 ? 0 : 1;
                canvas.fill(house.center() + 2, house.ridge() - 12 + i, 10 - Math.abs(i - 3) * 2 + drop, 1,
                        CRIMSON.tone(i < 4 ? 4 : 2));
            }
            canvas.fill(house.center(), house.ridge() - 13, 2, 13, GOLD.tone(1));
        }
    }

    private static void door(Canvas canvas, int center, int bottom, Ramp ramp) {
        arch(canvas, center, bottom - 1, 7, 20, WOOD.tone(0));
        arch(canvas, center, bottom - 1, 5, 18, ramp.tone(2));
        for (int y = bottom - 15; y < bottom; y++) {
            canvas.set(center - 2, y, ramp.tone(1));
            canvas.set(center + 2, y, ramp.tone(1));
        }
        canvas.fill(center + 3, bottom - 8, 2, 2, GOLD.tone(2));
    }

    /** Öffnung mit rundem oberem Ende. */
    private static void arch(Canvas canvas, int center, int bottom, int half, int height, int color) {
        for (int y = bottom - height + 1; y <= bottom; y++) {
            int fromTop = y - (bottom - height + 1);
            double reach = fromTop >= half ? half : Math.sqrt(half * half - (half - fromTop - 0.5) * (half - fromTop - 0.5));
            for (int x = (int) Math.ceil(center - reach); x <= center + reach; x++) {
                canvas.set(x, y, color);
            }
        }
    }

    private static void window(Canvas canvas, int left, int top, int width, int height) {
        canvas.fill(left - 1, top - 1, width + 2, height + 2, WOOD.tone(1));
        canvas.fill(left, top, width, height, WINDOW);
        canvas.fill(left, top, width / 2, height / 2, WINDOW_BRIGHT);
        canvas.fill(left + width / 2, top, 1, height, WOOD.tone(1));
        canvas.fill(left, top + height / 2, width, 1, WOOD.tone(1));
        canvas.fill(left - 2, top + height + 1, width + 4, 1, WOOD.tone(4));
    }

    private static void chimney(Canvas canvas, int left, int top, int bottom, int width) {
        for (int y = top; y <= bottom; y++) {
            for (int x = left; x < left + width; x++) {
                boolean joint = y % 4 == 3 || (x + y / 4 % 2 * 3) % 6 == 5;
                canvas.set(x, y, Ramp.STONE.tone(joint ? 1 : x < left + 3 ? 4 : x < left + width - 3 ? 3 : 2));
            }
        }
        canvas.fill(left - 1, top - 2, width + 2, 3, Ramp.STONE.tone(4));
        canvas.fill(left + 2, top - 2, width - 4, 1, DARK);
    }

    private static void hangingSign(Canvas canvas, String type, int center, int top) {
        canvas.fill(center - 8, top, 16, 12, WOOD.tone(1));
        canvas.fill(center - 7, top + 1, 14, 10, WOOD.tone(4));
        sign(canvas, type, center, top + 6);
    }

    /** Kleines Zeichen, {@code x} und {@code y} sind die Mitte. */
    private static void sign(Canvas canvas, String type, int x, int y) {
        switch (type) {
            case "forge" -> {
                canvas.fill(x - 4, y - 3, 8, 3, IRON.tone(1));
                canvas.fill(x - 4, y - 3, 8, 1, IRON.tone(2));
                canvas.fill(x - 1, y, 2, 4, WOOD.tone(1));
            }
            case "alchemist" -> bottle(canvas, x - 2, y + 3, 0xd8435a);
            case "storage" -> crate(canvas, x - 4, y + 4, 8);
            case "training" -> {
                for (int i = -3; i <= 3; i++) {
                    canvas.set(x + i, y + i, IRON.tone(1));
                    canvas.set(x - i, y + i, IRON.tone(0));
                }
            }
            case "trader" -> {
                canvas.fill(x - 2, y - 3, 4, 6, GOLD.tone(2));
                canvas.fill(x - 3, y - 2, 6, 4, GOLD.tone(2));
                canvas.fill(x - 1, y - 2, 1, 4, GOLD.tone(0));
            }
            default -> throw new IllegalArgumentException("Kein Zeichen für " + type);
        }
    }

    private static void bottle(Canvas canvas, int left, int bottom, int color) {
        canvas.fill(left + 1, bottom - 5, 2, 2, 0xe8f2ee);
        canvas.fill(left, bottom - 3, 4, 3, color);
        canvas.set(left, bottom - 3, 0xfff6e8);
    }

    private static void barrel(Canvas canvas, int left, int bottom, Ramp ramp) {
        for (int y = bottom - 11; y < bottom; y++) {
            int bulge = y < bottom - 9 || y > bottom - 3 ? 1 : 0;
            for (int x = left + bulge; x < left + 9 - bulge; x++) {
                boolean hoop = y == bottom - 8 || y == bottom - 3;
                canvas.set(x, y, hoop ? IRON.tone(x < left + 4 ? 2 : 0) : ramp.tone(x < left + 3 ? 3 : x < left + 6 ? 2 : 1));
            }
        }
        canvas.fill(left + 1, bottom - 11, 7, 2, ramp.tone(3));
    }

    private static void crate(Canvas canvas, int left, int bottom, int size) {
        canvas.fill(left, bottom - size, size, size, WOOD.tone(3));
        canvas.fill(left, bottom - size, size, 1, WOOD.tone(5));
        canvas.fill(left, bottom - 1, size, 1, WOOD.tone(1));
        canvas.fill(left + size - 1, bottom - size, 1, size, WOOD.tone(1));
        for (int i = 1; i < size - 1; i++) {
            canvas.set(left + i, bottom - 1 - i, WOOD.tone(1));
        }
    }

    private static void pot(Canvas canvas, int left, int bottom, int flower) {
        canvas.fill(left, bottom - 5, 7, 5, CRIMSON.tone(3));
        canvas.fill(left, bottom - 5, 7, 1, CRIMSON.tone(4));
        canvas.fill(left + 5, bottom - 4, 2, 4, CRIMSON.tone(1));
        canvas.fill(left - 1, bottom - 9, 9, 4, Ramp.OAK.tone(3));
        for (int i = 0; i < 4; i++) {
            canvas.fill(left - 1 + i * 2, bottom - 10 + i % 2 * 2, 2, 2, flower);
        }
    }

    private static void vine(Canvas canvas, int x, int top, int length) {
        for (int i = 0; i < length; i++) {
            int sway = (int) Math.round(Math.sin(i * 0.6) * 2);
            canvas.fill(x + 2 + sway, top + i, 3, 2, Ramp.OAK.tone(i % 3 == 0 ? 5 : 3));
        }
    }

    private static void anvil(Canvas canvas, int left, int bottom) {
        canvas.fill(left + 2, bottom - 4, 8, 4, WOOD.tone(2));
        canvas.fill(left + 3, bottom - 7, 6, 3, IRON.tone(1));
        canvas.fill(left, bottom - 10, 12, 3, IRON.tone(2));
        canvas.fill(left, bottom - 10, 12, 1, IRON.tone(3));
    }

    private static void weapon(Canvas canvas, int x, int bottom, boolean sword) {
        canvas.fill(x, bottom - 12, 2, 11, sword ? IRON.tone(3) : WOOD.tone(4));
        canvas.fill(x - 1, sword ? bottom - 4 : bottom - 13, 4, 2, sword ? GOLD.tone(1) : IRON.tone(2));
    }

    private static void target(Canvas canvas, int cx, int cy, int radius) {
        canvas.fill(cx - 5, cy, 2, radius + 8, WOOD.tone(2));
        canvas.fill(cx + 4, cy, 2, radius + 8, WOOD.tone(1));
        for (int y = -radius; y <= radius; y++) {
            for (int x = -radius; x <= radius; x++) {
                double distance = Math.hypot(x, y);
                if (distance <= radius + 0.3) {
                    int ring = (int) (distance / (radius / 3.0));
                    canvas.set(cx + x, cy + y, ring % 2 == 0 ? ring == 0 ? GOLD.tone(2) : 0xf3e6c4 : CRIMSON.tone(3));
                }
            }
        }
    }

    private static void dummy(Canvas canvas, int cx, int bottom) {
        canvas.fill(cx - 1, bottom - 8, 2, 8, WOOD.tone(1));
        canvas.fill(cx - 8, bottom - 17, 16, 2, WOOD.tone(3));
        canvas.fill(cx - 4, bottom - 19, 8, 13, THATCH.tone(3));
        canvas.fill(cx - 4, bottom - 19, 3, 13, THATCH.tone(4));
        canvas.fill(cx + 2, bottom - 19, 2, 13, THATCH.tone(1));
        canvas.fill(cx - 4, bottom - 11, 8, 2, CRIMSON.tone(2));
        canvas.fill(cx - 3, bottom - 25, 6, 6, THATCH.tone(4));
        canvas.fill(cx + 1, bottom - 25, 2, 6, THATCH.tone(2));
        for (int side : new int[] {-9, 7}) {
            canvas.fill(cx + side, bottom - 18, 2, 4, THATCH.tone(4));
        }
    }

    private static void banner(Canvas canvas, int x, int bottom, int height, Ramp ramp) {
        canvas.fill(x, bottom - height, 2, height, WOOD.tone(2));
        for (int i = 0; i < 12; i++) {
            canvas.fill(x - 8, bottom - height + 1 + i, i > 9 ? 3 : 8, 1, ramp.tone(i < 3 ? 4 : 2));
        }
    }

    private static void fence(Canvas canvas, int left, int right, int bottom) {
        canvas.fill(left, bottom - 7, right - left + 1, 2, WOOD.tone(4));
        canvas.fill(left, bottom - 3, right - left + 1, 2, WOOD.tone(2));
        for (int x = left; x <= right; x += 7) {
            canvas.fill(x, bottom - 10, 3, 10, WOOD.tone(3));
            canvas.fill(x + 2, bottom - 10, 1, 10, WOOD.tone(1));
            canvas.set(x, bottom - 10, WOOD.tone(5));
        }
    }

    private static void post(Canvas canvas, int x, int top, int height) {
        canvas.fill(x, top, 3, height, WOOD.tone(3));
        canvas.fill(x + 2, top, 1, height, WOOD.tone(1));
        canvas.fill(x, top, 3, 1, WOOD.tone(5));
    }

    private static void rope(Canvas canvas, int left, int right, int y) {
        for (int x = left; x <= right; x++) {
            int sag = (int) Math.round(3 * Math.sin(Math.PI * (x - left) / (right - left)));
            canvas.set(x, y + sag, THATCH.tone(x % 3 == 0 ? 1 : 4));
        }
    }

    /** Symbole der Anzeigen in der Reihenfolge von SpriteSheet.ICONS. */
    static Canvas icon(int size, int index) {
        Canvas canvas = new Canvas(size, size);
        switch (index) {
            case 0 -> {
                for (int i = 0; i < 2; i++) {
                    canvas.fill(2, 3 + i * 4, 9, 3, WOOD.tone(3 - i));
                    canvas.fill(2, 3 + i * 4, 9, 1, WOOD.tone(4));
                    canvas.fill(9, 3 + i * 4, 2, 3, WOOD.tone(5));
                }
            }
            case 1 -> {
                canvas.fill(3, 4, 7, 6, Ramp.STONE.tone(3));
                canvas.fill(2, 6, 9, 4, Ramp.STONE.tone(3));
                canvas.fill(4, 3, 4, 2, Ramp.STONE.tone(5));
                canvas.fill(2, 9, 9, 1, Ramp.STONE.tone(1));
                canvas.fill(8, 5, 2, 5, Ramp.STONE.tone(2));
            }
            case 2 -> {
                canvas.fill(3, 4, 7, 6, IRON.tone(1));
                canvas.fill(2, 6, 9, 4, IRON.tone(0));
                canvas.fill(4, 5, 2, 2, 0xff9d4a);
                canvas.fill(7, 7, 2, 2, 0xffc06a);
                canvas.fill(3, 8, 2, 1, 0xff9d4a);
            }
            case 3 -> {
                for (int y = -4; y <= 4; y++) {
                    for (int x = -4; x <= 4; x++) {
                        if (Math.abs(x) + Math.abs(y) <= 4) {
                            canvas.set(6 + x, 6 + y, x + y < -1 ? 0xffc2f0 : x + y < 2 ? 0xd85fd0 : 0x8a2f9c);
                        }
                    }
                }
            }
            case 4 -> {
                for (int y = -4; y <= 4; y++) {
                    for (int x = -4; x <= 4; x++) {
                        double distance = Math.hypot(x, y);
                        if (distance < 4.6) {
                            canvas.set(6 + x, 6 + y, GOLD.tone(distance > 3.4 ? 1 : x + y < -1 ? 3 : 2));
                        }
                    }
                }
                canvas.fill(6, 4, 1, 5, GOLD.tone(0));
            }
            default -> {
                canvas.fill(5, 2, 3, 3, 0xe8f2ee);
                canvas.fill(4, 1, 5, 1, WOOD.tone(3));
                canvas.fill(3, 6, 7, 4, 0xd8435a);
                canvas.fill(4, 5, 5, 6, 0xd8435a);
                canvas.fill(4, 6, 2, 2, 0xffb0b0);
            }
        }
        canvas.outline(Ramp.OUTLINE);
        return canvas;
    }
}
