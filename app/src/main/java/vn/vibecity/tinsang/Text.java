package vn.vibecity.tinsang;

import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Đọc RSS/Atom và lấy phần chữ của bài báo. Không phụ thuộc Android. */
final class Text {
    static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
    static final class Item { String title = "", desc = "", link = ""; long time; }

    private static final Pattern ENTITY = Pattern.compile("&(#[0-9]{1,7}|#[xX][0-9a-fA-F]{1,6}|[A-Za-z][A-Za-z0-9]{1,9});");
    private static final Pattern RFC = Pattern.compile("(\\d{1,2}) ([A-Za-z]{3})[a-z]* (\\d{2,4}) (\\d{1,2}):(\\d{2})(?::(\\d{2}))?(?: *([+-])(\\d{2}):?(\\d{2}))?");
    private static final Pattern US = Pattern.compile("(\\d{1,2})/(\\d{1,2})/(\\d{4}) (\\d{1,2}):(\\d{2})(?::(\\d{2}))? ?([AaPp])?[Mm]?");
    private static final String MONTHS = "janfebmaraprmayjunjulaugsepoctnovdec";
    private static final Map<String, String> NAMED = new HashMap<>();
    static {
        String[] basic = {"amp", "&", "lt", "<", "gt", ">", "quot", "\"", "apos", "'", "nbsp", " ", "ndash", "–", "mdash", "—", "hellip", "…",
            "lsquo", "‘", "rsquo", "’", "ldquo", "“", "rdquo", "”", "bull", "•", "middot", "·", "laquo", "«", "raquo", "»", "deg", "°", "euro", "€", "pound", "£"};
        for (int i = 0; i < basic.length; i += 2) NAMED.put(basic[i], basic[i + 1]);
        // Chữ Latin-1 có dấu, theo đúng thứ tự U+00C0..U+00FF
        String[] latin = ("Agrave Aacute Acirc Atilde Auml Aring AElig Ccedil Egrave Eacute Ecirc Euml Igrave Iacute Icirc Iuml ETH Ntilde Ograve Oacute Ocirc Otilde Ouml times Oslash Ugrave Uacute Ucirc Uuml Yacute THORN szlig "
            + "agrave aacute acirc atilde auml aring aelig ccedil egrave eacute ecirc euml igrave iacute icirc iuml eth ntilde ograve oacute ocirc otilde ouml divide oslash ugrave uacute ucirc uuml yacute thorn yuml").split(" ");
        for (int i = 0; i < latin.length; i++) NAMED.put(latin[i], String.valueOf((char) (0xC0 + i)));
    }

    static String decode(String s) {
        if (s.indexOf('&') < 0) return s;
        Matcher m = ENTITY.matcher(s);
        StringBuffer o = new StringBuffer();
        while (m.find()) {
            String e = m.group(1), r = NAMED.get(e);
            if (e.charAt(0) == '#') {
                boolean hex = e.charAt(1) == 'x' || e.charAt(1) == 'X';
                int cp = Integer.parseInt(e.substring(hex ? 2 : 1), hex ? 16 : 10);
                r = cp == 160 ? " " : cp > 31 && Character.isValidCodePoint(cp) ? new String(Character.toChars(cp)) : " ";
            }
            m.appendReplacement(o, Matcher.quoteReplacement(r == null ? m.group() : r));
        }
        return m.appendTail(o).toString();
    }
    /** Bỏ thẻ HTML, giải mã ký tự, gộp khoảng trắng. */
    static String plain(String html) {
        StringBuilder o = new StringBuilder(html.length());
        for (int i = 0; i < html.length(); ) {
            char ch = html.charAt(i);
            boolean tag = ch == '<' && i + 1 < html.length() && (Character.isLetter(html.charAt(i + 1)) || html.charAt(i + 1) == '/' || html.charAt(i + 1) == '!');
            int end = tag ? html.indexOf('>', i) : -1;
            if (end > 0) { o.append(html.regionMatches(true, i, "<br", 0, 3) || html.regionMatches(true, i, "</p", 0, 3) || html.regionMatches(true, i, "</div", 0, 5) ? " " : ""); i = end + 1; }
            else { o.append(ch); i++; }
        }
        return decode(o.toString()).replaceAll("[\\s\\u00A0\\u200B\\uFEFF]+", " ").trim();
    }
    static String clip(String s, int max) {
        if (s.length() <= max) return s;
        int at = s.lastIndexOf(' ', max - 1);
        return s.substring(0, at > max / 2 ? at : max - 1).trim() + "…";
    }

