package vn.vibecity.tinsang;

import java.io.IOException;
import java.time.Instant;
import java.util.*;
import org.json.JSONArray;
import org.json.JSONObject;

/** Tin trong bài kiểm tra này là bịa. */
public class CoreTest {
    static void ok(boolean b, String m) { if (!b) throw new AssertionError(m); }
    static void eq(Object want, Object got, String m) { if (!Objects.equals(want, got)) throw new AssertionError(m + ": muốn <" + want + "> được <" + got + ">"); }
    static final long NOW = Instant.parse("2026-12-30T06:00:00+07:00").toEpochMilli();

    static void text() {
        eq("Tin về cà phê & trà – “ngon”", Text.plain("<p>Tin v&#7873; c&agrave; ph&ecirc; &amp; tr&agrave;&nbsp;&ndash; <b>&ldquo;ngon&rdquo;</b></p>"), "giải mã");
        eq("3 < 5 và ÷ × ÿ", Text.plain("3 < 5 v&agrave; &divide; &times; &yuml;"), "dấu nhỏ hơn");
        long t = Instant.parse("2026-12-30T07:23:00+07:00").toEpochMilli();
        for (String s : new String[]{"Wed, 30 Dec 26 07:23:00 +0700", "Wed, 30 Dec 2026 07:23:00 +0700", "Wed, 30 Dec 2026 00:23:00 GMT", "12/30/2026 7:23:00 AM", "2026-12-30T00:23:00Z", "2026-12-30T07:23:00+07:00", "2026-12-30T07:23:00"})
            eq(t, Text.time(s), "giờ " + s);
        eq(t + 12 * 3600000L, Text.time("12/30/2026 7:23:00 PM"), "giờ chiều");
        eq(0L, Text.time("hôm qua"), "giờ hỏng");
        List<Text.Item> r = Text.feed("<rss><channel><title>Báo</title><item><title><![CDATA[Giá điện & nước]]></title><description><![CDATA[<a href=\"x\"><img src=\"y\"/></a></br>Mô tả ngắn.]]></description><pubDate>Wed, 30 Dec 2026 07:23:00 +0700</pubDate><link>https://a.vn/1.html</link></item>"
            + "<item><title>Lỗi</title><link>http://a.vn/2.html</link></item><item><title>M&amp;amp;A tăng</title><description>&lt;p&gt;V&amp;igrave; sao&lt;/p&gt;</description><link>https://a.vn/3.html</link></item></channel></rss>");
        eq(2, r.size(), "số tin"); eq("Giá điện & nước", r.get(0).title, "tiêu đề"); eq("Mô tả ngắn.", r.get(0).desc, "mô tả"); eq(t, r.get(0).time, "giờ tin");
        eq("M&A tăng", r.get(1).title, "mã hóa hai lớp"); eq("Vì sao", r.get(1).desc, "mô tả mã hóa");
        List<Text.Item> a = Text.feed("<feed><entry><title>Hi</title><link rel=\"self\" href=\"https://b.com/s\"/><link rel=\"alternate\" href=\"https://b.com/1\"/><updated>2026-12-30T00:23:00Z</updated></entry></feed>");
        eq("https://b.com/1", a.get(0).link, "atom"); eq(t, a.get(0).time, "giờ atom");
        String p = "Đoạn này đủ dài để được coi là một đoạn văn thật trong bài báo.";
        eq(p + "\nĐoạn thứ hai cũng đủ dài để được tính là nội dung của bài báo này.", Text.article("<html><p>Quảng cáo đầu trang rất dài, dài hơn bốn mươi ký tự nhé.</p><script>var a='<p>x</p>'</script><article class=\"fck_detail\"><p class=\"Normal\">" + p + "</p><p>Ngắn</p><figure><p>Chú thích ảnh rất dài, dài hơn bốn mươi ký tự luôn đó.</p></figure><p>" + p + "</p><p>Đoạn thứ hai cũng đủ dài để được tính là nội dung của bài báo này.</p></article><p>Tin liên quan cũng rất dài, dài hơn bốn mươi ký tự nhé.</p></html>", 5000), "bài gốc");
        eq("", Text.article("<html>không có gì", 100), "trang rỗng");
        String cut = "<rss><item><title><![CDATA[a]]></title><link>https://a.vn/1</link></item><item><link href=";
        for (int i = 0; i <= cut.length(); i++) { Text.feed(cut.substring(0, i)); Text.article(cut.substring(0, i), 100); } // file cụt không được làm hỏng app
        for (String s : new String[]{"MU thắng", "M.U trước giờ bóng lăn", "Man United mua người", "Man Utd", "Manchester United", "Quỷ đỏ"}) ok(News.UNITED.matcher(s).find(), "MU: " + s);
        for (String s : new String[]{"Man City thắng", "MUA sắm", "Newcastle United", "samu"}) ok(!News.UNITED.matcher(s).find(), "không phải MU: " + s);
    }

