package org.telegram.ui.ActionBar;

import android.app.Activity;
import android.content.SharedPreferences;
import android.text.TextUtils;
import android.view.View;

import androidx.annotation.Nullable;

import org.json.JSONException;
import org.json.JSONObject;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.ui.LauncherIconController;
import org.telegram.ui.LauncherIconController.LauncherIcon;
import org.telegram.utils.settings.YkSettings;

import java.io.File;

/**
 * YK Chat: the looks that go with the launcher icons. One of them changes the app's colors, the background of the chats
 * and the icon together. The colors are an accent of a built-in theme, with an id that the app itself does not use.
 */
public final class YkThemes {

    /** The slugs of our patterns begin with it: they are in the app, the server does not know them. */
    private static final String SLUG_PREFIX = "yk_";

    private static final String LAST_DAY_THEME = "lastDayTheme";
    private static final String LAST_DARK_THEME = "lastDarkTheme";

    public enum Look {
        // The number at the end of a slug goes up when its picture changes: the drawn one is kept in a file.
        SAMARKAND(60, "Day", LauncherIcon.SAMARKAND, R.raw.yk_pattern_samarkand, "samarkand_1", .55f,
            new int[]{0xFFBFE6E4, 0xFF8FD0E0, 0xFFD9ECD9, 0xFF7CC3DC},
            0xFF1288B0, 0xFFFFFFFF, new int[]{0xFF0F86AE, 0xFF16A3B5, 0xFF1B6FB8, 0xFF12989B}, false),
        NEON(61, "Night", LauncherIcon.NEON, R.raw.yk_pattern_neon, "neon_1", -.75f,
            new int[]{0xFFFF3FB4, 0xFF7A3CFF, 0xFF18D4FF, 0xFFB02BFF},
            0xFFD83CBB, 0xFF2A262D, new int[]{0xFF7A2BF0, 0xFFD6249F, 0xFF2B6BF3, 0xFF00A8C6}, true),
        NIGHT(62, "Dark Blue", LauncherIcon.NIGHT, R.raw.yk_pattern_night, "night_1", .9f,
            new int[]{0xFF221A5C, 0xFF120E38, 0xFF3E2470, 0xFF0C0F2C},
            0xFF8E7CF8, 0xFF2F2B45, new int[]{0xFF4B3FB5, 0xFF6C4BD0, 0xFF3F5BC9, 0xFF7A4AC0}, false),
        GOLD(63, "Night", LauncherIcon.GOLD, R.raw.yk_pattern_gold, "gold_1", -.6f,
            new int[]{0xFFE9C46A, 0xFF8A5A16, 0xFFF4DFA1, 0xFFA8741F},
            0xFFDEC03E, 0xFF2A2722, new int[]{0xFF6E4B14, 0xFF8F6720, 0xFF7A5518, 0xFF9C7430}, false);

        public final LauncherIcon icon;
        private final int accentId;
        private final String theme;
        private final int pattern;
        private final String slug;
        private final float intensity;
        private final int[] background;
        private final int accent;
        private final int inBubble;
        private final int[] outBubble;
        private final boolean outBubbleAnimated;

        Look(int accentId, String theme, LauncherIcon icon, int pattern, String slug, float intensity, int[] background, int accent, int inBubble, int[] outBubble, boolean outBubbleAnimated) {
            this.accentId = accentId;
            this.theme = theme;
            this.icon = icon;
            this.pattern = pattern;
            this.slug = SLUG_PREFIX + slug;
            this.intensity = intensity;
            this.background = background;
            this.accent = accent;
            this.inBubble = inBubble;
            this.outBubble = outBubble;
            this.outBubbleAnimated = outBubbleAnimated;
        }

        private Theme.ThemeAccent createAccent(Theme.ThemeInfo parent) {
            final Theme.ThemeAccent result = new Theme.ThemeAccent();
            result.id = accentId;
            result.parentTheme = parent;
            result.accentColor = accent;
            result.myMessagesAccentColor = outBubble[0];
            result.myMessagesGradientAccentColor1 = outBubble[1];
            result.myMessagesGradientAccentColor2 = outBubble[2];
            result.myMessagesGradientAccentColor3 = outBubble[3];
            result.myMessagesAnimated = outBubbleAnimated;
            result.backgroundOverrideColor = background[0];
            result.backgroundGradientOverrideColor1 = background[1];
            result.backgroundGradientOverrideColor2 = background[2];
            result.backgroundGradientOverrideColor3 = background[3];
            result.patternSlug = slug;
            result.patternIntensity = intensity;
            return result;
        }
    }

    /** What a card with a small chat in it shows. */
    public static final class Picture {
        public final int[] background;
        public final int pattern;
        /** In percent; below zero the gradient shines through the pattern, on black. */
        public final int intensity;
        public final int inBubble;
        public final int[] outBubble;
        public final LauncherIcon icon;

