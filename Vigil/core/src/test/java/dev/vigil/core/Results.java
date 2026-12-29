package dev.vigil.core;

/** Counts what passed and prints what did not. */
public final class Results {
    private static int passed, failed;

    private Results() {
    }

    public static void check(String name, boolean ok) {
        if (ok) {
            passed++;
        } else {
            failed++;
            System.out.println("FAIL " + name);
        }
    }

    /** Prints the totals and returns whether everything passed. */
    static boolean allPassed() {
        System.out.println(passed + " passed, " + failed + " failed");
        return failed == 0;
    }
}
