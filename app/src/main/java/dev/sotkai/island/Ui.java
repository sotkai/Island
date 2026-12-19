package dev.sotkai.island;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

final class Ui {
    static final int FILL = MATCH_PARENT, FIT = WRAP_CONTENT;
    static final int BG = 0xff101114, SURFACE = 0xff1b1d22, RAISED = 0xff272a31,
            LINE = 0xff303239, WHITE = 0xfff8f9fa, MUTED = 0xffb0b4bf, QUIET = 0xff969aa7,
            LIME = 0xffb9f468, RED = 0xffff8882, INK = 0xff101509, CLEAR = 0;

    final Context c;
    final float density;
    private final Typeface face;

    Ui(Context context) {
        c = context;
        density = c.getResources().getDisplayMetrics().density;
        face = c.getResources().getFont(R.font.manrope);
    }

    int dp(float value) { return Math.round(value * density); }
    int size(int value) { return value < 0 ? value : dp(value); }

    static void update(TextView target, String value) {
        if (!TextUtils.equals(target.getText(), value)) target.setText(value);
    }

    LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(size(w), size(h));
    }

    LinearLayout.LayoutParams weight(int height) {
        return new LinearLayout.LayoutParams(0, size(height), 1);
    }

    FrameLayout.LayoutParams at(int w, int h, int gravity) {
        return new FrameLayout.LayoutParams(size(w), size(h), gravity);
    }

    LinearLayout row() {
        LinearLayout view = new LinearLayout(c);
        view.setOrientation(LinearLayout.HORIZONTAL);
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setBaselineAligned(false);
        return view;
    }

    LinearLayout col() {
        LinearLayout view = new LinearLayout(c);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    void space(LinearLayout group, int value) {
        View gap = new View(c);
        boolean row = group.getOrientation() == LinearLayout.HORIZONTAL;
        group.addView(gap, lp(row ? value : 1, row ? 1 : value));
    }

    void pad(View view, int x, int y) { view.setPadding(dp(x), dp(y), dp(x), dp(y)); }

    void pad(View view, int l, int t, int r, int b) {
        view.setPadding(dp(l), dp(t), dp(r), dp(b));
    }

    GradientDrawable box(int color, float radius) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(radius * density);
        return bg;
    }

    GradientDrawable outline(int color, float radius, int border) {
        GradientDrawable bg = box(color, radius);
        bg.setStroke(Math.max(1, dp(1)), border);
        return bg;
    }

    void click(View v, int fill, float radius, Runnable action) {
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x40b0b3ba),
                box(fill, radius), box(WHITE, radius)));
        tap(v, action);
    }

    void tap(View v, Runnable action) {
        v.setFocusable(true);
        v.setOnClickListener(view -> action.run());
    }

    TextView text(CharSequence value, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setText(value);
        t.setTypeface(face, bold ? Typeface.BOLD : Typeface.NORMAL);
        t.setIncludeFontPadding(false);
        t.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        t.setLineSpacing(dp(2), 1);
        return t;
    }

    TextView line(CharSequence value, float sp, int color, boolean bold) {
        TextView t = text(value, sp, color, bold);
        t.setMaxLines(1);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    TextView digits(CharSequence value, float sp, int color, int font) {
        TextView t = line(value, sp, color, true);
        t.setFontFeatureSettings("tnum");
        t.setLetterSpacing(-.035f);
        if (font == 1) t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        if (font == 2) t.setTypeface(Typeface.create("monospace", Typeface.BOLD));
        if (font == 3) t.setTypeface(Typeface.create("serif", Typeface.BOLD));
        return t;
    }

    ImageView icon(int res, int tint) {
        ImageView v = new ImageView(c);
        v.setImageResource(res);
        v.setColorFilter(tint);
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        return v;
    }

    ImageView key(int res, String name, int tint, int fill, int iconSize, int boxSize, Runnable action) {
        ImageView v = icon(res, tint);
        v.setContentDescription(name);
        int inset = Math.max(0, (boxSize - iconSize) / 2);
        pad(v, inset, inset);
        click(v, fill, boxSize / 2f, action);
        v.setLayoutParams(lp(boxSize, boxSize));
        return v;
    }

    TextView button(String value, int fill, int color, Runnable action) {
        TextView b = line(value, 14, color, true);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(46));
        click(b, fill, 16, action);
        pad(b, 12, 9);
        b.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host,
                    android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Button.class.getName());
            }
        });
        return b;
    }

    EditText input(String hint, String value) {
        EditText e = new EditText(c);
        e.setTextColor(WHITE);
        e.setHintTextColor(QUIET);
        e.setHint(hint);
        e.setTextSize(16);
        e.setTypeface(face);
        e.setText(value);
        e.setSelection(e.length());
        e.setBackground(box(RAISED, 14));
        pad(e, 16, 13);
        return e;
    }

    ScrollView scroll(View child) {
        ScrollView view = new ScrollView(c);
        view.setVerticalScrollBarEnabled(false);
        view.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        view.addView(child, new FrameLayout.LayoutParams(FILL, FIT));
        return view;
    }

    LinearLayout choices(String[] names, int active, int surface, int fill, int ink,
                         int selectedInk, java.util.function.IntConsumer select) {
        LinearLayout group = row();
        group.setBackground(box(surface, 16));
        pad(group, 4, 4);
        for (int i = 0; i < names.length; i++) {
            int index = i;
            boolean checked = i == active;
            TextView t = line(names[i], 13, checked ? selectedInk : ink, true);
            t.setSelected(checked);
            t.setGravity(Gravity.CENTER);
            click(t, checked ? fill : CLEAR, 12, () -> select.accept(index));
            pad(t, 3, 5);
            t.setMinHeight(dp(40));
            group.addView(t, weight(FIT));
        }
        return group;
    }

    void rule(LinearLayout parent, int margin, int color) {
        View rule = new View(c);
        rule.setBackgroundColor(color);
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(FILL, Math.max(1, dp(.5f)));
        layout.leftMargin = dp(margin);
        layout.rightMargin = dp(16);
        parent.addView(rule, layout);
    }

    static void detach(View v) {
        if (v.getParent() instanceof ViewGroup group) group.removeView(v);
    }

    static void toast(Context context, String message) {
        Toast.makeText(context.getApplicationContext(), message, Toast.LENGTH_SHORT).show();
    }
}
