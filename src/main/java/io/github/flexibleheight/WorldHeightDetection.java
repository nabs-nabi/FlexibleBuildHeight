package io.github.flexibleheight;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.regex.Pattern;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.visitors.CollectFields;
import net.minecraft.nbt.visitors.FieldSelector;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.chunk.storage.RegionFileVersion;

public final class WorldHeightDetection {
    public record Geometry(int minY, int height, int logicalHeight) {}

    private static final Geometry EXPANDED = new Geometry(-2000, 3008, 3001);
    private static final Geometry EARLY_FLEXIBLE = new Geometry(-256, 1024, 384);
    private static final Pattern REGION_NAME = Pattern.compile("r\\.(-?\\d+)\\.(-?\\d+)\\.mca");
    public record WorldPaths(Path root, Path region) {}
    public static final Map<PackRepository, WorldPaths> WORLD_PATHS = Collections.synchronizedMap(new WeakHashMap<>());
    public static final Map<ResourceManager, WorldHeightDetection> LOADS =
            Collections.synchronizedMap(new WeakHashMap<>());

    private final WorldPaths paths;
    private final Path regionDirectory;
    private final boolean legacyPack;
    private boolean checked;
    private HeightSettings configured;
    private Geometry geometry;
    private boolean scanned;

    public WorldHeightDetection(WorldPaths paths, boolean legacyPack) {
        this.paths = paths;
        this.regionDirectory = paths.region();
        this.legacyPack = legacyPack;
    }

    public synchronized Geometry geometry(int originalMin, int originalHeight) {
        if (!checked) {
            try {
                configured = HeightSettings.read(paths.root());
                checked = true;
            } catch (IOException ex) {
                throw new IllegalStateException("Could not safely determine the saved Overworld height in "
                        + regionDirectory, ex);
            }
        }
        if (configured != null) {
            int min = Math.min(originalMin, configured.minY());
            int max = Math.max(originalMin + originalHeight - 1, configured.maxY());
            if (min != originalMin || max != originalMin + originalHeight - 1) {
                int height = max - min + 1;
                return new Geometry(min, height, height);
            }
            return null;
        }
        if (originalMin != -64 || originalHeight != 384) {
            return null;
        }
        if (!scanned) {
            try {
                geometry = legacyPack ? EXPANDED : scanRegions();
                scanned = true;
            } catch (IOException ex) {
                throw new IllegalStateException("Could not detect the saved Overworld height in " + regionDirectory, ex);
            }
        }
        return geometry;
    }

    private Geometry scanRegions() throws IOException {
        if (!Files.isDirectory(regionDirectory)) {
            return null;
        }
        Geometry detected = null;
        try (var files = Files.newDirectoryStream(regionDirectory, "r.*.*.mca")) {
            for (Path path : files) {
                var name = REGION_NAME.matcher(path.getFileName().toString());
                if (!name.matches()) {
                    continue;
                }
                int regionX = Integer.parseInt(name.group(1));
                int regionZ = Integer.parseInt(name.group(2));
                try (var file = new RandomAccessFile(path.toFile(), "r")) {
                    if (file.length() < 4096) {
                        continue;
                    }
                    byte[] offsets = new byte[4096];
                    file.readFully(offsets);
                    ByteBuffer header = ByteBuffer.wrap(offsets);
                    for (int index = 0; header.hasRemaining(); index++) {
                        int sector = header.getInt() >>> 8;
                        if (sector == 0) {
                            continue;
                        }
                        file.seek(sector * 4096L);
                        int size = file.readInt();
                        int compression = file.readUnsignedByte();
                        RegionFileVersion codec = RegionFileVersion.fromId(compression & 127);
                        if (codec == null || size < 1 || size > 255 * 4096) {
                            throw new IOException("Invalid chunk header in " + path);
                        }
                        int chunkX = regionX * 32 + index % 32;
                        int chunkZ = regionZ * 32 + index / 32;
                        int minSection;
                        if ((compression & 128) != 0) {
                            Path external = regionDirectory.resolve("c." + chunkX + "." + chunkZ + ".mcc");
                            try (var stream = Files.newInputStream(external);
                                    var input = new DataInputStream(codec.wrap(stream))) {
                                minSection = readMinSection(input);
                            }
                        } else {
                            byte[] bytes = new byte[size - 1];
                            file.readFully(bytes);
                            try (var input = new DataInputStream(codec.wrap(new ByteArrayInputStream(bytes)))) {
                                minSection = readMinSection(input);
                            }
                        }
                        if (minSection == (EXPANDED.minY() >> 4)) {
                            return EXPANDED;
                        }
                        if (minSection == (EARLY_FLEXIBLE.minY() >> 4)) {
                            detected = EARLY_FLEXIBLE;
                        } else if (minSection < -4) {
                            throw new IOException("Unknown saved minimum section " + minSection
                                    + "; restore the datapack or mod that defines this world's height.");
                        }
                    }
                }
            }
        }
        return detected;
    }

    private static int readMinSection(DataInputStream input) throws IOException {
        var fields = new CollectFields(new FieldSelector(IntTag.TYPE, "yPos"));
        NbtIo.parse(input, fields, NbtAccounter.create(32L * 1024 * 1024));
        return fields.getResult() instanceof CompoundTag tag ? tag.getIntOr("yPos", -4) : -4;
    }
}
