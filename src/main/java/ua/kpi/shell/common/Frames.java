package ua.kpi.shell.common;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Кадрування повідомлень: 4 байти довжини (big-endian) + JSON у UTF-8.
 */
public final class Frames {
    public static final int MAX_FRAME = 32 * 1024 * 1024;

    private Frames() {
    }

    public static void write(OutputStream out, Map<String, Object> message) throws IOException {
        byte[] body = Json.write(message).getBytes(StandardCharsets.UTF_8);
        if (body.length > MAX_FRAME) {
            throw new IOException("Повідомлення завелике: " + body.length + " байт");
        }
        DataOutputStream d = new DataOutputStream(out);
        d.writeInt(body.length);
        d.write(body);
        d.flush();
    }

    /** Повертає null, якщо з'єднання закрито на межі кадру. */
    public static Map<String, Object> read(InputStream in) throws IOException {
        DataInputStream d = new DataInputStream(in);
        int len;
        try {
            len = d.readInt();
        } catch (EOFException e) {
            return null;
        }
        if (len < 0 || len > MAX_FRAME) {
            throw new IOException("Недопустима довжина кадру: " + len);
        }
        byte[] body = new byte[len];
        d.readFully(body);
        return Json.parseObject(new String(body, StandardCharsets.UTF_8));
    }
}
