package ua.kpi.shell.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.Test;

public class FramesTest {
    @Test
    public void writesLengthPrefixAndReadsBack() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Frames.write(out, Map.of("command", "ListDrives", "id", 7L));
        byte[] bytes = out.toByteArray();
        int len = ((bytes[0] & 0xFF) << 24) | ((bytes[1] & 0xFF) << 16) | ((bytes[2] & 0xFF) << 8) | (bytes[3] & 0xFF);
        assertEquals(bytes.length - 4, len);
        Map<String, Object> back = Frames.read(new ByteArrayInputStream(bytes));
        assertEquals("ListDrives", back.get("command"));
    }

    @Test
    public void readsSeveralFramesFromOneStream() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Frames.write(out, Map.of("n", 1L));
        Frames.write(out, Map.of("n", 2L));
        ByteArrayInputStream in = new ByteArrayInputStream(out.toByteArray());
        assertEquals(1L, ((Number) Frames.read(in).get("n")).longValue());
        assertEquals(2L, ((Number) Frames.read(in).get("n")).longValue());
        assertNull(Frames.read(in));
    }

    @Test
    public void supportsCyrillicBody() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Frames.write(out, Map.of("path", "C:\\Користувачі\\Документи"));
        assertEquals("C:\\Користувачі\\Документи", Frames.read(new ByteArrayInputStream(out.toByteArray())).get("path"));
    }

    @Test
    public void returnsNullOnClosedStream() throws IOException {
        assertNull(Frames.read(new ByteArrayInputStream(new byte[0])));
    }

    @Test(expected = IOException.class)
    public void rejectsTooLargeDeclaredLength() throws IOException {
        byte[] header = {0x7F, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF};
        Frames.read(new ByteArrayInputStream(header));
    }

    @Test(expected = IOException.class)
    public void rejectsNegativeLength() throws IOException {
        byte[] header = {(byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF};
        Frames.read(new ByteArrayInputStream(header));
    }

    @Test(expected = IOException.class)
    public void failsOnTruncatedBody() throws IOException {
        byte[] body = "{\"a\":1}".getBytes(StandardCharsets.UTF_8);
        byte[] data = new byte[4 + 3];
        data[3] = (byte) body.length;
        System.arraycopy(body, 0, data, 4, 3);
        Frames.read(new ByteArrayInputStream(data));
    }
}
