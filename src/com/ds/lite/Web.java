package com.ds.lite;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

/** 联网搜索与网页抓取（HTTP + 解析），无 Android 依赖。 */
public final class Web {
    private Web() {}

    static JSONArray ddgSearch(String q, int max) throws Exception {
        String url = "https://html.duckduckgo.com/html/?q=" + java.net.URLEncoder.encode(q, "UTF-8");
        String html = httpGet(url);
        JSONArray arr = new JSONArray();
        int i = 0;
        while (arr.length() < max) {
            int st = html.indexOf("result__a", i);
            if (st < 0) break;
            int tagStart = html.lastIndexOf("<a", st);
            int tagEnd = html.indexOf(">", st);
            if (tagStart < 0 || tagEnd < 0) break;
            String tag = html.substring(tagStart, tagEnd);
            String u = firstHrefFromTag(tag);
            int ae = html.indexOf("</a>", tagEnd);
            String title = ae > tagEnd ? stripTags(html.substring(tagEnd + 1, ae)) : "";
            i = Math.max(tagEnd + 1, ae);
            if (u == null) continue;
            String sn = "";
            int sp = html.indexOf("result__snippet", i);
            if (sp > 0) {
                int se = html.indexOf("</a>", sp);
                if (se > sp) { sn = stripTags(html.substring(sp, se)); i = se; }
            }
            JSONObject o = new JSONObject();
            o.put("t", title);
            o.put("u", u);
            o.put("s", sn);
            arr.put(o);
        }
        return arr;
    }

    static String firstHrefFromTag(String tag) {
        int s = tag.indexOf("href=\"");
        if (s < 0) return null;
        int e = tag.indexOf('"', s + 6);
        if (e < 0) return null;
        String u = tag.substring(s + 6, e);
        if (u.startsWith("//")) u = "https:" + u;
        int q = u.indexOf("uddg=");
        if (q >= 0) {
            String enc = u.substring(q + 5);
            int amp = enc.indexOf('&');
            if (amp >= 0) enc = enc.substring(0, amp);
            try { u = java.net.URLDecoder.decode(enc, "UTF-8"); } catch (Throwable ignored) {}
        }
        return u.startsWith("http") ? u : null;
    }

    static String fetchBody(String url) {
        if (url == null || !url.startsWith("http")) return "";
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setInstanceFollowRedirects(true);
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14; Pixel 7) "
                    + "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Mobile Safari/537.36");
            if (c.getResponseCode() != 200) return "";
            InputStream in = c.getInputStream();
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) {
                b.write(buf, 0, n);
                if (b.size() > 400000) break;
            }
            in.close();
            String html = new String(b.toByteArray(), StandardCharsets.UTF_8);
            String t = stripTags(html);
            if (t.length() > 1200) t = t.substring(0, 1200);
            return t;
        } catch (Throwable t) {
            return "";
        } finally {
            if (c != null) c.disconnect();
        }
    }

    static JSONArray bingSearch(String q, int max) throws Exception {
        String url = "https://www.bing.com/search?q=" + java.net.URLEncoder.encode(q, "UTF-8")
                + "&setlang=zh-hans&count=10";
        String html = httpGet(url);
        JSONArray arr = new JSONArray();
        int i = 0;
        while (arr.length() < max) {
            int st = html.indexOf("<li class=\"b_algo", i);
            if (st < 0) break;
            int en = html.indexOf("</li>", st);
            if (en < 0) break;
            String block = html.substring(st, en);
            i = en + 5;
            String u = firstHttpHref(block);
            if (u == null) continue;
            String t = stripTags(innerTag(block, "<h2", "</h2>"));
            if (t.isEmpty()) t = stripTags(innerTag(block, "<a", "</a>"));
            String sn = "";
            int p1 = block.indexOf("b_lineclamp");
            if (p1 >= 0) {
                int pe = block.indexOf("</p>", p1);
                if (pe > p1) sn = stripTags(block.substring(p1, pe));
            }
            if (sn.isEmpty()) {
                int p2 = block.indexOf("b_caption");
                if (p2 >= 0) sn = stripTags(block.substring(p2, Math.min(block.length(), p2 + 600)));
            }
            JSONObject o = new JSONObject();
            o.put("t", t);
            o.put("u", u);
            o.put("s", sn);
            arr.put(o);
        }
        if (arr.length() > 0 && !related(q, arr)) return new JSONArray();
        return arr;
    }

    /** Bing 偶尔返回与查询完全无关的缓存 SERP，用词重叠度挡掉。 */
    static boolean related(String q, JSONArray arr) {
        Set<String> toks = new HashSet<String>();
        StringBuilder cjk = new StringBuilder();
        for (int i = 0; i < q.length(); i++) {
            char ch = q.charAt(i);
            if (Character.UnicodeScript.of(ch) == Character.UnicodeScript.HAN) cjk.append(ch);
        }
        String cs = cjk.toString();
        for (int i = 0; i + 1 < cs.length(); i++) toks.add(cs.substring(i, i + 2));
        for (String w : q.split("[^\\p{L}\\p{N}]+")) {
            String lw = w.toLowerCase();
            if (lw.length() >= 2) toks.add(lw);
        }
        if (toks.isEmpty()) return true;
        StringBuilder all = new StringBuilder();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            all.append(o.optString("t", "")).append(' ').append(o.optString("s", ""));
        }
        String text = all.toString().toLowerCase();
        for (String t : toks) if (text.contains(t)) return true;
        return false;
    }

    static String httpGet(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setConnectTimeout(15000);
            c.setReadTimeout(20000);
            c.setInstanceFollowRedirects(true);
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14; Pixel 7) "
                    + "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Mobile Safari/537.36");
            c.setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.6");
            c.setRequestProperty("Accept", "text/html,application/xhtml+xml");
            int code = c.getResponseCode();
            if (code != 200) throw new Exception("HTTP " + code);
            InputStream in = c.getInputStream();
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) {
                b.write(buf, 0, n);
                if (b.size() > 3000000) break;
            }
            in.close();
            return new String(b.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            try { c.disconnect(); } catch (Throwable ignored) {}
        }
    }

    static String innerTag(String html, String openKey, String closeKey) {
        int s = html.indexOf(openKey);
        if (s < 0) return "";
        int g = html.indexOf('>', s);
        int e = html.indexOf(closeKey, g);
        if (g < 0 || e < 0) return "";
        return html.substring(g + 1, e);
    }

    static String firstHttpHref(String block) {
        int i = 0;
        while (true) {
            int s = block.indexOf("href=\"", i);
            if (s < 0) return null;
            int e = block.indexOf('"', s + 6);
            if (e < 0) return null;
            String u = block.substring(s + 6, e);
            if (u.startsWith("http") && !u.contains("bing.com/ck/")) return u;
            i = e;
        }
    }

    static String stripTags(String h) {
        if (h == null || h.isEmpty()) return "";
        String s = h.replaceAll("(?is)<script[^>]*>.*?</script>", " ")
                .replaceAll("(?is)<style[^>]*>.*?</style>", " ")
                .replaceAll("<[^>]+>", " ");
        return unescape(s).replaceAll("\\s+", " ").trim();
    }

    static String unescape(String s) {
        if (s == null) return "";
        return s.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'")
                .replace("&nbsp;", " ");
    }

}