        private Picture(int[] background, int pattern, float intensity, int inBubble, int[] outBubble, LauncherIcon icon) {
            this.background = background;
            this.pattern = pattern;
            this.intensity = Math.round(intensity * 100);
            this.inBubble = inBubble;
            this.outBubble = outBubble;
            this.icon = icon;
        }
    }

    private YkThemes() {
    }

    /** For {@link Theme}, while it makes its built-in themes. */
    static void addAccents(Theme.ThemeInfo info) {
        for (Look look : Look.values()) {
            if (look.theme.equals(info.name)) {
                final Theme.ThemeAccent accent = look.createAccent(info);
                info.themeAccentsMap.put(accent.id, accent);
                info.themeAccents.add(accent);
                info.defaultAccentCount++;
            }
        }
    }

    public static boolean isOwnPattern(@Nullable String slug) {
        return slug != null && slug.startsWith(SLUG_PREFIX);
    }

    /** The raw resource that a missing background file is drawn from. */
    static int getPattern(File wallpaper) {
        for (Look look : Look.values()) {
            if (wallpaper.getName().contains(look.slug)) {
                return look.pattern;
            }
        }
        return R.raw.default_pattern;
    }

    /** The look that is on the screen now; null for any other colors. */
    @Nullable
    public static Look getCurrent() {
        final Theme.ThemeInfo theme = Theme.getActiveTheme();
        for (Look look : Look.values()) {
            if (theme != null && look.theme.equals(theme.getKey()) && look.accentId == theme.currentAccentId) {
                return look;
            }
        }
        return null;
    }

    /** Null brings back what the user had before the first look. The change spreads from the given view. */
    public static void show(@Nullable Look look, @Nullable View from) {
        try {
            if (look != null) {
                showLook(look, from);
            } else {
                showOwn(from);
            }
        } catch (JSONException e) {
            FileLog.e(e);
        }
    }

    private static void showLook(Look look, View from) throws JSONException {
        if (look == getCurrent()) {
            return;
        }
        JSONObject own = getOwn();
        if (own == null || getCurrent() == null) {
            own = rememberOwn(own);
        }
        // the look before this one may have been in another theme
        setAccents(own.getJSONObject("accents"));
        final Theme.ThemeInfo theme = Theme.getTheme(look.theme);
        themeConfig().edit().putString(theme.isDark() ? LAST_DARK_THEME : LAST_DAY_THEME, theme.getKey()).apply();
        // the app's own list of themes has a place for the last custom one: it is this, unless the user has made one
        if (!themeConfig().contains(theme.isDark() ? "lastDarkCustomTheme" : "lastDayCustomTheme")) {
            EmojiThemes.saveCustomTheme(theme, look.accentId);
        }
        Theme.showTheme(theme, look.accentId, Theme.AUTO_NIGHT_TYPE_NONE, from);
        setIcon(look.icon);
    }

    private static void showOwn(View from) throws JSONException {
        final Look current = getCurrent();
        final JSONObject own = getOwn();
        if (own == null && current == null) {
            return;
        }
        Theme.ThemeInfo theme = null;
        int nightType = Theme.selectedAutoNightType;
        LauncherIcon icon = LauncherIcon.DEFAULT;
        if (own != null) {
            setAccents(own.getJSONObject("accents"));
            theme = Theme.getTheme(own.getString("theme"));
            nightType = own.getInt("night");
            icon = getIcon(own.optString("icon"));
            final SharedPreferences.Editor editor = themeConfig().edit();
            for (String name : new String[]{LAST_DAY_THEME, LAST_DARK_THEME}) {
                if (own.has(name)) {
                    editor.putString(name, own.getString(name));
                } else {
                    editor.remove(name);
                }
            }
            editor.apply();
            YkSettings.ownLook.set("");
        }
        if (theme == null) {
            theme = Theme.getTheme("Blue");
            setAccent(theme, Theme.DEFALT_THEME_ACCENT_ID);
        }
        Theme.showTheme(theme, theme.currentAccentId, nightType, from);
        if (isLookIcon(LauncherIconController.getIcon())) {
            setIcon(icon);
        }
    }

