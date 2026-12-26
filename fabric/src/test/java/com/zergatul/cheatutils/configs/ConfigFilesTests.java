package com.zergatul.cheatutils.configs;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

public class ConfigFilesTests {

    @TempDir
    private Path directory;

    @Test
    public void readsFileSavedByWriter() throws IOException {
        Path file = directory.resolve("config.json");
        ConfigWriterQueue.writeAtomically(file.toFile(), "{\"name\":\"\u2665 \u0411\u0430\u0437\u0430\"}");
        assertEquals("{\"name\":\"\u2665 \u0411\u0430\u0437\u0430\"}", ConfigFiles.read(file.toFile()));
    }

    /** older versions of the mod used default charset */
    @Test
    public void readsFileInPlatformCharset() throws IOException {
        Charset charset = Charset.forName(System.getProperty("native.encoding"));
        String text = charset.newEncoder().canEncode('\u00E9') ? "caf\u00E9" : "\u0411\u0430\u0437\u0430";
        assumeTrue(charset.newEncoder().canEncode(text));

        Path file = directory.resolve("config.json");
        Files.writeString(file, "{\"name\":\"" + text + "\"}", charset);
        assertEquals("{\"name\":\"" + text + "\"}", ConfigFiles.read(file.toFile()));
    }
}
