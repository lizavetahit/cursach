package ua.kpi.shell.server.transport;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import ua.kpi.shell.common.Commands;
import ua.kpi.shell.common.Frames;

/** Перевіряє протокол «сирим» сокетом: автентифікація, відповіді, події, паралельні запити, скасування. */
public class ShellServerTest {
    private static final String TOKEN = "secret-token-123";

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();
    private ShellServer server;
    private Path root;
    private int port;
    private final List<Socket> sockets = new ArrayList<>();

    @Before
    public void setUp() throws Exception {
        root = tmp.newFolder("root").toPath();
        server = new ShellServer(new ServerConfig("127.0.0.1", 0, TOKEN, List.of(root), tmp.newFolder("data").toPath(), null, null));
        port = server.start();
    }

    @After
    public void tearDown() throws Exception {
        for (Socket s : sockets) {
            s.close();
        }
        server.stop();
    }

    private Socket connect() throws IOException {
        Socket s = new Socket("127.0.0.1", port);
        s.setSoTimeout(10_000);
        sockets.add(s);
        return s;
    }

    private static Map<String, Object> message(long id, String command, Map<String, Object> payload) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("command", command);
        m.put("payload", payload);
        return m;
    }

    private Socket login() throws IOException {
        Socket s = connect();
        Frames.write(s.getOutputStream(), message(1, Commands.HELLO, Map.of("token", TOKEN)));
        Map<String, Object> r = Frames.read(s.getInputStream());
        assertEquals(Boolean.TRUE, r.get("ok"));
        return s;
    }

    /** Читає кадри, доки не надійде відповідь на запит id; повертає всі кадри. */
    private List<Map<String, Object>> readUntilResponse(Socket s, long id) throws IOException {
        List<Map<String, Object>> all = new ArrayList<>();
        while (true) {
            Map<String, Object> m = Frames.read(s.getInputStream());
            all.add(m);
            if ("response".equals(m.get("type")) && ((Number) m.get("id")).longValue() == id) {
                return all;
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> error(Map<String, Object> response) {
        return (Map<String, Object>) response.get("error");
    }

    @Test
    public void wrongTokenIsRejectedWithAuthErrorAndConnectionClosed() throws Exception {
        Socket s = connect();
        Frames.write(s.getOutputStream(), message(1, Commands.HELLO, Map.of("token", "wrong")));
        Map<String, Object> r = Frames.read(s.getInputStream());
        assertEquals(Boolean.FALSE, r.get("ok"));
        assertEquals(Commands.ERR_AUTH, error(r).get("code"));
        assertNull(Frames.read(s.getInputStream()));
    }

    @Test
    public void listDirectoryRoundTrip() throws Exception {
        Files.writeString(root.resolve("a.txt"), "x");
        Socket s = login();
        Frames.write(s.getOutputStream(), message(2, Commands.LIST_DIRECTORY, Map.of("path", root.toString())));
        Map<String, Object> r = readUntilResponse(s, 2).get(0);
        assertEquals(Boolean.TRUE, r.get("ok"));
        assertEquals(1, ((List<?>) ((Map<?, ?>) r.get("payload")).get("entries")).size());
    }

    @Test
    public void errorsCarryCodeAndDoNotCloseConnection() throws Exception {
        Socket s = login();
        Frames.write(s.getOutputStream(), message(2, Commands.LIST_DIRECTORY, Map.of("path", tmp.getRoot().getAbsolutePath())));
        assertEquals(Commands.ERR_FORBIDDEN, error(readUntilResponse(s, 2).get(0)).get("code"));
        Frames.write(s.getOutputStream(), message(3, "Format", Map.of()));
        assertEquals(Commands.ERR_UNKNOWN_COMMAND, error(readUntilResponse(s, 3).get(0)).get("code"));
        Frames.write(s.getOutputStream(), message(4, Commands.LIST_DRIVES, Map.of()));
        assertEquals(Boolean.TRUE, readUntilResponse(s, 4).get(0).get("ok"));
    }

    @Test
    public void parallelRequestsAreAnsweredByTheirOwnIds() throws Exception {
        Files.writeString(root.resolve("a.txt"), "x");
        Socket s = login();
        for (int i = 10; i < 60; i++) {
            Frames.write(s.getOutputStream(), message(i, Commands.LIST_DIRECTORY, Map.of("path", root.toString())));
        }
        Set<Long> ids = new HashSet<>();
        for (int i = 10; i < 60; i++) {
            Map<String, Object> r = Frames.read(s.getInputStream());
            assertEquals(Boolean.TRUE, r.get("ok"));
            ids.add(((Number) r.get("id")).longValue());
        }
        assertEquals(50, ids.size());
    }

    @Test
    public void copyEmitsProgressEventsBeforeResponse() throws Exception {
        Files.writeString(root.resolve("a.txt"), "hello");
        Files.createDirectory(root.resolve("dst"));
        Socket s = login();
        Frames.write(s.getOutputStream(), message(5, Commands.COPY, Map.of("sources", List.of(root.resolve("a.txt").toString()),
                "target", root.resolve("dst").toString(), "policy", "rename")));
        List<Map<String, Object>> frames = readUntilResponse(s, 5);
        assertTrue(frames.size() >= 2);
        assertEquals("progress", frames.get(0).get("type"));
        Map<String, Object> last = frames.get(frames.size() - 1);
        assertEquals(Boolean.TRUE, last.get("ok"));
        assertTrue(Files.exists(root.resolve("dst/a.txt")));
    }

    @Test
    public void searchEmitsFoundEvents() throws Exception {
        Files.writeString(root.resolve("a.txt"), "x");
        Files.writeString(root.resolve("b.md"), "x");
        Socket s = login();
        Frames.write(s.getOutputStream(), message(6, Commands.SEARCH, Map.of("root", root.toString(), "query", "ext = txt")));
        List<Map<String, Object>> frames = readUntilResponse(s, 6);
        long found = frames.stream().filter(f -> "found".equals(f.get("type"))).count();
        assertEquals(1, found);
    }

    @Test
    public void cancelStopsLongOperation() throws Exception {
        Path big = Files.createDirectory(root.resolve("big"));
        for (int i = 0; i < 40; i++) {
            Files.write(big.resolve("f" + i), new byte[2_000_000]);
        }
        Files.createDirectory(root.resolve("dst"));
        Socket s = login();
        Frames.write(s.getOutputStream(), message(8, Commands.COPY, Map.of("sources", List.of(big.toString()),
                "target", root.resolve("dst").toString(), "policy", "rename")));
        Frames.write(s.getOutputStream(), message(9, Commands.CANCEL, Map.of("targetId", 8L)));
        Map<String, Object> result = null;
        Map<String, Object> cancelAck = null;
        while (result == null || cancelAck == null) {
            Map<String, Object> m = Frames.read(s.getInputStream());
            if ("response".equals(m.get("type"))) {
                if (((Number) m.get("id")).longValue() == 8) {
                    result = m;
                } else {
                    cancelAck = m;
                }
            }
        }
        assertEquals(Boolean.TRUE, cancelAck.get("ok"));
        Map<?, ?> payload = (Map<?, ?>) result.get("payload");
        assertEquals(Boolean.TRUE, payload.get("cancelled"));
        try (var stream = Files.walk(root.resolve("dst"))) {
            assertFalse(stream.anyMatch(p -> p.toString().endsWith(".shell-part")));
        }
    }

    private static Map<String, Object> readOrNull(Socket s) {
        try {
            return Frames.read(s.getInputStream());
        } catch (IOException e) {
            return null;
        }
    }
}
