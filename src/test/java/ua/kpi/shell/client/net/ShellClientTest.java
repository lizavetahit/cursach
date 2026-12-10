package ua.kpi.shell.client.net;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import ua.kpi.shell.common.Commands;
import ua.kpi.shell.common.EntryInfo;
import ua.kpi.shell.common.ShellException;
import ua.kpi.shell.server.transport.ServerConfig;
import ua.kpi.shell.server.transport.ShellServer;

/** Клієнт проти справжнього сервера: уся прикладна поведінка проходить через TCP. */
public class ShellClientTest {
    private static final String TOKEN = "tok-123";

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();
    private ShellServer server;
    private ShellClient client;
    private Path root;
    private int port;

    @Before
    public void setUp() throws Exception {
        root = tmp.newFolder("root").toPath();
        server = new ShellServer(new ServerConfig("127.0.0.1", 0, TOKEN, List.of(root), tmp.newFolder("data").toPath(), null, null));
        port = server.start();
        client = ShellClient.connect("127.0.0.1", port, TOKEN, false, null, null);
    }

    @After
    public void tearDown() {
        client.close();
        server.stop();
    }

    private static <T> T get(CompletableFuture<T> f) throws Exception {
        return f.get(10, TimeUnit.SECONDS);
    }

    private static String errorCode(CompletableFuture<?> f) throws Exception {
        try {
            f.get(10, TimeUnit.SECONDS);
            return "none";
        } catch (ExecutionException e) {
            Throwable c = e.getCause();
            return c instanceof ShellException s ? s.code() : c.getClass().getSimpleName();
        }
    }

    @Test
    public void wrongTokenFailsToConnect() {
        try {
            ShellClient.connect("127.0.0.1", port, "bad", false, null, null);
            fail("очікували AUTH");
        } catch (ShellException e) {
            assertEquals(Commands.ERR_AUTH, e.code());
        } catch (Exception e) {
            fail("не той виняток: " + e);
        }
    }

    @Test
    public void listsDirectoryWithTypedEntries() throws Exception {
        Files.writeString(root.resolve("a.txt"), "hello");
        Files.createDirectory(root.resolve("sub"));
        DirectoryListing l = get(client.listDirectory(root.toString()));
        assertEquals(2, l.entries().size());
        EntryInfo a = l.entries().stream().filter(e -> e.name().equals("a.txt")).findFirst().orElseThrow();
        assertEquals(5, a.size());
        assertFalse(a.directory());
        assertTrue(l.entries().stream().anyMatch(EntryInfo::directory));
    }

    @Test
    public void forbiddenAndNotFoundMapToErrorCodes() throws Exception {
        assertEquals(Commands.ERR_FORBIDDEN, errorCode(client.listDirectory(tmp.getRoot().getAbsolutePath())));
        assertEquals(Commands.ERR_NOT_FOUND, errorCode(client.listDirectory(root.resolve("none").toString())));
    }

    @Test
    public void copyReportsProgressAndOutcome() throws Exception {
        Files.writeString(root.resolve("a.txt"), "data");
        Files.createDirectory(root.resolve("dst"));
        List<ProgressInfo> progress = new CopyOnWriteArrayList<>();
        OperationListener l = new OperationListener() {
            @Override
            public void onProgress(ProgressInfo info) {
                progress.add(info);
            }
        };
        OperationOutcome o = get(client.copy(List.of(root.resolve("a.txt").toString()), root.resolve("dst").toString(),
                "rename", l).outcome());
        assertEquals(1, o.processed());
        assertFalse(o.cancelled());
        assertFalse(progress.isEmpty());
        assertTrue(Files.exists(root.resolve("dst/a.txt")));
        assertTrue(Files.exists(root.resolve("a.txt")));
    }

    @Test
    public void deleteRemovesAndIsJournaled() throws Exception {
        Path f = Files.writeString(root.resolve("x.txt"), "1");
        OperationOutcome o = get(client.delete(List.of(f.toString()), OperationListener.NONE).outcome());
        assertEquals(1, o.processed());
        assertFalse(Files.exists(f));
        List<Map<String, Object>> j = get(client.journal(10));
        assertEquals(1, j.size());
    }

