package com.zergatul.cheatutils.configs.modules;

import com.zergatul.cheatutils.configs.ImmutableConfig;
import com.zergatul.cheatutils.configs.ModuleStateProvider;
import com.zergatul.cheatutils.configs.Sanitizable;

public record BaseFinderConfig(
        boolean enabled,
        boolean includeContainers,
        boolean includeWorkstations,
        boolean includeShulkerBoxes,
        int clusterDistance,
        int minClusterSize,
        int rescanInterval,
        int maxWidth,
        int maxHeight,
        int maxDepth,
        float lineWidth
) implements ImmutableConfig, ModuleStateProvider, Sanitizable {

    public BaseFinderConfig {
        clusterDistance = clamp(clusterDistance, 4, 64);
        minClusterSize = clamp(minClusterSize, 2, 128);
        rescanInterval = clamp(rescanInterval, 1, 200);
        maxWidth = clamp(maxWidth, 8, 256);
        maxHeight = clamp(maxHeight, 8, 128);
        maxDepth = clamp(maxDepth, 8, 256);
        if (!Float.isFinite(lineWidth)) {
            lineWidth = 2.0f;
        }
        lineWidth = Math.max(0.5f, Math.min(10.0f, lineWidth));
    }

    public static BaseFinderConfig defaults() {
        return new BaseFinderConfig(false, true, true, true, 12, 3, 20, 48, 32, 48, 2.0f);
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public void sanitize() {}

    public BaseFinderConfig withEnabled(boolean value) {
        return new BaseFinderConfig(value, includeContainers, includeWorkstations, includeShulkerBoxes,
                clusterDistance, minClusterSize, rescanInterval, maxWidth, maxHeight, maxDepth, lineWidth);
    }

    public BaseFinderConfig withIncludeContainers(boolean value) {
        return new BaseFinderConfig(enabled, value, includeWorkstations, includeShulkerBoxes,
                clusterDistance, minClusterSize, rescanInterval, maxWidth, maxHeight, maxDepth, lineWidth);
    }

    public BaseFinderConfig withIncludeWorkstations(boolean value) {
        return new BaseFinderConfig(enabled, includeContainers, value, includeShulkerBoxes,
                clusterDistance, minClusterSize, rescanInterval, maxWidth, maxHeight, maxDepth, lineWidth);
    }

    public BaseFinderConfig withIncludeShulkerBoxes(boolean value) {
        return new BaseFinderConfig(enabled, includeContainers, includeWorkstations, value,
                clusterDistance, minClusterSize, rescanInterval, maxWidth, maxHeight, maxDepth, lineWidth);
    }

    public BaseFinderConfig withClusterDistance(int value) {
        return new BaseFinderConfig(enabled, includeContainers, includeWorkstations, includeShulkerBoxes,
                value, minClusterSize, rescanInterval, maxWidth, maxHeight, maxDepth, lineWidth);
    }

    public BaseFinderConfig withMinClusterSize(int value) {
        return new BaseFinderConfig(enabled, includeContainers, includeWorkstations, includeShulkerBoxes,
                clusterDistance, value, rescanInterval, maxWidth, maxHeight, maxDepth, lineWidth);
    }

    public BaseFinderConfig withRescanInterval(int value) {
        return new BaseFinderConfig(enabled, includeContainers, includeWorkstations, includeShulkerBoxes,
                clusterDistance, minClusterSize, value, maxWidth, maxHeight, maxDepth, lineWidth);
    }

    public BaseFinderConfig withMaxWidth(int value) {
        return new BaseFinderConfig(enabled, includeContainers, includeWorkstations, includeShulkerBoxes,
                clusterDistance, minClusterSize, rescanInterval, value, maxHeight, maxDepth, lineWidth);
    }

    public BaseFinderConfig withMaxHeight(int value) {
        return new BaseFinderConfig(enabled, includeContainers, includeWorkstations, includeShulkerBoxes,
                clusterDistance, minClusterSize, rescanInterval, maxWidth, value, maxDepth, lineWidth);
    }

    public BaseFinderConfig withMaxDepth(int value) {
        return new BaseFinderConfig(enabled, includeContainers, includeWorkstations, includeShulkerBoxes,
                clusterDistance, minClusterSize, rescanInterval, maxWidth, maxHeight, value, lineWidth);
    }

    public BaseFinderConfig withLineWidth(float value) {
        return new BaseFinderConfig(enabled, includeContainers, includeWorkstations, includeShulkerBoxes,
                clusterDistance, minClusterSize, rescanInterval, maxWidth, maxHeight, maxDepth, value);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
