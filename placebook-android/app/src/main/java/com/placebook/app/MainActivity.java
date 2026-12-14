package com.placebook.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.drawable.GradientDrawable;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    private static final int REQ_PICK = 101;
    private static final String PLACES_FILE = "places.json";
    private static final String TAGS_FILE = "tags.json";
    private static final int TAG_DISPLAY_MAX = 15;

    private static final int[] TINTS = {
            0xFF1F6F5C, 0xFFB4643A, 0xFF3A6BA5, 0xFF8A5AA8,
            0xFFA08427, 0xFFB0455C, 0xFF3E7C8A
    };

    private static final String[][] POLY = {
            {"重庆", "cq"}, {"厦门", "xm"}, {"六安", "la"}, {"蚌埠", "bb"},
            {"亳州", "bz"}, {"番禺", "py"}, {"涪陵", "fl"}, {"台州", "tz"},
            {"丽水", "ls"}, {"铅山", "ys"}, {"大埔", "db"}, {"涡阳", "gy"},
            {"盱眙", "xy"}, {"犍为", "qw"}, {"会稽", "kj"}, {"洪洞", "hd"},
            {"乐亭", "lt"}, {"尉犁", "yl"}
    };

    static class Place {
        String id = "";
        String name = "";
        String note = "";
        String py = "";
        long createdAt = 0L;
        long updatedAt = 0L;
        final ArrayList<String> imgs = new ArrayList<>();
        final ArrayList<String> tags = new ArrayList<>();
    }

    private final ArrayList<Place> places = new ArrayList<>();
    private final ArrayList<String> tagLib = new ArrayList<>();
    private Place cur;
    private boolean detailOpen = false;
    private String query = "";
    private String pyTable = "";

    private EditText search;
    private TextView clearBtn;
    private TextView addBtn;
    private LinearLayout listBox;
    private LinearLayout emptyBox;
    private TextView emptyTitle;
    private TextView emptySub;

    private LinearLayout detail;
    private EditText nameEt;
    private EditText noteEt;
    private LinearLayout imgBox;
    private FlowLayout tagBox;
    private TextView statusTv;
    private TextView metaTv;

    private File imgDir;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newFixedThreadPool(2);

    private final Runnable saveTask = new Runnable() {
        @Override
        public void run() {
            commit(false);
        }
    };
    private final Runnable hideStatus = new Runnable() {
        @Override
        public void run() {
            statusTv.setText("");
        }
    };

    private final TextWatcher saveWatcher = new TextWatcher() {
        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {
        }

        @Override
        public void onTextChanged(CharSequence s, int start, int before, int count) {
        }

        @Override
        public void afterTextChanged(Editable s) {
            if (binding) return;
            scheduleSave();
        }
    };

    private boolean binding = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        imgDir = new File(getFilesDir(), "img");
        if (!imgDir.exists()) imgDir.mkdirs();

        loadPyTable();
        loadPlaces();
        loadTags();

        setContentView(R.layout.activity_main);
        bindViews();
        setupSystemBars();

        nameEt.addTextChangedListener(saveWatcher);
        noteEt.addTextChangedListener(saveWatcher);

        renderList();
        showKeyboardOnStart();
    }

    private void bindViews() {
        search = findViewById(R.id.search);
        clearBtn = findViewById(R.id.clear);
        addBtn = findViewById(R.id.add);
        listBox = findViewById(R.id.list);
        emptyBox = findViewById(R.id.empty);
        emptyTitle = findViewById(R.id.emptyTitle);
        emptySub = findViewById(R.id.emptySub);

        detail = findViewById(R.id.detail);
        nameEt = findViewById(R.id.name);
        noteEt = findViewById(R.id.note);
        imgBox = findViewById(R.id.imgBox);
        tagBox = findViewById(R.id.tagBox);
        statusTv = findViewById(R.id.status);
        metaTv = findViewById(R.id.meta);

        tagBox.setGap(dp(8), dp(8));

        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                query = s.toString();
                clearBtn.setVisibility(query.isEmpty() ? View.GONE : View.VISIBLE);
                renderList();
            }
        });
        search.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    hideIme(search);
                    return true;
                }
                return false;
            }
        });

        clearBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                search.setText("");
            }
        });
        addBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                createPlace();
            }
        });
        findViewById(R.id.back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                closeDetail();
            }
        });
        findViewById(R.id.del).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmDeletePlace();
            }
        });
    }

    private void setupSystemBars() {
        Window w = getWindow();
        w.setStatusBarColor(color(R.color.paper));
        w.setNavigationBarColor(color(R.color.paper));
        if (Build.VERSION.SDK_INT >= 23) {
            View dv = w.getDecorView();
            int flags = dv.getSystemUiVisibility() | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            dv.setSystemUiVisibility(flags);
        }
    }

    private void showKeyboardOnStart() {
        search.requestFocus();
        search.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (detailOpen) return;
                InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                if (imm != null) {
                    imm.showSoftInput(search, InputMethodManager.SHOW_IMPLICIT);
                }
            }
        }, 120);
    }

    private void hideIme(View v) {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null && v != null) {
            imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
        }
    }

    /* ------------------------- 存储 ------------------------- */

    private void loadPyTable() {
        InputStream in = null;
        BufferedReader br = null;
        try {
            in = getAssets().open("pinyin.txt");
            br = new BufferedReader(new InputStreamReader(in, "UTF-8"));
            StringBuilder sb = new StringBuilder(21000);
            char[] buf = new char[8192];
            int n;
            while ((n = br.read(buf)) > 0) sb.append(buf, 0, n);
            pyTable = sb.toString();
        } catch (Exception e) {
            pyTable = "";
        } finally {
            try {
                if (br != null) br.close();
                if (in != null) in.close();
            } catch (Exception ignored) {
            }
        }
    }

    private void loadPlaces() {
        File f = new File(getFilesDir(), PLACES_FILE);
        if (!f.exists()) return;
        BufferedReader br = null;
        try {
            br = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            JSONArray arr = new JSONArray(sb.toString());
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Place p = new Place();
                p.id = o.optString("id", "");
                p.name = o.optString("name", "");
                p.note = o.optString("note", "");
                p.py = o.optString("py", "");
                p.updatedAt = o.optLong("updatedAt", 0L);
                p.createdAt = o.optLong("createdAt", p.updatedAt);
                JSONArray im = o.optJSONArray("imgs");
                if (im != null) {
                    for (int j = 0; j < im.length(); j++) {
                        String id = im.optString(j, "");
                        if (!id.isEmpty()) p.imgs.add(id);
                    }
                }
                JSONArray tg = o.optJSONArray("tags");
                if (tg != null) {
                    for (int j = 0; j < tg.length(); j++) {
                        String t = tg.optString(j, "").trim();
                        if (!t.isEmpty() && !p.tags.contains(t)) p.tags.add(t);
                    }
                }
                if (p.py.isEmpty()) p.py = pyOf(p.name);
                if (!p.id.isEmpty()) places.add(p);
            }
        } catch (Exception ignored) {
        } finally {
            try {
                if (br != null) br.close();
            } catch (Exception ignored) {
            }
        }
    }

    private void save() {
        try {
            JSONArray arr = new JSONArray();
            for (Place p : places) {
                JSONObject o = new JSONObject();
                o.put("id", p.id);
                o.put("name", p.name);
                o.put("note", p.note);
                o.put("py", p.py);
                o.put("createdAt", p.createdAt);
                o.put("updatedAt", p.updatedAt);
                JSONArray im = new JSONArray();
                for (String k : p.imgs) im.put(k);
                o.put("imgs", im);
                JSONArray tg = new JSONArray();
                for (String t : p.tags) tg.put(t);
                o.put("tags", tg);
                arr.put(o);
            }
            File tmp = new File(getFilesDir(), PLACES_FILE + ".tmp");
            FileOutputStream fos = new FileOutputStream(tmp);
            fos.write(arr.toString().getBytes("UTF-8"));
            fos.flush();
            fos.getFD().sync();
            fos.close();
            File dst = new File(getFilesDir(), PLACES_FILE);
            if (!tmp.renameTo(dst)) {
                tmp.delete();
            }
        } catch (Exception e) {
            toast("本地保存失败");
        }
    }

    private void loadTags() {
        File f = new File(getFilesDir(), TAGS_FILE);
        if (f.exists()) {
            BufferedReader br = null;
            try {
                br = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                JSONArray arr = new JSONArray(sb.toString());
                for (int i = 0; i < arr.length(); i++) {
                    String t = arr.optString(i, "").trim();
                    if (!t.isEmpty() && !tagLib.contains(t)) tagLib.add(t);
                }
            } catch (Exception ignored) {
            } finally {
                try {
                    if (br != null) br.close();
                } catch (Exception ignored) {
                }
            }
        }
        for (Place p : places) {
            for (String t : p.tags) {
                if (!tagLib.contains(t)) tagLib.add(t);
            }
        }
    }

    private void saveTags() {
        try {
            JSONArray arr = new JSONArray();
            for (String t : tagLib) arr.put(t);
            File tmp = new File(getFilesDir(), TAGS_FILE + ".tmp");
            FileOutputStream fos = new FileOutputStream(tmp);
            fos.write(arr.toString().getBytes("UTF-8"));
            fos.flush();
            fos.getFD().sync();
            fos.close();
            File dst = new File(getFilesDir(), TAGS_FILE);
            if (!tmp.renameTo(dst)) tmp.delete();
        } catch (Exception ignored) {
        }
    }

    private File imgFile(String id) {
        return new File(imgDir, id + ".jpg");
    }

    /* ------------------------- 拼音 ------------------------- */

    private String pyOf(String s) {
        if (s == null || s.isEmpty()) return "";
        StringBuilder out = new StringBuilder(s.length());
        int n = s.length();
        for (int i = 0; i < n; i++) {
            char c = s.charAt(i);
            if (i + 2 <= n) {
                String w = s.substring(i, i + 2);
                String hit = null;
                for (String[] pair : POLY) {
                    if (pair[0].equals(w)) {
                        hit = pair[1];
                        break;
                    }
                }
                if (hit != null) {
                    out.append(hit);
                    i++;
                    continue;
                }
            }
            if (c >= 0x4E00 && c <= 0x9FFF && pyTable.length() >= 20992) {
                char l = pyTable.charAt(c - 0x4E00);
                if (l != '-') out.append(l);
            } else if ((c >= '0' && c <= '9') || (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) {
                out.append(Character.toLowerCase(c));
            }
        }
        return out.toString();
    }

    /* ------------------------- 列表 ------------------------- */

    private void renderList() {
        listBox.removeAllViews();
        List<Place> items = filtered();
        boolean hasQuery = !query.trim().isEmpty();

        if (items.isEmpty()) {
            emptyBox.setVisibility(View.VISIBLE);
            emptyTitle.setText(hasQuery ? R.string.no_result_title : R.string.empty_title);
            emptySub.setText(hasQuery ? R.string.no_result_sub : R.string.empty_sub);
            return;
        }
        emptyBox.setVisibility(View.GONE);

        for (int i = 0; i < items.size(); i++) {
            final Place p = items.get(i);
            View row = getLayoutInflater().inflate(R.layout.item_place, listBox, false);
            TextView av = row.findViewById(R.id.av);
            TextView nm = row.findViewById(R.id.nm);
            TextView sub = row.findViewById(R.id.sub);

            String name = displayName(p);
            nm.setText(name);
            int tint = tintOf(name);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(13));
            bg.setColor(Color.argb(38, Color.red(tint), Color.green(tint), Color.blue(tint)));
            av.setBackground(bg);
            av.setTextColor(tint);
            av.setText(firstChar(name));

            String preview = p.note.replaceAll("\\s+", " ").trim();
            StringBuilder subText = new StringBuilder();
            if (!p.tags.isEmpty()) {
                subText.append("#").append(ellipsize(p.tags.get(0), TAG_DISPLAY_MAX));
            }
            if (!preview.isEmpty()) {
                if (subText.length() > 0) subText.append("  ·  ");
                subText.append(preview);
            } else if (subText.length() == 0) {
                subText.append("暂无备注");
            }
            if (!p.imgs.isEmpty()) {
                subText.append("  ·  ").append(p.imgs.size()).append(" 张图片");
            }
            sub.setText(subText.toString());

            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openDetail(p);
                }
            });
            listBox.addView(row);

            if (i != items.size() - 1) {
                View line = new View(this);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
                line.setLayoutParams(lp);
                line.setBackgroundColor(color(R.color.line2));
                listBox.addView(line);
            }
        }
    }

    private List<Place> filtered() {
        String q = query.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
        if (q.isEmpty()) {
            ArrayList<Place> all = new ArrayList<>(places);
            Collections.sort(all, new Comparator<Place>() {
                @Override
                public int compare(Place a, Place b) {
                    return Long.compare(createdOf(b), createdOf(a));
                }
            });
            return all;
        }
        final Map<Place, Integer> score = new IdentityHashMap<>();
        ArrayList<Place> res = new ArrayList<>();
        for (Place p : places) {
            String n = p.name == null ? "" : p.name.toLowerCase(Locale.ROOT);
            String py = p.py == null ? "" : p.py;
            int s = 0;
            if (n.startsWith(q)) {
                s = 60;
            } else if (n.contains(q)) {
                s = 50;
            } else {
                for (String t : p.tags) {
                    String tl = t.toLowerCase(Locale.ROOT);
                    if (tl.equals(q)) {
                        s = Math.max(s, 45);
                    } else if (tl.contains(q)) {
                        s = Math.max(s, 35);
                    }
                }
                if (s == 0) {
                    if (py.startsWith(q)) s = 40;
                    else if (py.contains(q)) s = 25;
                }
                if (s == 0 && !p.tags.isEmpty()) {
                    StringBuilder joined = new StringBuilder();
                    for (String t : p.tags) joined.append(t);
                    String tagPy = pyOf(joined.toString());
                    if (tagPy.startsWith(q)) s = 30;
                    else if (tagPy.contains(q)) s = 20;
                }
                if (s == 0 && p.note != null && p.note.toLowerCase(Locale.ROOT).contains(q)) {
                    s = 10;
                }
            }
            if (s > 0) {
                score.put(p, s);
                res.add(p);
            }
        }
        Collections.sort(res, new Comparator<Place>() {
            @Override
            public int compare(Place a, Place b) {
                int sa = score.get(a) == null ? 0 : score.get(a);
                int sb = score.get(b) == null ? 0 : score.get(b);
                if (sa != sb) return sb - sa;
                return Long.compare(createdOf(b), createdOf(a));
            }
        });
        return res;
    }

    private long createdOf(Place p) {
        return p.createdAt > 0 ? p.createdAt : p.updatedAt;
    }

    private void createPlace() {
        Place p = new Place();
        p.id = newId();
        p.createdAt = System.currentTimeMillis();
        p.updatedAt = p.createdAt;
        places.add(p);
        save();
        renderList();
        openDetail(p);
    }

    /* ------------------------- 详情 ------------------------- */

    private void openDetail(Place p) {
        cur = p;
        detailOpen = true;
        binding = true;
        nameEt.setText(p.name);
        noteEt.setText(p.note);
        binding = false;
        statusTv.setText("");
        renderTags();
        renderImgs();
        renderMeta();
        hideIme(search);

        detail.setVisibility(View.VISIBLE);
        detail.setTranslationX(getResources().getDisplayMetrics().widthPixels);
        detail.animate().translationX(0f).setDuration(220).start();

        final boolean brandNew = p.name.trim().isEmpty() && p.note.trim().isEmpty() && p.imgs.isEmpty();
        if (brandNew) {
            nameEt.postDelayed(new Runnable() {
                @Override
                public void run() {
                    nameEt.requestFocus();
                    InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                    if (imm != null) imm.showSoftInput(nameEt, InputMethodManager.SHOW_IMPLICIT);
                }
            }, 260);
        }
    }

    private void closeDetail() {
        if (!detailOpen) return;
        handler.removeCallbacks(saveTask);
        commit(true);
        Place p = cur;
        boolean blank = p != null && p.name.trim().isEmpty() && p.note.trim().isEmpty() && p.imgs.isEmpty();
        if (blank) {
            places.remove(p);
            save();
            renderList();
        }
        cur = null;
        animateOut();
    }

    private void animateOut() {
        detailOpen = false;
        detail.animate().translationX(getResources().getDisplayMetrics().widthPixels)
                .setDuration(200)
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        if (!detailOpen) detail.setVisibility(View.GONE);
                    }
                }).start();
        hideIme(noteEt);
    }

    private void scheduleSave() {
        if (!detailOpen) return;
        showStatus("保存中…");
        handler.removeCallbacks(saveTask);
        handler.postDelayed(saveTask, 350);
    }

    private void commit(boolean silent) {
        if (cur == null) return;
        cur.name = nameEt.getText().toString();
        cur.note = noteEt.getText().toString();
        cur.py = pyOf(cur.name);
        cur.updatedAt = System.currentTimeMillis();
        save();
        renderList();
        renderMeta();
        if (!silent) showStatus("已保存");
    }

    private void showStatus(String text) {
        if (!detailOpen) return;
        statusTv.setText(text);
        handler.removeCallbacks(hideStatus);
        if ("已保存".equals(text) || "已删除".equals(text)) {
            handler.postDelayed(hideStatus, 1400);
        }
    }

    private void renderMeta() {
        if (cur == null) return;
        StringBuilder sb = new StringBuilder();
        sb.append("创建于 ").append(rel(createdOf(cur)));
        sb.append("　·　更新于 ").append(rel(cur.updatedAt));
        if (!cur.imgs.isEmpty()) sb.append("　·　").append(cur.imgs.size()).append(" 张图片");
        if (!cur.tags.isEmpty()) sb.append("　·　").append(cur.tags.size()).append(" 个标签");
        sb.append("　·　首字母 ").append(cur.py.isEmpty() ? "—" : cur.py.toUpperCase(Locale.ROOT));
        metaTv.setText(sb.toString());
    }

    /* ------------------------- 标签 ------------------------- */

    private void renderTags() {
        tagBox.removeAllViews();
        if (cur == null) return;
        for (final String t : new ArrayList<>(cur.tags)) {
            tagBox.addView(makeTagChip(t));
        }
        tagBox.addView(makeAddTagChip());
    }

    private View makeTagChip(final String tag) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(9));
        bg.setColor(Color.argb(30, 31, 111, 92));
        box.setBackground(bg);

        TextView tv = new TextView(this);
        tv.setText(ellipsize(tag, TAG_DISPLAY_MAX));
        tv.setTextSize(13);
        tv.setTextColor(color(R.color.accent));
        tv.setPadding(dp(10), dp(6), dp(4), dp(6));
        box.addView(tv);

        TextView x = new TextView(this);
        x.setText("×");
        x.setTextSize(14);
        x.setTextColor(color(R.color.accent));
        x.setPadding(dp(2), dp(5), dp(10), dp(6));
        x.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (cur == null) return;
                cur.tags.remove(tag);
                cur.updatedAt = System.currentTimeMillis();
                save();
                renderTags();
                renderMeta();
                renderList();
                showStatus("已保存");
            }
        });
        box.addView(x);
        return box;
    }

    private View makeAddTagChip() {
        TextView add = new TextView(this);
        add.setText("+ 标签");
        add.setTextSize(13);
        add.setTextColor(color(R.color.sub));
        add.setBackgroundResource(R.drawable.bg_dash);
        add.setPadding(dp(10), dp(6), dp(10), dp(6));
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showTagPicker();
            }
        });
        return add;
    }

    private void showTagPicker() {
        if (cur == null) return;
        final Place target = cur;
        final LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(16), dp(20), dp(4));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        final EditText input = new EditText(this);
        input.setHint("新标签");
        input.setSingleLine(true);
        input.setTextSize(15);
        input.setBackgroundResource(R.drawable.bg_search);
        input.setPadding(dp(12), dp(8), dp(12), dp(8));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        row.addView(input, ilp);

        TextView add = new TextView(this);
        add.setText("添加");
        add.setTextColor(color(R.color.accent));
        add.setTextSize(15);
        add.setTypeface(null, android.graphics.Typeface.BOLD);
        add.setPadding(dp(14), dp(10), dp(4), dp(10));
        row.addView(add);
        root.addView(row);

        final List<String> avail = new ArrayList<>();
        for (String t : tagLib) {
            if (!target.tags.contains(t)) avail.add(t);
        }

        final AlertDialog[] holder = new AlertDialog[1];

        if (!avail.isEmpty()) {
            TextView label = new TextView(this);
            label.setText("已有标签");
            label.setTextColor(color(R.color.sub));
            label.setTextSize(12);
            label.setPadding(0, dp(16), 0, dp(8));
            root.addView(label);

            FlowLayout flow = new FlowLayout(this);
            flow.setGap(dp(8), dp(8));
            for (final String t : avail) {
                TextView chip = new TextView(this);
                chip.setText(ellipsize(t, TAG_DISPLAY_MAX));
                chip.setTextSize(13);
                chip.setTextColor(color(R.color.text));
                chip.setBackgroundResource(R.drawable.bg_tile);
                chip.setPadding(dp(10), dp(6), dp(10), dp(6));
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        addTagToPlace(t);
                        if (holder[0] != null) holder[0].dismiss();
                    }
                });
                flow.addView(chip);
            }
            ScrollView sv = new ScrollView(this);
            sv.addView(flow);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(220));
            root.addView(sv, slp);
        }

        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("添加标签")
                .setView(root)
                .setNegativeButton("关闭", null)
                .create();
        holder[0] = dlg;

        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String t = input.getText().toString().trim();
                if (t.isEmpty()) {
                    toast("标签不能为空");
                    return;
                }
                addTagToPlace(t);
                dlg.dismiss();
            }
        });

        dlg.show();
        dlg.getWindow().setSoftInputMode(
                android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        input.requestFocus();
    }

    private void addTagToPlace(String raw) {
        if (cur == null) return;
        String t = raw == null ? "" : raw.trim();
        if (t.isEmpty()) return;
        if (t.codePointCount(0, t.length()) > 40) {
            t = t.substring(0, t.offsetByCodePoints(0, 40));
        }
        if (!cur.tags.contains(t)) cur.tags.add(t);
        if (!tagLib.contains(t)) {
            tagLib.add(t);
            saveTags();
        }
        cur.updatedAt = System.currentTimeMillis();
        save();
        renderTags();
        renderMeta();
        renderList();
        showStatus("已保存");
    }

    private String ellipsize(String s, int max) {
        if (s == null) return "";
        if (s.codePointCount(0, s.length()) <= max) return s;
        return s.substring(0, s.offsetByCodePoints(0, max)) + "…";
    }

    private void confirmDeletePlace() {
        if (cur == null) return;
        final Place p = cur;
        new AlertDialog.Builder(this)
                .setTitle(R.string.delete_place_title)
                .setMessage("删除「" + displayName(p) + "」？")
                .setPositiveButton(R.string.delete, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        handler.removeCallbacks(saveTask);
                        places.remove(p);
                        for (String k : p.imgs) imgFile(k).delete();
                        save();
                        cur = null;
                        animateOut();
                        renderList();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    /* ------------------------- 图片 ------------------------- */

    private void renderImgs() {
        imgBox.removeAllViews();
        if (cur == null) return;

        int gap = dp(8);
        int avail = getResources().getDisplayMetrics().widthPixels - dp(40);
        final int tile = Math.min((avail - gap * 2) / 3, dp(132));

        LinearLayout row = null;
        int col = 0;
        for (int i = 0; i < cur.imgs.size(); i++) {
            if (col == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) rlp.topMargin = gap;
                imgBox.addView(row, rlp);
            }
            final String id = cur.imgs.get(i);
            row.addView(makeThumb(id, tile, gap, col == 0));
            col = (col + 1) % 3;
        }

        if (row == null || col == 0) {
            row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (!cur.imgs.isEmpty()) rlp.topMargin = gap;
            imgBox.addView(row, rlp);
            col = 0;
        }
        row.addView(makeAddTile(tile, gap, col == 0));
    }

    private View makeThumb(final String id, int size, int gap, boolean first) {
        FrameLayout tile = new FrameLayout(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
        if (!first) lp.leftMargin = gap;
        tile.setLayoutParams(lp);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(13));
        bg.setColor(color(R.color.card));
        bg.setStroke(dp(1), color(R.color.line));
        tile.setBackground(bg);
        tile.setClipToOutline(true);

        final ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        tile.addView(iv);

        final File f = imgFile(id);
        io.execute(new Runnable() {
            @Override
            public void run() {
                final Bitmap bm = decodeSampled(f, dp(180));
                if (bm == null) return;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        iv.setImageBitmap(bm);
                    }
                });
            }
        });

        tile.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                viewImage(id);
            }
        });
        return tile;
    }

    private View makeAddTile(int size, int gap, boolean first) {
        TextView add = new TextView(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
        if (!first) lp.leftMargin = gap;
        add.setLayoutParams(lp);
        add.setBackgroundResource(R.drawable.bg_dash);
        add.setText("+");
        add.setTextColor(color(R.color.sub));
        add.setTextSize(22);
        add.setGravity(Gravity.CENTER);
        add.setContentDescription("添加图片");
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickImages();
            }
        });
        return add;
    }

    private void pickImages() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("image/*");
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try {
            startActivityForResult(Intent.createChooser(i, "选择图片"), REQ_PICK);
        } catch (Exception e) {
            toast("没有可用的图片选择器");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_PICK || resultCode != RESULT_OK || data == null) return;
        final List<Uri> uris = new ArrayList<>();
        if (data.getClipData() != null) {
            int n = data.getClipData().getItemCount();
            for (int i = 0; i < n; i++) {
                Uri u = data.getClipData().getItemAt(i).getUri();
                if (u != null) uris.add(u);
            }
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }
        importImages(uris);
    }

    private void importImages(final List<Uri> uris) {
        final Place target = cur;
        if (target == null || uris.isEmpty()) return;
        showStatus("图片处理中…");
        io.execute(new Runnable() {
            @Override
            public void run() {
                for (final Uri u : uris) {
                    try {
                        Bitmap bm = readBitmap(u);
                        if (bm == null) continue;
                        final String id = newId();
                        FileOutputStream fos = new FileOutputStream(imgFile(id));
                        bm.compress(Bitmap.CompressFormat.JPEG, 85, fos);
                        fos.flush();
                        fos.close();
                        bm.recycle();
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                if (cur != target) {
                                    imgFile(id).delete();
                                    return;
                                }
                                target.imgs.add(id);
                                target.updatedAt = System.currentTimeMillis();
                                save();
                                renderImgs();
                                renderMeta();
                                renderList();
                                showStatus("已保存");
                            }
                        });
                    } catch (Exception e) {
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                toast("这张图片没能保存");
                            }
                        });
                    }
                }
            }
        });
    }

    private Bitmap readBitmap(Uri uri) throws Exception {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        InputStream in = getContentResolver().openInputStream(uri);
        if (in == null) return null;
        BitmapFactory.decodeStream(in, null, bounds);
        in.close();
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;

        int sample = 1;
        while (Math.max(bounds.outWidth, bounds.outHeight) / sample > 3200) sample *= 2;

        BitmapFactory.Options opt = new BitmapFactory.Options();
        opt.inSampleSize = sample;
        in = getContentResolver().openInputStream(uri);
        if (in == null) return null;
        Bitmap bm = BitmapFactory.decodeStream(in, null, opt);
        in.close();
        if (bm == null) return null;

        int rotation = readRotation(uri);
        if (rotation != 0) {
            Matrix m = new Matrix();
            m.postRotate(rotation);
            Bitmap rotated = Bitmap.createBitmap(bm, 0, 0, bm.getWidth(), bm.getHeight(), m, true);
            if (rotated != bm) bm.recycle();
            bm = rotated;
        }

        int max = 1600;
        int w = bm.getWidth();
        int h = bm.getHeight();
        float s = Math.min(1f, (float) max / Math.max(w, h));
        if (s < 1f) {
            Bitmap scaled = Bitmap.createScaledBitmap(bm, Math.max(1, Math.round(w * s)),
                    Math.max(1, Math.round(h * s)), true);
            if (scaled != bm) bm.recycle();
            bm = scaled;
        }
        return bm;
    }

    private int readRotation(Uri uri) {
        if (Build.VERSION.SDK_INT < 24) return 0;
        InputStream in = null;
        try {
            in = getContentResolver().openInputStream(uri);
            if (in == null) return 0;
            int o = new ExifInterface(in).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            switch (o) {
                case ExifInterface.ORIENTATION_ROTATE_90:
                    return 90;
                case ExifInterface.ORIENTATION_ROTATE_180:
                    return 180;
                case ExifInterface.ORIENTATION_ROTATE_270:
                    return 270;
                default:
                    return 0;
            }
        } catch (Exception e) {
            return 0;
        } finally {
            try {
                if (in != null) in.close();
            } catch (Exception ignored) {
            }
        }
    }

    private void viewImage(final String id) {
        final Dialog dlg = new Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        final ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        root.addView(iv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER);

        TextView close = viewerButton("关闭");
        TextView del = viewerButton("删除图片");
        del.setTextColor(0xFFFF8A80);
        bar.addView(close);
        bar.addView(del);

        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM);
        blp.bottomMargin = dp(28);
        root.addView(bar, blp);

        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dlg.dismiss();
            }
        });
        del.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (cur == null) {
                    dlg.dismiss();
                    return;
                }
                cur.imgs.remove(id);
                imgFile(id).delete();
                cur.updatedAt = System.currentTimeMillis();
                save();
                dlg.dismiss();
                renderImgs();
                renderMeta();
                renderList();
                showStatus("已删除");
            }
        });

        dlg.setContentView(root);
        dlg.show();
        final int px = getResources().getDisplayMetrics().widthPixels;
        io.execute(new Runnable() {
            @Override
            public void run() {
                final Bitmap bm = decodeSampled(imgFile(id), Math.max(px, 1080));
                if (bm == null) return;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        iv.setImageBitmap(bm);
                    }
                });
            }
        });
    }

    private TextView viewerButton(String text) {
        TextView tv = new TextView(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(8);
        lp.rightMargin = dp(8);
        tv.setLayoutParams(lp);
        tv.setText(text);
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(15);
        tv.setPadding(dp(18), dp(12), dp(18), dp(12));
        return tv;
    }

    private Bitmap decodeSampled(File f, int target) {
        if (f == null || !f.exists()) return null;
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getAbsolutePath(), bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
        int sample = 1;
        while (Math.max(bounds.outWidth, bounds.outHeight) / sample > target * 2) sample *= 2;
        BitmapFactory.Options opt = new BitmapFactory.Options();
        opt.inSampleSize = sample;
        return BitmapFactory.decodeFile(f.getAbsolutePath(), opt);
    }

    /* ------------------------- 生命周期 ------------------------- */

    @Override
    protected void onPause() {
        super.onPause();
        if (cur != null) commit(true);
    }

    @Override
    public void onBackPressed() {
        if (detailOpen) {
            closeDetail();
        } else {
            super.onBackPressed();
        }
    }

    /* ------------------------- 工具 ------------------------- */

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private int color(int id) {
        return getResources().getColor(id);
    }

    private String newId() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private String displayName(Place p) {
        String n = p.name == null ? "" : p.name.trim();
        return n.isEmpty() ? "未命名地点" : n;
    }

    private String firstChar(String s) {
        if (s == null || s.isEmpty()) return "·";
        int cp = s.codePointAt(0);
        return new String(Character.toChars(cp));
    }

    private int tintOf(String name) {
        int h = name == null ? 0 : name.hashCode();
        return TINTS[Math.abs(h) % TINTS.length];
    }

    private String rel(long ts) {
        if (ts <= 0) return "";
        long diff = System.currentTimeMillis() - ts;
        if (diff < 60_000L) return "刚刚";
        if (diff < 3_600_000L) return (diff / 60_000L) + " 分钟前";
        java.util.Calendar a = java.util.Calendar.getInstance();
        java.util.Calendar b = java.util.Calendar.getInstance();
        a.setTimeInMillis(ts);
        boolean sameDay = a.get(java.util.Calendar.YEAR) == b.get(java.util.Calendar.YEAR)
                && a.get(java.util.Calendar.DAY_OF_YEAR) == b.get(java.util.Calendar.DAY_OF_YEAR);
        String hm = String.format(Locale.ROOT, "%02d:%02d",
                a.get(java.util.Calendar.HOUR_OF_DAY), a.get(java.util.Calendar.MINUTE));
        if (sameDay) return "今天 " + hm;
        b.add(java.util.Calendar.DAY_OF_YEAR, -1);
        boolean yesterday = a.get(java.util.Calendar.YEAR) == b.get(java.util.Calendar.YEAR)
                && a.get(java.util.Calendar.DAY_OF_YEAR) == b.get(java.util.Calendar.DAY_OF_YEAR);
        if (yesterday) return "昨天 " + hm;
        return (a.get(java.util.Calendar.MONTH) + 1) + "月" + a.get(java.util.Calendar.DAY_OF_MONTH) + "日";
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }
}
