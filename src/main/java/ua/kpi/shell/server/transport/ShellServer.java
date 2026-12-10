package ua.kpi.shell.server.transport;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Files;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import ua.kpi.shell.server.application.CommandDispatcher;
import ua.kpi.shell.server.application.OperationCreatorRegistry;
import ua.kpi.shell.server.infrastructure.FileShellRepository;
import ua.kpi.shell.server.infrastructure.FileSystemService;
import ua.kpi.shell.server.infrastructure.PathGuard;

/** TCP-сервер оболонки: приймає з'єднання та створює сеанс для кожного клієнта. */
public final class ShellServer {
    private final ServerConfig config;
    private final CommandDispatcher dispatcher;
    private final ExecutorService pool;
    private final List<Socket> clients = new ArrayList<>();
    private ServerSocket serverSocket;
    private volatile boolean running;

    public ShellServer(ServerConfig config) {
        this.config = config;
        PathGuard guard = new PathGuard(config.allowedRoots());
        this.dispatcher = new CommandDispatcher(new FileSystemService(guard), new FileShellRepository(config.dataDir()),
                guard, OperationCreatorRegistry.standard());
        this.pool = Executors.newCachedThreadPool(daemonFactory("shell-worker"));
    }

    private static ThreadFactory daemonFactory(String name) {
        return r -> {
            Thread t = new Thread(r, name);
            t.setDaemon(true);
            return t;
        };
    }

    /** Запускає прослуховування й повертає фактичний порт. */
    public int start() throws IOException {
        serverSocket = createSocket();
        running = true;
        Thread acceptor = new Thread(this::acceptLoop, "shell-acceptor");
        acceptor.setDaemon(true);
        acceptor.start();
        return serverSocket.getLocalPort();
    }

    public int port() {
        return serverSocket.getLocalPort();
    }

    private ServerSocket createSocket() throws IOException {
        InetAddress addr = InetAddress.getByName(config.host());
        if (config.tls()) {
            try {
                KeyStore ks = KeyStore.getInstance("PKCS12");
                try (InputStream in = Files.newInputStream(config.keyStore())) {
                    ks.load(in, config.keyStorePass());
                }
                KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
                kmf.init(ks, config.keyStorePass());
                SSLContext ctx = SSLContext.getInstance("TLS");
                ctx.init(kmf.getKeyManagers(), null, null);
                ServerSocket s = ctx.getServerSocketFactory().createServerSocket(config.port(), 50, addr);
                ((javax.net.ssl.SSLServerSocket) s).setEnabledProtocols(new String[] {"TLSv1.3", "TLSv1.2"});
                return s;
            } catch (GeneralSecurityException e) {
                throw new IOException("Не вдалося налаштувати TLS: " + e.getMessage(), e);
            }
        }
        return new ServerSocket(config.port(), 50, addr);
    }

    private void acceptLoop() {
        while (running) {
            try {
                Socket s = serverSocket.accept();
                synchronized (clients) {
                    clients.add(s);
                }
                Thread t = new Thread(new ClientSession(s, dispatcher, pool, config.token()), "shell-session");
                t.setDaemon(true);
                t.start();
            } catch (IOException e) {
                if (!running) {
                    return;
                }
            }
        }
    }

    public void stop() {
        running = false;
        try {
            serverSocket.close();
        } catch (IOException ignored) {
            // вже закрито
        }
        synchronized (clients) {
            for (Socket s : clients) {
                try {
                    s.close();
                } catch (IOException ignored) {
                    // вже закрито
                }
            }
            clients.clear();
        }
        pool.shutdownNow();
    }
}
