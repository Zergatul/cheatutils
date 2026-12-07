package com.zergatul.cheatutils.configs.modules;

import com.zergatul.cheatutils.configs.ImmutableConfigWithUpdateOptions;
import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import org.jspecify.annotations.Nullable;

/**
 * @param interaction used for all actions: placing and breaking lectern, interacting with villager
 */
public record VillagerRollerConfig(
        InteractionConfig interaction,
        @Nullable String code
) implements ImmutableConfigWithUpdateOptions<VillagerRollerConfig.UpdateOptions> {

    public VillagerRollerConfig {
        if (interaction == null) {
            interaction = InteractionConfig.defaults();
        }

        if (code != null && code.isBlank()) {
            code = null;
        }
    }

    public static VillagerRollerConfig defaults() {
        return new Builder()
                .interaction(InteractionConfig.defaults())
                .code(null)
                .build();
    }

    // <generated-code>

    public VillagerRollerConfig withInteraction(InteractionConfig interaction) {
        return Builder.from(this).interaction(interaction).build();
    }

    public VillagerRollerConfig withCode(@Nullable String code) {
        return Builder.from(this).code(code).build();
    }

    @Override
    public VillagerRollerConfig withOptions(UpdateOptions options) {
        return Builder.from(this)
                .interaction(options.interaction())
                .build();
    }

    public record UpdateOptions(
            InteractionConfig interaction
    ) {}

    public static class Builder {

        private InteractionConfig interaction;
        private @Nullable String code;

        private Builder() {}

        public static Builder from(VillagerRollerConfig config) {
            return new Builder()
                    .interaction(config.interaction)
                    .code(config.code);
        }

        public Builder interaction(InteractionConfig interaction) {
            this.interaction = interaction;
            return this;
        }

        public Builder code(@Nullable String code) {
            this.code = code;
            return this;
        }

        public VillagerRollerConfig build() {
            return new VillagerRollerConfig(interaction, code);
        }
    }

    // </generated-code>
}