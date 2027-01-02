package org.telegram.utils.settings;

/** YK Chat's own options, shown in {@link org.telegram.ui.YkModSettingsActivity}. Whatever changes the usual look or behaviour is off by default. */
public final class YkSettings {

    public static final BooleanSetting timeWithSeconds = BooleanSetting.of("yk_time_with_seconds", false);
    public static final BooleanSetting exactNumbers = BooleanSetting.of("yk_exact_numbers", false);
    public static final BooleanSetting editedIcon = BooleanSetting.of("yk_edited_icon", false);
    public static final BooleanSetting hideShareButton = BooleanSetting.of("yk_hide_share_button", false);
    public static final BooleanSetting hideKeyboardOnScroll = BooleanSetting.of("yk_hide_keyboard_on_scroll", false);
    public static final BooleanSetting hideStories = BooleanSetting.of("yk_hide_stories", false);
    public static final BooleanSetting hidePhone = BooleanSetting.of("yk_hide_phone", false);
    public static final BooleanSetting confirmSticker = BooleanSetting.of("yk_confirm_sticker", false);
    public static final BooleanSetting confirmGif = BooleanSetting.of("yk_confirm_gif", false);
    public static final BooleanSetting messageDetails = BooleanSetting.of("yk_message_details", true);
    public static final BooleanSetting keepDeleted = BooleanSetting.of("yk_keep_deleted", false);
    /** The files of new messages are loaded at once, or nothing of them is left after a deletion. */
    public static final BooleanSetting keepDeletedMedia = BooleanSetting.of("yk_keep_deleted_media", true);
    public static final BooleanSetting editHistory = BooleanSetting.of("yk_edit_history", true);
    public static final BooleanSetting repeatMessage = BooleanSetting.of("yk_repeat_message", true);
    /** The hidden chats open with a fingerprint too, not only with their PIN. */
    public static final BooleanSetting lockFingerprint = BooleanSetting.of("yk_lock_fingerprint", true);
    /** The item that shows an Uzbek message in the other alphabet; only this device shows it so. */
    public static final BooleanSetting otherScript = BooleanSetting.of("yk_other_script", true);
    /** A tap on a price shows it in so'm at the rate of the Central Bank. */
    public static final BooleanSetting priceInSom = BooleanSetting.of("yk_price_in_som", true);
    /** Only a star next to the own name on this device: it opens no Premium feature and nobody else sees it. */
    public static final BooleanSetting ownStar = BooleanSetting.of("yk_own_star", false);
    public static final BooleanSetting showProfileId = BooleanSetting.of("yk_show_profile_id", true);
    public static final BooleanSetting fastDownload = BooleanSetting.of("yk_fast_download", false);

    // Telegram's API terms (1.4) forbid these three: they stay off until the user turns them on.
    public static final BooleanSetting ghostRead = BooleanSetting.of("yk_ghost_read", false);
    public static final BooleanSetting ghostOnline = BooleanSetting.of("yk_ghost_online", false);
    public static final BooleanSetting ghostTyping = BooleanSetting.of("yk_ghost_typing", false);

    /** Percent, 0 for the usual glass; {@link org.telegram.utils.glass.ClearGlass} reads it once per launch. */
    public static final IntSetting glassClarity = IntSetting.of("yk_glass_clarity", 75);

    public static final int STICKER_SIZE_MIN = 40;
    public static final int STICKER_SIZE_MAX = 140;
    /** Percent of the usual sticker size. */
    public static final IntSetting stickerSize = IntSetting.of("yk_sticker_size", 100);

    /** {@link org.telegram.utils.font.IosFont} reads it once per launch. */
    public static final BooleanSetting iosFont = BooleanSetting.of("yk_ios_font", true);

    /** Lists, rows and switches as in Telegram for iOS; lists take it when they are opened. */
    public static final BooleanSetting iosLook = BooleanSetting.of("yk_ios_look", true);
    /** Menus, windows and bars of glass open as a drop and run into each other; needs Android 13 and the glass itself. */
    public static final BooleanSetting glassDrops = BooleanSetting.of("yk_glass_drops", true);

    /** A sign of the hands in a round video lets hearts, balloons and the like come out from behind the person. */
    public static final BooleanSetting videoReactions = BooleanSetting.of("yk_video_reactions", true);

    /** The user's own theme, night mode and icon while one of {@link org.telegram.ui.ActionBar.YkThemes} is in use. */
    public static final StringSetting ownLook = StringSetting.of("yk_own_look", "");

    /** {@link org.telegram.messenger.YkStats}: the developer sees how many phones use the app, not whose. */
    public static final BooleanSetting statistics = BooleanSetting.of("yk_statistics", true);

    /** What {@link org.telegram.messenger.YkUpdater} has found: the newest build, when it was looked for and when it was offered. */
    public static final StringSetting updateRelease = StringSetting.of("yk_update_release", "");
    public static final LongSetting updateChecked = LongSetting.of("yk_update_checked", 0);
    public static final LongSetting updateOffered = LongSetting.of("yk_update_offered", 0);
    /** The newest version of Telegram itself, and when the user was last told that YK Chat is on its way to it. */
    public static final StringSetting officialVersion = StringSetting.of("yk_official_version", "");
    public static final LongSetting officialTold = LongSetting.of("yk_official_told", 0);

    /** The last year whose summary the chat list does not remind of any more. */
    public static final IntSetting yearSeen = IntSetting.of("yk_year_seen", 0);

    /** Writes to the disk what is still pending, before the process ends. */
    public static void flush() {
        SettingsPreferences.get().edit().commit();
    }

    private YkSettings() {
    }
}
