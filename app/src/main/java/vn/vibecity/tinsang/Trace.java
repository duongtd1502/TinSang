package vn.vibecity.tinsang;

/** Ghi lại từng bước và thời gian. Phần lõi chỉ gọi add(); nơi lưu do Android gắn vào. */
final class Trace {
    interface Sink { void line(String s); }
    static volatile Sink sink;
    static void add(String s) { Sink x = sink; if (x != null) x.line(clean(s)); }
    /** Che mọi thứ trông giống khóa API, vì lời báo lỗi của hãng có khi nhắc lại khóa. */
    static String clean(String s) {
        return s.replaceAll("\\b(AIza|AQ\\.|sk-|khoa-)[A-Za-z0-9_*.\\-]{4,}", "[khóa đã che]").replaceAll("\\s+", " ").trim();
    }
    static String sec(long fromNano) { return String.format(java.util.Locale.ROOT, "%.1fs", (System.nanoTime() - fromNano) / 1e9); }
    static String why(Throwable e) { return e instanceof java.net.SocketTimeoutException ? "quá thời gian chờ" : e.getClass().getSimpleName() + (e.getMessage() == null ? "" : " " + Text.clip(e.getMessage(), 160)); }
}