    private static boolean tagAt(String s, int i, String tag) {
        int e = i + 1 + tag.length();
        if (e >= s.length() || !s.regionMatches(true, i + 1, tag, 0, tag.length())) return false;
        char c = s.charAt(e);
        return c == '>' || c == '/' || Character.isWhitespace(c);
    }
    private static int open(String s, String tag, int from) {
        for (int i = s.indexOf('<', from); i >= 0; i = s.indexOf('<', i + 1)) if (tagAt(s, i, tag)) return i;
        return -1;
    }
    private static int close(String s, String tag, int from) {
        for (int i = s.indexOf("</", from); i >= 0; i = s.indexOf("</", i + 2)) if (tagAt(s, i + 1, tag)) return i;
        return -1;
    }
    static List<String> inner(String s, String tag) {
        List<String> l = new ArrayList<>();
        for (int i = open(s, tag, 0); i >= 0; ) {
            int a = s.indexOf('>', i) + 1;
            if (a == 0) break;
            if (s.charAt(a - 2) == '/') { i = open(s, tag, a); continue; }
            int b = close(s, tag, a);
            if (b < 0) break;
            l.add(s.substring(a, b));
            i = open(s, tag, b);
        }
        return l;
    }
    static String drop(String s, String tag) {
        StringBuilder o = new StringBuilder(s.length());
        int at = 0;
        for (int i = open(s, tag, 0); i >= 0; i = open(s, tag, at)) {
            int b = close(s, tag, i + 1);
            o.append(s, at, i);
            if (b < 0) return o.toString();
            int e = s.indexOf('>', b);
            if (e < 0) return o.toString();
            at = e + 1;
        }
        return o.append(s, at, s.length()).toString();
    }
    private static String attr(String tag, String name) {
        Matcher m = Pattern.compile("\\s" + name + "\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')", Pattern.CASE_INSENSITIVE).matcher(tag);
        return !m.find() ? "" : decode(m.group(1) != null ? m.group(1) : m.group(2)).trim();
    }
    private static String cdata(String s) {
        s = s.trim();
        if (!s.contains("<![CDATA[")) return decode(s);
        return s.replace("<![CDATA[", "").replace("]]>", "");
    }
    private static String first(String s, String... tags) {
        for (String t : tags) for (String v : inner(s, t)) if (!v.trim().isEmpty()) return cdata(v);
        return "";
    }

