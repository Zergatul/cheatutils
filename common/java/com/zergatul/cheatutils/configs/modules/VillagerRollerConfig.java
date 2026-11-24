package com.zergatul.cheatutils.configs.modules;

import com.zergatul.cheatutils.configs.InteractionConfig;
import com.zergatul.cheatutils.configs.ImmutableConfigWithUpdateOptions;
import org.jspecify.annotations.Nullable;

public record VillagerRollerConfig(
        boolean autoRotate,
        @Nullable String code
) implements ImmutableConfigWithUpdateOptions<VillagerRollerConfig.UpdateOptions>, InteractionConfig {

    public VillagerRollerConfig {
        if (code != null && code.isBlank()) {
            code = null;
        }
    }

    public static VillagerRollerConfig defaults() {
        return new Builder()
                .autoRotate(false)
                .code(null)
                .build();
    }

    @Override
    public double getMaxRange() {
        return 4;
    }

    @Override
    public boolean shouldAutoRotate() {
        return autoRotate;
    }

    // <generated-code>

    public VillagerRollerConfig withAutoRotate(boolean autoRotate) {
        return Builder.from(this).autoRotate(autoRotate).build();
    }

    public VillagerRollerConfig withCode(@Nullable String code) {
        return Builder.from(this).code(code).build();
    }

    @Override
    public VillagerRollerConfig withOptions(UpdateOptions options) {
        return Builder.from(this)
                .autoRotate(options.autoRotate())
                .build();
    }

    public record UpdateOptions(
            boolean autoRotate
    ) {}

    public static class Builder {

        private boolean autoRotate;
        private @Nullable String code;

        private Builder() {}

        public static Builder from(VillagerRollerConfig config) {
            return new Builder()
                    .autoRotate(config.autoRotate)
                    .code(config.code);
        }

        public Builder autoRotate(boolean autoRotate) {
            this.autoRotate = autoRotate;
            return this;
        }

        public Builder code(@Nullable String code) {
            this.code = code;
            return this;
        }

        public VillagerRollerConfig build() {
            return new VillagerRollerConfig(autoRotate, code);
        }
    }

    // </generated-code>
}