package com.zergatul.cheatutils.scripting.types;

import com.zergatul.scripting.Getter;
import com.zergatul.scripting.MethodDescription;
import com.zergatul.scripting.type.CustomType;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.StringUtil;

@CustomType(name = "TextStyle")
public class StyleWrapper {

    private final Style inner;

    public StyleWrapper(Style style) {
        this.inner = style;
    }

    @Getter(name = "isBold")
    public boolean isBold() {
        return inner.isBold();
    }

    @Getter(name = "hasClickEvent")
    public boolean hasClickEvent() {
        return inner.getClickEvent() != null;
    }

    @Getter(name = "hasHoverEvent")
    public boolean hasHoverEvent() {
        return inner.getHoverEvent() != null;
    }

    @Getter(name = "clickEventType")
    public String getClickEventType() {
        ClickEvent event = inner.getClickEvent();
        if (event == null) {
            return "";
        }
        return event.getAction().toString();
    }

    @Getter(name = "hoverEventType")
    public String getHoverEventType() {
        HoverEvent event = inner.getHoverEvent();
        if (event == null) {
            return "";
        }

        return event.getAction().toString();
    }

    @Getter(name = "hoverText")
    public ComponentWrapper getHoverText() {
        HoverEvent event = inner.getHoverEvent();
        if (event == null) {
            return ComponentWrapper.EMPTY;
        }
        if (event.getAction() == HoverEvent.Action.SHOW_TEXT) {
            return new ComponentWrapper(event.getValue(HoverEvent.Action.SHOW_TEXT));
        } else {
            return ComponentWrapper.EMPTY;
        }
    }

    @MethodDescription("""
            If click event type is RUN_COMMAND or SUGGEST_COMMAND, sends this command to server.
            Other click event types are ignored.
            Returns true on success.
            """)
    public boolean click() {
        ClickEvent event = inner.getClickEvent();
        if (event == null) {
            return false;
        }

        return switch (event.getAction()) {
            case RUN_COMMAND -> executeCommand(event.getValue());
            case SUGGEST_COMMAND -> executeCommand(event.getValue());
            default -> false;
        };
    }

    private boolean executeCommand(String command) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return false;
        }
        // 1.21.1: no sendUnattendedCommand and Commands.trimOptionalPrefix, filter like Screen.handleComponentClicked does
        command = StringUtil.filterText(command);
        return mc.player.connection.sendUnsignedCommand(command.startsWith("/") ? command.substring(1) : command);
    }
}