package io.github.flexibleheight;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import net.minecraft.world.level.dimension.DimensionType;

public record HeightSettings(int minY, int maxY, BuildHeight.Range allowed) {
    public HeightSettings {
        if (minY < DimensionType.MIN_Y || maxY > DimensionType.MAX_Y
                || (minY & 15) != 0 || (maxY & 15) != 15
                || minY > allowed.min() || allowed.max() > maxY || allowed.min() > allowed.max()) {
            throw new IllegalArgumentException("Invalid world height settings");
        }
    }

    public static HeightSettings read(Path root) throws IOException {
        Path file = root.resolve("flexible-build-height.txt");
        if (Files.notExists(file)) {
            return null;
        }
        String[] fields = Files.readString(file).strip().split("\\s+");
        try {
            if (fields.length != 4) {
                throw new IllegalArgumentException("Expected four height values");
            }
            return new HeightSettings(Integer.parseInt(fields[0]), Integer.parseInt(fields[1]),
                    new BuildHeight.Range(Integer.parseInt(fields[2]), Integer.parseInt(fields[3])));
        } catch (IllegalArgumentException ex) {
            throw new IOException("Invalid height settings in " + file, ex);
        }
    }

    public void write(Path root) throws IOException {
        Path temporary = Files.createTempFile(root, "flexible-build-height-", ".tmp");
        try {
            Files.writeString(temporary, minY + " " + maxY + " " + allowed.min() + " " + allowed.max() + "\n");
            Files.move(temporary, root.resolve("flexible-build-height.txt"),
                    StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
