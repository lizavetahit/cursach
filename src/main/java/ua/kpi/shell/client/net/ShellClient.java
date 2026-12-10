package ua.kpi.shell.client.net;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManagerFactory;
import ua.kpi.shell.common.Commands;
import ua.kpi.shell.common.DriveInfo;
import ua.kpi.shell.common.EntryInfo;
import ua.kpi.shell.common.Frames;
import ua.kpi.shell.common.ShellException;

/** Мережевий клієнт: тримає TCP-з'єднання, зіставляє відповіді з запитами за ідентифікатором. */
public final class ShellClient implements ShellApi, AutoCloseable {

    private record Pending(CompletableFuture<Map<String, Object>> future, OperationListener listener) {
    }

    private final Socket socket;
    private final Map<Long, Pending> pending = new ConcurrentHashMap<>();
    private final AtomicLong ids = new AtomicLong(1);
    private final Object writeLock = new Object();
    private final OutputStream out;
    private volatile boolean closed;

    private ShellClient(Socket socket) throws IOException {
        this.socket = socket;
        this.out = socket.getOutputStream();
    }

    /**
     * Підключається до сервера й виконує рукостискання з токеном.
     *
     * @param trustStore файл PKCS12 з довіреним сертифікатом сервера (лише для tls=true) або null
     */
    public static ShellClient connect(String host, int port, String token, boolean tls, Path trustStore,
                                      char[] trustStorePass) throws IOException, ShellException {
        Socket s;
        if (tls) {
            try {
                SSLContext ctx = SSLContext.getInstance("TLS");
                if (trustStore != null) {
                    KeyStore ks = KeyStore.getInstance("PKCS12");
                    try (InputStream in = Files.newInputStream(trustStore)) {
                        ks.load(in, trustStorePass);
                    }
                    TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
                    tmf.init(ks);
                    ctx.init(null, tmf.getTrustManagers(), null);
                } else {
                    ctx.init(null, null, null);
                }
                SSLSocket ss = (SSLSocket) ctx.getSocketFactory().createSocket();
                ss.connect(new InetSocketAddress(host, port), 5000);
                ss.startHandshake();
                s = ss;
            } catch (GeneralSecurityException e) {
                throw new IOException("Помилка налаштування TLS: " + e.getMessage(), e);
            }
        } else {
            s = new Socket();
            s.connect(new InetSocketAddress(host, port), 5000);
        }
        s.setTcpNoDelay(true);
        ShellClient c = new ShellClient(s);
        Thread reader = new Thread(c::readLoop, "shell-client-reader");
        reader.setDaemon(true);
        reader.start();
        try {
            c.request(Commands.HELLO, Map.of("token", token), OperationListener.NONE).future().get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            c.close();
            throw new IOException("Підключення перервано");
        } catch (java.util.concurrent.ExecutionException e) {
            c.close();
            if (e.getCause() instanceof ShellException se) {
                throw se;
            }
            throw new IOException(e.getCause().getMessage(), e.getCause());
        }
        return c;
    }

