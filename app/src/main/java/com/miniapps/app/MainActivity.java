package com.miniapps.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.database.Cursor;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.io.FileInputStream;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int REQ_PICK_HTML = 41;
    private static final int REQ_BACKUP = 42;
    private static final int REQ_RESTORE = 43;

    private static final int BG = 0xFF0B0C10, SURFACE = 0xFF14161D, SURFACE2 = 0xFF1A1D26,
            TEXT = 0xFFF4F5F8, MUTED = 0xFF8F96A3, GOLD = 0xFFE9B44C, GOLD_DEEP = 0xFFC9993A,
            RED = 0xFFFF7B72, BLUE = 0xFF7DB4FC, GREEN = 0xFF6FDE9B;

    private android.graphics.Typeface REG, BOLD_TF;
    private ItemStore store;
    private FrameLayout root;
    private LinearLayout listContainer;
    private View dim;
    private LinearLayout fabView;
    private LinearLayout sheet;
    private TextView tabSite, tabFile;
    private LinearLayout siteForm, fileForm;
    private String pickedFileName;
    private long pickedSize;

    private void applyFont(View v) {
        if (v instanceof TextView) {
            TextView t = (TextView) v;
            android.graphics.Typeface cur = t.getTypeface();
            boolean bold = cur != null && cur.isBold();
            t.setTypeface(bold ? BOLD_TF : REG);
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) applyFont(g.getChildAt(i));
        }
    }

    private int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density + .5f); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        installCrashHandler();
        try {
            REG = android.graphics.Typeface.createFromAsset(getAssets(), "fonts/cairo-regular.ttf");
            BOLD_TF = android.graphics.Typeface.createFromAsset(getAssets(), "fonts/cairo-bold.ttf");
        } catch (Exception e) {
            REG = android.graphics.Typeface.DEFAULT;
            BOLD_TF = android.graphics.Typeface.DEFAULT_BOLD;
        }
        store = new ItemStore(this);
        Window w = getWindow();
        w.setStatusBarColor(BG);
        w.setNavigationBarColor(BG);

        root = new FrameLayout(this);
        root.setBackgroundColor(BG);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(14), dp(18), 0);
        root.addView(content, new FrameLayout.LayoutParams(-1, -1));

        content.addView(buildHeader());
        content.addView(buildSectionTitle("العناصر"));

        ScrollView scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(listContainer, new ScrollView.LayoutParams(-1, -2));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, 0, 1f);
        content.addView(scroll, slp);

        fabView = buildFab();
        root.addView(fabView);

        dim = new View(this);
        dim.setBackgroundColor(0x9E040508);
        dim.setVisibility(View.GONE);
        dim.setOnClickListener(v -> hideSheet());
        root.addView(dim, new FrameLayout.LayoutParams(-1, -1));

        sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(18), dp(10), dp(18), dp(28));
        GradientDrawable sh = new GradientDrawable();
        sh.setColor(0xFF151821);
        float r = dp(26);
        sh.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        sh.setStroke(dp(1), 0x12FFFFFF);
        sheet.setBackground(sh);
        FrameLayout.LayoutParams slp2 = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        sheet.setLayoutParams(slp2);
        sheet.setVisibility(View.GONE);
        root.addView(sheet);

        setContentView(root);
        renderList();
        applyFont(root);
        handleIncoming(getIntent());
    }

    private View buildHeader() {
        LinearLayout h = new LinearLayout(this);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(0, 0, 0, dp(22));

        LinearLayout wm = new LinearLayout(this);
        wm.setOrientation(LinearLayout.VERTICAL);
        TextView name = new TextView(this);
        android.text.SpannableString wmText = new android.text.SpannableString("MiniApps");
        wmText.setSpan(new android.text.style.ForegroundColorSpan(GOLD), 0, 4, 0);
        wmText.setSpan(new android.text.style.ForegroundColorSpan(TEXT), 4, 8, 0);
        name.setText(wmText);
        name.setTextSize(26);
        name.setTypeface(null, android.graphics.Typeface.BOLD);
        name.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        name.setGravity(Gravity.RIGHT);
        TextView sub = new TextView(this);
        sub.setText("ملفاتك ومواقعك في مكان واحد");
        sub.setTextColor(MUTED);
        sub.setTextSize(12);
        wm.addView(name, new LinearLayout.LayoutParams(-1, -2));
        wm.addView(sub, new LinearLayout.LayoutParams(-1, -2));
        h.addView(wm, new LinearLayout.LayoutParams(0, -2, 1f));

        ImageView menu = new ImageView(this);
        menu.setImageResource(R.drawable.ic_dots);
        menu.setColorFilter(TEXT);
        GradientDrawable mb = new GradientDrawable();
        mb.setColor(SURFACE); mb.setCornerRadius(dp(13)); mb.setStroke(dp(1), 0x12FFFFFF);
        menu.setBackground(mb);
        menu.setScaleType(ImageView.ScaleType.CENTER);
        menu.setOnClickListener(v -> showMainMenu());
        h.addView(menu, new LinearLayout.LayoutParams(dp(40), dp(40)));
        return h;
    }

    private View buildSectionTitle(String t) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(4), 0, dp(4), dp(12));
        TextView tv = new TextView(this);
        tv.setText(t); tv.setTextColor(MUTED); tv.setTextSize(12);
        tv.setTypeface(null, android.graphics.Typeface.BOLD);
        row.addView(tv);
        View line = new View(this);
        line.setBackgroundColor(0x12FFFFFF);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(1), 1f);
        lp.setMarginStart(dp(10));
        row.addView(line, lp);
        return row;
    }

    private LinearLayout buildFab() {
        LinearLayout fab = new LinearLayout(this);
        fab.setGravity(Gravity.CENTER);
        fab.setOrientation(LinearLayout.HORIZONTAL);
        fab.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{GOLD, GOLD_DEEP});
        g.setCornerRadius(dp(28));
        fab.setBackground(g);
        ImageView plus = new ImageView(this);
        plus.setImageResource(R.drawable.ic_plus);
        plus.setColorFilter(0xFF191204);
        fab.addView(plus, new LinearLayout.LayoutParams(dp(20), dp(20)));
        TextView t = new TextView(this);
        t.setText("إضافة"); t.setTextColor(0xFF191204); t.setTextSize(15);
        t.setTypeface(null, android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-2, -2);
        tp.setMarginStart(dp(8));
        fab.addView(t, tp);
        fab.setOnClickListener(v -> showAddSheet());
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, dp(56), Gravity.BOTTOM | Gravity.LEFT);
        lp.leftMargin = dp(20); lp.bottomMargin = dp(24);
        fab.setLayoutParams(lp);
        fab.setPadding(dp(24), 0, dp(24), 0);
        return fab;
    }

    private void renderList() {
        listContainer.removeAllViews();
        List<Item> items = store.list();
        if (items.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("لسه مفيش حاجة مضافة.\nدوس + تحت عشان تضيف أول ملف أو موقع.");
            empty.setTextColor(MUTED); empty.setTextSize(14); empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, dp(60), 0, 0);
            listContainer.addView(empty, new LinearLayout.LayoutParams(-1, -2));
            return;
        }
        for (Item it : items) listContainer.addView(buildCard(it));
        applyFont(listContainer);
    }

    private View buildCard(Item it) {
        LinearLayout card = new LinearLayout(this);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(12), dp(13), dp(12), dp(13));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{SURFACE2, SURFACE});
        bg.setCornerRadius(dp(17)); bg.setStroke(dp(1), 0x12FFFFFF);
        card.setBackground(bg);

        FrameLayout iconWrap = new FrameLayout(this);
        boolean isFile = "file".equals(it.type);
        int tint = isFile ? GOLD : BLUE;
        GradientDrawable ib = new GradientDrawable();
        ib.setColor(withAlpha(tint, 0.10f)); ib.setCornerRadius(dp(13)); ib.setStroke(dp(1), withAlpha(tint, 0.28f));
        iconWrap.setBackground(ib);
        ImageView icon = new ImageView(this);
        icon.setImageResource(isFile ? R.drawable.ic_file : R.drawable.ic_globe);
        icon.setColorFilter(tint);
        icon.setScaleType(ImageView.ScaleType.CENTER);
        iconWrap.addView(icon, new FrameLayout.LayoutParams(-1, -1));
        card.addView(iconWrap, new LinearLayout.LayoutParams(dp(44), dp(44)));

        LinearLayout meta = new LinearLayout(this);
        meta.setOrientation(LinearLayout.VERTICAL);
        TextView nm = new TextView(this);
        nm.setText(it.name); nm.setTextColor(TEXT); nm.setTextSize(14.5f);
        nm.setTypeface(null, android.graphics.Typeface.BOLD);
        nm.setSingleLine(true);
        meta.addView(nm);
        TextView sb = new TextView(this);
        String sub = isFile ? "ملف HTML" : (it.label == null || it.label.isEmpty() ? hostOf(it.url) : it.label);
        boolean broken = isFile && !fileReady(it);
        if (broken) sub = "الملف مش موجود — افتحه عشان تستورده تاني";
        sb.setText(sub); sb.setTextColor(broken ? RED : MUTED); sb.setTextSize(11.5f); sb.setSingleLine(true);
        meta.addView(sb);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, -2, 1f);
        mp.setMarginStart(dp(12));
        card.addView(meta, mp);

        ImageView dots = new ImageView(this);
        dots.setImageResource(R.drawable.ic_dots);
        dots.setColorFilter(MUTED);
        dots.setScaleType(ImageView.ScaleType.CENTER);
        dots.setOnClickListener(v -> showItemMenu(it));
        card.addView(dots, new LinearLayout.LayoutParams(dp(34), dp(34)));

        card.setOnClickListener(v -> openItem(it));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(10);
        card.setLayoutParams(lp);
        return card;
    }

    private String hostOf(String url) {
        try { String h = Uri.parse(url).getHost(); return h == null ? "موقع" : h; }
        catch (Exception e) { return "موقع"; }
    }

    private int withAlpha(int color, float a) {
        return (color & 0xFFFFFF) | (((int) (a * 255)) << 24);
    }

    private void openItem(Item it) {
        store.touchOpened(it.id);
        Intent i = new Intent(this, ViewerActivity.class);
        i.putExtra("id", it.id);
        startActivity(i);
    }

    // ---------- sheets ----------
    private void showSheet() {
        applyFont(sheet);
        fabView.setVisibility(View.GONE);
        dim.setVisibility(View.VISIBLE);
        sheet.setVisibility(View.VISIBLE);
        sheet.setTranslationY(dp(300));
        sheet.animate().translationY(0).setDuration(220).start();
    }

    private void hideSheet() { hideSheet(true); }

    // Tapping a sheet row must NOT drop the staged incoming file: the row action
    // still needs it (this was deleting the file 190ms before the import ran).
    private void hideSheet(boolean dropPending) {
        if (dropPending && !pendingConsumed) consumePending(null);
        sheet.animate().translationY(dp(300)).setDuration(180)
                .withEndAction(() -> { sheet.setVisibility(View.GONE); dim.setVisibility(View.GONE); fabView.setVisibility(View.VISIBLE); }).start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        try { if (listContainer != null) renderList(); } catch (Throwable ignored) {}
    }

    @Override
    public void onBackPressed() {
        if (sheet.getVisibility() == View.VISIBLE) { hideSheet(); return; }
        super.onBackPressed();
    }

    private void sheetHeader(String title) {
        sheet.removeAllViews();
        View grab = new View(this);
        grab.setBackgroundColor(0x29FFFFFF);
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(dp(42), dp(4));
        gp.gravity = Gravity.CENTER_HORIZONTAL; gp.bottomMargin = dp(14);
        GradientDrawable gg = new GradientDrawable(); gg.setColor(0x29FFFFFF); gg.setCornerRadius(dp(4));
        grab.setBackground(gg);
        sheet.addView(grab, gp);
        TextView t = new TextView(this);
        t.setText(title); t.setTextColor(TEXT); t.setTextSize(15);
        t.setTypeface(null, android.graphics.Typeface.BOLD);
        t.setPadding(dp(4), 0, dp(4), dp(10));
        sheet.addView(t);
    }

    private void addSheetRow(int iconRes, int tint, String name, String desc, Runnable onTap) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(12), dp(10), dp(12));
        GradientDrawable press = new GradientDrawable(); press.setColor(SURFACE2); press.setCornerRadius(dp(15));
        row.setBackground(press);
        FrameLayout iw = new FrameLayout(this);
        GradientDrawable ib = new GradientDrawable();
        ib.setColor(withAlpha(tint, 0.10f)); ib.setCornerRadius(dp(12)); ib.setStroke(dp(1), withAlpha(tint, 0.25f));
        iw.setBackground(ib);
        ImageView ic = new ImageView(this);
        ic.setImageResource(iconRes); ic.setColorFilter(tint); ic.setScaleType(ImageView.ScaleType.CENTER);
        iw.addView(ic, new FrameLayout.LayoutParams(-1, -1));
        row.addView(iw, new LinearLayout.LayoutParams(dp(40), dp(40)));
        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        TextView n = new TextView(this); n.setText(name); n.setTextColor(tint == RED ? RED : TEXT);
        n.setTextSize(14); n.setTypeface(null, android.graphics.Typeface.BOLD);
        tx.addView(n);
        if (desc != null) { TextView d = new TextView(this); d.setText(desc); d.setTextColor(MUTED); d.setTextSize(11); tx.addView(d); }
        LinearLayout.LayoutParams xp = new LinearLayout.LayoutParams(0, -2, 1f); xp.setMarginStart(dp(13));
        row.addView(tx, xp);
        row.setOnClickListener(v -> { row.setEnabled(false); hideSheet(false); v.postDelayed(onTap::run, 190); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.bottomMargin = dp(6);
        sheet.addView(row, lp);
    }

    private void showItemMenu(Item it) {
        String title = it.name + (it.label != null && !it.label.isEmpty() ? " — " + it.label : "");
        sheetHeader(title);
        addSheetRow(R.drawable.ic_back, GOLD, "فتح", null, () -> openItem(it));
        addSheetRow(R.drawable.ic_rename, TEXT, "إعادة تسمية", null, () -> showRenameSheet(it));
        addSheetRow(R.drawable.ic_details, TEXT, "التفاصيل", "الحجم، آخر فتح، وحالة الحفظ", () -> showDetailsSheet(it));
        addSheetRow(R.drawable.ic_delete, RED, "حذف", "بيشيل العنصر وبياناته من التطبيق", () -> showDeleteSheet(it));
        showSheet();
    }

    private void showMainMenu() {
        sheetHeader("القايمة");
        addSheetRow(R.drawable.ic_backup, GOLD, "نسخة احتياطية", "تصدير كل الملفات وكل بياناتها في ملف واحد", this::startBackup);
        addSheetRow(R.drawable.ic_restore, GOLD, "استعادة نسخة احتياطية", "رجّع كل حاجة من ملف نسخة قديم، حتى على موبايل تاني", this::startRestore);
        addSheetRow(R.drawable.ic_info, TEXT, "حول التطبيق", "MiniApps · النسخة 1.12", this::showAbout);
        LinearLayout note = new LinearLayout(this);
        note.setPadding(dp(13), dp(11), dp(13), dp(11));
        GradientDrawable nb = new GradientDrawable(); nb.setColor(SURFACE); nb.setCornerRadius(dp(14)); nb.setStroke(dp(1), 0x12FFFFFF);
        note.setBackground(nb);
        ImageView lock = new ImageView(this); lock.setImageResource(R.drawable.ic_lock); lock.setColorFilter(GOLD);
        note.addView(lock, new LinearLayout.LayoutParams(dp(20), dp(20)));
        TextView p = new TextView(this);
        p.setText("بيئة معزولة بالكامل: كل ملفاتك وبياناتها متخزنة في مساحة خاصة بالتطبيق جوا الموبايل، ومفيش تطبيق تاني يقدر يوصلها. وكل نسخة من موقع ليها تسجيل دخول وبيانات لوحدها.");
        p.setTextColor(MUTED); p.setTextSize(11); p.setLineSpacing(0, 1.35f);
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(0, -2, 1f); pp.setMarginStart(dp(10));
        note.addView(p, pp);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-1, -2); np.topMargin = dp(8);
        sheet.addView(note, np);
        showSheet();
    }

    // ---------- add sheet ----------
    private EditText urlField, nameField, labelField, fileNameField;

    private TextView tab(String t, boolean on) {
        TextView tv = new TextView(this);
        tv.setText(t); tv.setTextSize(12.5f); tv.setGravity(Gravity.CENTER);
        tv.setTypeface(null, android.graphics.Typeface.BOLD);
        tv.setTextColor(on ? GOLD : MUTED);
        if (on) { GradientDrawable g = new GradientDrawable(); g.setColor(withAlpha(GOLD, 0.12f)); g.setCornerRadius(dp(10)); tv.setBackground(g); }
        return tv;
    }

    private EditText field(String hint, boolean ltr) {
        EditText e = new EditText(this);
        e.setHint(hint); e.setHintTextColor(0xFF5C6372);
        e.setTextColor(TEXT); e.setTextSize(13.5f); e.setSingleLine(true);
        GradientDrawable g = new GradientDrawable(); g.setColor(SURFACE); g.setCornerRadius(dp(13)); g.setStroke(dp(1), 0x12FFFFFF);
        e.setBackground(g); e.setPadding(dp(14), dp(12), dp(14), dp(12));
        if (ltr) { e.setLayoutDirection(View.LAYOUT_DIRECTION_LTR); e.setTextDirection(View.TEXT_DIRECTION_LTR); }
        return e;
    }

    private void showAddSheet() {
        sheetHeader("إضافة عنصر جديد");
        LinearLayout seg = new LinearLayout(this);
        seg.setPadding(dp(4), dp(4), dp(4), dp(4));
        GradientDrawable sgb = new GradientDrawable(); sgb.setColor(SURFACE); sgb.setCornerRadius(dp(13)); sgb.setStroke(dp(1), 0x12FFFFFF);
        seg.setBackground(sgb);
        tabSite = tab("موقع برابط", true);
        tabFile = tab("ملف HTML من الموبايل", false);
        seg.addView(tabSite, new LinearLayout.LayoutParams(0, dp(40), 1f));
        seg.addView(tabFile, new LinearLayout.LayoutParams(0, dp(40), 1f));
        sheet.addView(seg, new LinearLayout.LayoutParams(-1, -2));

        siteForm = new LinearLayout(this); siteForm.setOrientation(LinearLayout.VERTICAL);
        siteForm.setPadding(0, dp(14), 0, 0);
        urlField = field("https://example.com", true); urlField.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
        nameField = field("الاسم (مثال: فيسبوك)", false);
        labelField = field("اسم النسخة — اختياري (مثال: حساب الشغل)", false);
        siteForm.addView(urlField, withMargin(-1, dp(48), 10));
        siteForm.addView(nameField, withMargin(-1, dp(48), 10));
        siteForm.addView(labelField, withMargin(-1, dp(48), 10));
        sheet.addView(siteForm);

        fileForm = new LinearLayout(this); fileForm.setOrientation(LinearLayout.VERTICAL);
        fileForm.setPadding(0, dp(14), 0, 0); fileForm.setVisibility(View.GONE);
        fileNameField = field("اختار الملف الأول…", false); fileNameField.setEnabled(false);
        fileForm.addView(fileNameField, withMargin(-1, dp(48), 10));
        sheet.addView(fileForm);

        tabSite.setOnClickListener(v -> switchTab(true));
        tabFile.setOnClickListener(v -> switchTab(false));

        TextView add = new TextView(this);
        add.setText("إضافة"); add.setTextColor(0xFF191204); add.setTextSize(14.5f);
        add.setTypeface(null, android.graphics.Typeface.BOLD); add.setGravity(Gravity.CENTER);
        GradientDrawable ab = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{GOLD, GOLD_DEEP});
        ab.setCornerRadius(dp(15)); add.setBackground(ab);
        add.setOnClickListener(v -> {
            if (siteForm.getVisibility() == View.VISIBLE) addSite();
            else pickHtmlFile();
        });
        sheet.addView(add, withMargin(-1, dp(50), 4));
        showSheet();
    }

    private LinearLayout.LayoutParams withMargin(int w, int h, int bottomDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, h);
        lp.bottomMargin = dp(bottomDp);
        return lp;
    }

    private void switchTab(boolean site) {
        tabSite = restyleTab(tabSite, site); tabFile = restyleTab(tabFile, !site);
        siteForm.setVisibility(site ? View.VISIBLE : View.GONE);
        fileForm.setVisibility(site ? View.GONE : View.VISIBLE);
    }

    private TextView restyleTab(TextView tv, boolean on) {
        tv.setTextColor(on ? GOLD : MUTED);
        if (on) { GradientDrawable g = new GradientDrawable(); g.setColor(withAlpha(GOLD, 0.12f)); g.setCornerRadius(dp(10)); tv.setBackground(g); }
        else tv.setBackground(null);
        return tv;
    }

    private void addSite() {
        String url = urlField.getText().toString().trim();
        String name = nameField.getText().toString().trim();
        String label = labelField.getText().toString().trim();
        if (url.isEmpty()) { toast("اكتب رابط الموقع الأول"); return; }
        if (!url.startsWith("http://") && !url.startsWith("https://")) url = "https://" + url;
        if (name.isEmpty()) name = hostOf(url);
        Item it = new Item();
        it.type = "site"; it.url = url; it.name = name; it.label = label;
        store.add(it);
        hideSheet(); renderList();
        toast("اتضاف");
        openItem(it);
    }

    private void pickHtmlFile() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"text/html", "application/xhtml+xml", "text/plain"});
        startActivityForResult(i, REQ_PICK_HTML);
    }

    // ---------- rename / details / about / delete ----------
    private void showRenameSheet(Item it) {
        sheetHeader("إعادة تسمية");
        boolean isSite = !"file".equals(it.type);
        EditText n = field("الاسم", false); n.setText(it.name);
        sheet.addView(n, withMargin(-1, dp(48), 10));
        EditText l = null;
        if (isSite) {
            l = field("اسم النسخة — اختياري", false); l.setText(it.label == null ? "" : it.label);
            sheet.addView(l, withMargin(-1, dp(48), 10));
        }
        final EditText lf = l;
        TextView save = new TextView(this);
        save.setText("حفظ"); save.setTextColor(0xFF191204); save.setTextSize(14.5f);
        save.setTypeface(null, android.graphics.Typeface.BOLD); save.setGravity(Gravity.CENTER);
        GradientDrawable ab = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{GOLD, GOLD_DEEP});
        ab.setCornerRadius(dp(15)); save.setBackground(ab);
        save.setOnClickListener(v -> {
            String nn = n.getText().toString().trim();
            if (nn.isEmpty()) { toast("الاسم فاضي"); return; }
            store.rename(it.id, nn, lf == null ? (it.label == null ? "" : it.label) : lf.getText().toString().trim());
            hideSheet(); renderList(); toast("اتحفظ");
        });
        sheet.addView(save, withMargin(-1, dp(50), 4));
        showSheet();
    }

    private void showDetailsSheet(Item it) {
        sheetHeader("التفاصيل");
        SimpleDateFormat f = new SimpleDateFormat("yyyy/MM/dd · h:mm a", new Locale("ar"));
        String size = "file".equals(it.type) ? humanSize(store.dirSize(store.itemDir(it.id))) : "—";
        addDetailRow("الاسم", it.name);
        addDetailRow("النوع", "file".equals(it.type) ? "ملف HTML" : "موقع");
        if (!"file".equals(it.type)) addDetailRow("الرابط", it.url);
        if (it.label != null && !it.label.isEmpty()) addDetailRow("النسخة", it.label);
        addDetailRow("الحجم", size);
        if ("file".equals(it.type)) addDetailRow("حالة الملف", fileReady(it) ? "موجود" : "مش موجود — محتاج استيراد تاني");
        addDetailRow("اتضاف", it.addedAt > 0 ? f.format(new Date(it.addedAt)) : "—");
        addDetailRow("آخر فتح", it.lastOpenedAt > 0 ? f.format(new Date(it.lastOpenedAt)) : "لسه");
        addDetailRow("البيانات", "محفوظة في مساحة معزولة خاصة بالعنصر ده");
        showSheet();
    }

    private void addDetailRow(String k, String v) {
        LinearLayout row = new LinearLayout(this);
        row.setPadding(dp(4), dp(8), dp(4), dp(8));
        TextView tk = new TextView(this); tk.setText(k); tk.setTextColor(MUTED); tk.setTextSize(12.5f);
        row.addView(tk, new LinearLayout.LayoutParams(dp(90), -2));
        TextView tv = new TextView(this); tv.setText(v); tv.setTextColor(TEXT); tv.setTextSize(13f);
        row.addView(tv, new LinearLayout.LayoutParams(0, -2, 1f));
        sheet.addView(row);
    }

    private String humanSize(long b) {
        if (b < 1024) return b + " بايت";
        if (b < 1024 * 1024) return String.format(Locale.US, "%.0f ك.ب", b / 1024.0);
        return String.format(Locale.US, "%.1f م.ب", b / 1048576.0);
    }

    private void showAbout() {
        new AlertDialog.Builder(this)
                .setTitle("MiniApps · 1.0")
                .setMessage("مشغّل معزول لملفات HTML والمواقع. كل عنصر بيشتغل في بيئة لوحده، ببيانات محفوظة منفصلة، ونسخة احتياطية واحدة بتشيل كل حاجة.")
                .setPositiveButton("تمام", null).show();
    }

    private void showDeleteSheet(Item it) {
        sheetHeader("حذف " + it.name + "؟");
        TextView msg = new TextView(this);
        msg.setText("هيتشال من القايمة مع كل بياناته المحفوظة. مفيش تراجع.");
        msg.setTextColor(MUTED); msg.setTextSize(13); msg.setLineSpacing(0, 1.4f);
        msg.setPadding(dp(4), 0, dp(4), dp(14));
        sheet.addView(msg);
        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        TextView del = new TextView(this);
        del.setText("احذف"); del.setTextColor(0xFF1A0505); del.setTextSize(14);
        del.setTypeface(null, android.graphics.Typeface.BOLD); del.setGravity(Gravity.CENTER);
        GradientDrawable db = new GradientDrawable(); db.setColor(RED); db.setCornerRadius(dp(14));
        del.setBackground(db);
        del.setOnClickListener(v -> { hideSheet(); store.remove(it.id); renderList(); toast("اتحذف"); });
        btns.addView(del, new LinearLayout.LayoutParams(0, dp(48), 1f));
        TextView cancel = new TextView(this);
        cancel.setText("تراجع"); cancel.setTextColor(TEXT); cancel.setTextSize(14); cancel.setGravity(Gravity.CENTER);
        GradientDrawable cb = new GradientDrawable(); cb.setColor(SURFACE2); cb.setCornerRadius(dp(14)); cb.setStroke(dp(1), 0x12FFFFFF);
        cancel.setBackground(cb);
        cancel.setOnClickListener(v -> hideSheet());
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, dp(48), 1f);
        cp.setMarginStart(dp(10));
        btns.addView(cancel, cp);
        sheet.addView(btns, new LinearLayout.LayoutParams(-1, -2));
        showSheet();
    }

    // ---------- backup / restore ----------
    private void startBackup() {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/zip");
        String stamp = new SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(new Date());
        i.putExtra(Intent.EXTRA_TITLE, "MiniApps-backup-" + stamp + ".zip");
        startActivityForResult(i, REQ_BACKUP);
    }

    private void startRestore() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/zip");
        startActivityForResult(i, REQ_RESTORE);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (req == REQ_PICK_HTML) importHtml(uri);
        else if (req == REQ_BACKUP) doBackup(uri);
        else if (req == REQ_RESTORE) doRestore(uri);
    }

    private File pendingTemp;
    private boolean pendingConsumed = true;

    private void handleIncoming(Intent i) {
        if (i == null || i.getAction() == null) return;
        try {
            Uri u = null;
            if (Intent.ACTION_VIEW.equals(i.getAction())) u = i.getData();
            else if (Intent.ACTION_SEND.equals(i.getAction())) u = i.getParcelableExtra(Intent.EXTRA_STREAM);
            if (u == null) return;
            stageIncoming(u);
        } catch (Exception ignored) {}
    }

    private String sha256(File f) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            FileInputStream in = new FileInputStream(f);
            byte[] buf = new byte[16384]; int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
            in.close();
            StringBuilder sb = new StringBuilder();
            for (byte bb : md.digest()) sb.append(String.format("%02x", bb));
            return sb.toString();
        } catch (Exception e) { return ""; }
    }

    private String displayName(Uri uri) {
        String name = null;
        try {
            Cursor c = getContentResolver().query(uri, null, null, null, null);
            if (c != null) {
                int ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (c.moveToFirst() && ni >= 0) name = c.getString(ni);
                c.close();
            }
        } catch (Exception ignored) {}
        if (name == null || name.isEmpty()) {
            String p = uri.getLastPathSegment();
            name = (p == null || p.isEmpty()) ? "ملف HTML" : p;
        }
        return name.replaceAll("(?i)\\.html?$", "");
    }

    private void stageIncoming(Uri uri) {
        try {
            String name = displayName(uri);
            File tmp = new File(getCacheDir(), "incoming.html");
            InputStream in = getContentResolver().openInputStream(uri);
            FileOutputStream fos = new FileOutputStream(tmp);
            byte[] buf = new byte[16384]; int n;
            while ((n = in.read(buf)) > 0) fos.write(buf, 0, n);
            in.close(); fos.close();
            String hash = sha256(tmp);
            Item dup = null;
            for (Item it : store.list()) {
                if (!"file".equals(it.type)) continue;
                File f = new File(store.itemDir(it.id), "index.html");
                if (f.exists() && sha256(f).equals(hash)) { dup = it; break; }
            }
            pendingTemp = tmp;
            pendingConsumed = false;
            showIncomingSheet(name, tmp, dup);
        } catch (Exception e) {
            toast("حصلت مشكلة في فتح الملف");
        }
    }

    private void showIncomingSheet(String name, File tmp, Item dup) {
        sheetHeader(name);
        if (dup != null) {
            TextView msg = new TextView(this);
            msg.setText("الملف ده متضاف عندك بالفعل باسم \u201C" + dup.name + "\u201D");
            msg.setTextColor(MUTED); msg.setTextSize(13); msg.setLineSpacing(0, 1.4f);
            msg.setPadding(dp(4), 0, dp(4), dp(12));
            sheet.addView(msg);
            final Item d = dup;
            addSheetRow(R.drawable.ic_back, GOLD, "فتح النسخة الموجودة", null, () -> { consumePending(null); openItem(d); });
            addSheetRow(R.drawable.ic_file, TEXT, "فتح فقط", "يتفتح مرة واحدة من غير ما يتحفظ", () -> openOnce(tmp));
        } else {
            addSheetRow(R.drawable.ic_plus, GOLD, "إضافة للتطبيق", "يتحفظ في القايمة وتقدر تفتحه أي وقت", () -> importStaged(name, tmp));
            addSheetRow(R.drawable.ic_file, TEXT, "فتح فقط", "يتفتح مرة واحدة من غير ما يتحفظ", () -> openOnce(tmp));
        }
        showSheet();
    }

    private void consumePending(File keep) {
        pendingConsumed = true;
        if (pendingTemp != null && pendingTemp != keep) { pendingTemp.delete(); }
        pendingTemp = null;
    }

    private void importStaged(String name, File tmp) {
        if (tmp == null || !tmp.isFile() || tmp.length() == 0) {
            consumePending(null);
            toast("الملف مش موجود — جرّب تفتحه تاني");
            return;
        }
        Item it = new Item();
        it.type = "file"; it.name = name; it.label = "";
        it.id = ItemStore.newId();
        File dir = store.itemDir(it.id);
        if (!dir.isDirectory() && !dir.mkdirs()) {
            consumePending(null);
            toast("مش قادر أحفظ الملف");
            return;
        }
        File out = new File(dir, "index.html");
        if (!copyFile(tmp, out)) {
            ItemStore.deleteRecursive(dir);
            consumePending(null);
            toast("مش قادر أحفظ الملف — جرّب تاني");
            return;
        }
        it.sizeBytes = out.length();
        store.add(it);
        consumePending(out);
        renderList();
        toast("اتضاف الملف");
        openItem(it);
    }

    // Copies src to dst through a temp file and verifies the result, so an item is
    // never saved in the list without a readable page behind it.
    private boolean copyFile(File src, File dst) {
        if (src == null || dst == null || !src.isFile() || src.length() == 0) return false;
        File tmp = new File(dst.getParentFile(), dst.getName() + ".tmp");
        try {
            InputStream in = new FileInputStream(src);
            FileOutputStream out = new FileOutputStream(tmp);
            byte[] buf = new byte[16384]; int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            in.close(); out.close();
            if (tmp.length() == 0) { tmp.delete(); return false; }
            if (!tmp.renameTo(dst)) { tmp.delete(); return false; }
            return dst.isFile() && dst.length() > 0;
        } catch (Exception e) {
            try { tmp.delete(); } catch (Exception ignored) {}
            return false;
        }
    }

    private boolean fileReady(Item it) {
        try {
            File f = new File(store.itemDir(it.id), "index.html");
            return f.isFile() && f.length() > 0;
        } catch (Exception e) { return false; }
    }

    private void openOnce(File tmp) {
        File dir = new File(getCacheDir(), "once");
        ItemStore.deleteRecursive(dir);
        dir.mkdirs();
        boolean ok = copyFile(tmp, new File(dir, "index.html"));
        consumePending(null);
        if (!ok) { toast("الملف مش موجود — جرّب تفتحه تاني"); return; }
        Intent i = new Intent(this, ViewerActivity.class);
        i.putExtra("once", true);
        startActivity(i);
    }

    private void importHtml(Uri uri) {
        File dirRef = null;
        try {
            String name = "ملف HTML";
            Cursor c = getContentResolver().query(uri, null, null, null, null);
            if (c != null) {
                int ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (c.moveToFirst() && ni >= 0) { String dn = c.getString(ni); if (dn != null) name = dn; }
                c.close();
            }
            Item it = new Item();
            it.type = "file"; it.name = name.replaceAll("\\.html?$", "").replaceAll("\\.HTML$", "");
            it.label = "";
            it.id = ItemStore.newId();
            File dir = store.itemDir(it.id);
            dirRef = dir;
            if (!dir.isDirectory() && !dir.mkdirs()) throw new Exception("no dir");
            File out = new File(dir, "index.html");
            File tmpOut = new File(dir, "index.import.tmp");
            InputStream in = getContentResolver().openInputStream(uri);
            if (in == null) throw new Exception("no stream");
            FileOutputStream fos = new FileOutputStream(tmpOut);
            byte[] buf = new byte[16384]; int n;
            while ((n = in.read(buf)) > 0) fos.write(buf, 0, n);
            in.close(); fos.close();
            if (tmpOut.length() == 0) throw new Exception("empty");
            if (!tmpOut.renameTo(out) || !out.isFile() || out.length() == 0) throw new Exception("rename");
            it.sizeBytes = out.length();
            store.add(it);
            renderList();
            toast("اتضاف الملف");
            openItem(it);
        } catch (Exception e) {
            try { if (dirRef != null) ItemStore.deleteRecursive(dirRef); } catch (Exception ignored) {}
            toast("حصلت مشكلة في استيراد الملف");
        }
    }

    private void doBackup(Uri uri) {
        try {
            BackupManager.exportAll(this, uri);
            toast("النسخة الاحتياطية اتحفظت");
        } catch (Exception e) { toast("النسخة الاحتياطية فشلت"); }
    }

    private void doRestore(Uri uri) {
        try {
            BackupManager.importAll(this, uri);
            new AlertDialog.Builder(this)
                    .setTitle("تمت الاستعادة")
                    .setMessage("كل الملفات والبيانات رجعت. التطبيق هيقفل دلوقتي، افتحه تاني عادي.")
                    .setPositiveButton("تمام", (d, w) -> { finishAffinity(); System.exit(0); })
                    .setCancelable(false).show();
        } catch (Exception e) { toast("الاستعادة فشلت"); }
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private void installCrashHandler() {
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                StringWriter sw = new StringWriter();
                e.printStackTrace(new PrintWriter(sw));
                String report = "MiniApps crash\n" + new Date() + "\n" + t.getName() + "\n\n" + sw;
                if (android.os.Build.VERSION.SDK_INT >= 29) {
                    android.content.ContentValues cv = new android.content.ContentValues();
                    cv.put(android.provider.MediaStore.Downloads.DISPLAY_NAME, "crash.txt");
                    cv.put(android.provider.MediaStore.Downloads.MIME_TYPE, "text/plain");
                    cv.put(android.provider.MediaStore.Downloads.RELATIVE_PATH,
                            android.os.Environment.DIRECTORY_DOWNLOADS + "/MiniApps");
                    Uri uri = getContentResolver().insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                    if (uri != null) {
                        java.io.OutputStream os = getContentResolver().openOutputStream(uri);
                        if (os != null) { os.write(report.getBytes("UTF-8")); os.close(); }
                    }
                } else {
                    File dir = getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS);
                    if (dir != null) {
                        FileOutputStream fos = new FileOutputStream(new File(dir, "crash.txt"));
                        fos.write(report.getBytes("UTF-8"));
                        fos.close();
                    }
                }
            } catch (Throwable ignored) {}
            if (prev != null) prev.uncaughtException(t, e);
            else { android.os.Process.killProcess(android.os.Process.myPid()); }
        });
    }
}
