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
        final String id, name; final int hours, archive; final Feed[] feeds;
        /** @param archive mã chuyên mục của VnExpress, để lấy tin ngày cũ */
        Topic(String id, String name, int hours, int archive, Feed... feeds) { this.archive = archive; this.id = id; this.name = name; this.hours = hours; this.feeds = feeds; }
    }
    static final class Candidate { String id, topic, title, desc, url, source, body = ""; long time; boolean united, guess; }

    /** Muốn thêm hay bớt nguồn thì sửa ở đây. */
    static final Topic[] TOPICS = {
        new Topic("vn", "Việt Nam", 30, 1001005,
            new Feed("VnExpress", "https://vnexpress.net/rss/thoi-su.rss"),
            new Feed("Tuổi Trẻ", "https://tuoitre.vn/thoi-su.rss"),
            new Feed("Thanh Niên", "https://thanhnien.vn/rss/thoi-su.rss")),
        new Topic("tg", "Thế giới", 30, 1001002,
            new Feed("VnExpress", "https://vnexpress.net/rss/the-gioi.rss"),
            new Feed("Tuổi Trẻ", "https://tuoitre.vn/the-gioi.rss"),
            new Feed("Thanh Niên", "https://thanhnien.vn/rss/the-gioi.rss")),
        new Topic("cn", "Công nghệ, AI", 72, 1006219,
            new Feed("VnExpress", "https://vnexpress.net/rss/khoa-hoc-cong-nghe.rss"),
            new Feed("Tuổi Trẻ", "https://tuoitre.vn/nhip-song-so.rss"),
            new Feed("Thanh Niên", "https://thanhnien.vn/rss/cong-nghe.rss"),
            new Feed("TechCrunch", "https://techcrunch.com/category/artificial-intelligence/feed/")),
        new Topic("bd", "Bóng đá", 36, 1002565,
            new Feed("Thanh Niên", "https://thanhnien.vn/rss/the-thao.rss"),
            new Feed("VnExpress", "https://vnexpress.net/rss/the-thao.rss"),
            new Feed("Tuổi Trẻ", "https://tuoitre.vn/the-thao.rss")),
    };
    static final Pattern UNITED = Pattern.compile("\\bM\\.?U\\b|(?i:\\bman(?:chester)?\\.? ?(?:united|utd)\\b|quỷ đỏ|old trafford|red devils)");

    /** Trang liệt kê mọi bài của một chuyên mục trong đúng một ngày. RSS chỉ giữ vài ngày nên không dùng cho ngày cũ. */
    static String archiveUrl(Topic t, java.time.LocalDate d) {
        long from = d.atStartOfDay(Text.VN).toEpochSecond();
        return "https://vnexpress.net/category/day/cateid/" + t.archive + "/fromdate/" + from + "/todate/" + (from + 86399) + "/allcate/" + t.archive;
    }

    /** Danh sách bài của Tuổi Trẻ và Thanh Niên, mỗi file gồm 5 ngày. */
    static String sitemapUrl(boolean tuoiTre, java.time.LocalDate d) {
        int a = Math.min(26, (d.getDayOfMonth() - 1) / 5 * 5 + 1), b = a == 26 ? d.lengthOfMonth() : a + 4;
        return (tuoiTre ? "https://tuoitre.vn/StaticSitemaps" : "https://thanhnien.vn/sitemaps") + "/sitemaps-" + d.getYear() + "-" + d.getMonthValue() + "-" + a + "-" + b + ".xml";
    }

    static String norm(String s) { return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim(); }

    /** Xen kẽ các báo để không báo nào lấn át; riêng bóng đá đưa tin Man United lên đầu. */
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
        if (t.id.equals("bd")) all.sort((a, b) -> Boolean.compare(b.united, a.united));
        List<Candidate> out = new ArrayList<>(all.subList(0, Math.min(max, all.size())));
        for (int i = 0; i < out.size(); i++) out.get(i).id = t.id + (i + 1);
        return out;
    }
}
