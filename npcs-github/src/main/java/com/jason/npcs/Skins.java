package com.jason.npcs;

public class Skins {
    public static final int FEMININAS = 42, MASCULINAS = 33;
    private static final int[] FINAS_F = {7, 10, 25, 26, 28, 29, 31}, FINAS_M = {1, 13};

    public static boolean fina(boolean feminino, int i) {
        for (int n : feminino ? FINAS_F : FINAS_M) if (n == i) return true;
        return false;
    }
}
