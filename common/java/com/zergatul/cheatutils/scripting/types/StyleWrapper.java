package com.zergatul.cheatutils.scripting.types;

import com.zergatul.cheatutils.utils.ColorUtils;
import com.zergatul.scripting.Getter;
import com.zergatul.scripting.MethodDescription;
import com.zergatul.scripting.PropertyDescription;
import com.zergatul.scripting.type.CustomType;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.*;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.UUID;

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

    @Getter(name = "isItalic")
    public boolean isItalic() {
        return inner.isItalic();
    }

    @Getter(name = "isStrikethrough")
    public boolean isStrikethrough() {
        return inner.isStrikethrough();
    }

    @Getter(name = "isUnderlined")
    public boolean isUnderlined() {
        return inner.isUnderlined();
    }

    @Getter(name = "isObfuscated")
    public boolean isObfuscated() {
        return inner.isObfuscated();
    }

    @Getter(name = "hasClickEvent")
    public boolean hasClickEvent() {
        return inner.getClickEvent() != null;
    }

    @Getter(name = "hasColor")
    public boolean hasColor() {
        return inner.getColor() != null;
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

    @Getter(name = "color")
    public String getColor() {
        TextColor color = inner.getColor();
        if (color == null) {
            return "";
        }
        return ColorUtils.asHexRGB(color.getValue());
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

        // 1.20.1: HoverEvent.Action is a class, not an enum
        if (event.getAction() == HoverEvent.Action.SHOW_TEXT) {
            return new ComponentWrapper(event.getValue(HoverEvent.Action.SHOW_TEXT));
        } else {
            return ComponentWrapper.EMPTY;
        }
    }

    @Getter(name = "hoverTooltip")
    public ComponentWrapper[] getHoverTooltip() {
        HoverEvent event = inner.getHoverEvent();
        if (event == null) {
            return new ComponentWrapper[0];
        }

        if (event.getAction() == HoverEvent.Action.SHOW_TEXT) {
            return new ComponentWrapper[] { new ComponentWrapper(event.getValue(HoverEvent.Action.SHOW_TEXT)) };
        } else if (event.getAction() == HoverEvent.Action.SHOW_ITEM) {
            List<Component> components = Screen.getTooltipFromItem(Minecraft.getInstance(), event.getValue(HoverEvent.Action.SHOW_ITEM).getItemStack());
            return components.stream().map(ComponentWrapper::new).toArray(ComponentWrapper[]::new);
        } else if (event.getAction() == HoverEvent.Action.SHOW_ENTITY) {
            List<Component> components = event.getValue(HoverEvent.Action.SHOW_ENTITY).getTooltipLines();
            return components.stream().map(ComponentWrapper::new).toArray(ComponentWrapper[]::new);
        } else {
            return new ComponentWrapper[0];
        }
    }

    @Getter(name = "hoverItem")
    public ItemStackWrapper getHoverItem() {
        HoverEvent event = inner.getHoverEvent();
        if (event == null) {
            return new ItemStackWrapper(ItemStack.EMPTY);
        }

        if (event.getAction() == HoverEvent.Action.SHOW_ITEM) {
            return new ItemStackWrapper(event.getValue(HoverEvent.Action.SHOW_ITEM).getItemStack());
        } else {
            return new ItemStackWrapper(ItemStack.EMPTY);
        }
    }

    @PropertyDescription("May return null")
    @Getter(name = "hoverEntity")
    public UUIDWrapper getHoverEntity() {
        HoverEvent event = inner.getHoverEvent();
        if (event == null) {
            return null;
        }

        if (event.getAction() == HoverEvent.Action.SHOW_ENTITY) {
            return new UUIDWrapper(event.getValue(HoverEvent.Action.SHOW_ENTITY).id);
        } else {
            return null;
        }
    }

    @PropertyDescription("Click event payload: URL, file path, command, or clipboard text; empty when absent.")
    @Getter(name = "clickCommand")
    public String getClickCommand() {
        ClickEvent event = inner.getClickEvent();
        if (event == null) {
            return "";
        }

        return switch (event.getAction()) {
            case OPEN_URL -> event.getValue();
            case OPEN_FILE -> event.getValue();
            case RUN_COMMAND -> event.getValue();
            case SUGGEST_COMMAND -> event.getValue();
            case COPY_TO_CLIPBOARD -> event.getValue();
            default -> "";
        };
    }

    @Getter(name = "insertion")
    public String getInsertion() {
        String insertion = inner.getInsertion();
        return insertion != null ? insertion : "";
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
        // 1.20.1: no sendUnattendedCommand and Commands.trimOptionalPrefix, filter like Screen.handleComponentClicked does
        command = SharedConstants.filterText(command);
        return mc.player.connection.sendUnsignedCommand(command.startsWith("/") ? command.substring(1) : command);
    }
}