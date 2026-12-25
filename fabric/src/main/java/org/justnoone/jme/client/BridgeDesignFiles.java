/*
 * MAGIC Bridge Creator. Licence notices: THIRD_PARTY_NOTICES (in the jar).
 */
package org.justnoone.jme.client;

import net.minecraft.client.MinecraftClient;
import org.justnoone.jme.bridge.BridgeDesign;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Bridge designs as files in {@code magic_bridges} in the game's folder. Folders inside it are listed too, one level deep.
 */
public final class BridgeDesignFiles {

    private static final String FOLDER = "magic_bridges";
    private static final String MIX_FOLDER = "schemes";
    private static final String EXTENSION = ".json";
    private static final long MAX_FILE_SIZE = 12_000_000;

    private BridgeDesignFiles() {
    }

    private static Path folder() {
        return MinecraftClient.getInstance().runDirectory.toPath().resolve(FOLDER);
    }

    /**
     * The files' names with their folder, the newest first.
     */
    public static List<String> list() {
        final Path folder = folder();
        if (!Files.isDirectory(folder)) {
            return new ArrayList<>();
        }
        try (final Stream<Path> files = Files.walk(folder, 2)) {
            return files.filter(path -> path.toString().endsWith(EXTENSION) && Files.isRegularFile(path))
                    .sorted(Comparator.comparingLong(path -> -path.toFile().lastModified()))
                    .map(path -> folder.relativize(path).toString().replace('\\', '/'))
                    .collect(Collectors.toList());
        } catch (IOException | java.io.UncheckedIOException e) {
            return new ArrayList<>();
        }
    }

    public static boolean exists(String name) {
        return Files.exists(folder().resolve(fileName(name)));
    }

    /**
     * @return the file's name
     */
    public static String write(String name, BridgeDesign design) throws IOException {
        final String fileName = fileName(name);
        Files.createDirectories(folder());
        Files.write(folder().resolve(fileName), design.toJson().getBytes(StandardCharsets.UTF_8));
        return fileName;
    }

    /**
     * @throws IllegalArgumentException if it is not a design
     */
    public static BridgeDesign read(String name) throws IOException {
        return BridgeDesign.fromJson(readText(folder().resolve(name)), BridgeDesignFiles::readMix);
    }

    private static String readMix(String name) {
        final Path fileName = folder().getFileSystem().getPath(name).getFileName();
        if (fileName == null) {
            return null;
        }
        try {
            return readText(folder().resolve(MIX_FOLDER).resolve(fileName));
        } catch (IOException e) {
            return null;
        }
    }

    private static String readText(Path path) throws IOException {
        if (!path.normalize().startsWith(folder()) || Files.size(path) > MAX_FILE_SIZE) {
            throw new IOException("Not a design file: " + path.getFileName());
        }
        return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
    }

    private static String fileName(String name) {
        final String safe = name.trim().replaceAll("[^\\p{L}\\p{N} ._()-]", "_").replace("..", "_");
        return (safe.isEmpty() ? "bridge" : safe) + EXTENSION;
    }
}
