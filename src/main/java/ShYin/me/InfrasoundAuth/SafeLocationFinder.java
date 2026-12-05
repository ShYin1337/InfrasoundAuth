package ShYin.me.InfrasoundAuth;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;

public final class SafeLocationFinder {
    private SafeLocationFinder() {}

    public static Location find(World w, int x, int z) {
        for (int y = w.getMaxHeight() - 1; y >= 0; y--) {
            if (isSafe(w, x, y, z)) return new Location(w, x + 0.5, y + 1, z + 0.5);
        }
        for (int r = 1; r <= 8; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    int nx = x + dx, nz = z + dz;
                    for (int y = w.getMaxHeight() - 1; y >= 0; y--) {
                        if (isSafe(w, nx, y, nz)) return new Location(w, nx + 0.5, y + 1, nz + 0.5);
                    }
                }
            }
        }
        return null;
    }

    public static boolean isSafe(World w, int x, int y, int z) {
        if (y < 0 || y > w.getMaxHeight() - 3) return false;
        Block ground = w.getBlockAt(x, y, z);
        if (!ground.getType().isOccluding() || isDangerous(ground.getType())) return false;
        Block feet = w.getBlockAt(x, y + 1, z);
        Block head = w.getBlockAt(x, y + 2, z);
        if (isDangerous(feet.getType()) || isDangerous(head.getType())) return false;
        return feet.isPassable() && head.isPassable();
    }

    public static boolean isDangerous(Material m) {
        return switch (m) {
            case LAVA, MAGMA_BLOCK, WATER, FIRE, SOUL_FIRE, CACTUS, SWEET_BERRY_BUSH,
                 WITHER_ROSE, POWDER_SNOW, LILY_PAD, COBWEB -> true;
            default -> false;
        };
    }
}