package com.zergatul.cheatutils.configs.modules;

import com.zergatul.cheatutils.collections.ImmutableList;
import com.zergatul.cheatutils.configs.ImmutableConfig;
import com.zergatul.cheatutils.utils.MathUtils;

import java.util.Locale;
import java.util.Objects;

public record CoreConfig(
        int port,
        ListenMode listenMode,
        String listenIp,
        ImmutableList<String> allowedHosts,
        boolean advancedScripting
) implements ImmutableConfig {

    public enum ListenMode { LOCALHOST, ALL, SPECIFIC }

    public CoreConfig {
        port = MathUtils.clamp(port, 1, 65535);
        if (listenMode == null) {
            listenMode = ListenMode.LOCALHOST;
        }
        listenIp = listenIp == null ? "127.0.0.1" : listenIp.trim();
        allowedHosts = allowedHosts == null ? ImmutableList.empty() : new ImmutableList<>(allowedHosts.stream()
                .filter(Objects::nonNull)
                .map(host -> host.trim().toLowerCase(Locale.ROOT))
                .filter(host -> !host.isEmpty())
                .distinct()
                .toList());
    }

    public static CoreConfig defaults() {
        return new Builder()
                .port(5005)
                .listenMode(ListenMode.LOCALHOST)
                .listenIp("127.0.0.1")
                .allowedHosts(ImmutableList.empty())
                .advancedScripting(false)
                .build();
    }

    /** Allowed hosts are not compared: they are checked on every request and don't need a server restart. */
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

    public CoreConfig withAllowedHosts(ImmutableList<String> allowedHosts) {
        return Builder.from(this).allowedHosts(allowedHosts).build();
    }

    public CoreConfig withAdvancedScripting(boolean advancedScripting) {
        return Builder.from(this).advancedScripting(advancedScripting).build();
    }

    public static class Builder {

        private int port;
        private ListenMode listenMode;
        private String listenIp;
        private ImmutableList<String> allowedHosts;
        private boolean advancedScripting;

        private Builder() {}

        public static Builder from(CoreConfig config) {
            return new Builder()
                    .port(config.port)
                    .listenMode(config.listenMode)
                    .listenIp(config.listenIp)
                    .allowedHosts(config.allowedHosts)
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

        public Builder allowedHosts(ImmutableList<String> allowedHosts) {
            this.allowedHosts = allowedHosts;
            return this;
        }

        public Builder advancedScripting(boolean advancedScripting) {
            this.advancedScripting = advancedScripting;
            return this;
        }

        public CoreConfig build() {
            return new CoreConfig(port, listenMode, listenIp, allowedHosts, advancedScripting);
        }
    }

    // </generated-code>
}