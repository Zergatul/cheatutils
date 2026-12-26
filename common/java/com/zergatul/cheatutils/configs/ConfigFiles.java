package com.zergatul.cheatutils.configs;

import java.io.File;
import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.file.Files;

public class ConfigFiles {

    /**
     * 1.20.1: default charset on Java 17 depends on the platform, usually it is not UTF-8 on Windows. Configs are saved
     * in UTF-8, but older versions of the mod used default charset. Such files with non-ASCII text are not valid UTF-8.
     */
    public static String read(File file) throws IOException {
        try {
            return Files.readString(file.toPath());
        } catch (CharacterCodingException e) {
            return new String(Files.readAllBytes(file.toPath()), Charset.forName(System.getProperty("native.encoding")));
        }
    }
}
