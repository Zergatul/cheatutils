package com.zergatul.cheatutils.configs.modules;

import com.zergatul.cheatutils.configs.ImmutableConfig;
import com.zergatul.cheatutils.configs.ToggleableConfig;

public record NoWeatherConfig(
        boolean enabled
) implements ImmutableConfig, ToggleableConfig<NoWeatherConfig> {

    public static NoWeatherConfig defaults() {
        return new Builder()
                .enabled(false)
                .build();
    }

    // <generated-code>

    public NoWeatherConfig withEnabled(boolean enabled) {
        return Builder.from(this).enabled(enabled).build();
    }

    public static class Builder {

        private boolean enabled;

        private Builder() {}

        public static Builder from(NoWeatherConfig config) {
            return new Builder()
                    .enabled(config.enabled);
        }

        public Builder enabled(boolean enabled) {
            this.enabled = enabled;
            return this;
        }

        public NoWeatherConfig build() {
            return new NoWeatherConfig(enabled);
        }
    }

    // </generated-code>
}