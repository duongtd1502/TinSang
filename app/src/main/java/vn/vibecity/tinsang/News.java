package vn.vibecity.tinsang;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Mảng tin, nguồn RSS và cách lọc tin trước khi đưa cho AI. */
final class News {
    static final int PER_TOPIC = 3;
    static final class Feed { final String source, url; Feed(String s, String u) { source = s; url = u; } }
    static final class Topic {
        final String id, name; final int color, hours; final int[] archive; final Pattern hot; final Feed[] feeds;
        /**
         * @param color 0 đỏ, 1 xanh dương, 2 tím, 3 xanh lá
         * @param archive mã chuyên mục của VnExpress, để lấy tin ngày cũ
         * @param hot từ khóa gợi ý: tin khớp được đưa lên trước khi gửi cho AI chọn
         */
        Topic(String id, String name, int color, int hours, int[] archive, String hot, Feed... feeds) {
            this.id = id; this.name = name; this.color = color; this.hours = hours; this.archive = archive; this.feeds = feeds;
            this.hot = Pattern.compile(hot, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        }
        String tone() { return new String[]{"vn", "tg", "cn", "bd"}[color]; }
    }
    static final class Candidate { String id, topic, title, desc, url, source, body = ""; long time; boolean united, guess; }

    /** Muốn thêm hay bớt nguồn thì sửa ở đây; tiêu chí chọn tin nằm ở Maker.choosePrompt. */
    static final Topic[] TOPICS = {
        new Topic("tc", "Tài chính cá nhân", 1, 36, new int[]{1003159},
            "lãi suất|tiết kiệm|gửi tiền|tiền gửi|vay|tín dụng|vàng|tỷ giá|usd|chứng khoán|cổ phiếu|vn-index|chứng chỉ quỹ|trái phiếu|bảo hiểm|thuế|lương|thưởng|chung cư|giá nhà|chi tiêu|tài khoản|lừa đảo|xăng|giá điện|đầu tư cá nhân",
            new Feed("VnExpress", "https://vnexpress.net/rss/kinh-doanh.rss"),
            new Feed("Tuổi Trẻ", "https://tuoitre.vn/kinh-doanh.rss"),
            new Feed("Thanh Niên", "https://thanhnien.vn/rss/kinh-te/ngan-hang.rss"),
            new Feed("Thanh Niên", "https://thanhnien.vn/rss/kinh-te/lam-giau.rss"),
            new Feed("Thanh Niên", "https://thanhnien.vn/rss/kinh-te.rss")),
        new Topic("ai", "AI", 2, 72, new int[]{1006219},
            "(?-i:\\bAI\\b)|trí tuệ nhân tạo|chatgpt|openai|gemini|claude|anthropic|copilot|deepseek|chatbot|nvidia|deepfake",
            new Feed("VnExpress", "https://vnexpress.net/rss/khoa-hoc-cong-nghe.rss"),
            new Feed("Tuổi Trẻ", "https://tuoitre.vn/nhip-song-so.rss"),
            new Feed("Thanh Niên", "https://thanhnien.vn/rss/cong-nghe.rss"),
            new Feed("TechCrunch", "https://techcrunch.com/category/artificial-intelligence/feed/")),
        new Topic("cs", "Chính sách", 0, 48, new int[]{1001005, 1001007},
            "nghị định|thông tư|nghị quyết|luật|đề xuất|quy định|chính sách|có hiệu lực|từ 1/|từ ngày|bắt buộc|xử phạt|mức phạt|lương|bảo hiểm|bhxh|bhyt|thuế|trợ cấp|hỗ trợ|vneid|căn cước|bằng lái|giấy phép lái xe|đăng kiểm|học phí|viện phí|nghỉ tết|nghỉ lễ|giá điện|giảm trừ|lệ phí|hộ kinh doanh|sổ đỏ|nhà ở xã hội",
            new Feed("VnExpress", "https://vnexpress.net/rss/thoi-su.rss"),
            new Feed("Tuổi Trẻ", "https://tuoitre.vn/thoi-su.rss"),
            new Feed("Thanh Niên", "https://thanhnien.vn/rss/thoi-su.rss"),
            new Feed("Thanh Niên", "https://thanhnien.vn/rss/kinh-te/chinh-sach-phat-trien.rss"),
            new Feed("VnExpress", "https://vnexpress.net/rss/phap-luat.rss"),
            new Feed("Tuổi Trẻ", "https://tuoitre.vn/phap-luat.rss")),
        new Topic("bd", "Bóng đá", 3, 36, new int[]{1002565},
            "v-league|v\\.league|tuyển việt nam|u17|u20|u22|u23|hlv kim|ngoại hạng|premier league|\\bman |arsenal|chelsea|liverpool|tottenham|newcastle|aston villa|everton|fulham|hà nội fc|công an hà nội|nam định|hagl|thể công",
            new Feed("Thanh Niên", "https://thanhnien.vn/rss/the-thao/bong-da-viet-nam.rss"),
            new Feed("Thanh Niên", "https://thanhnien.vn/rss/the-thao/bong-da-quoc-te.rss"),
            new Feed("VnExpress", "https://vnexpress.net/rss/the-thao.rss"),
            new Feed("Tuổi Trẻ", "https://tuoitre.vn/the-thao.rss")),
    };
    /** Các mảng cũ, chỉ để hiện lại những tờ đã lưu trước bản 1.8. */
    static final Topic[] OLD = {
        new Topic("vn", "Việt Nam", 0, 0, new int[0], ""), new Topic("tg", "Thế giới", 1, 0, new int[0], ""), new Topic("cn", "Công nghệ, AI", 2, 0, new int[0], ""),
    };
    static final List<Topic> ALL = new ArrayList<>();
    static { ALL.addAll(java.util.Arrays.asList(TOPICS)); ALL.addAll(TOPICS.length - 1, java.util.Arrays.asList(OLD)); } // mảng cũ đứng trước Bóng đá, đúng thứ tự của tờ cũ
    static final Pattern UNITED = Pattern.compile("\\bM\\.?U\\b|(?i:\\bman(?:chester)?\\.? ?(?:united|utd)\\b|quỷ đỏ|old trafford|red devils)");

