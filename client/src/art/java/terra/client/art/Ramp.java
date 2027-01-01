package terra.client.art;

/** Farbverlauf von dunkel nach hell mit wenigen festen Tönen. */
record Ramp(int... tones) {
    static final int OUTLINE = 0x10292b;

    static final Ramp OAK = new Ramp(0x143c38, 0x1b523d, 0x276c3e, 0x3b8740, 0x5da345, 0x8fc04f, 0xc6d968);
    static final Ramp OAK_WARM = new Ramp(0x1c4035, 0x2a5a38, 0x40753a, 0x5f903c, 0x86ab43, 0xb3c552, 0xe0dc76);
    static final Ramp LINDEN = new Ramp(0x15423f, 0x1c5b45, 0x297848, 0x42944a, 0x6bb150, 0x9dca5c, 0xd0e27c);
    static final Ramp PINE = new Ramp(0x10323a, 0x164542, 0x1f5a49, 0x2f714d, 0x4b8a50, 0x77a557, 0xa9c069);
    static final Ramp BARK = new Ramp(0x33221f, 0x4b3128, 0x684633, 0x86603f, 0xa98050, 0xcda56a);
    static final Ramp BIRCH = new Ramp(0x4c5350, 0x7a7f74, 0xa8aa98, 0xcfcdb6, 0xe9e5cd, 0xfaf6e2);
    static final Ramp STONE = new Ramp(0x2f4247, 0x465a5d, 0x637573, 0x86948b, 0xaab2a2, 0xcfd0b8);
    static final Ramp MOSS = new Ramp(0x24503a, 0x356a3b, 0x50863f, 0x77a346, 0xa3be54, 0xc9d56e);
    static final Ramp GRASS = new Ramp(0x2c6240, 0x3c7a40, 0x559243, 0x78aa49, 0xa2c355, 0xcfd96f);
    static final Ramp DRY_GRASS = new Ramp(0x4d6b3b, 0x73843d, 0x9f9c45, 0xc7b352, 0xe5cb6a, 0xf7e49a);
    static final Ramp EARTH = new Ramp(0x5f4a35, 0x7a5f40, 0x94764d, 0xac8d5d, 0xc3a571, 0xd9bf8b);

    /** Ton zu einer Helligkeit, 0 ist der dunkelste und 1 der hellste. */
    int at(double brightness) {
        return tones[Math.clamp((int) Math.floor(brightness * tones.length), 0, tones.length - 1)];
    }

    int tone(int index) {
        return tones[Math.clamp(index, 0, tones.length - 1)];
    }
}
