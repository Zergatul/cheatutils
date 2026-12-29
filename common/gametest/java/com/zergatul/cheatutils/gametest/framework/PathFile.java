package com.zergatul.cheatutils.gametest.framework;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** File in any file system, not only the default one. Supports only methods used by the world storage. */
public final class PathFile extends File {

    private final transient Path path;

    public PathFile(Path path) {
        super(path.toString());
        this.path = path;
    }

    @Override
    public Path toPath() {
        return path;
    }

    @Override
    public boolean exists() {
        return Files.exists(path);
    }

    @Override
    public boolean isFile() {
        return Files.isRegularFile(path);
    }

    @Override
    public boolean isDirectory() {
        return Files.isDirectory(path);
    }

    @Override
    public boolean mkdirs() {
        try {
            Files.createDirectories(path);
            return true;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}