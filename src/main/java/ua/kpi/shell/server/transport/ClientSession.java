package ua.kpi.shell.server.transport;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import ua.kpi.shell.common.Commands;
import ua.kpi.shell.common.EntryInfo;
import ua.kpi.shell.common.Frames;
import ua.kpi.shell.common.ShellException;
import ua.kpi.shell.server.application.CommandDispatcher;
import ua.kpi.shell.server.application.OperationContext;

/** Сеанс одного клієнта: читає кадри, перевіряє токен, передає команди диспетчеру й повертає відповіді. */
final class ClientSession implements Runnable {
    private final Socket socket;
    private final CommandDispatcher dispatcher;
    private final ExecutorService pool;
    private final String token;
    private final Map<Long, OperationContext> running = new ConcurrentHashMap<>();
    private final Object writeLock = new Object();
    private OutputStream out;

    ClientSession(Socket socket, CommandDispatcher dispatcher, ExecutorService pool, String token) {
        this.socket = socket;
        this.dispatcher = dispatcher;
        this.pool = pool;
        this.token = token;
    }

    @Override
    public void run() {
        try (socket) {
            InputStream in = socket.getInputStream();
            out = socket.getOutputStream();
            if (!authenticate(in)) {
                return;
            }
            while (true) {
                Map<String, Object> msg = Frames.read(in);
                if (msg == null) {
                    break;
                }
                handle(msg);
            }
        } catch (IOException | RuntimeException e) {
            // розрив з'єднання або некоректний кадр – завершуємо сеанс
        } finally {
            running.values().forEach(OperationContext::cancel);
        }
    }

    private boolean authenticate(InputStream in) throws IOException {
        Map<String, Object> msg = Frames.read(in);
        long id = msg == null ? 0 : num(msg.get("id"));
        boolean ok = false;
        if (msg != null && Commands.HELLO.equals(msg.get("command")) && msg.get("payload") instanceof Map<?, ?> p
                && p.get("token") instanceof String t) {
            ok = MessageDigest.isEqual(t.getBytes(StandardCharsets.UTF_8), token.getBytes(StandardCharsets.UTF_8));
        }
        if (ok) {
            send(response(id, true, Map.of("server", "Shell", "protocol", 1L), null));
        } else {
            send(response(id, false, null, new ShellException(Commands.ERR_AUTH, "Невірний токен доступу")));
        }
        return ok;
    }

    @SuppressWarnings("unchecked")
    private void handle(Map<String, Object> msg) {
        long id = num(msg.get("id"));
        String command = String.valueOf(msg.get("command"));
        Map<String, Object> payload = msg.get("payload") instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
        if (Commands.CANCEL.equals(command)) {
            OperationContext c = running.get(num(payload.get("targetId")));
            if (c != null) {
                c.cancel();
            }
            send(response(id, true, Map.of(), null));
            return;
        }
        OperationContext ctx = new OperationContext(dispatcher.guard(), dispatcher.repository(), new OperationContext.EventSink() {
            @Override
            public void progress(long done, long total, long itemsDone, long itemsTotal, String current) {
                Map<String, Object> p = new LinkedHashMap<>();
                p.put("done", done);
                p.put("total", total);
                p.put("itemsDone", itemsDone);
                p.put("itemsTotal", itemsTotal);
                p.put("current", current);
                send(event(id, "progress", p));
            }

            @Override
            public void found(List<EntryInfo> batch) {
                List<Object> l = new ArrayList<>();
                for (EntryInfo e : batch) {
                    l.add(e.toMap());
                }
                send(event(id, "found", Map.of("entries", l)));
            }
        });
        running.put(id, ctx);
        pool.execute(() -> {
            try {
                Map<String, Object> result = dispatcher.dispatch(command, payload, ctx);
                send(response(id, true, result, null));
            } catch (ShellException e) {
                send(response(id, false, null, e));
            } catch (RuntimeException e) {
                send(response(id, false, null, new ShellException(Commands.ERR_INTERNAL,
                        "Внутрішня помилка сервера: " + e)));
            } finally {
                running.remove(id);
            }
        });
    }

    private static Map<String, Object> response(long id, boolean ok, Map<String, Object> payload, ShellException err) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("type", "response");
        m.put("ok", ok);
        if (ok) {
            m.put("payload", payload == null ? Map.of() : payload);
        } else {
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("code", err.code());
            e.put("message", err.getMessage());
            e.put("position", err.position());
            m.put("error", e);
        }
        return m;
    }

    private static Map<String, Object> event(long id, String type, Map<String, Object> payload) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("type", type);
        m.put("payload", payload);
        return m;
    }

    private void send(Map<String, Object> message) {
        synchronized (writeLock) {
            try {
                Frames.write(out, message);
            } catch (IOException e) {
                try {
                    socket.close();
                } catch (IOException ignored) {
                    // сокет уже закрито
                }
            }
        }
    }

    private static long num(Object o) {
        return o instanceof Number n ? n.longValue() : -1L;
    }
}
