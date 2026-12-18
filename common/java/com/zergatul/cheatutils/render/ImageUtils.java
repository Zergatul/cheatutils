package com.zergatul.cheatutils.render;

import com.mojang.blaze3d.platform.NativeImage;

import java.io.IOException;
import java.io.UncheckedIOException;

public class ImageUtils {

    public static byte[] toPng(NativeImage image) {
        // 1.21.1: NativeImage has no getPointer(), asByteArray() encodes the same PNG with STB
        try {
            return image.asByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}