package com.zergatul.cheatutils.web;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.abort;

class LocalFilesHandlerTest {

    @Test
    void servesOnlyFilesUnderMods(@TempDir Path game) throws IOException {
        Path mods = Files.createDirectory(game.resolve("mods"));
        Path nested = Files.createDirectory(mods.resolve("assets"));
        Path file = Files.createFile(nested.resolve("test.png"));
        Files.createFile(game.resolve("private.txt"));

        assertEquals(file.toRealPath(), LocalFilesHandler.resolveFile(mods, "assets/test.png"));
        assertNull(LocalFilesHandler.resolveFile(mods, "assets"));
        assertNull(LocalFilesHandler.resolveFile(mods, "missing"));
        assertNull(LocalFilesHandler.resolveFile(mods, file.toAbsolutePath().toString()));
        assertNull(LocalFilesHandler.resolveFile(mods, "../private.txt"));
        assertNull(LocalFilesHandler.resolveFile(mods, "..\\private.txt"));
        assertNull(LocalFilesHandler.resolveFile(mods, URI.create("%2e%2e%2fprivate.txt").getPath()));
        assertNull(LocalFilesHandler.resolveFile(mods, "bad\0name"));
    }

    @Test
    void rejectsLinksOutsideMods(@TempDir Path game) throws IOException {
        Path mods = Files.createDirectory(game.resolve("mods"));
        Path outside = Files.createDirectory(game.resolve("mods-other"));
        Files.createFile(outside.resolve("private.txt"));
        try {
            Files.createSymbolicLink(mods.resolve("link"), outside);
        } catch (IOException | UnsupportedOperationException exception) {
            abort("Cannot create symbolic link: " + exception);
        }
        assertNull(LocalFilesHandler.resolveFile(mods, "link/private.txt"));
    }
}