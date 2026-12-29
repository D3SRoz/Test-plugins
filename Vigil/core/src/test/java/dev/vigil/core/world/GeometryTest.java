package dev.vigil.core.world;

import dev.vigil.core.Results;

/** Boxes, rays and block names. */
public final class GeometryTest {
    private GeometryTest() {
    }

    public static void run() {
        Box box = Box.block(0, 0, 3);
        Results.check("ray distance", Math.abs(box.rayDistance(0.5, 0.5, 0, 0, 0) - 3) < 1e-9);
        Results.check("ray miss", Double.isInfinite(box.rayDistance(0.5, 0.5, 0, 180, 0)));
        Results.check("ray inside", box.rayDistance(0.5, 0.5, 3.5, 90, 0) == 0);
        Results.check("point distance", Math.abs(box.distance(0.5, 0.5, 0) - 3) < 1e-9);
        Results.check("traits", BlockTraits.of("cave_air") == BlockTraits.AIR && BlockTraits.of("STATIONARY_WATER") == BlockTraits.LIQUID
                && (BlockTraits.of("oak_trapdoor") & BlockTraits.CLIMB) != 0 && BlockTraits.of("STONE") == BlockTraits.OTHER);
        Results.check("26.3 blocks", (BlockTraits.of("shelf_mushroom") & BlockTraits.BOUNCY) != 0
                && (BlockTraits.of("straw_bed") & BlockTraits.BOUNCY) != 0
                && BlockTraits.of("poplar_shelf") == BlockTraits.OTHER && BlockTraits.of("red_shrub") == BlockTraits.OTHER);
    }
}
