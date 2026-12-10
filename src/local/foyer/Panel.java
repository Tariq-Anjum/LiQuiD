package local.foyer;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** Every menu in Foyer: a sheet of glass at the right with a title, optional plain text and a column of choices. */
final class Panel {
    static final int WIDTH = 372;
    private static final int ROW = 46, MOST_ROWS = 8;
    private final String title;
    private final String note;
    private final List<String> labels = new ArrayList<>();
    private final List<Runnable> actions = new ArrayList<>();
    private final List<Bitmap> pictures = new ArrayList<>();
    private final List<View> rows = new ArrayList<>();
    private String typed;
    private EditText input;
    private int index;

    Panel(String title, String note) { this.title = title; this.note = note; }
    Panel row(String label, Runnable action) { return row(label, null, action); }
    /** A choice with a small picture before its name. */
    Panel row(String label, Bitmap picture, Runnable action) { labels.add(label); pictures.add(picture); actions.add(action); return this; }
    /** Adds a text field; its keyboard's Done button runs the first choice. */
    Panel field(String value) { typed = value; return this; }
    boolean hasField() { return typed != null; }
    String typed() { return input == null ? typed : input.getText().toString(); }

    /** Which choice is lit first. */

    View view(Context c) {
        if (input != null) typed = typed();
        rows.clear();
        LinearLayout sheet = new LinearLayout(c); sheet.setOrientation(LinearLayout.VERTICAL);
        Glass.dress(sheet, 28, .16f);
        sheet.setPadding(dp(c, 18), dp(c, 20), dp(c, 18), dp(c, 18));
        sheet.addView(title(c, title));
        if (note != null) {
            TextView text = text(c, note, 16); text.setTextColor(Wallpaper.MUTED); text.setLineSpacing(0, 1.12f);
            text.setPadding(dp(c, 12), dp(c, 6), dp(c, 12), dp(c, 4));
            sheet.addView(text);
        }
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(-1, dp(c, ROW)); gap.topMargin = dp(c, 8);
        if (hasField()) sheet.addView(field(c), gap);
        // Long menus scroll: the TV is 540 dp tall, and the chosen row is always brought into view.
        LinearLayout list = new LinearLayout(c); list.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < labels.size(); i++) list.addView(row(c, i), new LinearLayout.LayoutParams(-1, dp(c, ROW)));
        ScrollView scroll = new ScrollView(c);
        scroll.setVerticalScrollBarEnabled(false); scroll.setFocusable(false); scroll.setClipToPadding(false);
        scroll.addView(list);
        int shown = Math.min(labels.size(), MOST_ROWS - (note == null ? 0 : 2) - (hasField() ? 1 : 0));
        LinearLayout.LayoutParams space = new LinearLayout.LayoutParams(-1, dp(c, ROW * Math.max(1, shown)));
        space.topMargin = dp(c, 8);
        sheet.addView(scroll, space);
        return sheet;
    }

    private View row(Context c, int position) {
        TextView row = text(c, labels.get(position), 18);
        row.setTypeface(Typeface.DEFAULT_BOLD); row.setSingleLine(); row.setEllipsize(TextUtils.TruncateAt.END);
        dress(row);
        Bitmap picture = pictures.get(position);
        if (picture != null) {
            BitmapDrawable small = new BitmapDrawable(c.getResources(), picture);
            small.setBounds(0, 0, dp(c, 64), dp(c, 36));
            row.setCompoundDrawablesRelative(small, null, null, null); row.setCompoundDrawablePadding(dp(c, 12));
        }
        row.setOnClickListener(view -> { index = position; actions.get(position).run(); });
        rows.add(row);
        return row;
    }

    private View field(Context c) {
        input = new EditText(c);
        input.setText(typed); input.setTextSize(18); input.setSingleLine();
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(160)});
        input.setSelectAllOnFocus(true); input.setContentDescription(title);
        dress(input);
        input.setOnEditorActionListener((view, action, event) -> { // Fire TV's keyboard sends Next as well as Done.
            actions.get(0).run();
            return true;
        });
        input.setOnKeyListener((view, key, event) -> { // A one-line box would keep Down for itself.
            if (key != KeyEvent.KEYCODE_DPAD_DOWN || rows.isEmpty()) return false;
            if (event.getAction() == KeyEvent.ACTION_DOWN) { index = 0; rows.get(0).requestFocus(); }
            return true;
        });
        return input;
    }

    private static void dress(TextView view) {
        Context c = view.getContext();
        view.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        view.setFocusable(true); view.setFocusableInTouchMode(true); view.setDefaultFocusHighlightEnabled(false);
        view.setOnFocusChangeListener((ignored, focus) -> background(view, focus));
        background(view, false);
        view.setPadding(dp(c, 14), 0, dp(c, 14), 0);
    }

    private static void background(TextView view, boolean focus) {
        boolean field = view instanceof EditText;
        view.setBackground(box(view.getContext(), focus ? 0xf5ffffff : field ? 0x33ffffff : 0, 14));
        view.setTextColor(focus ? Wallpaper.DARK : Wallpaper.TEXT);
    }

    void focus() {
        if (hasField()) input.requestFocus();
        else if (!rows.isEmpty()) rows.get(index).requestFocus();
    }
    void move(int step) { index = Math.max(0, Math.min(rows.size() - 1, index + step)); focus(); }
    void click() { if (!actions.isEmpty()) actions.get(index).run(); }

    static int dp(Context c, float value) { return Math.round(value * c.getResources().getDisplayMetrics().density); }
    static GradientDrawable box(Context c, int color, int radius) {
        GradientDrawable box = new GradientDrawable();
        box.setColor(color); box.setCornerRadius(dp(c, radius));
        return box;
    }
    static TextView text(Context c, String value, int size) {
        TextView text = new TextView(c);
        text.setText(value); text.setTextSize(size); text.setTextColor(Wallpaper.TEXT);
        return text;
    }
    static TextView title(Context c, String value) {
        TextView title = text(c, value, 22);
        title.setTypeface(Typeface.DEFAULT_BOLD); title.setSingleLine(); title.setEllipsize(TextUtils.TruncateAt.END);
        title.setPadding(dp(c, 12), 0, dp(c, 12), 0);
        return title;
    }
}
