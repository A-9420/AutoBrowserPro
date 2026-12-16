package com.vmb.auto;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.ParcelFileDescriptor;
import android.graphics.pdf.PdfRenderer;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.MediaController;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * 内置文件查看器：压缩包、PDF、音乐/视频、EPUB 电子书、Office 文本预览、图片。
 * 全部离线，不依赖手机里装没装第三方应用。
 */
public class FileViewerActivity extends Activity {
    private File file;
    private String ext;
    private FrameLayout content;
    private LinearLayout bottom;
    private WebView web;
    private PdfRenderer pdfRenderer;
    private ParcelFileDescriptor pdfPfd;
    private VideoView video;
    private MediaController mediaController;
    private final Handler ui = new Handler();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(0xFF0E1218);
        String p = getIntent() == null ? null : getIntent().getStringExtra("path");
        if (p == null) { finish(); return; }
        file = new File(p);
        if (!file.exists() || file.length() <= 0) {
            Toast.makeText(this, "文件不存在或大小为 0", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        ext = nameOf(file).toLowerCase();
        buildShell();
        if (ext.endsWith(".zip")) showZip();
        else if (ext.endsWith(".pdf")) showPdf();
        else if (isVideo(ext) || isAudio(ext)) showMedia();
        else if (ext.endsWith(".epub")) showEpub();
        else if (ext.endsWith(".docx") || ext.endsWith(".xlsx") || ext.endsWith(".pptx")) showOffice();
        else if (isImage(ext)) showImage();
        else showText();
    }

    private static String nameOf(File f) { return f.getName(); }

    private static boolean isVideo(String n) {
        return n.endsWith(".mp4") || n.endsWith(".mkv") || n.endsWith(".webm")
                || n.endsWith(".avi") || n.endsWith(".mov") || n.endsWith(".3gp");
    }

    private static boolean isAudio(String n) {
        return n.endsWith(".mp3") || n.endsWith(".wav") || n.endsWith(".flac")
                || n.endsWith(".ogg") || n.endsWith(".m4a") || n.endsWith(".aac");
    }

    private static boolean isImage(String n) {
        return n.endsWith(".png") || n.endsWith(".jpg") || n.endsWith(".jpeg")
                || n.endsWith(".gif") || n.endsWith(".webp") || n.endsWith(".bmp");
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private void buildShell() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundDrawable(getResources().getDrawable(R.drawable.bg_app_gradient));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(0xFF161B23);
        bar.setPadding(dp(6), dp(6), dp(6), dp(6));

        TextView back = new TextView(this);
        back.setText("‹");
        back.setTextSize(26);
        back.setTextColor(0xFFE6EAF2);
        back.setGravity(Gravity.CENTER);
        bar.addView(back, new LinearLayout.LayoutParams(dp(42), dp(42)));
        back.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { finish(); } });

