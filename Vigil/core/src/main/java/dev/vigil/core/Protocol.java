package dev.vigil.core;

/** Protocol numbers of the versions where client behavior changed in a way Vigil cares about. */
public final class Protocol {
    public static final int V1_8 = 47;
    public static final int V1_13 = 393;
    public static final int V1_14 = 477;
    public static final int V1_17 = 755;
    public static final int V1_18_2 = 758;
    public static final int V1_21 = 767;
    /** From here clients send an explicit end-of-tick packet. */
    public static final int V1_21_2 = 768;
    /** From here servers send movement paths, and the teleport confirmation carries the position. */
    public static final int V26_3 = 777;

    private Protocol() {
    }
}