    /** Mạng giả: mỗi báo 12 tin, AI trả lời theo kịch bản. */
    static class Fake implements Net {
        final Map<String, Deque<Reply>> script = new HashMap<>();
        final List<String> calls = new ArrayList<>(); final List<String> prompts = new ArrayList<>();
        boolean unitedOnly = false, noArticles = false, noFeeds = false, noArchive = false, maps = false, home = false; String choice = null; int paused = 0;
        public String get(String url, int max) throws IOException {
            if (url.contains(".rss") || url.endsWith("/feed/")) {
                if (noFeeds || url.contains("techcrunch")) throw new IOException("HTTP 503");
                StringBuilder s = new StringBuilder("<rss>");
                String host = url.replaceAll("[^a-z]", "");
                for (int i = 0; i < 12; i++) {
                    String title = host + " tin số " + i + (host.contains("thethao") && i == 9 ? " của Man United" : "");
                    s.append("<item><title>").append(title).append("</title><description>Mô tả ").append(i).append("</description><link>https://bao.vn/").append(host).append(i).append(".html?utm=rss</link><pubDate>Wed, 30 Dec 2026 0").append(i % 5).append(":00:00 +0700</pubDate></item>");
                }
                return s.append("<item><title>").append(host).append(" tin cũ</title><link>https://bao.vn/cu").append(host).append("</link><pubDate>Wed, 02 Dec 2026 01:00:00 +0700</pubDate></item></rss>").toString();
            }
            if (url.contains("itemaps/sitemaps-")) {
                if (!maps) throw new IOException("HTTP 404");
                ok(url.equals("https://tuoitre.vn/StaticSitemaps/sitemaps-2026-12-26-31.xml") || url.equals("https://thanhnien.vn/sitemaps/sitemaps-2026-12-26-31.xml"), "địa chỉ danh sách bài: " + url);
                StringBuilder s = new StringBuilder("\uFEFF<urlset>");
                for (int i = 10; i < 40; i++) s.append("<url><loc>").append(url.contains("tuoitre") ? "https://tuoitre.vn/" : "https://thanhnien.vn/").append("tin-khong-dau-so-").append(i).append(url.contains("tuoitre") ? "-100" : "-185").append(i % 2 == 0 ? "261228" : "261229").append("1012").append(i).append("123.htm</loc><lastmod>2026-12-30T01:00:00+07:00</lastmod></url>");
                return s.append("</urlset>").toString();
            }
            if (url.contains("/category/day/") && (noArchive || home)) return home ? "<h3 class=\"title-news\"><a href=\"/a-111.html\">Tin hôm nay</a></h3>" : "<html><title>VnExpress</title></html>";
            if (url.contains("/category/day/")) {
                if (noFeeds) throw new IOException("HTTP 503");
                ok(url.matches("https://vnexpress\\.net/category/day/cateid/(\\d+)/fromdate/1798390800/todate/1798477199/allcate/\\1"), "địa chỉ ngày cũ: " + url);
                String id = url.replaceAll(".*allcate/", "");
                StringBuilder s = new StringBuilder("<h3 class=\"title-news\"><a href=\"/thoi-su\">Mục</a></h3>");
                for (int i = 0; i < 8; i++) s.append("<article class=\"item-news\"><h3 class=\"title-news\"><a href=\"").append(i % 2 == 0 ? "https://vnexpress.net" : "").append("/bai-").append(i).append("-").append(id).append(i).append(".html\" title=\"x\">Tin cũ ").append(id).append(" số ").append(i).append("</a></h3><p class=\"description\"><a href=\"#\">Mô tả bài ").append(i).append("</a></p></article>");
                return s.append("<article><p>Quảng cáo</p></article>").toString();
            }
            ok(!url.contains("utm"), "đường dẫn sạch");
            if (noArticles) throw new IOException("HTTP 404");
            if (url.contains("tin-khong-dau")) return "<meta property=\"og:title\" content=\"Tựa có dấu &amp; đủ\"><meta property=\"og:description\" content=\"Mô tả có dấu\"><div class=\"detail-content\">" + "<p>Một đoạn văn đủ dài để tính là nội dung thật của bài báo này.</p><p>Đoạn khác cũng đủ dài, nói tiếp về sự việc đang được nhắc tới ở trên.</p>".repeat(1) + "<p>" + "Nội dung chi tiết của bài. ".repeat(20) + "</p></div>";
            StringBuilder s = new StringBuilder(url.startsWith("https://vnexpress.net/bai-") ? "<meta name=\"pubdate\" content=\"2026-12-" + (url.contains("/bai-0-") ? "30" : "28") + "T09:15:00+07:00\"><article>" : "<article>");
            for (int i = 0; i < 12; i++) s.append("<p>Đoạn ").append(i).append(" của bài ").append(url).append(" có nội dung đủ dài.</p>");
            return s.append("</article>").toString();
        }
        public Reply post(String url, Map<String, String> h, String body) {
            String who = url.contains("google") ? "gemini" : url.contains("anthropic") ? "claude" : "openai";
            synchronized (this) { calls.add(who); }
            Deque<Reply> q = script.get(who);
            if (q != null && !q.isEmpty()) return q.size() > 1 ? q.poll() : q.peek();
            JSONObject b = new JSONObject(body);
            String prompt = who.equals("gemini") ? b.getJSONArray("contents").getJSONObject(0).getJSONArray("parts").getJSONObject(0).getString("text") : b.getJSONArray("messages").getJSONObject(0).getString("content");
            synchronized (this) { prompts.add(prompt); }
            if (who.equals("gemini")) eq("low", b.getJSONObject("generationConfig").getJSONObject("thinkingConfig").getString("thinkingLevel"), "Gemini nghĩ ít");
            String out;
            if (prompt.startsWith("Dưới đây là tiêu đề")) out = "{\"tc\":[\"s1\",\"s2\",\"s3\",\"s4\"],\"ai\":[\"s5\",\"s6\",\"s7\"],\"cs\":[\"s8\",\"s9\",\"s10\",\"s1\"],\"bd\":[\"s11\",\"s12\",\"s13\"]}";
            else if (prompt.startsWith("Bạn là biên tập")) out = choice != null ? choice : "{\"tc\":[\"tc3\",\"tc3\",\"tc999\",\"tc1\",\"tc2\",\"tc4\"],\"ai\":[\"ai2\",\"ai1\",\"ai3\",\"ai4\"],\"cs\":[\"cs4\",\"cs3\",\"cs2\",\"cs1\"],\"bd\":[\"bd10\",\"bd11\",\"bd12\",\"bd13\",\"bd2\",\"bd3\",\"bd4\",\"bd5\",\"bd1\"]}";
            else {
                JSONArray a = new JSONArray();
                for (String line : prompt.split("\n")) if (line.startsWith("=== id: ")) {
                    String id = line.substring(8).split(" ")[0];
                    if (id.equals("tc1")) continue; // AI bỏ sót một bài
                    a.put(new JSONObject().put("id", id).put("title", "Tựa " + id).put("short", "Gọn " + id).put("what", "Chuyện <b>" + id + "</b>").put("why", id.equals("tc3") ? JSONObject.NULL : "Vì " + id).put("impact", ""));
                }
                out = "```json\n" + new JSONObject().put("items", a) + "\n```";
            }
            return new Reply(200, wrap(who, out));
        }
        static String wrap(String who, String t) {
            if (who.equals("gemini")) return new JSONObject().put("candidates", new JSONArray().put(new JSONObject().put("content", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", "nghĩ {").put("thought", true)).put(new JSONObject().put("text", t)))))).toString();
            if (who.equals("claude")) return new JSONObject().put("content", new JSONArray().put(new JSONObject().put("type", "text").put("text", t))).toString();
            return new JSONObject().put("choices", new JSONArray().put(new JSONObject().put("message", new JSONObject().put("content", t)))).toString();
        }
        public void pause(long ms) { paused++; }
        Fake say(String who, int code, String body) { script.computeIfAbsent(who, k -> new ArrayDeque<>()).add(new Reply(code, body)); return this; }
    }
    static Map<String, String> keys(String... order) { Map<String, String> m = new LinkedHashMap<>(); for (String o : order) m.put(o, "khoa-" + o); return m; }
    static JSONObject make(Fake f, Set<String> seen, String... order) throws Exception { return new Maker(f, new Ai(f, keys(order)), s -> { }).make("2026-12-30", "kỹ sư", seen, NOW, null); }

    static void whole() throws Exception {
        for (String who : Ai.ALL) {
            Fake f = new Fake();
            JSONObject d = make(f, new HashSet<>(), who);
            JSONArray a = d.getJSONArray("items");
            eq(12, a.length(), "12 tin"); eq(3, f.calls.size(), "3 lượt gọi AI"); eq(Ai.name(who), d.getString("ai"), "tên AI");
            Map<String, Integer> n = new TreeMap<>(); Set<String> urls = new HashSet<>();
            for (int i = 0; i < a.length(); i++) { n.merge(a.getJSONObject(i).getString("topic"), 1, Integer::sum); urls.add(a.getJSONObject(i).getString("url")); ok(!a.getJSONObject(i).getString("title").contains("cũ"), "không có tin cũ"); }
            eq("{ai=3, bd=3, cs=3, tc=3}", n.toString(), "chia đều"); eq(12, urls.size(), "không trùng");
            JSONObject x = a.getJSONObject(0), y = a.getJSONObject(1);
            eq("tc3", x.getString("id"), "thứ tự AI chọn"); eq("Chuyện tc3", x.getString("what"), "bỏ thẻ"); eq("Gọn tc3", x.getString("short"), "tiêu đề ngắn"); eq("", y.getString("short"), "bài bị sót không có tiêu đề ngắn"); eq(Maker.UNKNOWN, x.getString("why"), "không bịa nguyên nhân"); eq("Không ảnh hưởng trực tiếp.", x.getString("impact"), "ảnh hưởng"); ok(x.getBoolean("full"), "đọc bài gốc");
            eq("tc1", y.getString("id"), "bài bị sót vẫn còn"); ok(!y.getBoolean("full") && y.getString("what").startsWith("Mô tả"), "bài bị sót dùng mô tả");
            boolean united = false;
            for (int i = 9; i < 12; i++) united |= Integer.parseInt(a.getJSONObject(i).getString("id").substring(2)) <= 3;
            ok(united, "phải có tin Man United");
            ok(d.getJSONArray("broken").toString().contains("TechCrunch"), "báo nguồn hỏng");
            for (int i = 1; i < 3; i++) ok(f.prompts.get(i).contains("Đoạn 0 của bài") && f.prompts.get(i).contains("kỹ sư"), "đưa bài gốc cho AI");
        }
        Fake f = new Fake();
        Set<String> seen = new HashSet<>();
        JSONArray first = make(f, seen, "gemini").getJSONArray("items");
        for (int i = 0; i < 12; i++) seen.add(first.getJSONObject(i).getString("url"));
        JSONArray second = make(new Fake(), seen, "gemini").getJSONArray("items");
        for (int i = 0; i < 12; i++) ok(!seen.contains(second.getJSONObject(i).getString("url")), "không lặp tin hôm trước");
        f = new Fake(); f.noArticles = true;
        JSONObject thin = make(f, new HashSet<>(), "gemini");
        eq(12, thin.getJSONArray("items").length(), "không mở được bài vẫn đủ tin"); ok(!thin.getJSONArray("items").getJSONObject(0).getBoolean("full"), "đánh dấu mô tả ngắn"); ok(f.prompts.get(1).contains("(chỉ có mô tả ngắn)"), "nhắc AI thận trọng");
        f = new Fake(); f.noFeeds = true;
        try { make(f, new HashSet<>(), "gemini"); ok(false, "phải báo mất mạng"); } catch (IOException e) { ok(e.getMessage().contains("kết nối"), "lời báo"); }
    }
    static void strict() throws Exception {
        Fake f = new Fake(); f.choice = "{\"tc\":[\"tc2\"],\"ai\":[],\"cs\":[],\"bd\":[]}";
        JSONArray a = make(f, new HashSet<>(), "gemini").getJSONArray("items");
        eq(2, a.length(), "chỉ tin AI chọn, cộng một tin Man United"); eq("tc2", a.getJSONObject(0).getString("id"), "tin được chọn"); eq("bd1", a.getJSONObject(1).getString("id"), "tin Man United");
        ok(f.prompts.get(0).contains("Người đọc: kỹ sư") && f.prompts.get(0).contains("Ngoại hạng Anh"), "AI biết người đọc và tiêu chí");
        // Lượt trưa không có tin hợp: ghi nhận là đã chạy, không báo lỗi
        JSONObject day = Slots.merge(null, make(new Fake(), new HashSet<>(), "gemini"), 0);
        Map<String, List<News.Candidate>> pool = new LinkedHashMap<>(); for (News.Topic t : News.TOPICS) pool.put(t.id, new ArrayList<>());
        JSONObject none = new JSONObject().put("date", "2026-12-30").put("made", NOW).put("ai", "Gemini").put("broken", new JSONArray()).put("items", new JSONArray());
        JSONObject both = Slots.merge(day, none, 1);
        ok(Slots.has(both, 1), "lượt trống vẫn tính là đã chạy"); eq(0, Slots.last(both), "widget vẫn hiện lượt có tin"); eq(12, both.getJSONArray("items").length(), "tin sáng còn nguyên");
        try { Maker.rank(pool, new JSONObject("{\"x\":1}")); ok(false, "phải báo sai dạng"); } catch (IOException e) { ok(e.getMessage().contains("không đúng dạng"), "sai dạng"); }
        // Từ khóa đưa tin hợp lên trước
        News.Topic cs = null, ai = null; for (News.Topic t : News.TOPICS) { if (t.id.equals("cs")) cs = t; if (t.id.equals("ai")) ai = t; }
        List<List<Text.Item>> feeds = new ArrayList<>();
        for (News.Feed x : cs.feeds) feeds.add(new ArrayList<>());
        for (String x : new String[]{"Hội nghị tổng kết cuối năm", "Khánh thành cầu mới", "Đề xuất tăng mức giảm trừ gia cảnh"}) { Text.Item i = new Text.Item(); i.title = x; i.link = "https://a.vn/" + x.hashCode() + ".html"; feeds.get(0).add(i); }
        eq("Đề xuất tăng mức giảm trừ gia cảnh", News.pick(cs, feeds, new HashSet<>(), NOW, 0, 40).get(0).title, "chính sách lên đầu");
        ok(ai.hot.matcher("Công cụ AI mới").find() && !ai.hot.matcher("Không biết ai đúng").find(), "phân biệt AI và ai");
    }
    static void fallback() throws Exception {
        String quota = "{\"error\":{\"message\":\"Quota exceeded\"}}";
        Fake f = new Fake().say("gemini", 429, quota);
        eq("Claude", make(f, new HashSet<>(), "gemini", "claude", "openai").getString("ai"), "Gemini hết lượt thì sang Claude"); eq(0, f.paused, "không phải chờ");
        f = new Fake().say("gemini", 400, "{\"error\":{\"message\":\"API key not valid.\"}}").say("claude", 401, "{}");
        eq("ChatGPT", make(f, new HashSet<>(), "gemini", "claude", "openai").getString("ai"), "sai khóa thì sang hãng kế"); eq("[gemini, claude, openai]", f.calls.subList(0, 3).toString(), "sai khóa không thử model khác");
        f = new Fake().say("gemini", 404, "{}").say("gemini", 200, Fake.wrap("gemini", "{\"tc\":[]}"));
        new Ai(f, keys("gemini")).ask("x"); eq(2, f.calls.size(), "model cũ thì thử model kế");
        f = new Fake().say("gemini", 429, quota);
        try { new Ai(f, keys("gemini")).ask("x"); ok(false, "phải lỗi"); } catch (IOException e) { ok(e.getMessage().startsWith("Gemini: hết lượt gọi (429)\nNhập thêm khóa"), e.getMessage()); }
        eq(2, f.paused, "chờ hai lần rồi thử lại"); eq(12, f.calls.size(), "ba vòng, bốn model");
        // Hai model đầu bận, model thứ ba chạy: lần gọi sau vào thẳng model đang chạy được
        String busy = "{\"error\":{\"message\":\"high demand\"}}", good = Fake.wrap("gemini", "{\"ok\":1}");
        f = new Fake().say("gemini", 503, busy).say("gemini", 503, busy).say("gemini", 200, good);
        List<String> log = Collections.synchronizedList(new ArrayList<>()); Trace.sink = log::add;
        Ai mem = new Ai(f, keys("gemini")); mem.ask("x"); eq(3, f.calls.size(), "model thứ ba trả lời"); mem.ask("x"); eq(4, f.calls.size(), "lần sau gọi một phát ăn ngay");
        ok(log.get(log.size() - 1).startsWith("AI gemini-3.5-flash-lite: xong"), "đúng model"); eq(2, mem.tired.size(), "nhớ hai model bận");
        Ai next = new Ai(f, keys("gemini")); next.tired.putAll(mem.tired); next.ask("x"); ok(log.get(log.size() - 1).startsWith("AI gemini-3.5-flash-lite: xong"), "lần chạy sau vẫn nhớ");
        next.tired.replaceAll((k, v) -> 1L); next.ask("x"); ok(log.get(log.size() - 1).startsWith("AI gemini-3.8-flash: xong"), "hết hạn thì thử lại model tốt nhất"); ok(!next.tired.containsKey("gemini-3.8-flash"), "chạy được thì bỏ dấu bận");
        Trace.sink = null;
        // Một nửa phần tóm tắt lỗi: vẫn có đủ tin, nửa lỗi dùng mô tả của báo
        f = new Fake() { @Override public Reply post(String u, Map<String, String> h, String body) { return body.contains("=== id: tc1 ") ? new Reply(503, "{}") : super.post(u, h, body); } };
        JSONArray half = make(f, new HashSet<>(), "gemini").getJSONArray("items"); int raw = 0; for (int i = 0; i < half.length(); i++) if (half.getJSONObject(i).getBoolean("raw")) raw++;
        eq(12, half.length(), "không bỏ cả lượt"); eq(6, raw, "nửa chưa tóm tắt"); ok(half.getJSONObject(0).getString("what").startsWith("Mô tả"), "dùng mô tả của báo");
        f = new Fake() { @Override public Reply post(String u, Map<String, String> h, String body) { return body.contains("=== id: ") ? new Reply(503, "{}") : super.post(u, h, body); } };
        try { make(f, new HashSet<>(), "gemini"); ok(false, "phải lỗi"); } catch (IOException e) { ok(e.getMessage().contains("503"), "lỗi cả hai nửa thì báo"); }
        f = new Fake().say("gemini", 404, "{}"); Ai two = new Ai(f, keys("gemini", "claude")); f.say("claude", 200, Fake.wrap("claude", "{}"));
        two.ask("x"); two.ask("x"); eq(6, f.calls.size(), "lượt sau bỏ qua model đã hỏng");
        f = new Fake().say("claude", 200, "<html>");
        try { new Ai(f, keys("claude")).ask("x"); ok(false, "phải lỗi"); } catch (IOException e) { ok(e.getMessage().contains("không đúng dạng"), e.getMessage()); }
        try { new Ai(new Fake(), new HashMap<>()).ask("x"); ok(false, "phải lỗi"); } catch (IOException e) { ok(e.getMessage().contains("Chưa có khóa"), e.getMessage()); }
    }
    static void past() throws Exception {
        java.time.LocalDate d = java.time.LocalDate.of(2026, 12, 28);
        Set<String> seen = new HashSet<>(Collections.singleton("https://vnexpress.net/bai-1-10010051.html"));
        JSONObject x = new Maker(new Fake(), new Ai(new Fake(), keys("gemini")), s -> { }).past(d, "", seen, NOW, new ArrayList<>());
        eq("2026-12-28", x.getString("date"), "ngày"); JSONArray a = x.getJSONArray("items"); eq(12, a.length(), "đủ 12 tin ngày cũ");
        for (int i = 0; i < 12; i++) {
            JSONObject o = a.getJSONObject(i);
            ok(!o.getString("url").contains("/bai-0-"), "bỏ bài khác ngày"); ok(!seen.contains(o.getString("url")), "không lặp tin");
            eq("VnExpress", o.getString("source"), "nguồn"); eq(Instant.parse("2026-12-28T09:15:00+07:00").toEpochMilli(), o.getLong("time"), "giờ đăng"); ok(o.getBoolean("full"), "đọc đủ bài");
        }
        // Trang ngày hỏng, RSS còn giữ tin của ngày đó
        for (int k = 0; k < 2; k++) {
            Fake r = new Fake(); r.noArchive = k == 0; r.home = k == 1;
            JSONObject y = new Maker(r, new Ai(r, keys("gemini")), s -> { }).past(java.time.LocalDate.of(2026, 12, 30), "", new HashSet<>(), NOW, new ArrayList<>());
            eq(12, y.getJSONArray("items").length(), "lấy bù từ RSS"); eq(3, r.calls.size(), "đủ tin thì không gọi thêm AI");
        }
        // Trang ngày và RSS đều hỏng, còn danh sách bài của Tuổi Trẻ, Thanh Niên
        Fake g = new Fake(); g.noFeeds = true; g.maps = true;
        JSONArray z = new Maker(g, new Ai(g, keys("gemini")), s -> { }).past(d, "", new HashSet<>(), NOW, new ArrayList<>()).getJSONArray("items");
        eq(12, z.length(), "lấy bù từ danh sách bài"); eq(4, g.calls.size(), "thêm một lượt AI để chia mảng");
        Set<String> zu = new HashSet<>();
        for (int i = 0; i < 12; i++) { JSONObject o = z.getJSONObject(i); zu.add(o.getString("url")); ok(o.getString("url").contains("261228"), "đúng ngày"); ok(o.getBoolean("full") || o.getString("id").equals("tc1"), "đọc được bài"); }
        eq(12, zu.size(), "không trùng"); ok(g.prompts.get(2).contains("Tựa có dấu & đủ") && g.prompts.get(2).contains("Mô tả có dấu"), "lấy tiêu đề có dấu từ bài gốc");
        for (Object[] q : new Object[][]{{1, "1-5"}, {5, "1-5"}, {6, "6-10"}, {25, "21-25"}, {26, "26-31"}, {31, "26-31"}}) ok(News.sitemapUrl(true, java.time.LocalDate.of(2026, 12, (int) q[0])).endsWith("2026-12-" + q[1] + ".xml"), "file ngày " + q[0]);
        ok(News.sitemapUrl(false, java.time.LocalDate.of(2026, 2, 27)).endsWith("2026-2-26-28.xml"), "tháng 2");
        Fake f = new Fake(); f.noFeeds = true;
        try { new Maker(f, new Ai(f, keys("gemini")), s -> { }).past(d, "", seen, NOW, new ArrayList<>()); ok(false, "phải báo"); } catch (IOException e) { ok(e.getMessage().contains("ngày này"), "lời báo ngày cũ"); }
        for (String s : new String[]{"\"datePublished\": \"2026-12-28T09:15:00+0700\"", "<meta itemprop=\"datePublished\" content=\"2026-12-28T09:15:00+07:00\"", "<meta property=\"article:published_time\" content=\"2026-12-28T09:15+07:00\""})
            eq(Instant.parse("2026-12-28T09:15:00+07:00").toEpochMilli(), Text.published(s), "giờ trong trang: " + s);
        eq(0L, Text.published("<html>"), "trang không ghi giờ");
    }
    static void slots() throws Exception {
        int[] at = Slots.DEFAULT;
        int[][] c = {{0, -1}, {419, -1}, {420, 0}, {719, 0}, {720, 1}, {1019, 1}, {1020, 2}, {1439, 2}};
        for (int[] x : c) eq(x[1], Slots.current(at, x[0]), "lượt lúc phút " + x[0]);
        java.time.LocalDateTime d = java.time.LocalDateTime.of(2026, 12, 31, 7, 0);
        eq("2026-12-31T07:00", Slots.next(at, d.minusSeconds(1)).toString(), "trước 7 giờ"); eq("2026-12-31T12:00", Slots.next(at, d).toString(), "đúng 7 giờ"); eq("2026-12-31T17:00", Slots.next(at, d.withHour(12)).toString(), "đúng 12 giờ"); eq("2027-01-01T07:00", Slots.next(at, d.withHour(17)).toString(), "sau lượt chiều");
        // Tờ làm từ bản cũ, đã đọc một tin, rồi thêm lượt trưa
        JSONObject day = make(new Fake(), new HashSet<>(), "gemini");
        ok(!day.has("turns"), "bản cũ không ghi lượt"); day.getJSONArray("items").getJSONObject(0).put("read", true);
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 12; i++) seen.add(day.getJSONArray("items").getJSONObject(i).getString("url"));
        Fake f = new Fake();
        JSONObject noon = new Maker(f, new Ai(f, keys("claude")), s -> { }).make("2026-12-30", "", seen, NOW + 5 * 3600000L, day);
        ok(f.prompts.get(0).contains("Đã đưa hôm nay") && f.prompts.get(0).contains("Tựa tc3"), "nhắc AI không chọn lại");
        JSONObject both = Slots.merge(day, noon, 1);
        eq(24, both.getJSONArray("items").length(), "thêm chứ không ghi đè"); eq(12, Slots.items(both, 0).length(), "lượt sáng còn nguyên"); eq(12, Slots.items(both, 1).length(), "lượt trưa"); eq(1, Slots.last(both), "lượt mới nhất");
        ok(both.getJSONArray("items").getJSONObject(0).getBoolean("read"), "giữ dấu đã đọc"); eq(2, both.getJSONArray("turns").length(), "ghi hai lượt"); eq("Gemini", both.getJSONArray("turns").getJSONObject(0).getString("ai"), "AI lượt sáng"); eq("Claude", both.getJSONArray("turns").getJSONObject(1).getString("ai"), "AI lượt trưa");
        Set<String> ids = new HashSet<>(), urls = new HashSet<>();
        for (int i = 0; i < 24; i++) { JSONObject x = both.getJSONArray("items").getJSONObject(i); ids.add(x.getString("id")); urls.add(x.getString("url")); ok(x.getString("id").matches("[a-z]{2}\\d{1,3}"), "mã tin"); }
        eq(24, ids.size(), "mã không trùng"); eq(24, urls.size(), "tin không trùng");
        ok(Slots.has(both, 1) && !Slots.has(both, 2) && !Slots.has(null, 0), "có lượt nào");
        JSONObject first = Slots.merge(null, make(new Fake(), new HashSet<>(), "gemini"), 2);
        eq(2, Slots.last(first), "bỏ lỡ sáng và trưa"); eq(1, first.getJSONArray("turns").length(), "chỉ lượt chiều");
    }
    static void tell() { String b = "Gemini: máy chủ đang bận (503)"; StringBuilder s = new StringBuilder(); for (int i = 1; i <= 6; i++) if (Slots.tellFail(i, 6, b)) s.append(i); eq("26", s.toString(), "báo lỗi hai lần là cùng"); ok(Slots.tellFail(1, 6, "Gemini: khóa API không dùng được (401)"), "lỗi khóa báo ngay"); }
    static JSONObject at(JSONObject day, int i) throws Exception { return day.getJSONArray("items").getJSONObject(i); }
    /** Lấy lại tin theo mô tả mới. */
    static void again() throws Exception {
        long H = 3600000L;
        JSONObject day = Slots.merge(null, make(new Fake(), new HashSet<>(), "gemini"), 0);
        eq("kỹ sư", day.getJSONArray("turns").getJSONObject(0).getString("about"), "nhớ mô tả đã dùng");
        Set<String> seen = new HashSet<>(); for (int i = 0; i < 12; i++) seen.add(at(day, i).getString("url"));
        day = Slots.merge(day, new Maker(new Fake(), new Ai(new Fake(), keys("gemini")), s -> { }).make("2026-12-30", "", seen, NOW + 5 * H, day), 1);
        at(day, 0).put("read", true); at(day, 1).put("read", true).put("bad", true); // sáng: đọc một tin, loại một tin
        String keep = at(day, 0).getString("url"), drop = at(day, 1).getString("url"), morning = day.getJSONArray("turns").getJSONObject(0).toString();
        for (int i = 0; i < 24; i++) seen.add(at(day, i).getString("url"));
        Set<String> gone = Slots.leaving(day, 0); eq(11, gone.size(), "giữ tin đã đọc, bỏ tin bị loại"); ok(gone.contains(drop) && !gone.contains(keep), "đúng tin");
        seen.removeAll(gone); seen.add(drop);
        Fake f = new Fake(); Maker m = new Maker(f, new Ai(f, keys("claude")), s -> { }); m.bad = Arrays.asList("Tin tôi không thích");
        JSONObject fresh = m.redo("có con nhỏ", seen, NOW + 15 * H, day, 0);
        String ask = f.prompts.get(0);
        ok(ask.contains("có con nhỏ") && ask.contains("Người đọc đã loại") && ask.contains("Tin tôi không thích"), "AI biết mô tả mới và tin bị loại");
        for (int i = 0; i < fresh.getJSONArray("items").length(); i++) { ok(at(fresh, i).getLong("time") <= NOW, "lượt sáng không lẫn tin buổi trưa"); ok(!at(fresh, i).getString("url").equals(drop) && !seen.contains(at(fresh, i).getString("url")), "không lấy lại tin bị loại hay tin lượt khác"); }
        int n = fresh.getJSONArray("items").length(); ok(n > 0, "có tin");
        JSONObject x = Slots.replace(new JSONObject(day.toString()), fresh, 0);
        eq(12, Slots.items(x, 1).length(), "lượt trưa còn nguyên"); eq(n + 1, Slots.items(x, 0).length(), "tin đã đọc cộng tin chọn lại"); eq(1, x.getInt("rev"), "số lần sửa");
        Set<String> ids = new HashSet<>(), urls = new HashSet<>(); int isNew = 0;
        for (int i = 0; i < x.getJSONArray("items").length(); i++) { JSONObject o = at(x, i); ids.add(o.getString("id")); urls.add(o.getString("url")); if (o.optBoolean("fresh")) { isNew++; ok(!gone.contains(o.getString("url")), "nhãn Mới chỉ cho tin chưa từng có"); } ok(o.getString("id").matches("[a-z]{2}\\d{1,3}"), "mã tin"); }
        eq(n + 13, ids.size(), "mã không trùng"); eq(n + 13, urls.size(), "tin không trùng"); ok(urls.contains(keep) && !urls.contains(drop), "giữ đúng tin");
        eq(2, x.getJSONArray("turns").length(), "vẫn hai lượt");
        for (int i = 0; i < 2; i++) { JSONObject t = x.getJSONArray("turns").getJSONObject(i); if (t.getInt("turn") == 0) { eq(NOW, t.getLong("made"), "giữ giờ gốc"); eq("có con nhỏ", t.getString("about"), "mô tả mới"); eq(isNew, t.getJSONObject("redo").getInt("added"), "đếm tin mới"); eq(n + 1 - isNew, t.getJSONObject("redo").getInt("kept"), "đếm tin cũ"); } }
        ok(!morning.contains("redo"), "bản trước không có dấu lấy lại");
        // Chọn lại lần nữa vẫn không trùng mã
        JSONObject two = Slots.replace(new JSONObject(x.toString()), new JSONObject(fresh.toString()), 0); eq(2, two.getInt("rev"), "lần hai"); eq(n + 13, two.getJSONArray("items").length(), "không phình ra");
        // Ngày cũ: gộp cả ngày về một lượt
        JSONObject whole = Slots.replace(new JSONObject(day.toString()), new JSONObject(fresh.toString()), -1);
        eq(1, whole.getJSONArray("turns").length(), "một lượt"); eq(n + 1, Slots.items(whole, 0).length(), "cả ngày một danh sách"); eq(0, Slots.last(whole), "không còn lượt trưa");
        // Tờ từ bản cũ không ghi lượt
        JSONObject plain = make(new Fake(), new HashSet<>(), "gemini"); eq(1, Slots.replace(plain, new JSONObject(fresh.toString()), 0).getJSONArray("turns").length(), "tờ bản cũ");
        // Không có tin hợp thì báo và giữ nguyên
        try { Maker.some(new JSONObject("{\"items\":[]}")); ok(false, "phải báo"); } catch (IOException e) { ok(e.getMessage().contains("giữ nguyên"), "lời báo"); }
    }
    static void trace() throws Exception {
        List<String> l = Collections.synchronizedList(new ArrayList<>());
        Trace.sink = l::add;
        make(new Fake().say("gemini", 401, "{\"error\":{\"message\":\"Incorrect API key provided: sk-abc12***xyz AIzaSyD_1234567\"}}"), new HashSet<>(), "gemini", "claude");
        Trace.sink = null;
        String all = String.join("\n", l);
        ok(all.contains("RSS VnExpress") && all.contains("AI claude-haiku-5-5: xong") && all.contains("Bài tc3"), "nhật ký đủ bước");
        ok(!all.contains("sk-abc") && !all.contains("AIza") && !all.contains("khoa-"), "nhật ký không lộ khóa");
        for (String s : l) ok(!s.contains("\n") && s.length() < 600, "mỗi việc một dòng");
    }
    public static void main(String[] a) throws Exception { text(); whole(); strict(); fallback(); past(); slots(); tell(); again(); trace(); System.out.println("Phần lõi: đạt"); }
}