        TextView title = new TextView(this);
        title.setText(file.getName());
        title.setTextSize(15);
        title.setTextColor(0xFFF0F3F8);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1);
        tlp.leftMargin = dp(4);
        bar.addView(title, tlp);

        TextView close = new TextView(this);
        close.setText("×");
        close.setTextSize(24);
        close.setTextColor(0xFF9AA4B5);
        close.setGravity(Gravity.CENTER);
        bar.addView(close, new LinearLayout.LayoutParams(dp(42), dp(42)));
        close.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { finish(); } });

        root.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1f));

        bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER);
        bottom.setBackgroundColor(0xFF161B23);
        bottom.setPadding(dp(8), dp(6), dp(8), dp(6));
        root.addView(bottom, new LinearLayout.LayoutParams(-1, -2));

        setContentView(root);
    }

    private Button btn(String text, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(13);
        b.setTextColor(0xFFEAF0FF);
        b.setBackgroundColor(0xFF243040);
        b.setOnClickListener(l);
        return b;
    }

    private WebView newWeb() {
        WebView w = new WebView(this);
        w.setBackgroundColor(Color.rgb(14, 18, 24));
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setDomStorageEnabled(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setTextZoom(110);
        return w;
    }

    private void addWeb(String html, String base) {
        web = newWeb();
        content.addView(web, new FrameLayout.LayoutParams(-1, -1));
        web.loadDataWithBaseURL(base, html, "text/html", "utf-8", null);
    }

    /* ---------------- 压缩包 ---------------- */

    private void showZip() {
        final List<String> names = new ArrayList<String>();
        final List<ZipEntry> entries = new ArrayList<ZipEntry>();
        try {
            ZipFile zf = new ZipFile(file);
            Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                entries.add(e);
                long sz = e.getSize();
                names.add((e.isDirectory() ? "📁 " : "📄 ") + e.getName()
                        + (sz > 0 ? "    " + human(sz) : ""));
            }
            zf.close();
        } catch (Throwable t) {
            Toast.makeText(this, "打不开压缩包：" + t.getMessage(), Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        TextView tip = new TextView(this);
        tip.setText("共 " + entries.size() + " 项 · 点一项单独解压，或点下面「解压全部」");
        tip.setTextSize(12);
        tip.setTextColor(0xFF9AA4B5);
        tip.setPadding(dp(14), dp(8), dp(14), dp(8));
        LinearLayout zipBox = new LinearLayout(this);
        zipBox.setOrientation(LinearLayout.VERTICAL);
        zipBox.addView(tip, new LinearLayout.LayoutParams(-1, -2));
        content.addView(zipBox, new FrameLayout.LayoutParams(-1, -1));

        ListView lv = new ListView(this);
        lv.setBackgroundColor(0xFF0E1218);
        lv.setDividerHeight(1);
        ArrayAdapter<String> ad = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, names) {
            @Override
            public View getView(int pos, View cv, ViewGroup parent) {
                TextView tv = (TextView) super.getView(pos, cv, parent);
                tv.setTextColor(0xFFE6EAF2);
                tv.setTextSize(13);
                tv.setPadding(dp(14), dp(11), dp(14), dp(11));
                tv.setBackgroundColor(pos % 2 == 0 ? 0xFF121821 : 0xFF0E1218);
                return tv;
            }
        };
        lv.setAdapter(ad);
        lv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> p, View v, int i, long id) {
                File out = extractOne(entries.get(i));
                if (out != null && (out.getName().toLowerCase().endsWith(".html")
                        || out.getName().toLowerCase().endsWith(".htm"))) {
                    askOpenInBrowser(out);
                }
            }
        });
        zipBox.addView(lv, new LinearLayout.LayoutParams(-1, 0, 1f));

        bottom.addView(btn("解压全部", new View.OnClickListener() {
            public void onClick(View v) { extractAll(); }
        }), new LinearLayout.LayoutParams(0, dp(40), 1f));
        bottom.addView(btn("解压并打开网页", new View.OnClickListener() {
            public void onClick(View v) {
                extractAll();
                File idx = findEntry(outDirForZip(), "index.html");
                if (idx == null) idx = findFirst(outDirForZip(), ".html");
                if (idx == null) {
                    Toast.makeText(FileViewerActivity.this, "这个压缩包里没有网页文件（.html）", Toast.LENGTH_LONG).show();
                    return;
                }
                openInMainBrowser(idx);
            }
        }), new LinearLayout.LayoutParams(0, dp(40), 1f));
    }

    private File outDirForZip() {
        String base = file.getName();
        int dot = base.lastIndexOf('.');
        if (dot > 0) base = base.substring(0, dot);
        File dir = new File(file.getParentFile(), base + "_解压");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    private File extractOne(ZipEntry e) {
        if (e.isDirectory()) { Toast.makeText(this, "这是文件夹", Toast.LENGTH_SHORT).show(); return null; }
        try {
            ZipFile zf = new ZipFile(file);
            InputStream in = zf.getInputStream(e);
            File out = safeChild(outDirForZip(), e.getName());
            out.getParentFile().mkdirs();
            FileOutputStream fo = new FileOutputStream(out);
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) fo.write(buf, 0, n);
            fo.close(); in.close(); zf.close();
            Toast.makeText(this, "已解压到 " + out.getAbsolutePath(), Toast.LENGTH_LONG).show();
            return out;
        } catch (Throwable t) {
            Toast.makeText(this, "解压失败：" + t.getMessage(), Toast.LENGTH_LONG).show();
            return null;
        }
    }

    private void extractAll() {
        try {
            File dir = outDirForZip();
            ZipFile zf = new ZipFile(file);
            int count = 0;
            Enumeration<? extends ZipEntry> en = zf.entries();
            byte[] buf = new byte[8192];
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (e.isDirectory()) continue;
                File out = safeChild(dir, e.getName());
                out.getParentFile().mkdirs();
                InputStream in = zf.getInputStream(e);
                FileOutputStream fo = new FileOutputStream(out);
                int n;
                while ((n = in.read(buf)) > 0) fo.write(buf, 0, n);
                fo.close(); in.close();
                count++;
            }
            zf.close();
            Toast.makeText(this, "已解压 " + count + " 个文件到\n" + dir.getAbsolutePath(), Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            Toast.makeText(this, "解压失败：" + t.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void askOpenInBrowser(final File html) {
        new android.app.AlertDialog.Builder(this, R.style.ABDialog)
                .setTitle("已解压")
                .setMessage(html.getName() + " 已解压到：\n" + html.getAbsolutePath() + "\n\n现在用浏览器打开它吗？")
                .setPositiveButton("用浏览器打开", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int i) { openInMainBrowser(html); }
                })
                .setNegativeButton("先不用", null)
                .show();
    }

    /** 把本地网页交给主浏览器（独立窗口加载，脚本/收藏/返回都能用） */
    private void openInMainBrowser(File html) {
        try {
            android.content.Intent it = new android.content.Intent(this, MainActivity.class);
            it.setAction(android.content.Intent.ACTION_VIEW);
            it.putExtra("open_local_path", html.getAbsolutePath());
            it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK | android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(it);
            Toast.makeText(this, "已在浏览器打开：" + html.getName(), Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            Toast.makeText(this, "打开失败：" + t.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private static File findEntry(File dir, String name) {
        if (dir == null || !dir.exists()) return null;
        File[] fs = dir.listFiles();
        if (fs == null) return null;
        for (File f : fs) if (f.isFile() && f.getName().equalsIgnoreCase(name)) return f;
        for (File f : fs) if (f.isDirectory()) {
            File r = findEntry(f, name);
            if (r != null) return r;
        }
        return null;
    }

    private static File findFirst(File dir, String suffix) {
        if (dir == null || !dir.exists()) return null;
        File[] fs = dir.listFiles();
        if (fs == null) return null;
        for (File f : fs) if (f.isFile() && f.getName().toLowerCase().endsWith(suffix)) return f;
        for (File f : fs) if (f.isDirectory()) {
            File r = findFirst(f, suffix);
            if (r != null) return r;
        }
        return null;
    }

    private static File safeChild(File dir, String entry) throws IOException {
        if (entry.contains("..")) throw new IOException("压缩包里有非法路径");
        File f = new File(dir, entry.replace('/', File.separatorChar));
        if (!f.getAbsolutePath().startsWith(dir.getAbsolutePath())) throw new IOException("压缩包里有非法路径");
        return f;
    }

    private static String human(long n) {
        if (n < 1024) return n + " B";
        if (n < 1024 * 1024) return String.format("%.1f KB", n / 1024.0);
        return String.format("%.1f MB", n / 1024.0 / 1024.0);
    }

    /* ---------------- PDF ---------------- */

    private int pdfPage = 0;
    private int pdfCount = 0;
    private ImageView pdfView;
    private TextView pdfInfo;

    private void showPdf() {
        try {
            pdfPfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
            pdfRenderer = new PdfRenderer(pdfPfd);
            pdfCount = pdfRenderer.getPageCount();
        } catch (Throwable t) {
            Toast.makeText(this, "PDF 打不开：" + t.getMessage(), Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        if (pdfCount <= 0) { Toast.makeText(this, "PDF 没有页面", Toast.LENGTH_SHORT).show(); finish(); return; }
        ScrollView sc = new ScrollView(this);
        sc.setBackgroundColor(0xFF3A3F47);
        pdfView = new ImageView(this);
        pdfView.setAdjustViewBounds(true);
        sc.addView(pdfView, new ScrollView.LayoutParams(-1, -2));
        content.addView(sc, new FrameLayout.LayoutParams(-1, -1));

        pdfInfo = new TextView(this);
        pdfInfo.setTextColor(0xFFDCE3EE);
        pdfInfo.setTextSize(13);
        pdfInfo.setGravity(Gravity.CENTER);
        bottom.addView(pdfInfo, new LinearLayout.LayoutParams(0, dp(40), 1f));
        bottom.addView(btn("上一页", new View.OnClickListener() {
            public void onClick(View v) { if (pdfPage > 0) { pdfPage--; renderPdf(); } }
        }), new LinearLayout.LayoutParams(dp(84), dp(40)));
        bottom.addView(btn("下一页", new View.OnClickListener() {
            public void onClick(View v) { if (pdfPage < pdfCount - 1) { pdfPage++; renderPdf(); } }
        }), new LinearLayout.LayoutParams(dp(84), dp(40)));
        renderPdf();
    }

    private void renderPdf() {
        try {
            PdfRenderer.Page page = pdfRenderer.openPage(pdfPage);
            int w = getResources().getDisplayMetrics().widthPixels - dp(12);
            int h = (int) ((float) w * page.getHeight() / page.getWidth());
            Bitmap bm = Bitmap.createBitmap(Math.max(1, w), Math.max(1, h), Bitmap.Config.ARGB_8888);
            bm.eraseColor(Color.WHITE);
            page.render(bm, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            page.close();
            pdfView.setImageBitmap(bm);
            pdfInfo.setText((pdfPage + 1) + " / " + pdfCount);
        } catch (Throwable t) {
            Toast.makeText(this, "这一页渲染失败：" + t.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    /* ---------------- 音乐 / 视频 ---------------- */

    private void showMedia() {
        video = new VideoView(this);
        content.addView(video, new FrameLayout.LayoutParams(-1, -1));
        mediaController = new MediaController(this);
        mediaController.setAnchorView(video);
        video.setMediaController(mediaController);
        video.setVideoPath(file.getAbsolutePath());
        video.setOnPreparedListener(new android.media.MediaPlayer.OnPreparedListener() {
            public void onPrepared(android.media.MediaPlayer mp) { video.start(); }
        });
        video.setOnErrorListener(new android.media.MediaPlayer.OnErrorListener() {
            public boolean onError(android.media.MediaPlayer mp, int what, int extra) {
                Toast.makeText(FileViewerActivity.this, "这个格式播不了（" + what + "/" + extra + "）", Toast.LENGTH_LONG).show();
                return true;
            }
        });
        if (isAudio(ext)) {
            TextView cover = new TextView(this);
            cover.setText("♫\n\n" + file.getName() + "\n\n内置播放器 · 可拖动进度");
            cover.setTextSize(16);
            cover.setTextColor(0xFFB9C6DC);
            cover.setGravity(Gravity.CENTER);
            cover.setBackgroundColor(0xFF121821);
            content.addView(cover, new FrameLayout.LayoutParams(-1, -1));
            video.setVisibility(View.INVISIBLE);
            // 音频仍用 VideoView 后台播放，控制条挂在 cover 上
            mediaController.setAnchorView(cover);
        }
        video.start();
    }

    /* ---------------- EPUB ---------------- */

    private List<String> epubChapters = new ArrayList<String>();
    private int epubIndex = 0;
    private File epubDir;

    private void showEpub() {
        try {
            epubDir = new File(getCacheDir(), "epub_" + Math.abs(file.getName().hashCode()));
            if (!epubDir.exists()) epubDir.mkdirs();
            if (epubDir.list() == null || epubDir.list().length == 0) unzipTo(file, epubDir);
            String opf = findOpf(epubDir);
            if (opf == null) throw new Exception("EPUB 里找不到内容清单");
            File opfFile = new File(epubDir, opf);
            String opfText = readText(opfFile);
            String opfDirPath = opfFile.getParentFile() == null ? "" : opfFile.getParentFile().getAbsolutePath();
            List<String> hrefById = new ArrayList<String>();
            List<String> idById = new ArrayList<String>();
            Matcher im = Pattern.compile("<item\\s+[^>]*>", Pattern.CASE_INSENSITIVE).matcher(opfText);
            while (im.find()) {
                String tag = im.group();
                String id = attr(tag, "id");
                String href = attr(tag, "href");
                if (id != null && href != null) { idById.add(id); hrefById.add(href); }
            }
            Matcher sm = Pattern.compile("<itemref\\s+[^>]*>", Pattern.CASE_INSENSITIVE).matcher(opfText);
            while (sm.find()) {
                String idref = attr(sm.group(), "idref");
                int at = idById.indexOf(idref);
                if (at >= 0) {
                    String h = hrefById.get(at);
                    if (!h.startsWith("http")) {
                        try { h = java.net.URLDecoder.decode(h.replace("+", "%2B"), "UTF-8"); } catch (Throwable ignored) { }
                        epubChapters.add(opfDirPath + "/" + h);
                    }
                }
            }
            if (epubChapters.isEmpty()) throw new Exception("EPUB 没有可读章节");
        } catch (Throwable t) {
            Toast.makeText(this, "电子书打不开：" + t.getMessage(), Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        web = newWeb();
        content.addView(web, new FrameLayout.LayoutParams(-1, -1));
        final TextView ind = new TextView(this);
        ind.setTextColor(0xFFDCE3EE);
        ind.setTextSize(13);
        ind.setGravity(Gravity.CENTER);
        bottom.addView(ind, new LinearLayout.LayoutParams(0, dp(40), 1f));
        TextView prev = btn("上一章", new View.OnClickListener() {
            public void onClick(View v) { if (epubIndex > 0) { epubIndex--; openChapter(); } }
        });
        TextView next = btn("下一章", new View.OnClickListener() {
            public void onClick(View v) { if (epubIndex < epubChapters.size() - 1) { epubIndex++; openChapter(); } }
        });
        bottom.addView(prev, new LinearLayout.LayoutParams(dp(84), dp(40)));
        bottom.addView(next, new LinearLayout.LayoutParams(dp(84), dp(40)));
        openChapter();
    }

    private void openChapter() {
        String p = epubChapters.get(epubIndex);
        web.loadUrl("file://" + p);
        ((TextView) bottom.getChildAt(0)).setText("第 " + (epubIndex + 1) + " / " + epubChapters.size() + " 章");
    }

    private static String attr(String tag, String name) {
        Matcher m = Pattern.compile(name + "=\"([^\"]*)\"", Pattern.CASE_INSENSITIVE).matcher(tag);
        return m.find() ? m.group(1) : null;
    }

    private static String findOpf(File dir) {
        File c = new File(dir, "META-INF/container.xml");
        if (!c.exists()) return null;
        try {
            String t = readText(c);
            Matcher m = Pattern.compile("full-path=\"([^\"]+)\"", Pattern.CASE_INSENSITIVE).matcher(t);
            return m.find() ? m.group(1) : null;
        } catch (Exception e) { return null; }
    }

    /* ---------------- Office 文本预览 ---------------- */

    private void showOffice() {
        try {
            String html;
            if (ext.endsWith(".docx")) html = docxHtml();
            else if (ext.endsWith(".xlsx")) html = xlsxHtml();
            else html = pptxHtml();
            addWeb(html, "file:///android_asset/");
        } catch (Throwable t) {
            Toast.makeText(this, "文档打不开：" + t.getMessage(), Toast.LENGTH_LONG).show();
            finish();
        }
    }

    private String docxHtml() throws Exception {
        ZipFile zf = new ZipFile(file);
        ZipEntry e = zf.getEntry("word/document.xml");
        if (e == null) { zf.close(); throw new Exception("不是标准的 docx"); }
        String xml = readText(zf.getInputStream(e));
        zf.close();
        xml = xml.replace("</w:p>", "\n").replace("<w:tab/>", "\t").replace("<w:br/>", "\n");
        String text = unescape(stripTags(xml));
        return pageHtml("<pre style=\"white-space:pre-wrap;word-break:break-word\">" + escape(text) + "</pre>");
    }

    private String xlsxHtml() throws Exception {
        ZipFile zf = new ZipFile(file);
        List<String> shared = new ArrayList<String>();
        ZipEntry ss = zf.getEntry("xl/sharedStrings.xml");
        if (ss != null) {
            String x = readText(zf.getInputStream(ss));
            Matcher m = Pattern.compile("<si[^>]*>(.*?)</si>", Pattern.DOTALL).matcher(x);
            while (m.find()) shared.add(unescape(stripTags(m.group(1))));
        }
        ZipEntry sh = zf.getEntry("xl/worksheets/sheet1.xml");
        if (sh == null) { zf.close(); throw new Exception("找不到第一个工作表"); }
        String x = readText(zf.getInputStream(sh));
        zf.close();
        StringBuilder html = new StringBuilder("<table>");
        Matcher rows = Pattern.compile("<row[^>]*>(.*?)</row>", Pattern.DOTALL).matcher(x);
        while (rows.find()) {
            html.append("<tr>");
            Matcher cells = Pattern.compile("<c\\b([^>]*)>(.*?)</c>", Pattern.DOTALL).matcher(rows.group(1));
            while (cells.find()) {
                String attrs = cells.group(1);
                String t = attr(attrs, "t");
                String body = cells.group(2);
                String val;
                if ("s".equals(t)) {
                    Matcher vm = Pattern.compile("<v>(.*?)</v>", Pattern.DOTALL).matcher(body);
                    int idx = vm.find() ? parseInt(vm.group(1)) : -1;
                    val = idx >= 0 && idx < shared.size() ? shared.get(idx) : "";
                } else {
                    Matcher tm = Pattern.compile("<t[^>]*>(.*?)</t>", Pattern.DOTALL).matcher(body);
                    if (tm.find()) val = unescape(stripTags(tm.group(1)));
                    else {
                        Matcher vm = Pattern.compile("<v>(.*?)</v>", Pattern.DOTALL).matcher(body);
                        val = vm.find() ? unescape(vm.group(1)) : "";
                    }
                }
                html.append("<td>").append(escape(val)).append("</td>");
            }
            html.append("</tr>");
        }
        html.append("</table>");
        return pageHtml(html.toString());
    }

    private String pptxHtml() throws Exception {
        ZipFile zf = new ZipFile(file);
        List<String> slides = new ArrayList<String>();
        Enumeration<? extends ZipEntry> en = zf.entries();
        while (en.hasMoreElements()) {
            ZipEntry e = en.nextElement();
            if (e.getName().matches("ppt/slides/slide[0-9]+\\.xml")) slides.add(e.getName());
        }
        Collections.sort(slides, new Comparator<String>() {
            public int compare(String a, String b) { return slideNo(a) - slideNo(b); }
        });
        StringBuilder html = new StringBuilder();
        int i = 0;
        for (String name : slides) {
            i++;
            String x = readText(zf.getInputStream(zf.getEntry(name)));
            Matcher m = Pattern.compile("<a:t>(.*?)</a:t>", Pattern.DOTALL).matcher(x);
            StringBuilder line = new StringBuilder();
            while (m.find()) line.append(unescape(m.group(1))).append("\n");
            html.append("<h3>第 ").append(i).append(" 页</h3><div class=\"slide\">")
                    .append(escape(line.toString()).replace("\n", "<br>")).append("</div>");
        }
        zf.close();
        return pageHtml(html.toString());
    }

    private static int slideNo(String n) {
        Matcher m = Pattern.compile("slide([0-9]+)").matcher(n);
        return m.find() ? parseInt(m.group(1)) : 0;
    }

    private static int parseInt(String s) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return -1; }
    }

    private String pageHtml(String body) {
        return "<!doctype html><html><head><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<style>body{background:#0E1218;color:#E6EAF2;font:15px/1.7 -apple-system,sans-serif;padding:14px;}"
                + "table{border-collapse:collapse;width:100%;font-size:13px;}td{border:1px solid #2C3542;padding:6px;"
                + "word-break:break-word;}h3{color:#8FB4FF;margin:16px 0 6px;}.slide{background:#161B23;border-radius:8px;"
                + "padding:10px;margin-bottom:10px;}</style></head><body>" + body + "</body></html>";
    }

    private static String readText(InputStream in) throws IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        return new String(bo.toByteArray(), "UTF-8");
    }

    private static String readText(File f) throws IOException {
        return readText(new java.io.FileInputStream(f));
    }

    private static String stripTags(String s) {
        return s.replaceAll("<[^>]+>", "");
    }

    private static String unescape(String s) {
        return s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
                .replace("&apos;", "'").replace("&amp;", "&");
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static void unzipTo(File zip, File dir) throws IOException {
        ZipFile zf = new ZipFile(zip);
        Enumeration<? extends ZipEntry> en = zf.entries();
        byte[] buf = new byte[8192];
        while (en.hasMoreElements()) {
            ZipEntry e = en.nextElement();
            File out = new File(dir, e.getName());
            if (e.isDirectory()) { out.mkdirs(); continue; }
            out.getParentFile().mkdirs();
            InputStream in = zf.getInputStream(e);
            FileOutputStream fo = new FileOutputStream(out);
            int n;
            while ((n = in.read(buf)) > 0) fo.write(buf, 0, n);
            fo.close(); in.close();
        }
        zf.close();
    }

    /* ---------------- 图片 / 文本 ---------------- */

    private void showImage() {
        String html = "<!doctype html><html><head><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<style>html,body{margin:0;background:#0E1218;}img{display:block;width:100%;height:auto;}</style>"
                + "</head><body><img src=\"" + file.toURI().toString() + "\"></body></html>";
        addWeb(html, "file:///");
    }

    private void showText() {
        web = newWeb();
        content.addView(web, new FrameLayout.LayoutParams(-1, -1));
        web.loadUrl("file://" + file.getAbsolutePath());
    }

    @Override
    public void onBackPressed() {
        finish();
    }

    @Override
    protected void onDestroy() {
        try { if (web != null) { web.stopLoading(); web.destroy(); } } catch (Throwable ignored) { }
        try { if (video != null) { video.stopPlayback(); } } catch (Throwable ignored) { }
        try { if (pdfRenderer != null) pdfRenderer.close(); } catch (Throwable ignored) { }
        try { if (pdfPfd != null) pdfPfd.close(); } catch (Throwable ignored) { }
        ui.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
