package vn.vibecity.tinsang;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** Nhật ký nằm trong máy, giữ khoảng 40 KB gần nhất, không tự gửi đi đâu. */
final class Logs {
    private static final int MAX = 60000, KEEP = 40000;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd/MM HH:mm:ss");
    private static boolean hooked;
    private static File file(Context c) { return new File(c.getFilesDir(), "log.txt"); }

    static synchronized void start(Context any) {
        Context c = any.getApplicationContext();
        Trace.sink = s -> write(c, s);
        if (hooked) return;
        hooked = true;
        Thread.UncaughtExceptionHandler old = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            StringBuilder s = new StringBuilder("APP BỊ VĂNG: ").append(e);
            for (Throwable x = e; x != null; x = x.getCause()) for (int i = 0; i < Math.min(8, x.getStackTrace().length); i++) s.append(" < ").append(x.getStackTrace()[i]);
            Trace.add(s.toString());
            if (old != null) old.uncaughtException(t, e);
        });
    }
    private static synchronized void write(Context c, String s) {
        try {
            byte[] line = (LocalDateTime.now().format(TIME) + "  " + s + "\n").getBytes(StandardCharsets.UTF_8);
            if (file(c).length() > MAX) {
                String all = read(c);
                int cut = all.indexOf('\n', Math.max(0, all.length() - KEEP / 2)); // chữ Việt tốn khoảng 1,5 byte mỗi ký tự
                try (FileOutputStream o = new FileOutputStream(file(c))) { o.write(all.substring(cut + 1).getBytes(StandardCharsets.UTF_8)); }
            }
            try (FileOutputStream o = new FileOutputStream(file(c), true)) { o.write(line); }
        } catch (IOException e) { android.util.Log.w("TinSang", "Không ghi được nhật ký", e); }
    }
    static synchronized String read(Context c) {
        if (!file(c).isFile()) return "";
        try (InputStream in = new FileInputStream(file(c))) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[16384];
            for (int n; (n = in.read(b)) != -1; ) o.write(b, 0, n);
            return new String(o.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException e) { return ""; }
    }
    static synchronized void clear(Context c) { file(c).delete(); }
}
