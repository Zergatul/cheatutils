package com.zergatul.cheatutils.configs.modules;

import com.zergatul.cheatutils.configs.ImmutableConfigWithUpdateOptions;
import com.zergatul.cheatutils.configs.ToggleableConfig;
import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import org.jspecify.annotations.Nullable;

/**
 * @param interaction used for all actions script requests: placing blocks, using items on blocks, breaking blocks
 */
public record BlockAutomationConfig(
        boolean enabled,
        InteractionConfig interaction,
        @Nullable String code
) implements ImmutableConfigWithUpdateOptions<BlockAutomationConfig.UpdateOptions>, ToggleableConfig<BlockAutomationConfig> {

    public BlockAutomationConfig {
        if (interaction == null) {
            interaction = InteractionConfig.defaults();
        }

        if (code != null && code.isBlank()) {
            code = null;
        }
    }

    public static BlockAutomationConfig defaults() {
        return new Builder()
                .enabled(false)
                .interaction(InteractionConfig.defaults())
                .code(null)
                .build();
    }

    // <generated-code>

    public BlockAutomationConfig withEnabled(boolean enabled) {
        return Builder.from(this).enabled(enabled).build();
    }

    public BlockAutomationConfig withInteraction(InteractionConfig interaction) {
        return Builder.from(this).interaction(interaction).build();
    }

    public BlockAutomationConfig withCode(@Nullable String code) {
        return Builder.from(this).code(code).build();
    }

    @Override
    public BlockAutomationConfig withOptions(UpdateOptions options) {
        return Builder.from(this)
                .enabled(options.enabled())
                .interaction(options.interaction())
                .build();
    }

    public record UpdateOptions(
            boolean enabled,
            InteractionConfig interaction
    ) {}

    public static class Builder {

        private boolean enabled;
        private InteractionConfig interaction;
        private @Nullable String code;

        private Builder() {}

        public static Builder from(BlockAutomationConfig config) {
            return new Builder()
                    .enabled(config.enabled)
                    .interaction(config.interaction)
                    .code(config.code);
        }

        public Builder enabled(boolean enabled) {
            this.enabled = enabled;
            return this;
        }

        public Builder interaction(InteractionConfig interaction) {
            this.interaction = interaction;
            return this;
        }

        public Builder code(@Nullable String code) {
            this.code = code;
            return this;
        }

        public BlockAutomationConfig build() {
            return new BlockAutomationConfig(enabled, interaction, code);
        }
    }

    // </generated-code>
}