package com.ds.lite;

import android.app.Activity;
import android.Manifest;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.content.ClipboardManager;
import android.content.ClipData;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.os.PowerManager;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.util.Log;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebChromeClient;
import android.webkit.ValueCallback;
import android.webkit.WebView;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.MessageDigest;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class MainActivity extends Activity {

    private static final String TAG = "DSChat";
    private static final String API = "https://api.deepseek.com/chat/completions";
    private static final int REQ_DIR = 1001;

    private WebView web;
    private ValueCallback<Uri[]> fileCb;
    private volatile HttpURLConnection conn;
    private volatile boolean stopped;
    private PowerManager.WakeLock wake;
    private static final int REQ_PICK = 4001;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        web.setBackgroundColor(0xFF111316);
        try {
            float fs = getResources().getConfiguration().fontScale;
            s.setTextZoom(Math.round(100f * fs));
        } catch (Throwable ignored) {}
        web.addJavascriptInterface(new Bridge(), "DS");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                Uri u = req.getUrl();
                if (u != null && ("http".equals(u.getScheme()) || "https".equals(u.getScheme()))) {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, u));
                    } catch (Throwable ignored) {}
                    return true;
                }
                return false;
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
                try {
                    Uri u = req.getUrl();
                    if (u != null && "dsimg.local".equals(u.getHost())) {
                        String p = u.getPath();
                        File f = new File(imgDir(), safeName(p == null ? "" : p.substring(1)));
                        if (f.exists()) {
                            return new WebResourceResponse("image/jpeg", "UTF-8", new FileInputStream(f));
                        }
                        return new WebResourceResponse("text/plain", "UTF-8",
                                new java.io.ByteArrayInputStream(new byte[0]));
                    }
                } catch (Throwable t) { Log.e(TAG, "intercept", t); }
                return null;
            }
        });
        setContentView(web);
        web.loadUrl("file:///android_asset/ui.html");
    }

    private SharedPreferences prefs() {
        return getSharedPreferences("ds", MODE_PRIVATE);
    }

    private void emit(final String js) {
        web.post(new Runnable() {
            public void run() {
                web.evaluateJavascript(js, null);
            }
        });
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_PICK) {
            if (res != RESULT_OK || data == null) {
                emit("__onBusy(\"\")");
                return;
            }
            final ArrayList<Uri> uris = new ArrayList<Uri>();
            if (data.getClipData() != null) {
                int n = data.getClipData().getItemCount();
                for (int i = 0; i < n; i++) uris.add(data.getClipData().getItemAt(i).getUri());
            } else if (data.getData() != null) {
                uris.add(data.getData());
            }
            new Thread(new Runnable() {
                public void run() {
                    emit("__onBusy(\"正在读取文件…\")");
                    try {
                    for (int i = 0; i < uris.size(); i++) {
                        JSONObject o = readUri(uris.get(i));
                        if (o == null) continue;
                        if ("multi".equals(o.optString("k"))) {
                            JSONArray its = o.optJSONArray("items");
                            for (int j = 0; its != null && j < its.length(); j++) {
                                try {
                                    emit("__onPick(" + its.getJSONObject(j).toString() + ")");
                                } catch (Throwable ignored) {}
                            }
                        } else {
                            emit("__onPick(" + o.toString() + ")");
                        }
                    }
                    } finally {
                        emit("__onBusy(\"\")");
                    }
                }
            }).start();
            return;
        }
        if (req != REQ_DIR) return;
        if (res != RESULT_OK || data == null || data.getData() == null) {
            emit("__onDir(" + JSONObject.quote("") + ")");
            return;
        }
        Uri u = data.getData();
        try {
            getContentResolver().takePersistableUriPermission(u,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        } catch (Throwable t) {
            Log.w(TAG, "persist perm: " + t);
        }
        prefs().edit().putString("dirUri", u.toString())
                .putString("dirName", docName(getTreeDoc(u)))
                .apply();
        emit("__onDir(" + JSONObject.quote(docName(getTreeDoc(u))) + ")");
    }

    private Uri getTreeDoc(Uri tree) {
        try {
            String id = DocumentsContract.getTreeDocumentId(tree);
            return DocumentsContract.buildDocumentUriUsingTree(tree, id);
        } catch (Throwable t) {
            return tree;
        }
    }

    private String docName(Uri doc) {
        try {
            android.database.Cursor c = getContentResolver().query(doc,
                    new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null);
            if (c != null) {
                try {
                    if (c.moveToFirst()) return c.getString(0);
                } finally { c.close(); }
            }
        } catch (Throwable t) {
            Log.w(TAG, "docName: " + t);
        }
        return "文件夹";
    }

    /** 读一个 content:// 为 {k:'image'|'text', name, url|text}。图片压缩到 ≤900px JPEG。 */
    private JSONObject readUri(Uri uri) {
        JSONObject o = new JSONObject();
        String name = "文件";
        try {
            android.database.Cursor c = getContentResolver().query(uri,
                    new String[] { OpenableColumns.DISPLAY_NAME }, null, null, null);
            if (c != null) {
                try { if (c.moveToFirst()) name = c.getString(0); } finally { c.close(); }
            }
            String mime = getContentResolver().getType(uri);
            String lower = name.toLowerCase();
            emit("__onBusy(" + JSONObject.quote("正在读取 " + name + "…") + ")");
            if (lower.endsWith(".pdf") || "application/pdf".equals(mime)) {
                return pdfPages(uri, name);
            }
            if (lower.endsWith(".doc")) {
                o.put("k", "err");
                o.put("name", name);
                return o;
            }
            byte[] data = readAllBytes(uri);
            if (lower.endsWith(".docx") || (mime != null && mime.contains("wordprocessingml"))) {
                String txt = docxText(data);
                if (txt == null) { o.put("k", "err"); o.put("name", name); return o; }
                txt = txt.trim();
                if (txt.length() > 200000) txt = txt.substring(0, 200000);
                if (txt.isEmpty()) { o.put("k", "err"); o.put("name", name + "（没有可提取的文字）"); return o; }
                o.put("k", "text");
                o.put("name", name);
                o.put("text", txt);
                return o;
            }
            boolean img = (mime != null && mime.startsWith("image/"))
                    || lower.matches(".*\\.(jpg|jpeg|png|webp|gif|bmp|heic|heif|avif)$");
            if (img) {
                Bitmap bm = decodeImage(data);
                if (bm == null) { o.put("k", "err"); o.put("name", name); return o; }
                int w = bm.getWidth(), h = bm.getHeight(), max = 900;
                if (w > max || h > max) {
                    float r = Math.min(max / (float) w, max / (float) h);
                    Bitmap s2 = Bitmap.createScaledBitmap(bm, Math.max(1, Math.round(w * r)),
                            Math.max(1, Math.round(h * r)), true);
                    if (s2 != bm) bm.recycle();
                    bm = s2;
                }
                ByteArrayOutputStream jpg = new ByteArrayOutputStream();
                bm.compress(Bitmap.CompressFormat.JPEG, 82, jpg);
                bm.recycle();
                String fname = saveImgBytes(jpg.toByteArray());
                o.put("k", "image");
                o.put("name", name);
                o.put("file", fname);
            } else {
                String txt = new String(data, StandardCharsets.UTF_8);
                if (txt.length() > 200000) txt = txt.substring(0, 200000);
                o.put("k", "text");
                o.put("name", name);
                o.put("text", txt);
            }
        } catch (Throwable t) {
            Log.e(TAG, "readUri", t);
            try { o.put("k", "err"); o.put("name", name); } catch (Throwable ignored) {}
        }
        return o;
    }

    private byte[] readAllBytes(Uri uri) throws Exception {
        InputStream in = getContentResolver().openInputStream(uri);
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n, total = 0;
        while ((n = in.read(buf)) > 0) {
            bos.write(buf, 0, n);
            total += n;
            if (total > 24 * 1024 * 1024) break;
        }
        in.close();
        return bos.toByteArray();
    }

    private static Bitmap decodeImage(byte[] data) {
        try {
            BitmapFactory.Options op = new BitmapFactory.Options();
            op.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, op);
            int sc = 1;
            while ((op.outWidth / (sc * 2)) > 1600 && (op.outHeight / (sc * 2)) > 1600) sc *= 2;
            op.inJustDecodeBounds = false;
            op.inSampleSize = sc;
            Bitmap bm = BitmapFactory.decodeByteArray(data, 0, data.length, op);
            if (bm != null) return bm;
            if (Build.VERSION.SDK_INT >= 28) {
                Bitmap b2 = android.graphics.ImageDecoder.decodeBitmap(
                        android.graphics.ImageDecoder.createSource(java.nio.ByteBuffer.wrap(data)));
                if (b2 != null) return b2.copy(Bitmap.Config.ARGB_8888, false);
            }
            return null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 纯图片 PDF：整页渲成 JPEG，一页一条附件。 */
    private JSONObject pdfPages(Uri uri, String name) {
        JSONArray items = new JSONArray();
        ParcelFileDescriptor pfd = null;
        PdfRenderer r = null;
        try {
            pfd = getContentResolver().openFileDescriptor(uri, "r");
            if (pfd == null) throw new Exception("无法打开");
            r = new PdfRenderer(pfd);
            int n = r.getPageCount();
            emit("__onBusy(" + JSONObject.quote("正在转换 " + name + "…") + ")");
            for (int i = 0; i < n; i++) {
                PdfRenderer.Page pg = r.openPage(i);
                try {
                    int pw = pg.getWidth(), ph = pg.getHeight();
                    float sc = 1200f / pw;
                    if (sc > 2.5f) sc = 2.5f;
                    if (sc < 0.5f) sc = 0.5f;
                    int w = Math.max(1, Math.round(pw * sc)), h = Math.max(1, Math.round(ph * sc));
                    Bitmap bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                    bm.eraseColor(Color.WHITE);
                    pg.render(bm, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    ByteArrayOutputStream jo = new ByteArrayOutputStream();
                    bm.compress(Bitmap.CompressFormat.JPEG, 82, jo);
                    bm.recycle();
                    JSONObject it = new JSONObject();
                    it.put("k", "image");
                    it.put("name", name);
                    it.put("doc", name);
                    it.put("idx", i + 1);
                    it.put("total", n);
                    it.put("file", saveImgBytes(jo.toByteArray()));
                    items.put(it);
                } finally {
                    try { pg.close(); } catch (Throwable ignored) {}
                }
            }
            JSONObject out = new JSONObject();
            out.put("k", "multi");
            out.put("items", items);
            return out;
        } catch (Throwable t) {
            Log.e(TAG, "pdf", t);
            JSONObject o = new JSONObject();
            try { o.put("k", "err"); o.put("name", name); } catch (Throwable ignored) {}
            return o;
        } finally {
            try { if (r != null) r.close(); } catch (Throwable ignored) {}
            try { if (pfd != null) pfd.close(); } catch (Throwable ignored) {}
        }
    }

    /** docx = zip，抽 word/document.xml 里的 <w:t>。 */
    private static String docxText(byte[] data) {
        try {
            ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(data));
            String xml = null;
            ZipEntry e;
            while ((e = z.getNextEntry()) != null) {
                if ("word/document.xml".equals(e.getName())) {
                    ByteArrayOutputStream b = new ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = z.read(buf)) > 0) b.write(buf, 0, n);
                    xml = new String(b.toByteArray(), StandardCharsets.UTF_8);
                    break;
                }
            }
            z.close();
            if (xml == null) return null;
            StringBuilder sb = new StringBuilder();
            int i = 0;
            while (true) {
                int st = xml.indexOf("<w:p", i);
                if (st < 0) break;
                int en = xml.indexOf("</w:p>", st);
                if (en < 0) break;
                sb.append(paraText(xml.substring(st, en))).append('\n');
                i = en + 6;
            }
            return sb.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    private static String paraText(String para) {
        StringBuilder sb = new StringBuilder();
        int i = 0;
        while (true) {
            int s = para.indexOf("<w:t", i);
            if (s < 0) break;
            int g = para.indexOf('>', s);
            int en = para.indexOf("</w:t>", g);
            if (g < 0 || en < 0) break;
            sb.append(Web.unescape(para.substring(g + 1, en)));
            i = en + 6;
        }
        return sb.toString();
    }

    @Override
    public void onBackPressed() {
        if (web == null) { super.onBackPressed(); return; }
        web.evaluateJavascript("(window.__back && window.__back()) ? '1' : '0'", new ValueCallback<String>() {
            @Override
            public void onReceiveValue(String v) {
                if (!"\"1\"".equals(v)) MainActivity.super.onBackPressed();
            }
        });
    }

    private static final String KEY_ALIAS = "dschat.master";

    private synchronized SecretKey masterKey() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (!ks.containsAlias(KEY_ALIAS)) {
            KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            KeyGenParameterSpec.Builder b = new KeyGenParameterSpec.Builder(KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256);
            kg.init(b.build());
            kg.generateKey();
        }
        return (SecretKey) ks.getKey(KEY_ALIAS, null);
    }

    private String encryptStr(String plain) {
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, masterKey());
            byte[] iv = c.getIV();
            byte[] ct = c.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            byte[] out = new byte[iv.length + ct.length];
            System.arraycopy(iv, 0, out, 0, iv.length);
            System.arraycopy(ct, 0, out, iv.length, ct.length);
            return "enc1:" + Base64.encodeToString(out, Base64.NO_WRAP);
        } catch (Throwable t) {
            Log.e(TAG, "encrypt", t);
            return plain;
        }
    }

    private String decryptStr(String s) {
        if (s == null || !s.startsWith("enc1:")) return s == null ? "" : s;
        try {
            byte[] all = Base64.decode(s.substring(5), Base64.NO_WRAP);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, masterKey(), new GCMParameterSpec(128, all, 0, 12));
            return new String(c.doFinal(all, 12, all.length - 12), StandardCharsets.UTF_8);
        } catch (Throwable t) {
            Log.e(TAG, "decrypt", t);
            return "";
        }
    }

    private void startKeep() {
        try {
            Intent i = new Intent(this, KeepService.class);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
            else startService(i);
        } catch (Throwable t) { Log.e(TAG, "startKeep", t); }
        try {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            if (wake == null) wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "dschat:gen");
            if (!wake.isHeld()) wake.acquire(15 * 60 * 1000L);
        } catch (Throwable t) { Log.e(TAG, "wake", t); }
        try {
            if (Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                runOnUiThread(new Runnable() {
                    public void run() {
                        try { requestPermissions(new String[] { Manifest.permission.POST_NOTIFICATIONS }, 9101); }
                        catch (Throwable ignored) {}
                    }
                });
            }
        } catch (Throwable ignored) {}
    }

    private void stopKeep() {
        try { if (wake != null && wake.isHeld()) wake.release(); } catch (Throwable ignored) {}
        try { stopService(new Intent(this, KeepService.class)); } catch (Throwable ignored) {}
    }

    private File imgDir() {
        File d = new File(getFilesDir(), "img");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    private static String safeName(String n) {
        if (n == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n.length() && sb.length() < 120; i++) {
            char ch = n.charAt(i);
            if ((ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z')
                    || (ch >= '0' && ch <= '9') || ch == '.' || ch == '-' || ch == '_') sb.append(ch);
        }
        return sb.toString();
    }

    private static String sha1Hex(byte[] b) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] h = md.digest(b);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < h.length; i++) sb.append(String.format("%02x", h[i]));
            return sb.toString();
        } catch (Throwable t) {
            return Long.toHexString(System.nanoTime());
        }
    }

    private String saveImgBytes(byte[] data) {
        try {
            String name = sha1Hex(data).substring(0, 20) + ".jpg";
            File f = new File(imgDir(), name);
            if (!f.exists()) {
                FileOutputStream o = new FileOutputStream(f);
                try { o.write(data); } finally { o.close(); }
            }
            return name;
        } catch (Throwable t) {
            Log.e(TAG, "saveImg", t);
            return "";
        }
    }

    private class Bridge {

        @JavascriptInterface
        public void stop() {
            stopped = true;
            final HttpURLConnection c = conn;
            if (c != null) {
                try { c.disconnect(); } catch (Throwable t) { Log.w(TAG, "stop", t); }
            }
        }

        @JavascriptInterface
        public String saveImage(String dataUrl) {
            try {
                if (dataUrl == null) return "";
                int c = dataUrl.indexOf(',');
                String b64 = c >= 0 ? dataUrl.substring(c + 1) : dataUrl;
                byte[] raw = Base64.decode(b64, Base64.DEFAULT);
                if (raw == null || raw.length == 0) return "";
                return saveImgBytes(raw);
            } catch (Throwable t) { return ""; }
        }

        @JavascriptInterface
        public String readImage(String name) {
            try {
                File f = new File(imgDir(), safeName(name));
                if (!f.exists()) return "";
                byte[] b = new byte[(int) f.length()];
                FileInputStream in = new FileInputStream(f);
                int off = 0, n;
                while (off < b.length && (n = in.read(b, off, b.length - off)) > 0) off += n;
                in.close();
                return "data:image/jpeg;base64," + Base64.encodeToString(b, 0, off, Base64.NO_WRAP);
            } catch (Throwable t) { return ""; }
        }

        @JavascriptInterface
        public long fileSize(String name) {
            try { File f = new File(imgDir(), safeName(name)); return f.exists() ? f.length() : 0; }
            catch (Throwable t) { return 0; }
        }

        @JavascriptInterface
        public void deleteFiles(String json) {
            try {
                JSONArray arr = new JSONArray(json);
                for (int i = 0; i < arr.length(); i++) {
                    File f = new File(imgDir(), safeName(arr.getString(i)));
                    if (f.exists()) f.delete();
                }
            } catch (Throwable t) { Log.e(TAG, "deleteFiles", t); }
        }

        @JavascriptInterface
        public void pick() {
            runOnUiThread(new Runnable() {
                public void run() {
                    try {
                        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                        i.addCategory(Intent.CATEGORY_OPENABLE);
                        i.setType("*/*");
                        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                        startActivityForResult(Intent.createChooser(i, "选择图片或附件"), REQ_PICK);
                    } catch (Throwable t) {
                        Log.e(TAG, "pick", t);
                        emit("__onPick(" + new JSONObject().toString() + ")");
                    }
                }
            });
        }

        @JavascriptInterface
        public void balance(final String key) {
            new Thread(new Runnable() {
                public void run() {
                    HttpURLConnection c = null;
                    try {
                        c = (HttpURLConnection) new URL("https://api.deepseek.com/user/balance").openConnection();
                        c.setConnectTimeout(15000);
                        c.setReadTimeout(15000);
                        c.setRequestProperty("Authorization", "Bearer " + key);
                        int code = c.getResponseCode();
                        if (code != 200) {
                            emit("__onBalance(" + JSONObject.quote("ERR HTTP " + code) + ")");
                            return;
                        }
                        emit("__onBalance(" + JSONObject.quote(readAll(c.getInputStream())) + ")");
                    } catch (Throwable t) {
                        emit("__onBalance(" + JSONObject.quote("ERR " + t) + ")");
                    } finally {
                        if (c != null) c.disconnect();
                    }
                }
            }).start();
        }

        @JavascriptInterface
        public void chat(final String payload) {
            stopped = false;
            startKeep();
            new Thread(new Runnable() {
                public void run() {
                    runChat(payload);
                }
            }, "ds-chat").start();
        }

        @JavascriptInterface
        public String getPref(String k) {
            String v = prefs().getString(k, "");
            if ("key".equals(k)) return decryptStr(v);
            return v;
        }

        @JavascriptInterface
        public void setPref(String k, String v) {
            if ("key".equals(k) && v != null && !v.isEmpty()) v = encryptStr(v);
            prefs().edit().putString(k, v).apply();
        }

        @JavascriptInterface
        public void copy(String text) {
            try {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("dschat", text == null ? "" : text));
            } catch (Throwable ignored) {}
        }

        @JavascriptInterface
        public void summarize(final String payload) {
            new Thread(new Runnable() {
                public void run() {
                    HttpURLConnection c = null;
                    try {
                        JSONObject p = new JSONObject(payload);
                        JSONObject body = new JSONObject();
                        body.put("model", p.optString("model", "deepseek-flash"));
                        body.put("messages", p.optJSONArray("messages"));
                        body.put("stream", false);
                        body.put("max_tokens", 1600);
                        body.put("thinking", new JSONObject().put("type", "disabled"));
                        byte[] data = body.toString().getBytes(StandardCharsets.UTF_8);
                        c = (HttpURLConnection) new URL(API).openConnection();
                        c.setRequestMethod("POST");
                        c.setDoOutput(true);
                        c.setConnectTimeout(20000);
                        c.setReadTimeout(120000);
                        c.setRequestProperty("Content-Type", "application/json");
                        c.setRequestProperty("Authorization", "Bearer " + p.optString("key", ""));
                        OutputStream os = c.getOutputStream();
                        os.write(data);
                        os.flush();
                        os.close();
                        int code = c.getResponseCode();
                        if (code != 200) {
                            emit("__onSummary(" + JSONObject.quote("ERR HTTP " + code) + ")");
                            return;
                        }
                        JSONObject j = new JSONObject(readAll(c.getInputStream()));
                        JSONArray ch = j.optJSONArray("choices");
                        String txt = "";
                        if (ch != null && ch.length() > 0) {
                            JSONObject m = ch.getJSONObject(0).optJSONObject("message");
                            if (m != null) txt = m.optString("content", "");
                        }
                        emit("__onSummary(" + JSONObject.quote(txt) + ")");
                    } catch (Throwable t) {
                        emit("__onSummary(" + JSONObject.quote("ERR " + t) + ")");
                    } finally {
                        if (c != null) c.disconnect();
                    }
                }
            }).start();
        }

        @JavascriptInterface
        public void pickDir() {
            runOnUiThread(new Runnable() {
                public void run() {
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                            | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                            | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                            | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
                    try {
                        startActivityForResult(i, REQ_DIR);
                    } catch (Throwable t) {
                        emit("__onDir(" + JSONObject.quote("ERR " + t) + ")");
                    }
                }
            });
        }

        @JavascriptInterface
        public void resetDir() {
            prefs().edit().remove("dirUri").remove("dirName").apply();
        }

        @JavascriptInterface
        public String saveText(String name, String text, String mime) {
            if (name == null || name.trim().isEmpty()) name = "chat.txt";
            String dir = prefs().getString("dirUri", "");
            try {
                if (dir != null && !dir.isEmpty()) {
                    Uri tree = Uri.parse(dir);
                    Uri parent = getTreeDoc(tree);
                    Uri doc = DocumentsContract.createDocument(getContentResolver(), parent, mime, name);
                    if (doc == null) return "ERR create";
                    OutputStream o = getContentResolver().openOutputStream(doc);
                    try { o.write(text.getBytes(StandardCharsets.UTF_8)); o.flush(); }
                    finally { o.close(); }
                    return "OK " + name;
                }
            } catch (Throwable t) {
                Log.e(TAG, "saveText(tree)", t);
                return "ERR " + t;
            }
            try {
                ContentValues v = new ContentValues();
                v.put(MediaStore.Downloads.DISPLAY_NAME, name);
                v.put(MediaStore.Downloads.MIME_TYPE, mime);
                v.put(MediaStore.Downloads.RELATIVE_PATH, "Download/");
                v.put(MediaStore.Downloads.IS_PENDING, 1);
                Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                if (uri == null) return "ERR insert";
                OutputStream o = getContentResolver().openOutputStream(uri);
                try { o.write(text.getBytes(StandardCharsets.UTF_8)); o.flush(); }
                finally { o.close(); }
                ContentValues done = new ContentValues();
                done.put(MediaStore.Downloads.IS_PENDING, 0);
                getContentResolver().update(uri, done, null, null);
                return "OK " + name;
            } catch (Throwable t) {
                Log.e(TAG, "saveText(media)", t);
                return "ERR " + t;
            }
        }

        @JavascriptInterface
        public String loadData() {
            File f = new File(getFilesDir(), "store.json");
            if (!f.exists()) {
                String migrated = migrateLegacy();
                if (migrated != null) return migrated;
                return "";
            }
            try {
                FileInputStream in = new FileInputStream(f);
                byte[] buf = new byte[(int) f.length()];
                int off = 0, n;
                while (off < buf.length && (n = in.read(buf, off, buf.length - off)) > 0) off += n;
                in.close();
                return new String(buf, 0, off, StandardCharsets.UTF_8);
            } catch (Throwable t) {
                Log.e(TAG, "loadData", t);
                return "";
            }
        }

        @JavascriptInterface
        public void saveData(String json) {
            try {
                File f = new File(getFilesDir(), "store.json");
                File tmp = new File(getFilesDir(), "store.json.tmp");
                FileOutputStream out = new FileOutputStream(tmp);
                try { out.write(json.getBytes(StandardCharsets.UTF_8)); out.flush(); }
                finally { out.close(); }
                if (!tmp.renameTo(f)) {
                    if (f.exists()) f.delete();
                    tmp.renameTo(f);
                }
            } catch (Throwable t) {
                Log.e(TAG, "saveData", t);
            }
        }
    }

    /** v1.1 的 chat.json（纯消息数组）-> store.json 结构，避免升级后丢历史。 */
    private String migrateLegacy() {
        File legacy = new File(getFilesDir(), "chat.json");
        if (!legacy.exists()) return null;
        try {
            FileInputStream in = new FileInputStream(legacy);
            byte[] buf = new byte[(int) legacy.length()];
            int off = 0, n;
            while (off < buf.length && (n = in.read(buf, off, buf.length - off)) > 0) off += n;
            in.close();
            JSONArray arr = new JSONArray(new String(buf, 0, off, StandardCharsets.UTF_8));
            if (arr.length() == 0) return null;
            JSONObject c = new JSONObject();
            c.put("id", "legacy");
            c.put("title", "旧会话");
            c.put("updated", System.currentTimeMillis());
            c.put("msgs", arr);
            c.put("usage", new JSONObject().put("hit", 0).put("miss", 0).put("out", 0).put("req", 0));
            JSONObject store = new JSONObject();
            store.put("cur", "legacy");
            store.put("convs", new JSONArray().put(c));
            String json = store.toString();
            File f = new File(getFilesDir(), "store.json");
            FileOutputStream out = new FileOutputStream(f);
            try { out.write(json.getBytes(StandardCharsets.UTF_8)); out.flush(); }
            finally { out.close(); }
            return json;
        } catch (Throwable t) {
            Log.e(TAG, "migrateLegacy", t);
            return null;
        }
    }

    private void runChat(String payload) {
        HttpURLConnection c = null;
        try {
            JSONObject p = new JSONObject(payload);
            String key = p.optString("key", "").trim();
            String effort = p.optString("effort", "low");
            String model = p.optString("model", "deepseek-flash");
            boolean searchOn = "on".equals(p.optString("search", "off"));
            JSONArray msgs = p.optJSONArray("messages");
            if (msgs == null) msgs = new JSONArray();

            for (int round = 0; round < 4; round++) {
                JSONObject body = new JSONObject();
                body.put("model", model);
                body.put("messages", msgs);
                body.put("stream", true);
                body.put("stream_options", new JSONObject().put("include_usage", true));
                body.put("max_tokens", 16000);
                if ("off".equals(effort)) {
                    body.put("thinking", new JSONObject().put("type", "disabled"));
                } else {
                    body.put("thinking", new JSONObject().put("type", "enabled"));
                    body.put("reasoning_effort", effort);
                }
                if (searchOn) {
                    JSONObject fn = new JSONObject();
                    fn.put("name", "web_search");
                    fn.put("description", "联网检索。问题涉及新闻、当前时间、价格、人物近况、具体数据、产品或版本时调用。");
                    JSONObject q = new JSONObject();
                    q.put("type", "string");
                    q.put("description", "搜索关键词");
                    JSONObject props = new JSONObject();
                    props.put("query", q);
                    JSONObject params = new JSONObject();
                    params.put("type", "object");
                    params.put("properties", props);
                    params.put("required", new JSONArray().put("query"));
                    fn.put("parameters", params);
                    JSONObject tool = new JSONObject();
                    tool.put("type", "function");
                    tool.put("function", fn);
                    body.put("tools", new JSONArray().put(tool));
                    body.put("tool_choice", "auto");
                }

                byte[] data = body.toString().getBytes(StandardCharsets.UTF_8);
                int code = -1;
                String errBody = "";
                for (int attempt = 0; attempt < 3; attempt++) {
                    c = (HttpURLConnection) new URL(API).openConnection();
                    conn = c;
                    try {
                        c.setRequestMethod("POST");
                        c.setDoOutput(true);
                        c.setConnectTimeout(20000);
                        c.setReadTimeout(180000);
                        c.setRequestProperty("Content-Type", "application/json");
                        c.setRequestProperty("Accept", "text/event-stream");
                        c.setRequestProperty("Authorization", "Bearer " + key);
                        OutputStream os = c.getOutputStream();
                        os.write(data);
                        os.flush();
                        os.close();
                        code = c.getResponseCode();
                        if (code == 200) break;
                        try { errBody = readAll(c.getErrorStream()); } catch (Throwable ignored) {}
                        if ((code == 429 || code >= 500) && attempt < 2) {
                            try { c.disconnect(); } catch (Throwable ignored) {}
                            conn = null;
                            try { Thread.sleep(1200L * (attempt + 1)); } catch (Throwable ignored) {}
                            continue;
                        }
                        break;
                    } catch (java.io.IOException e) {
                        if (attempt < 2) {
                            try { c.disconnect(); } catch (Throwable ignored) {}
                            conn = null;
                            try { Thread.sleep(1200L * (attempt + 1)); } catch (Throwable ignored) {}
                            continue;
                        }
                        throw e;
                    }
                }
                if (stopped) return;
                if (code != 200) {
                    emit("__onError(" + JSONObject.quote(errMsg(code, errBody)) + ")");
                    return;
                }

                HashMap<Integer, JSONObject> calls = new HashMap<Integer, JSONObject>();
                StringBuilder content = new StringBuilder();
                BufferedReader r = new BufferedReader(
                        new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8));
                String line;
                while ((line = r.readLine()) != null) {
                    if (stopped) return;
                    if (!line.startsWith("data:")) continue;
                    String d = line.substring(5).trim();
                    if (d.isEmpty()) continue;
                    if ("[DONE]".equals(d)) break;
                    JSONObject j = new JSONObject(d);
                    JSONObject u = j.optJSONObject("usage");
                    if (u != null) emit("__onUsage(" + u.toString() + ")");
                    JSONArray ch = j.optJSONArray("choices");
                    if (ch == null || ch.length() == 0) continue;
                    JSONObject delta = ch.getJSONObject(0).optJSONObject("delta");
                    if (delta == null) continue;
                    if (delta.has("reasoning_content") && !delta.isNull("reasoning_content")) {
                        emit("__onR(" + JSONObject.quote(delta.optString("reasoning_content", "")) + ")");
                    }
                    if (delta.has("content") && !delta.isNull("content")) {
                        String t = delta.optString("content", "");
                        if (!t.isEmpty()) {
                            content.append(t);
                            emit("__onC(" + JSONObject.quote(t) + ")");
                        }
                    }
                    if (delta.has("tool_calls") && !delta.isNull("tool_calls")) {
                        JSONArray tcs = delta.optJSONArray("tool_calls");
                        for (int ti = 0; tcs != null && ti < tcs.length(); ti++) {
                            JSONObject tc = tcs.getJSONObject(ti);
                            int idx = tc.optInt("index", 0);
                            JSONObject acc = calls.get(idx);
                            if (acc == null) {
                                acc = new JSONObject();
                                acc.put("id", "");
                                acc.put("name", "");
                                acc.put("args", "");
                                calls.put(idx, acc);
                            }
                            String tid = tc.optString("id", "");
                            if (!tid.isEmpty()) acc.put("id", tid);
                            JSONObject f = tc.optJSONObject("function");
                            if (f != null) {
                                String nm = f.optString("name", "");
                                if (!nm.isEmpty()) acc.put("name", acc.optString("name", "") + nm);
                                String ar = f.optString("arguments", "");
                                if (!ar.isEmpty()) acc.put("args", acc.optString("args", "") + ar);
                            }
                        }
                    }
                }
                r.close();
                c.disconnect();
                if (conn == c) conn = null;

                if (calls.isEmpty()) {
                    if (!stopped) emit("__onDone()");
                    return;
                }

                // 模型要求联网：执行搜索后把结果回填，再请求一次
                JSONArray outCalls = new JSONArray();
                List<Integer> keys = new ArrayList<Integer>(calls.keySet());
                Collections.sort(keys);
                JSONArray toolMsgs = new JSONArray();
                for (int ki = 0; ki < keys.size(); ki++) {
                    JSONObject acc = calls.get(keys.get(ki));
                    String id = acc.optString("id", "");
                    if (id.isEmpty()) id = "call_" + round + "_" + ki;
                    String nm = acc.optString("name", "web_search");
                    String args = acc.optString("args", "{}");
                    if (args.isEmpty()) args = "{}";
                    JSONObject fn = new JSONObject();
                    fn.put("name", nm.isEmpty() ? "web_search" : nm);
                    fn.put("arguments", args);
                    JSONObject one = new JSONObject();
                    one.put("id", id);
                    one.put("type", "function");
                    one.put("function", fn);
                    outCalls.put(one);

                    JSONObject tm = new JSONObject();
                    tm.put("role", "tool");
                    tm.put("tool_call_id", id);
                    tm.put("content", doSearch(args));
                    toolMsgs.put(tm);
                }
                JSONObject am = new JSONObject();
                am.put("role", "assistant");
                am.put("content", content.toString());
                am.put("tool_calls", outCalls);
                msgs.put(am);
                for (int ti = 0; ti < toolMsgs.length(); ti++) msgs.put(toolMsgs.get(ti));
            }
            if (!stopped) emit("__onDone()");
        } catch (Throwable t) {
            if (!stopped) {
                String m = (t instanceof java.io.IOException)
                        ? "网络中断，已保留已收到的内容；可点「重新生成」再试"
                        : String.valueOf(t);
                emit("__onError(" + JSONObject.quote(m) + ")");
            }
        } finally {
            if (conn == c) conn = null;
            if (c != null) c.disconnect();
            stopKeep();
        }
    }

    private static String errMsg(int code, String body) {
        String detail = "";
        try {
            JSONObject j = new JSONObject(body);
            JSONObject e = j.optJSONObject("error");
            if (e != null) detail = e.optString("message", "");
            else detail = j.optString("message", "");
        } catch (Throwable ignored) {}
        if (detail.length() > 300) detail = detail.substring(0, 300);
        String prefix;
        if (code == 401) prefix = "API Key 无效（401），请到设置重新填写";
        else if (code == 402) prefix = "账户余额不足（402），请充值后再试";
        else if (code == 429) prefix = "请求过于频繁（429），请稍后再试";
        else if (code == 400) prefix = "请求被拒绝（400）";
        else if (code >= 500) prefix = "服务端错误（" + code + "）";
        else prefix = "请求失败（" + code + "）";
        return detail.isEmpty() ? prefix : (prefix + "：" + detail);
    }

    // ---------- 联网搜索（Bing + DDG 兜底） ----------
    private String doSearch(String argsJson) {
        String q = "";
        try {
            JSONObject a = new JSONObject(argsJson);
            q = a.optString("query", "").trim();
        } catch (Throwable ignored) {}
        if (q.isEmpty()) return "（搜索参数为空）";
        emit("__onSearch(" + JSONObject.quote(q) + ")");
        JSONArray arr = null;
        try { arr = Web.bingSearch(q, 6); } catch (Throwable ignored) {}
        if (arr == null || arr.length() == 0) {
            try { arr = Web.ddgSearch(q, 6); } catch (Throwable ignored) {}
        }
        if (arr == null || arr.length() == 0) return "（没有找到相关结果）";
        StringBuilder sb = new StringBuilder("搜索「" + q + "」的结果：\n\n");
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            sb.append(i + 1).append(". ").append(o.optString("t", "")).append('\n');
            sb.append(o.optString("u", "")).append('\n');
            String sn = o.optString("s", "");
            if (!sn.isEmpty()) sb.append(sn.length() > 400 ? sn.substring(0, 400) : sn).append('\n');
            if (i < 2) {
                String body = "";
                try { body = Web.fetchBody(o.optString("u", "")); } catch (Throwable ignored) {}
                if (!body.isEmpty()) sb.append("正文：").append(body).append('\n');
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    private static String readAll(InputStream in) {
        if (in == null) return "";
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String l;
            while ((l = r.readLine()) != null) sb.append(l);
            r.close();
            String s = sb.toString();
            return s.length() > 300 ? s.substring(0, 300) : s;
        } catch (Exception e) {
            return "";
        }
    }
}
