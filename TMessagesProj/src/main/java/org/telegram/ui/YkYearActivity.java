package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.net.Uri;
import android.os.Build;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;
import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.YkYear;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.YkThemes;
import org.telegram.ui.Components.AnimatedFloat;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.ColoredImageSpan;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RadialProgressView;
import org.telegram.ui.Components.ScaleStateListAnimator;
import org.telegram.ui.Components.YkYearCard;
import org.telegram.ui.Stories.recorder.StoryEntry;
import org.telegram.ui.Stories.recorder.StoryRecorder;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;

/** YK Chat: the user's year as a picture to share. Counts by itself when it has not been counted yet. */
public class YkYearActivity extends BaseFragment implements YkYear.Listener {

    private static final int RECOUNT = 1;
    private static final int AVATAR_SIZE = 160;
    private static final int GLASS = 0x26FFFFFF;

    private YkYear.Summary summary;
    private YkYearCard.Style style = YkYearCard.Style.YK;
    private boolean hideNames;

    private FrameLayout root;
    private CardView cardView;
    private LinearLayout progressLayout;
    private RadialProgressView progressView;
    private TextView progressText;
    private TextView retryButton;
    private LinearLayout content;
    private LinearLayout controls;
    private TextView namesButton;
    private final ArrayList<View> styleViews = new ArrayList<>();
    private View recountItem;

    private final ImageReceiver[] receivers = new ImageReceiver[YkYear.TOP];
    private final Bitmap[] avatars = new Bitmap[YkYear.TOP];
    private final Runnable renderCard = this::render;
    /** The picture on the screen; null while it is out of date. */
    private Bitmap card;
    private int rendering;