    static List<Item> feed(String xml) {
        List<Item> out = new ArrayList<>();
        boolean atom = open(xml, "item", 0) < 0;
        for (String x : inner(xml, atom ? "entry" : "item")) {
            Item i = new Item();
            i.title = plain(first(x, "title"));
            i.desc = clip(plain(first(x, "description", "summary", "content")), 500);
            i.link = first(x, "link").trim();
            for (int p = open(x, "link", 0); i.link.isEmpty() && p >= 0; p = open(x, "link", p + 1)) {
                int e = x.indexOf('>', p);
                if (e < 0) break;
                String t = x.substring(p, e), rel = attr(t, "rel");
                if (rel.isEmpty() || rel.equals("alternate")) i.link = attr(t, "href");
            }
            i.time = time(first(x, "pubDate", "published", "updated", "dc:date"));
            if (!i.title.isEmpty() && i.link.startsWith("https://")) out.add(i);
        }
        return out;
    }
    private static final Pattern HEAD = Pattern.compile("title[-_]news");
    /** Trang tin theo ngày của VnExpress: mỗi bài bắt đầu ở một tiêu đề, phần mô tả nằm trước tiêu đề kế tiếp. */
    static List<Item> archive(String html) {
        List<Item> out = new ArrayList<>();
        html = drop(drop(html, "script"), "style");
        List<Integer> at = new ArrayList<>();
        for (Matcher m = HEAD.matcher(html); m.find(); ) at.add(m.start());
        for (int n = 0; n < at.size(); n++) {
            String x = html.substring(at.get(n), n + 1 < at.size() ? at.get(n + 1) : Math.min(html.length(), at.get(n) + 4000));
            int a = open(x, "a", 0);
            if (a < 0) continue;
            String link = attr(x.substring(a, Math.max(a, x.indexOf('>', a))), "href").replaceAll("[?#].*$", "");
            if (link.startsWith("/")) link = "https://vnexpress.net" + link;
            if (!link.matches("https://vnexpress\\.net/[^/]+-\\d+\\.html")) continue;
            Item i = new Item();
            i.link = link;
            List<String> t = inner(x, "a");
            i.title = t.isEmpty() ? "" : plain(t.get(0));
            for (String p : inner(x, "p")) if (plain(p).length() > i.desc.length()) i.desc = clip(plain(p), 500);
            if (!i.title.isEmpty()) out.add(i);
        }
        return out;
    }
    private static final Pattern STAMP = Pattern.compile("/([a-z0-9-]+)-\\d*?(\\d{2})(\\d{2})(\\d{2})(\\d{2})(\\d{2})\\d{5}\\.htm$");
    /** Danh sách bài của Tuổi Trẻ, Thanh Niên. Không có tiêu đề, nhưng địa chỉ bài chứa tiêu đề không dấu và giờ đăng. */
    static List<Item> sitemap(String xml, java.time.LocalDate day) {
        List<Item> out = new ArrayList<>();
        for (String loc : inner(xml, "loc")) {
            String u = cdata(loc).trim();
            Matcher m = STAMP.matcher(u);
            if (!u.startsWith("https://") || !m.find()) continue;
            try {
                LocalDateTime t = LocalDateTime.of(2000 + Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)), Integer.parseInt(m.group(4)), Integer.parseInt(m.group(5)), Integer.parseInt(m.group(6)));
                if (!t.toLocalDate().equals(day)) continue;
                Item i = new Item();
                i.link = u; i.title = m.group(1).replace('-', ' '); i.time = t.atZone(VN).toInstant().toEpochMilli();
                out.add(i);
            } catch (DateTimeException e) { continue; }
        }
        return out;
    }
    /** Giá trị thẻ meta, ví dụ og:title. */
    static String meta(String html, String name) {
        for (int i = open(html, "meta", 0); i >= 0; i = open(html, "meta", i + 1)) {
            int e = html.indexOf('>', i);
            if (e < 0) break;
            String t = html.substring(i, e);
            if (attr(t, "property").equals(name) || attr(t, "name").equals(name)) return plain(attr(t, "content"));
        }
        return "";
    }
    private static final Pattern PUBLISHED = Pattern.compile("(?:datePublished|pubdate|article:published_time)[\"'][^>]{0,60}?(20\\d\\d-\\d\\d-\\d\\d[T ]\\d\\d:\\d\\d(?::\\d\\d)?(?:Z|[+-]\\d\\d:?\\d\\d)?)");
    /** Giờ đăng ghi trong trang bài báo; 0 nếu không có. */
    static long published(String html) {
        Matcher m = PUBLISHED.matcher(html);
        if (!m.find()) return 0;
        String s = m.group(1).replace(' ', 'T');
        if (s.matches(".*[+-]\\d{4}$")) s = s.substring(0, s.length() - 2) + ":" + s.substring(s.length() - 2);
        return time(s.matches(".*T\\d\\d:\\d\\d([+Z-].*)?$") ? s.replaceFirst("(T\\d\\d:\\d\\d)", "$1:00") : s);
    }
    /** Mỗi báo ghi giờ một kiểu; không ghi múi giờ thì hiểu là giờ Việt Nam. Không đọc được thì trả 0. */
    static long time(String s) {
        s = s.trim();
        try {
            Matcher m = RFC.matcher(s);
            if (m.find()) {
                int mon = MONTHS.indexOf(m.group(2).toLowerCase(Locale.ROOT)) / 3 + 1, y = Integer.parseInt(m.group(3));
                LocalDateTime t = LocalDateTime.of(y < 100 ? 2000 + y : y, mon, Integer.parseInt(m.group(1)), Integer.parseInt(m.group(4)), Integer.parseInt(m.group(5)));
                if (m.group(7) != null) {
                    int off = Integer.parseInt(m.group(8)) * 3600 + Integer.parseInt(m.group(9)) * 60;
                    return t.toInstant(ZoneOffset.ofTotalSeconds(m.group(7).equals("-") ? -off : off)).toEpochMilli();
                }
                return s.matches(".*\\b(GMT|UTC|UT|Z)$") ? t.toInstant(ZoneOffset.UTC).toEpochMilli() : t.atZone(VN).toInstant().toEpochMilli();
            }
            m = US.matcher(s);
            if (m.find()) {
                int h = Integer.parseInt(m.group(4));
                if (m.group(7) != null) h = h % 12 + (m.group(7).equalsIgnoreCase("p") ? 12 : 0);
                return LocalDateTime.of(Integer.parseInt(m.group(3)), Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), h, Integer.parseInt(m.group(5))).atZone(VN).toInstant().toEpochMilli();
            }
            if (s.length() > 18 && s.charAt(4) == '-') {
                if (s.matches(".*(Z|[+-]\\d{2}:\\d{2})$")) return OffsetDateTime.parse(s).toInstant().toEpochMilli();
                return LocalDateTime.parse(s).atZone(VN).toInstant().toEpochMilli();
            }
        } catch (DateTimeException | NumberFormatException e) { return 0; }
        return 0;
    }

    private static final String[] BODY = {"fck_detail", "data-role=\"content\"", "detail-content", "detail__content", "entry-content", "article-body", "articleBody"};
    /** Phần chữ của bài báo; trả chuỗi rỗng khi không tìm thấy đoạn nào đáng kể. */
    static String article(String html, int max) {
        for (String t : new String[]{"script", "style", "noscript", "figure", "nav", "footer", "aside", "form", "button", "svg"}) html = drop(html, t);
        int at = -1;
        for (String mark : BODY) if ((at = html.indexOf(mark)) >= 0) break;
        if (at < 0) at = Math.max(0, open(html, "article", 0));
        String body = html.substring(at);
        int end = close(body, "article", 0);
        if (end > 0) body = body.substring(0, end);
        StringBuilder o = new StringBuilder();
        for (String p : inner(body, "p")) {
            String t = plain(p);
            if (t.length() < 40) continue; // chú thích ảnh, tên tác giả, nút bấm
            if (o.indexOf(t) >= 0) continue;
            o.append(t).append('\n');
            if (o.length() > max) break;
        }
        return clip(o.toString().trim(), max);
    }
}