    /** For the card that brings the own look back. */
    public static Picture getOwnPicture() {
        final JSONObject own = getOwn();
        Theme.ThemeInfo theme = null;
        Theme.ThemeAccent accent = null;
        LauncherIcon icon = null;
        if (own != null) {
            theme = Theme.getTheme(own.optString("shown", own.optString("theme")));
            icon = getIcon(own.optString("icon"));
            final JSONObject accents = own.optJSONObject("accents");
            if (theme != null && theme.themeAccentsMap != null && accents != null) {
                accent = theme.themeAccentsMap.get(accents.optInt(theme.getKey()));
            }
        }
        if (theme == null) {
            theme = getCurrent() == null ? Theme.getActiveTheme() : Theme.getTheme("Blue");
            accent = getCurrent() == null ? theme.getAccent(false) : null;
        }
        if (icon == null) {
            icon = getCurrent() == null ? LauncherIconController.getIcon() : LauncherIcon.DEFAULT;
        }
        final boolean dark = theme.isDark();
        int[] background = dark ? new int[]{0xFF6C7FA6, 0xFF2E344B, 0xFF7874A7, 0xFF333258} : new int[]{0xFFDBDDBB, 0xFF6BA587, 0xFFD5D88D, 0xFF88B884};
        float intensity = dark ? -.57f : .34f;
        int[] outBubble = dark ? new int[]{0xFF258DE5, 0xFF4272DF} : new int[]{0xFFEFFFDE, 0xFFEFFFDE};
        if (accent != null) {
            if ((int) accent.backgroundOverrideColor != 0 && (int) accent.backgroundGradientOverrideColor1 != 0 && (int) accent.backgroundGradientOverrideColor2 != 0) {
                background = new int[]{(int) accent.backgroundOverrideColor, (int) accent.backgroundGradientOverrideColor1, (int) accent.backgroundGradientOverrideColor2, (int) accent.backgroundGradientOverrideColor3};
                intensity = accent.patternIntensity;
            }
            if (accent.myMessagesAccentColor != 0) {
                final int second = accent.myMessagesGradientAccentColor1;
                outBubble = new int[]{accent.myMessagesAccentColor, second != 0 ? second : accent.myMessagesAccentColor};
            }
        }
        return new Picture(background, R.raw.default_pattern, intensity, dark ? 0xFF212121 : 0xFFFFFFFF, outBubble, icon);
    }

    public static Picture getPicture(Look look) {
        return new Picture(look.background, look.pattern, look.intensity, look.inBubble, look.outBubble, look.icon);
    }

    private static JSONObject rememberOwn(@Nullable JSONObject before) throws JSONException {
        final JSONObject own = new JSONObject();
        final Theme.ThemeInfo theme = Theme.getCurrentTheme();
        own.put("theme", theme.getKey());
        // the night theme, if it is night now
        own.put("shown", Theme.getActiveTheme().getKey());
        final JSONObject accents = new JSONObject();
        for (Look look : Look.values()) {
            accents.put(look.theme, Theme.getTheme(look.theme).currentAccentId);
        }
        accents.put(theme.getKey(), theme.currentAccentId);
        accents.put(Theme.getActiveTheme().getKey(), Theme.getActiveTheme().currentAccentId);
        own.put("accents", accents);
        for (String name : new String[]{LAST_DAY_THEME, LAST_DARK_THEME}) {
            own.putOpt(name, themeConfig().getString(name, null));
        }
        int nightType = Theme.selectedAutoNightType;
        LauncherIcon icon = LauncherIconController.getIcon();
        if (before != null) {
            // the last look was left with the app's own theme settings: the night mode it turned off and its icon stayed
            if (nightType == Theme.AUTO_NIGHT_TYPE_NONE) {
                nightType = before.getInt("night");
            }
            if (isLookIcon(icon)) {
                icon = getIcon(before.optString("icon"));
            }
        }
        own.put("night", nightType);
        own.put("icon", icon.name());
        YkSettings.ownLook.set(own.toString());
        return own;
    }

    @Nullable
    private static JSONObject getOwn() {
        final String saved = YkSettings.ownLook.get();
        if (TextUtils.isEmpty(saved)) {
            return null;
        }
        try {
            return new JSONObject(saved);
        } catch (JSONException e) {
            FileLog.e(e);
            return null;
        }
    }

    private static void setAccents(JSONObject accents) throws JSONException {
        for (int i = 0; i < accents.names().length(); i++) {
            final String key = accents.names().getString(i);
            final Theme.ThemeInfo theme = Theme.getTheme(key);
            if (theme != null) {
                setAccent(theme, accents.getInt(key));
            }
        }
    }

    private static void setAccent(Theme.ThemeInfo theme, int id) {
        if (theme.themeAccentsMap != null && theme.themeAccentsMap.get(id) != null && theme.currentAccentId != id) {
            theme.setCurrentAccentId(id);
            Theme.saveThemeAccents(theme, true, false, true, false);
        }
    }

    private static boolean isLookIcon(LauncherIcon icon) {
        for (Look look : Look.values()) {
            if (look.icon == icon) {
                return true;
            }
        }
        return false;
    }

    private static LauncherIcon getIcon(String name) {
        for (LauncherIcon icon : LauncherIcon.values()) {
            if (icon.name().equals(name)) {
                return icon;
            }
        }
        return LauncherIcon.DEFAULT;
    }

    private static void setIcon(LauncherIcon icon) {
        if (!LauncherIconController.isEnabled(icon)) {
            LauncherIconController.setIcon(icon);
        }
    }

    private static SharedPreferences themeConfig() {
        return ApplicationLoader.applicationContext.getSharedPreferences("themeconfig", Activity.MODE_PRIVATE);
    }
}