    @Override
    public boolean onFragmentCreate() {
        final YkThemes.Look look = YkThemes.getCurrent();
        for (YkYearCard.Style value : YkYearCard.Style.values()) {
            if (look != null && value.icon == look.icon) {
                style = value;
            }
        }
        summary = YkYear.getSaved(currentAccount);
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        super.onFragmentDestroy();
        YkYear.removeListener(currentAccount, this);
        AndroidUtilities.cancelRunOnUIThread(renderCard);
        rendering++;
        for (ImageReceiver receiver : receivers) {
            if (receiver != null) {
                receiver.onDetachedFromWindow();
            }
        }
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAddToContainer(false);
        actionBar.setCastShadows(false);
        actionBar.setBackground(null);
        actionBar.setItemsColor(0xFFFFFFFF, false);
        actionBar.setItemsBackgroundColor(0x24FFFFFF, false);
        actionBar.setTitleColor(0xFFFFFFFF);
        actionBar.setTitle(formatString(R.string.YkYearRow, YkYear.getYear()));
        recountItem = actionBar.createMenu().addItem(RECOUNT, R.drawable.msg_retry);
        recountItem.setContentDescription(getString(R.string.YkYearRecount));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                } else if (id == RECOUNT) {
                    count();
                }
            }
        });

        root = new RootView(context);
        final LinearLayout layout = content = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.addView(actionBar, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        final FrameLayout cardLayout = new FrameLayout(context);
        cardView = new CardView(context);
        cardLayout.addView(cardView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.CENTER, 24, 4, 24, 8));

        progressLayout = new LinearLayout(context);
        progressLayout.setOrientation(LinearLayout.VERTICAL);
        progressLayout.setGravity(Gravity.CENTER_HORIZONTAL);
        progressView = new RadialProgressView(context);
        progressView.setSize(dp(44));
        progressView.setProgressColor(0xFFFFFFFF);
        progressLayout.addView(progressView, LayoutHelper.createLinear(56, 56));
        progressText = createText(context, 16);
        progressText.setGravity(Gravity.CENTER_HORIZONTAL);
        progressLayout.addView(progressText, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 40, 14, 40, 0));
        retryButton = createButton(context, R.string.YkYearRetry, R.drawable.msg_retry, true, v -> count());
        progressLayout.addView(retryButton, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 44, Gravity.CENTER_HORIZONTAL, 0, 18, 0, 0));
        cardLayout.addView(progressLayout, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 24, 120, 24, 0));
        layout.addView(cardLayout, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 0, 1f));

        controls = new LinearLayout(context);
        controls.setOrientation(LinearLayout.VERTICAL);
        final LinearLayout styles = new LinearLayout(context);
        styles.setGravity(Gravity.CENTER);
        styleViews.clear();
        for (YkYearCard.Style value : YkYearCard.Style.values()) {
            final StyleView view = new StyleView(context, value);
            view.setOnClickListener(v -> setStyle(value));
            styleViews.add(view);
            styles.addView(view, LayoutHelper.createLinear(48, 48, 0f, 3, 0, 3, 0));
        }
        controls.addView(styles, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48));

        namesButton = createButton(context, R.string.YkYearHideNames, R.drawable.menu_hide_from_profile, false, v -> {
            hideNames = !hideNames;
            updateNamesButton();
            invalidateCard();
        });
        controls.addView(namesButton, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 40, Gravity.CENTER_HORIZONTAL, 0, 8, 0, 0));

        final LinearLayout buttons = new LinearLayout(context);
        buttons.addView(createButton(context, R.string.YkYearStory, R.drawable.msg_stories_add, false, v -> withFile(this::openStory)), LayoutHelper.createLinear(0, 48, 1f, 0, 0, 8, 0));
        buttons.addView(createButton(context, R.string.YkYearSave, R.drawable.msg_download, false, v -> withFile(this::save)), LayoutHelper.createLinear(0, 48, 1f, 0, 0, 8, 0));
        buttons.addView(createButton(context, R.string.YkYearShare, R.drawable.msg_shareout, true, v -> withFile(this::share)), LayoutHelper.createLinear(0, 48, 1.15f, 0, 0, 0, 0));
        controls.addView(buttons, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 16, 14, 16, 14));
        layout.addView(controls, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        root.addView(layout, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        fragmentView = root;

        updateNamesButton();
        if (summary == null || YkYear.isCounting(currentAccount)) {
            count();
        } else {
            showSummary();
        }
        return fragmentView;
    }

    // --- views

    private static TextView createText(Context context, int size) {
        final TextView result = new TextView(context);
        result.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        result.setTextColor(0xFFFFFFFF);
        return result;
    }

    private static TextView createButton(Context context, int text, int icon, boolean main, View.OnClickListener listener) {
        final TextView result = createText(context, 14);
        result.setTypeface(AndroidUtilities.bold());
        result.setGravity(Gravity.CENTER);
        result.setSingleLine();
        result.setPadding(dp(14), 0, dp(16), 0);
        result.setTextColor(main ? 0xFF1B1430 : 0xFFFFFFFF);
        result.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(24), main ? 0xFFFFFFFF : GLASS, main ? 0xFFDDDDE8 : 0x40FFFFFF));
        result.setOnClickListener(listener);
        setContent(result, text, icon);
        ScaleStateListAnimator.apply(result);
        return result;
    }

    /** The icon stands right before the text, in the middle of the button together with it. */
    private static void setContent(TextView button, int text, int icon) {
        final SpannableStringBuilder content = new SpannableStringBuilder("i ");
        final ColoredImageSpan span = new ColoredImageSpan(icon);
        span.setSize(dp(20));
        content.setSpan(span, 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        content.append(getString(text));
        button.setText(content);
        button.setContentDescription(getString(text));
    }

    private void updateNamesButton() {
        setContent(namesButton, hideNames ? R.string.YkYearShowNames : R.string.YkYearHideNames, hideNames ? R.drawable.menu_show_on_profile : R.drawable.menu_hide_from_profile);
    }

    private void setStyle(YkYearCard.Style value) {
        if (style == value) {
            return;
        }
        style = value;
        root.invalidate();
        for (View view : styleViews) {
            view.invalidate();
        }
        invalidateCard();
    }

    // --- counting

    private void count() {
        summary = null;
        invalidateCard();
        showProgress(true);
        YkYear.count(currentAccount, this);
    }

    private void showProgress(boolean counting) {
        progressLayout.setVisibility(View.VISIBLE);
        progressView.setVisibility(counting ? View.VISIBLE : View.GONE);
        retryButton.setVisibility(counting ? View.GONE : View.VISIBLE);
        controls.setVisibility(View.INVISIBLE);
        recountItem.setVisibility(View.GONE);
    }

    @Override
    public void onProgress(int done, int total) {
        progressText.setText(total == 0 ? getString(R.string.YkYearListing) : formatString(R.string.YkYearCounting, done, total));
    }

    @Override
    public void onDone(@Nullable YkYear.Summary result) {
        if (isFinished) {
            return;
        }
        if (result == null || result.messages == 0) {
            showProgress(false);
            progressText.setText(getString(result == null ? R.string.YkYearFailed : R.string.YkYearEmpty));
            return;
        }
        summary = result;
        showSummary();
    }

    private void showSummary() {
        if (summary.messages == 0) {
            onDone(summary);
            return;
        }
        progressLayout.setVisibility(View.GONE);
        controls.setVisibility(View.VISIBLE);
        controls.setAlpha(0);
        controls.animate().alpha(1).setDuration(320).start();
        recountItem.setVisibility(View.VISIBLE);
        for (int i = 0; i < summary.friends.size(); i++) {
            loadAvatar(i, summary.friends.get(i));
        }
        invalidateCard();
    }

    private void loadAvatar(int index, YkYear.Friend friend) {
        final AvatarDrawable placeholder = new AvatarDrawable();
        placeholder.setInfo(friend.userId, friend.name, null);
        placeholder.setTextSize(AVATAR_SIZE * 2 / 5);
        placeholder.setBounds(0, 0, AVATAR_SIZE, AVATAR_SIZE);
        final Bitmap bitmap = Bitmap.createBitmap(AVATAR_SIZE, AVATAR_SIZE, Bitmap.Config.ARGB_8888);
        placeholder.draw(new Canvas(bitmap));
        avatars[index] = bitmap;

        final TLRPC.User user = getMessagesController().getUser(friend.userId);
        if (user != null) {
            loadPhoto(index, user);
        } else {
            getMessagesStorage().getStorageQueue().postRunnable(() -> {
                final TLRPC.User stored = getMessagesStorage().getUser(friend.userId);
                AndroidUtilities.runOnUIThread(() -> {
                    if (stored != null && !isFinished) {
                        getMessagesController().putUser(stored, true);
                        loadPhoto(index, stored);
                    }
                });
            });
        }
    }

    private void loadPhoto(int index, TLRPC.User user) {
        if (user.photo == null || user.photo instanceof TLRPC.TL_userProfilePhotoEmpty) {
            return;
        }
        if (receivers[index] == null) {
            receivers[index] = new ImageReceiver(cardView);
            receivers[index].onAttachedToWindow();
        }
        final ImageReceiver receiver = receivers[index];
        receiver.setCurrentAccount(currentAccount);
        receiver.setAllowStartAnimation(false);
        receiver.setDelegate((imageReceiver, set, thumb, memCache) -> {
            final Bitmap photo = set ? imageReceiver.getBitmap() : null;
            if (photo != null && !photo.isRecycled()) {
                // the receiver may let go of its own one while the card is being drawn
                avatars[index] = Bitmap.createScaledBitmap(photo, AVATAR_SIZE, AVATAR_SIZE, true).copy(Bitmap.Config.ARGB_8888, false);
                invalidateCard();
            }
        });
        receiver.setForUserOrChat(user, null);
    }

    // --- the picture

    private void invalidateCard() {
        card = null;
        AndroidUtilities.cancelRunOnUIThread(renderCard);
        // several avatars come at once
        AndroidUtilities.runOnUIThread(renderCard, 40);
    }

    private void render() {
        final int id = ++rendering;
        final YkYear.Summary shown = summary;
        final YkYearCard.Style shownStyle = style;
        final Bitmap[] shownAvatars = avatars.clone();
        final boolean shownHidden = hideNames;
        final TLRPC.User self = getUserConfig().getCurrentUser();
        final String owner = self == null ? "" : UserObject.getUserName(self);
        Utilities.globalQueue.postRunnable(() -> {
            if (id != rendering) {
                return;
            }
            Bitmap drawn = null;
            try {
                drawn = shown == null ? YkYearCard.drawEmpty(shownStyle, YkYear.getYear()) : YkYearCard.draw(shownStyle, shown, shownAvatars, owner, shownHidden);
            } catch (Throwable e) {
                FileLog.e(e);
            }
            final Bitmap result = drawn;
            AndroidUtilities.runOnUIThread(() -> {
                if (id == rendering && result != null && !isFinished) {
                    card = shown == null ? null : result;
                    cardView.setPicture(result);
                }
            });
        });
    }

    /** Outside the app's own folder: other apps and the gallery have to read it. */
    private void withFile(Utilities.Callback<File> done) {
        final Bitmap picture = card;
        if (picture == null) {
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            File file = null;
            try {
                final File folder = AndroidUtilities.getSharingDirectory();
                folder.mkdirs();
                file = new File(folder, "YK_Chat_" + YkYear.getYear() + "_" + System.currentTimeMillis() + ".jpg");
                try (FileOutputStream out = new FileOutputStream(file)) {
                    picture.compress(Bitmap.CompressFormat.JPEG, 95, out);
                }
            } catch (Exception e) {
                FileLog.e(e);
                file = null;
            }
            final File result = file;
            AndroidUtilities.runOnUIThread(() -> {
                if (result != null && getParentActivity() != null && !isFinished) {
                    done.run(result);
                }
            });
        });
    }

    private void openStory(File file) {
        StoryRecorder.getInstance(getParentActivity(), currentAccount).openRepost(null, StoryEntry.fromPhotoShoot(file, 0));
    }

    private void save(File file) {
        if (Build.VERSION.SDK_INT <= 28 && getParentActivity().checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            getParentActivity().requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, BasePermissionsActivity.REQUEST_CODE_EXTERNAL_STORAGE);
            return;
        }
        MediaController.saveFile(file.getAbsolutePath(), getParentActivity(), 0, null, null, uri -> {
            if (!isFinished) {
                BulletinFactory.of(this).createSimpleBulletin(R.raw.ic_save_to_gallery, getString(R.string.YkYearSaved)).show();
            }
        });
    }

    private void share(File file) {
        try {
            final Uri uri = FileProvider.getUriForFile(getParentActivity(), ApplicationLoader.getApplicationId() + ".provider", file);
            final Intent intent = new Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            getParentActivity().startActivity(Intent.createChooser(intent, getString(R.string.YkYearShare)));
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    // --- the page itself is as dark as the card

    @Override
    public boolean isLightStatusBar() {
        return false;
    }

    @Override
    public int getNavigationBarColor() {
        return ColorUtils.blendARGB(style.middle, 0xFF000000, .55f);
    }

    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }

    @Override
    public boolean drawEdgeNavigationBar() {
        return false;
    }

    @Override
    public void onInsets(int left, int top, int right, int bottom) {
        content.setPadding(0, 0, 0, bottom);
    }

    @Override
    public void onBecomeFullyVisible() {
        super.onBecomeFullyVisible();
        AndroidUtilities.setLightNavigationBar(getParentActivity(), false);
    }

    @Override
    public void onBecomeFullyHidden() {
        super.onBecomeFullyHidden();
        if (getParentActivity() instanceof LaunchActivity) {
            ((LaunchActivity) getParentActivity()).checkSystemBarColors(true, true, true);
        }
    }

    @Override
    public boolean isSwipeBackEnabled(MotionEvent event) {
        return true;
    }

    /** Darker colors of the card, they flow into those of the next one. */
    private final class RootView extends FrameLayout {

        private final Paint paint = new Paint();
        private final AnimatedFloat changing = new AnimatedFloat(this, 0, 420, CubicBezierInterpolator.EASE_OUT_QUINT);
        private int fromTop, fromBottom, top, bottom, drawnTop, drawnBottom;

        RootView(Context context) {
            super(context);
            setWillNotDraw(false);
            top = drawnTop = getTopColor();
            bottom = drawnBottom = getNavigationBarColor();
            changing.set(1, true);
        }

        private int getTopColor() {
            return ColorUtils.blendARGB(style.top, 0xFF000000, .45f);
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            if (top != getTopColor() || bottom != getNavigationBarColor()) {
                fromTop = drawnTop;
                fromBottom = drawnBottom;
                top = getTopColor();
                bottom = getNavigationBarColor();
                changing.set(0, true);
            }
            final float progress = changing.set(1);
            drawnTop = progress >= 1 ? top : ColorUtils.blendARGB(fromTop, top, progress);
            drawnBottom = progress >= 1 ? bottom : ColorUtils.blendARGB(fromBottom, bottom, progress);
            paint.setShader(new LinearGradient(0, 0, 0, getHeight(), drawnTop, drawnBottom, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, getWidth(), getHeight(), paint);
        }
    }

    private static final class CardView extends View {

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final AnimatedFloat appearing = new AnimatedFloat(this, 0, 360, CubicBezierInterpolator.EASE_OUT_QUINT);
        private final Matrix matrix = new Matrix();
        private final RectF rect = new RectF();
        private Bitmap picture, before;

        CardView(Context context) {
            super(context);
        }

        void setPicture(Bitmap value) {
            before = picture;
            picture = value;
            appearing.set(0, true);
            invalidate();
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            if (picture == null) {
                return;
            }
            final float scale = Math.min(getWidth() / (float) YkYearCard.WIDTH, getHeight() / (float) YkYearCard.HEIGHT);
            final float width = YkYearCard.WIDTH * scale, height = YkYearCard.HEIGHT * scale;
            rect.set((getWidth() - width) / 2f, (getHeight() - height) / 2f, (getWidth() + width) / 2f, (getHeight() + height) / 2f);
            final float progress = appearing.set(1);
            if (before != null) {
                draw(canvas, before, scale, 1);
            }
            draw(canvas, picture, scale, progress);
            if (progress >= 1) {
                before = null;
            }
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dpf2(.66f));
            paint.setColor(0x33FFFFFF);
            canvas.drawRoundRect(rect, dp(26), dp(26), paint);
            paint.setStyle(Paint.Style.FILL);
        }

        private void draw(Canvas canvas, Bitmap bitmap, float scale, float alpha) {
            matrix.setScale(scale, scale);
            matrix.postTranslate(rect.left, rect.top);
            final BitmapShader shader = new BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            shader.setLocalMatrix(matrix);
            paint.setShader(shader);
            paint.setColor(0xFFFFFFFF);
            paint.setAlpha((int) (0xFF * alpha));
            canvas.drawRoundRect(rect, dp(26), dp(26), paint);
        }
    }

    /** A circle in the colors of a style. */
    private final class StyleView extends View {

        private final YkYearCard.Style value;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final AnimatedFloat chosen = new AnimatedFloat(this, 0, 280, CubicBezierInterpolator.EASE_OUT_QUINT);

        StyleView(Context context, YkYearCard.Style value) {
            super(context);
            this.value = value;
            setContentDescription(getString(value.icon.title));
            ScaleStateListAnimator.apply(this);
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            final float x = getWidth() / 2f, y = getHeight() / 2f;
            final float factor = chosen.set(style == value ? 1 : 0);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dpf2(2));
            paint.setColor(ColorUtils.setAlphaComponent(0xFFFFFFFF, (int) (0xFF * (.25f + .75f * factor))));
            canvas.drawCircle(x, y, dpf2(15 + 3.5f * factor), paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFFFFFFFF);
            paint.setShader(new LinearGradient(x - dp(12), y - dp(14), x + dp(12), y + dp(14), new int[]{value.middle, value.bottom, value.second}, new float[]{0, .55f, 1}, Shader.TileMode.CLAMP));
            canvas.drawCircle(x, y, dpf2(14), paint);
        }

        @Override
        public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setClassName("android.widget.RadioButton");
            info.setCheckable(true);
            info.setChecked(style == value);
        }
    }
}