    @SuppressWarnings("unchecked")
    private void readLoop() {
        try {
            InputStream in = socket.getInputStream();
            while (true) {
                Map<String, Object> msg = Frames.read(in);
                if (msg == null) {
                    break;
                }
                long id = ((Number) msg.get("id")).longValue();
                String type = String.valueOf(msg.get("type"));
                Pending p = pending.get(id);
                if (p == null) {
                    continue;
                }
                Map<String, Object> payload = msg.get("payload") instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
                switch (type) {
                    case "progress" -> p.listener().onProgress(new ProgressInfo(num(payload.get("done")),
                            num(payload.get("total")), num(payload.get("itemsDone")), num(payload.get("itemsTotal")),
                            (String) payload.get("current")));
                    case "found" -> {
                        List<EntryInfo> list = new ArrayList<>();
                        if (payload.get("entries") instanceof List<?> l) {
                            for (Object o : l) {
                                list.add(EntryInfo.fromMap((Map<String, Object>) o));
                            }
                        }
                        p.listener().onFound(list);
                    }
                    default -> {
                        pending.remove(id);
                        if (Boolean.TRUE.equals(msg.get("ok"))) {
                            p.future().complete(payload);
                        } else {
                            Map<String, Object> e = (Map<String, Object>) msg.get("error");
                            p.future().completeExceptionally(new ShellException(String.valueOf(e.get("code")),
                                    String.valueOf(e.get("message")), (int) num(e.get("position"))));
                        }
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            // з'єднання розірвано
        } finally {
            failAll(new ShellException(Commands.ERR_IO, "З'єднання з сервером розірвано"));
        }
    }

    private void failAll(ShellException ex) {
        closed = true;
        for (Long id : new ArrayList<>(pending.keySet())) {
            Pending p = pending.remove(id);
            if (p != null) {
                p.future().completeExceptionally(ex);
            }
        }
    }

    public boolean isClosed() {
        return closed;
    }

    private record Sent(long id, CompletableFuture<Map<String, Object>> future) {
    }

    private Sent request(String command, Map<String, Object> payload, OperationListener listener) {
        long id = ids.getAndIncrement();
        CompletableFuture<Map<String, Object>> f = new CompletableFuture<>();
        if (closed) {
            f.completeExceptionally(new ShellException(Commands.ERR_IO, "З'єднання з сервером закрито"));
            return new Sent(id, f);
        }
        pending.put(id, new Pending(f, listener));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("command", command);
        m.put("payload", payload);
        try {
            synchronized (writeLock) {
                Frames.write(out, m);
            }
        } catch (IOException e) {
            pending.remove(id);
            f.completeExceptionally(new ShellException(Commands.ERR_IO, "Не вдалося надіслати запит: " + e.getMessage()));
        }
        return new Sent(id, f);
    }

    private CompletableFuture<Map<String, Object>> call(String command, Map<String, Object> payload) {
        return request(command, payload, OperationListener.NONE).future();
    }

    private RunningOperation operation(String command, Map<String, Object> payload, OperationListener l) {
        Sent s = request(command, payload, l == null ? OperationListener.NONE : l);
        return new RunningOperation(s.id(), s.future().thenApply(OperationOutcome::fromMap));
    }

    @Override
    @SuppressWarnings("unchecked")
    public CompletableFuture<List<DriveInfo>> listDrives() {
        return call(Commands.LIST_DRIVES, Map.of()).thenApply(m -> {
            List<DriveInfo> l = new ArrayList<>();
            for (Object o : (List<Object>) m.get("drives")) {
                l.add(DriveInfo.fromMap((Map<String, Object>) o));
            }
            return l;
        });
    }

    @Override
    @SuppressWarnings("unchecked")
    public CompletableFuture<DirectoryListing> listDirectory(String path) {
        return call(Commands.LIST_DIRECTORY, Map.of("path", path)).thenApply(m -> {
            List<EntryInfo> l = new ArrayList<>();
            for (Object o : (List<Object>) m.get("entries")) {
                l.add(EntryInfo.fromMap((Map<String, Object>) o));
            }
            return new DirectoryListing((String) m.get("path"), l);
        });
    }

    @Override
    public CompletableFuture<Void> makeDirectory(String path) {
        return call(Commands.MAKE_DIRECTORY, Map.of("path", path)).thenApply(m -> null);
    }

    @Override
    public RunningOperation copy(List<String> sources, String target, String policy, OperationListener l) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("sources", sources);
        p.put("target", target);
        p.put("policy", policy);
        return operation(Commands.COPY, p, l);
    }

    @Override
    public RunningOperation move(List<String> sources, String target, String policy, String newName, OperationListener l) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("sources", sources);
        p.put("target", target);
        p.put("policy", policy);
        if (newName != null) {
            p.put("newName", newName);
        }
        return operation(Commands.MOVE, p, l);
    }

    @Override
    public RunningOperation delete(List<String> paths, OperationListener l) {
        return operation(Commands.DELETE, Map.of("paths", paths), l);
    }

    @Override
    public RunningOperation search(String root, String query, OperationListener l) {
        return operation(Commands.SEARCH, Map.of("root", root, "query", query), l);
    }

    @Override
    public CompletableFuture<Void> cancel(long operationId) {
        return call(Commands.CANCEL, Map.of("targetId", operationId)).thenApply(m -> null);
    }

    @Override
    @SuppressWarnings("unchecked")
    public CompletableFuture<List<String>> favorites() {
        return call(Commands.GET_FAVORITES, Map.of()).thenApply(m -> (List<String>) m.get("favorites"));
    }

    @Override
    public CompletableFuture<Void> addFavorite(String path) {
        return call(Commands.ADD_FAVORITE, Map.of("path", path)).thenApply(m -> null);
    }

    @Override
    public CompletableFuture<Void> removeFavorite(String path) {
        return call(Commands.REMOVE_FAVORITE, Map.of("path", path)).thenApply(m -> null);
    }

    @Override
    @SuppressWarnings("unchecked")
    public CompletableFuture<List<Map<String, Object>>> journal(int limit) {
        return call(Commands.GET_JOURNAL, Map.of("limit", limit))
                .thenApply(m -> (List<Map<String, Object>>) m.get("records"));
    }

    @Override
    @SuppressWarnings("unchecked")
    public CompletableFuture<List<String>> searchHistory() {
        return call(Commands.GET_SEARCH_HISTORY, Map.of()).thenApply(m -> (List<String>) m.get("queries"));
    }

    @Override
    @SuppressWarnings("unchecked")
    public CompletableFuture<Map<String, Object>> settings() {
        return call(Commands.GET_SETTINGS, Map.of()).thenApply(m -> (Map<String, Object>) m.get("settings"));
    }

    @Override
    public CompletableFuture<Void> saveSettings(Map<String, Object> settings) {
        return call(Commands.SAVE_SETTINGS, Map.of("settings", settings)).thenApply(m -> null);
    }

    @Override
    public void close() {
        closed = true;
        try {
            socket.close();
        } catch (IOException ignored) {
            // вже закрито
        }
    }

    private static long num(Object o) {
        return o instanceof Number n ? n.longValue() : 0L;
    }
}
