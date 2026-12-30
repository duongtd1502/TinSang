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
        final String id, name, tag; final int hours; final Feed[] feeds;
        /** @param tag nhãn hai chữ cho widget */
        Topic(String id, String name, String tag, int hours, Feed... feeds) { this.id = id; this.name = name; this.tag = tag; this.hours = hours; this.feeds = feeds; }
    }
    static final class Candidate { String id, topic, title, desc, url, source, body = ""; long time; boolean united; }

    /** Muốn thêm hay bớt nguồn thì sửa ở đây. */
    static final Topic[] TOPICS = {
        new Topic("vn", "Việt Nam", "VN", 30,
            new Feed("VnExpress", "https://vnexpress.net/rss/thoi-su.rss"),
            new Feed("Tuổi Trẻ", "https://tuoitre.vn/thoi-su.rss"),
            new Feed("Thanh Niên", "https://thanhnien.vn/rss/thoi-su.rss")),
        new Topic("tg", "Thế giới", "TG", 30,
            new Feed("VnExpress", "https://vnexpress.net/rss/the-gioi.rss"),
            new Feed("Tuổi Trẻ", "https://tuoitre.vn/the-gioi.rss"),
            new Feed("Thanh Niên", "https://thanhnien.vn/rss/the-gioi.rss")),
        new Topic("cn", "Công nghệ, AI", "AI", 72,
            new Feed("VnExpress", "https://vnexpress.net/rss/khoa-hoc-cong-nghe.rss"),
            new Feed("Tuổi Trẻ", "https://tuoitre.vn/nhip-song-so.rss"),
            new Feed("Thanh Niên", "https://thanhnien.vn/rss/cong-nghe.rss"),
            new Feed("TechCrunch", "https://techcrunch.com/category/artificial-intelligence/feed/")),
        new Topic("bd", "Bóng đá", "BĐ", 36,
            new Feed("Thanh Niên", "https://thanhnien.vn/rss/the-thao.rss"),
            new Feed("VnExpress", "https://vnexpress.net/rss/the-thao.rss"),
            new Feed("Tuổi Trẻ", "https://tuoitre.vn/the-thao.rss")),
    };
    static final Pattern UNITED = Pattern.compile("\\bM\\.?U\\b|(?i:\\bman(?:chester)?\\.? ?(?:united|utd)\\b|quỷ đỏ|old trafford|red devils)");

    static String norm(String s) { return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim(); }

    /** Xen kẽ các báo để không báo nào lấn át; riêng bóng đá đưa tin Man United lên đầu. */
    static List<Candidate> pick(Topic t, List<List<Text.Item>> feeds, Set<String> seen, long now, int max) {
        List<Candidate> all = new ArrayList<>();
        Set<String> titles = new HashSet<>(), urls = new HashSet<>(seen);
        for (int row = 0, left = 1; left > 0; row++) {
            left = 0;
            for (int f = 0; f < feeds.size(); f++) {
                if (row >= feeds.get(f).size()) continue;
                left++;
                Text.Item i = feeds.get(f).get(row);
                if (i.time > 0 && now - i.time > t.hours * 3600000L) continue;
                String url = i.link.replaceAll("[?#].*$", "");
                if (urls.contains(url) || !titles.add(norm(i.title))) continue;
                urls.add(url);
                Candidate c = new Candidate();
                c.topic = t.id; c.title = i.title; c.desc = i.desc; c.url = url; c.source = t.feeds[f].source; c.time = i.time;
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