    /** Trang liệt kê mọi bài của một chuyên mục trong đúng một ngày. RSS chỉ giữ vài ngày nên không dùng cho ngày cũ. */
    static String archiveUrl(int id, java.time.LocalDate d) {
        long from = d.atStartOfDay(Text.VN).toEpochSecond();
        return "https://vnexpress.net/category/day/cateid/" + id + "/fromdate/" + from + "/todate/" + (from + 86399) + "/allcate/" + id;
    }

    /** Danh sách bài của Tuổi Trẻ và Thanh Niên, mỗi file gồm 5 ngày. */
    static String sitemapUrl(boolean tuoiTre, java.time.LocalDate d) {
        int a = Math.min(26, (d.getDayOfMonth() - 1) / 5 * 5 + 1), b = a == 26 ? d.lengthOfMonth() : a + 4;
        return (tuoiTre ? "https://tuoitre.vn/StaticSitemaps" : "https://thanhnien.vn/sitemaps") + "/sitemaps-" + d.getYear() + "-" + d.getMonthValue() + "-" + a + "-" + b + ".xml";
    }

    private static int weight(Topic t, Candidate c) { return c.united ? 2 : t.hot.matcher(c.title + " " + c.desc).find() ? 1 : 0; }

    static String norm(String s) { return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim(); }

    /** Xen kẽ các báo để không báo nào lấn át, rồi đưa tin khớp từ khóa lên trước; Man United đứng đầu mảng bóng đá. */
    static List<Candidate> pick(Topic t, List<List<Text.Item>> feeds, Set<String> seen, long now, long since, int max) {
        List<String> names = new ArrayList<>();
        for (Feed f : t.feeds) names.add(f.source);
        return pick(t, feeds, names, seen, now, since, max);
    }
    static List<Candidate> pick(Topic t, List<List<Text.Item>> feeds, List<String> names, Set<String> seen, long now, long since, int max) {
        List<Candidate> all = new ArrayList<>();
        Set<String> titles = new HashSet<>(), urls = new HashSet<>(seen);
        for (int row = 0, left = 1; left > 0; row++) {
            left = 0;
            for (int f = 0; f < feeds.size(); f++) {
                if (row >= feeds.get(f).size()) continue;
                left++;
                Text.Item i = feeds.get(f).get(row);
                if (i.time > 0 && (now - i.time > t.hours * 3600000L || i.time < since)) continue;
                String url = i.link.replaceAll("[?#].*$", "");
                if (urls.contains(url) || !titles.add(norm(i.title))) continue;
                urls.add(url);
                Candidate c = new Candidate();
                c.topic = t.id; c.title = i.title; c.desc = i.desc; c.url = url; c.source = names.get(f); c.time = i.time;
                c.united = t.id.equals("bd") && UNITED.matcher(i.title + " " + i.desc).find();
                all.add(c);
            }
        }
        all.sort((a, b) -> Integer.compare(weight(t, b), weight(t, a)));
        List<Candidate> out = new ArrayList<>(all.subList(0, Math.min(max, all.size())));
        for (int i = 0; i < out.size(); i++) out.get(i).id = t.id + (i + 1);
        return out;
    }
}