    @Test
    public void searchStreamsFoundEntries() throws Exception {
        Files.writeString(root.resolve("a.txt"), "1");
        Files.writeString(root.resolve("b.md"), "1");
        List<EntryInfo> found = new CopyOnWriteArrayList<>();
        OperationListener l = new OperationListener() {
            @Override
            public void onFound(List<EntryInfo> entries) {
                found.addAll(entries);
            }
        };
        OperationOutcome o = get(client.search(root.toString(), "ext = txt", l).outcome());
        assertEquals(1, o.found());
        assertEquals(1, found.size());
        assertEquals("a.txt", found.get(0).name());
        assertTrue(get(client.searchHistory()).contains("ext = txt"));
    }

    @Test
    public void cancelStopsOperation() throws Exception {
        Path big = Files.createDirectory(root.resolve("big"));
        for (int i = 0; i < 40; i++) {
            Files.write(big.resolve("f" + i), new byte[2_000_000]);
        }
        Files.createDirectory(root.resolve("dst"));
        RunningOperation op = client.copy(List.of(big.toString()), root.resolve("dst").toString(), "rename",
                OperationListener.NONE);
        get(client.cancel(op.id()));
        OperationOutcome o = get(op.outcome());
        assertTrue(o.cancelled());
    }

    @Test
    public void favoritesRoundTrip() throws Exception {
        get(client.addFavorite(root.toString()));
        assertEquals(List.of(root.toString()), get(client.favorites()));
        get(client.removeFavorite(root.toString()));
        assertTrue(get(client.favorites()).isEmpty());
    }

    @Test
    public void fiftyParallelRequestsAreMatchedToTheirCallers() throws Exception {
        for (int i = 0; i < 5; i++) {
            Files.writeString(root.resolve("f" + i), "x");
        }
        List<CompletableFuture<DirectoryListing>> fs = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            fs.add(client.listDirectory(root.toString()));
        }
        for (CompletableFuture<DirectoryListing> f : fs) {
            assertEquals(5, get(f).entries().size());
        }
    }

    @Test
    public void tlsWithTrustedCertificateWorksAndUntrustedIsRejected() throws Exception {
        Path ks = tmp.getRoot().toPath().resolve("server.p12");
        Path ts = tmp.getRoot().toPath().resolve("trust.p12");
        Path cer = tmp.getRoot().toPath().resolve("s.cer");
        if (!run("keytool", "-genkeypair", "-alias", "shell", "-keyalg", "RSA", "-keysize", "2048", "-validity", "30",
                "-dname", "CN=localhost", "-ext", "SAN=dns:localhost,ip:127.0.0.1", "-storetype", "PKCS12",
                "-keystore", ks.toString(), "-storepass", "changeit")) {
            return; // keytool недоступний — пропускаємо
        }
        run("keytool", "-exportcert", "-alias", "shell", "-keystore", ks.toString(), "-storepass", "changeit",
                "-file", cer.toString());
        run("keytool", "-importcert", "-noprompt", "-alias", "shell", "-file", cer.toString(), "-storetype", "PKCS12",
                "-keystore", ts.toString(), "-storepass", "changeit");
        ShellServer tls = new ShellServer(new ServerConfig("127.0.0.1", 0, TOKEN, List.of(root),
                tmp.newFolder("tlsdata").toPath(), ks, "changeit".toCharArray()));
        int p = tls.start();
        try {
            try (ShellClient c = ShellClient.connect("localhost", p, TOKEN, true, ts, "changeit".toCharArray())) {
                assertNotNull(get(c.listDirectory(root.toString())));
            }
            try {
                ShellClient.connect("localhost", p, TOKEN, true, null, null);
                fail("сертифікат не довірений");
            } catch (java.io.IOException expected) {
                // очікувано
            }
            try {
                ShellClient.connect("127.0.0.1", p, TOKEN, false, null, null);
                fail("відкритий текст до TLS-сервера");
            } catch (Exception expected) {
                // очікувано
            }
        } finally {
            tls.stop();
        }
    }

    private static boolean run(String... cmd) throws Exception {
        try {
            Process pr = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            pr.getInputStream().readAllBytes();
            return pr.waitFor() == 0;
        } catch (java.io.IOException e) {
            return false;
        }
    }
}
