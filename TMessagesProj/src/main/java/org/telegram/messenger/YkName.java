package org.telegram.messenger;

import android.util.SparseBooleanArray;

/**
 * YK Chat: the texts that call this app "Telegram". The translations come from Telegram's servers, so the name is
 * changed when a text is read. Texts about the network, its accounts and its services keep Telegram's name.
 */
public class YkName {

    private static final String NAME = "YK Chat";
    private static final String TELEGRAM = "Telegram";

    private static final int[] TEXTS = {
            // first screen
            R.string.Page1Title, R.string.Page2Message, R.string.Page3Message, R.string.Page4Message, R.string.Page5Message, R.string.Page6Message,
            R.string.NoChats, R.string.TelegramVersion,
            // notifications
            R.string.NotificationHiddenName, R.string.NotificationHiddenChatName, R.string.SecretChatName, R.string.NotificationsPermissionAlertSubtitle,
            R.string.ProfilePopupNotificationInfo, R.string.IncomingCallsSystemSettingDescription,
            R.string.AllowBackgroundActivityInfo, R.string.AllowBackgroundActivityInfoOneUIBelowS, R.string.AllowBackgroundActivityInfoOneUIAboveS,
            // updates
            R.string.AppUpdate, R.string.AppUpdateBeta, R.string.UpdateTelegram, R.string.UpdateAppAlert, R.string.UnsupportedMedia2,
            R.string.StoryUnsupported, R.string.UnsupportedBlockMessage, R.string.UnsupportedMessageMessage,
            // passcode
            R.string.ChangePasscodeInfo, R.string.EnterYourPasscodeInfo, R.string.EnterYourTelegramPasscode, R.string.ScreenCaptureAlert,
            R.string.CreatePasscodeInfoPIN, R.string.CreatePasscodeInfoPassword, R.string.UnlockToUse, R.string.AppLocked,
            // storage
            R.string.LowDiskSpaceMessage, R.string.ClearingCacheDescription, R.string.LocalDatabaseInfo, R.string.StorageUsageTelegram, R.string.StorageUsageTelegramLess,
            R.string.ClearTelegramCache, R.string.TelegramCacheSize, R.string.LocalDatabaseSize, R.string.OptimizingTelegram, R.string.MigrateOldFolderDescription,
            R.string.SdCardAlert, R.string.SdCardErrorDescription,
            // permissions
            R.string.ContactsPermissionAlert, R.string.UpdateContactsMessage, R.string.QRCodePermissionNoCameraWithHint,
            R.string.AllowReadCall, R.string.AllowReadCallAndLog, R.string.AllowReadCallLog, R.string.AllowFillNumber,
            R.string.PermissionStorageWithHint, R.string.PermissionNoAudioWithHint, R.string.PermissionNoBluetoothWithHint, R.string.PermissionNoAudioVideoWithHint,
            R.string.PermissionNoCameraWithHint, R.string.PermissionNoCameraMicVideo, R.string.PermissionNoLocation, R.string.PermissionNoLocationStory,
            R.string.PermissionNoLocationFriends, R.string.PermissionNoLocationNavigation, R.string.PermissionNoContactsSharing, R.string.PermissionNoContactsSaving,
            R.string.PermissionNoStorageAvatar, R.string.PermissionNoAudioStorageStory, R.string.PermissionDrawAboveOtherApps, R.string.PermissionDrawAboveOtherAppsGroupCall,
            R.string.PermissionXiaomiLockscreen, R.string.PermissionFSILockscreen, R.string.PermissionBackgroundLocation,
            R.string.BotLocationPermissionRequestDeniedApp, R.string.AgeVerificationNeedCameraPermission,
            // calls
            R.string.VoipInCallBranding, R.string.VoipInVideoCallBranding, R.string.VoipInConferenceCallBranding, R.string.VoipOutgoingCall,
            R.string.VoipInCallBrandingWithName, R.string.VoipInVideoCallBrandingWithName, R.string.CallViaTelegram, R.string.VideoCallViaTelegram, R.string.VoiceCallViaTelegram,
            R.string.VoipNeedMicPermissionWithHint, R.string.VoipNeedMicCameraPermissionWithHint, R.string.VoipNeedCameraPermission,
            // browser
            R.string.OpenInTelegramBrowser, R.string.BrowserSettingsCustomTabs, R.string.BrowserSettingsNoCustomTabsInfo, R.string.BrowserSettingsEnableInfo,
            R.string.BrowserSettingsCookiesInfo, R.string.BrowserExternalRestricted,
            // other
            R.string.ImportImportingInfo, R.string.LiveLocationPausedText, R.string.CreateNewThemeAlert, R.string.PremiumPreviewAppIconDescription,
    };

    private static volatile SparseBooleanArray texts;

    public static String inText(int res, String text) {
        if (res == 0 || text == null) {
            return text;
        }
        SparseBooleanArray texts = YkName.texts;
        if (texts == null) {
            texts = new SparseBooleanArray(TEXTS.length);
            for (int id : TEXTS) {
                texts.put(id, true);
            }
            YkName.texts = texts;
        }
        if (!texts.get(res)) {
            return text;
        }
        // "**Telegram** needs access ... synced with Telegram's servers": the servers stay Telegram's
        final String bold = text.replace("**" + TELEGRAM + "**", "**" + NAME + "**");
        return res == R.string.ContactsPermissionAlert || !bold.equals(text) ? bold : text.replace(TELEGRAM, NAME);
    }
}
