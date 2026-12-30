package vn.vibecity.tinsang;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

class Http implements Net {
    private static final Pattern CHARSET = Pattern.compile("charset=[\"']?([A-Za-z0-9_-]+)", Pattern.CASE_INSENSITIVE);

    private static void alive() throws IOException { if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Đã dừng"); }
    private static byte[] read(InputStream in, int max, boolean cut, long limit) throws IOException {
        long from = System.nanoTime();
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        if (in == null) return o.toByteArray();
        byte[] b = new byte[16384];
        for (int n; (n = in.read(b)) != -1; ) {
            alive();
            if (System.nanoTime() - from > limit * 1000000000L) throw new java.net.SocketTimeoutException("Tải quá lâu");
            o.write(b, 0, n);
            if (o.size() > max) { if (cut) break; throw new IOException("Trả lời quá lớn"); }
        }
        return o.toByteArray();
    }
    @Override public String get(String u, int max) throws IOException {
        for (int hop = 0; hop < 6; hop++) {
            alive();
            URL url = new URL(u);
            if (!"https".equals(url.getProtocol())) throw new IOException("Địa chỉ không phải HTTPS");
            HttpURLConnection c = (HttpURLConnection) url.openConnection();
            try {
                c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(8000);
                c.setReadTimeout(10000);
                // Trang lưu trữ có bản riêng cho điện thoại với cấu trúc khác, nên ở đó không xưng là Android
                boolean old = u.contains("/category/day/") || u.contains("itemaps/sitemaps-");
                c.setRequestProperty("User-Agent", old ? "TinSang/1.0 (+https://github.com/duongtd1502/TinSang; doc tin ca nhan)" : "Mozilla/5.0 (Linux; Android) TinSang/1.0 (doc RSS ca nhan)");
                c.setRequestProperty("Accept-Language", "vi-VN,vi;q=0.9");
                c.setRequestProperty("Accept", "application/rss+xml, application/atom+xml, text/html, */*;q=0.5");
                int n = c.getResponseCode();
                if (n >= 300 && n < 400 && c.getHeaderField("Location") != null) {
                    u = new URL(url, c.getHeaderField("Location")).toString();
                    if (old) Trace.add("Bị chuyển hướng (" + n + ") sang " + u);
                    continue;
                }
                if (n != 200) throw new IOException("HTTP " + n);
                byte[] b;
                try (InputStream in = c.getInputStream()) { b = read(in, max, true, 15); }
                Charset cs = StandardCharsets.UTF_8;
                Matcher m = CHARSET.matcher(String.valueOf(c.getContentType()));
                if (m.find()) try { cs = Charset.forName(m.group(1)); } catch (IllegalArgumentException e) { cs = StandardCharsets.UTF_8; }
                return new String(b, cs);
            } finally { c.disconnect(); }
        }
        throw new IOException("Chuyển hướng quá nhiều lần");
    }
    @Override public Reply post(String u, Map<String, String> headers, String body) throws IOException {
        alive();
        HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
        try {
            c.setInstanceFollowRedirects(false); // không để khóa API đi theo chuyển hướng sang nơi khác
            c.setConnectTimeout(15000);
            c.setReadTimeout(60000);
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            for (Map.Entry<String, String> h : headers.entrySet()) c.setRequestProperty(h.getKey(), h.getValue());
            try (OutputStream o = c.getOutputStream()) { o.write(body.getBytes(StandardCharsets.UTF_8)); }
            int n = c.getResponseCode();
            try (InputStream in = n >= 400 ? c.getErrorStream() : c.getInputStream()) { return new Reply(n, new String(read(in, 4000000, false, 90), StandardCharsets.UTF_8)); }
        } finally { c.disconnect(); }
    }
    @Override public void pause(long ms) throws IOException {
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new InterruptedIOException("Đã dừng"); }
    }
}
