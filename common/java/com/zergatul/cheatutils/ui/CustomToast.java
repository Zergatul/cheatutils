package com.zergatul.cheatutils.ui;

import com.google.common.collect.ImmutableList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.util.List;
import java.util.stream.Stream;

@NullMarked
public class CustomToast implements Toast {

    private static final ResourceLocation BACKGROUND_SPRITE = ResourceLocation.withDefaultNamespace("toast/system");
    private static final int MAX_LINE_SIZE = 200;
    private static final int LINE_SPACING = 12;
    private static final int MARGIN = 10;
    private static final int TEXT_X_START = 18;

    private final Duration duration;
    private List<FormattedCharSequence> titleLines;
    private List<FormattedCharSequence> messageLines;
    private long lastChanged;
    private boolean changed;
    private int width;
    private Toast.Visibility wantedVisibility = Toast.Visibility.HIDE;

    public CustomToast(Duration duration, Component title, @Nullable Component message) {
        this.duration = duration;
        this.update(title, message);
    }

    @Override
    public int width() {
        return this.width;
    }

    @Override
    public int height() {
        int titleHeight = (this.titleLines.size() - 1) * LINE_SPACING;
        int messageHeight = Math.max(this.messageLines.size(), 1) * LINE_SPACING;
        return 2 * MARGIN + titleHeight + messageHeight;
    }

    // 1.21.1: Toast has no getWantedVisibility/update, render returns the visibility
    private void update(ToastComponent manager, long fullyVisibleForMs) {
        if (this.changed) {
            this.lastChanged = fullyVisibleForMs;
            this.changed = false;
        }

        double timeToDisplayUpdate = this.duration.toMillis() * manager.getNotificationDisplayTimeMultiplier();
        long timeSinceUpdate = fullyVisibleForMs - this.lastChanged;
        this.wantedVisibility = timeSinceUpdate < timeToDisplayUpdate ? Toast.Visibility.SHOW : Toast.Visibility.HIDE;
    }

    @Override
    public Toast.Visibility render(GuiGraphics graphics, ToastComponent manager, long fullyVisibleForMs) {
        this.update(manager, fullyVisibleForMs);
        Font font = manager.getMinecraft().font;
        this.renderBackground(graphics);
        if (this.messageLines.isEmpty()) {
            this.renderTextLines(graphics, font, this.titleLines, LINE_SPACING, -256);
        } else {
            this.renderTextLines(graphics, font, this.titleLines, 7, -256);
            this.renderTextLines(graphics, font, this.messageLines, 7 + this.titleLines.size() * LINE_SPACING, -1);
        }
        return this.wantedVisibility;
    }

    // 1.21.1: the toast/system sprite has no nine-slice scaling, so draw it in rows like SystemToast
    private void renderBackground(GuiGraphics graphics) {
        int width = this.width();
        int height = this.height();
        int bottom = Math.min(4, height - 28);
        this.renderBackgroundRow(graphics, width, 0, 0, 28);
        for (int y = 28; y < height - bottom; y += 10) {
            this.renderBackgroundRow(graphics, width, 16, y, Math.min(16, height - y - bottom));
        }
        this.renderBackgroundRow(graphics, width, 32 - bottom, height - bottom, bottom);
    }

    private void renderBackgroundRow(GuiGraphics graphics, int width, int v, int y, int height) {
        int left = v == 0 ? 20 : 5;
        int right = Math.min(60, width - left);
        graphics.blitSprite(BACKGROUND_SPRITE, 160, 32, 0, v, 0, y, left, height);
        for (int x = left; x < width - right; x += 64) {
            graphics.blitSprite(BACKGROUND_SPRITE, 160, 32, 32, v, x, y, Math.min(64, width - x - right), height);
        }
        graphics.blitSprite(BACKGROUND_SPRITE, 160, 32, 160 - right, v, width - right, y, right, height);
    }

    private void renderTextLines(
            GuiGraphics graphics,
            Font font,
            List<FormattedCharSequence> textLines,
            int yStart,
            int textColor
    ) {
        for (int i = 0; i < textLines.size(); i++) {
            graphics.drawString(font, textLines.get(i), TEXT_X_START, yStart + i * LINE_SPACING, textColor, false);
        }
    }

    private void update(final Component title, final @Nullable Component message) {
        this.titleLines = splitToLength(title);
        this.messageLines = nullToEmpty(message);
        this.recalculateWidth();
    }

    private void recalculateWidth() {
        int width = Math.max(
                160, // 1.21.1: no Toast.DEFAULT_WIDTH
                Stream.concat(this.titleLines.stream(), this.messageLines.stream())
                        .mapToInt(Minecraft.getInstance().font::width)
                        .max()
                        .orElse(MAX_LINE_SIZE));
        this.width = width + 3 * MARGIN;
    }

    private static List<FormattedCharSequence> nullToEmpty(final @Nullable Component text) {
        return text == null ? ImmutableList.of() : splitToLength(text);
    }

    private static List<FormattedCharSequence> splitToLength(final Component text) {
        return Minecraft.getInstance().font.split(text, MAX_LINE_SIZE);
    }
}