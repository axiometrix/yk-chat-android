package org.telegram.ui.Components;

public enum IconBackgroundColors {
    BLUE(0xFF1CA5ED, 0xFF1488E1, YkRow.BLUE),
    BLUE_ALT(0xFF1CA5ED, 0xFF1387E1, YkRow.LIGHT_BLUE),
    BLUE_DEEP(0xFF4F85F6, 0xFF3568E8, YkRow.VIOLET),
    BLUE_LIGHT(0xFF1BA4ED, 0xFF1488E1, YkRow.LIGHT_BLUE),

    ORANGE(0xFFF09F1B, 0xFFE18A11, YkRow.ORANGE),
    ORANGE_DEEP(0xFFF28B31, 0xFFE26314, YkRow.ORANGE),

    GREEN(0xFF55CA47, 0xFF27B434, YkRow.GREEN),
    RED(0xFFF45255, 0xFFDF3955, YkRow.RED),
    CYAN(0xFF32C0CE, 0xFF1D9CC6, YkRow.TEAL),
    PURPLE(0xFFC46EF4, 0xFF9F55DF, YkRow.PURPLE),
    GRAY(0xFF8699AA, 0xFF6E8397, YkRow.GRAY);

    public final int top;
    public final int bottom;

    private IconBackgroundColors(int top, int bottom, int ios) {
        this.top = YkRow.IOS ? ios : top;
        this.bottom = YkRow.IOS ? ios : bottom;
    }
}
