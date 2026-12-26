package com.zergatul.cheatutils.configs.modules;

import com.zergatul.cheatutils.configs.ImmutableConfig;
import com.zergatul.cheatutils.utils.MathUtils;

public record CoreConfig(
        int port,
        ListenMode listenMode,
        String listenIp,
        boolean advancedScripting
) implements ImmutableConfig {

    public enum ListenMode { LOCALHOST, ALL, SPECIFIC }

    public CoreConfig {
        port = MathUtils.clamp(port, 1, 65535);
        if (listenMode == null) {
            listenMode = ListenMode.LOCALHOST;
        }
        listenIp = listenIp == null ? "127.0.0.1" : listenIp.trim();
    }

    public static CoreConfig defaults() {
        return new Builder()
                .port(5005)
                .listenMode(ListenMode.LOCALHOST)
                .listenIp("127.0.0.1")
                .advancedScripting(false)
                .build();
    }

    public boolean hasSameServerSettings(CoreConfig other) {
        return port == other.port && listenMode == other.listenMode && listenIp.equals(other.listenIp);
    }

    // <generated-code>

    public CoreConfig withPort(int port) {
        return Builder.from(this).port(port).build();
    }

    public CoreConfig withListenMode(ListenMode listenMode) {
        return Builder.from(this).listenMode(listenMode).build();
    }

    public CoreConfig withListenIp(String listenIp) {
        return Builder.from(this).listenIp(listenIp).build();
    }

    public CoreConfig withAdvancedScripting(boolean advancedScripting) {
        return Builder.from(this).advancedScripting(advancedScripting).build();
    }

    public static class Builder {

        private int port;
        private ListenMode listenMode;
        private String listenIp;
        private boolean advancedScripting;

        private Builder() {}

        public static Builder from(CoreConfig config) {
            return new Builder()
                    .port(config.port)
                    .listenMode(config.listenMode)
                    .listenIp(config.listenIp)
                    .advancedScripting(config.advancedScripting);
        }

        public Builder port(int port) {
            this.port = port;
            return this;
        }

        public Builder listenMode(ListenMode listenMode) {
            this.listenMode = listenMode;
            return this;
        }

        public Builder listenIp(String listenIp) {
            this.listenIp = listenIp;
            return this;
        }

        public Builder advancedScripting(boolean advancedScripting) {
            this.advancedScripting = advancedScripting;
            return this;
        }

        public CoreConfig build() {
            return new CoreConfig(port, listenMode, listenIp, advancedScripting);
        }
    }

    // </generated-code>
}