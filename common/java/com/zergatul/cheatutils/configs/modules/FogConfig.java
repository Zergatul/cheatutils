package com.zergatul.cheatutils.configs.modules;

import com.zergatul.cheatutils.configs.ImmutableConfig;
import com.zergatul.cheatutils.configs.ToggleableConfig;

public record FogConfig(
        boolean enabled,
        String method
) implements ImmutableConfig, ToggleableConfig<FogConfig> {

    public static final String METHOD_SKIP_SETUP_FOG = "SkipSetupFog";
    public static final String METHOD_MODIFY_FOG_DISTANCES = "FogDistanceMod";

    public FogConfig {
        if (!METHOD_SKIP_SETUP_FOG.equals(method)) {
            method = METHOD_MODIFY_FOG_DISTANCES;
        }
    }

    public static FogConfig defaults() {
        return new Builder()
                .enabled(false)
                .method(METHOD_MODIFY_FOG_DISTANCES)
                .build();
    }

    // <generated-code>

    public FogConfig withEnabled(boolean enabled) {
        return Builder.from(this).enabled(enabled).build();
    }

    public FogConfig withMethod(String method) {
        return Builder.from(this).method(method).build();
    }

    public static class Builder {

        private boolean enabled;
        private String method;

        private Builder() {}

        public static Builder from(FogConfig config) {
            return new Builder()
                    .enabled(config.enabled)
                    .method(config.method);
        }

        public Builder enabled(boolean enabled) {
            this.enabled = enabled;
            return this;
        }

        public Builder method(String method) {
            this.method = method;
            return this;
        }

        public FogConfig build() {
            return new FogConfig(enabled, method);
        }
    }

    // </generated-code>
}