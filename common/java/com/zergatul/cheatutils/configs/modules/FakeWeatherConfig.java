package com.zergatul.cheatutils.configs.modules;

import com.zergatul.cheatutils.configs.ImmutableConfig;
import com.zergatul.cheatutils.configs.ToggleableConfig;

public record FakeWeatherConfig(
        boolean enabled
) implements ImmutableConfig, ToggleableConfig<FakeWeatherConfig> {

    public static FakeWeatherConfig defaults() {
        return new Builder()
                .enabled(false)
                .build();
    }

    // <generated-code>

    public FakeWeatherConfig withEnabled(boolean enabled) {
        return Builder.from(this).enabled(enabled).build();
    }

    public static class Builder {

        private boolean enabled;

        private Builder() {}

        public static Builder from(FakeWeatherConfig config) {
            return new Builder()
                    .enabled(config.enabled);
        }

        public Builder enabled(boolean enabled) {
            this.enabled = enabled;
            return this;
        }

        public FakeWeatherConfig build() {
            return new FakeWeatherConfig(enabled);
        }
    }

    // </generated-code>
}