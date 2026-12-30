package vn.vibecity.tinsang;

import java.io.IOException;
import java.util.Map;

/** Đường ra mạng, tách riêng để kiểm tra phần lõi mà không cần mạng thật. */
interface Net {
    final class Reply {
        final int code; final String body;
        Reply(int code, String body) { this.code = code; this.body = body; }
    }
    String get(String url, int max) throws IOException;
    Reply post(String url, Map<String, String> headers, String body) throws IOException;
    void pause(long ms) throws IOException;
}
