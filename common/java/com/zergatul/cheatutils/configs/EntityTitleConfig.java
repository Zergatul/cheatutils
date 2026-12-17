package com.zergatul.cheatutils.configs;

public class EntityTitleConfig implements Sanitizable {

    public String hpPrefix;
    public FontConfig titleFont;
    public FontConfig enchantmentFont;

    public EntityTitleConfig() {
        hpPrefix = "\u2665";
        titleFont = new FontConfig();
        enchantmentFont = new FontConfig();
    }

    @Override
    public void sanitize() {
        if (titleFont == null) {
            titleFont = new FontConfig();
        }
        titleFont.sanitize();

        if (enchantmentFont == null) {
            enchantmentFont = new FontConfig();
        }
        enchantmentFont.sanitize();
    }
}