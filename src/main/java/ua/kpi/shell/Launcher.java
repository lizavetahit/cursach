package ua.kpi.shell;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import ua.kpi.shell.client.net.ShellClient;
import ua.kpi.shell.client.view.MainFrame;
import ua.kpi.shell.common.ShellException;
import ua.kpi.shell.server.transport.ServerConfig;
import ua.kpi.shell.server.transport.ShellServer;

/**
 * Точка входу. Режими:
 * <ul>
 *   <li>без аргументів – локальний режим: сервер запускається в цьому ж процесі на випадковому порту;</li>
 *   <li>{@code --connect host:port --token T [--tls --truststore f --storepass p]} – клієнт до віддаленого сервера;</li>
 *   <li>{@code --server [--host H] [--port N] --token T [--root DIR]... [--data DIR] [--keystore f --storepass p]} –
 *       лише сервер без вікна.</li>
 * </ul>
 */
public final class Launcher {

    private Launcher() {
    }

    public static void main(String[] args) {
        Map<String, List<String>> opts = Args.parse(args);
        try {
            if (opts.containsKey("help")) {
                System.out.println(Args.USAGE);
            } else if (opts.containsKey("server")) {
                runServer(opts);
            } else if (opts.containsKey("connect")) {
                runClient(opts);
            } else {
                runLocal(opts);
            }
        } catch (IllegalArgumentException e) {
            System.err.println(e.getMessage() + "\n\n" + Args.USAGE);
            System.exit(2);
        } catch (Exception e) {
            fatal(e.getMessage() == null ? e.toString() : e.getMessage());
        }
    }

    private static Path dataDir(Map<String, List<String>> o) {
        String d = Args.first(o, "data");
        return d != null ? Path.of(d) : Path.of(System.getProperty("user.home"), ".shell-commander");
    }

    private static void runServer(Map<String, List<String>> o) throws IOException {
        String token = Args.first(o, "token");
        if (token == null || token.length() < 8) {
            throw new IllegalArgumentException("Для режиму --server потрібен --token довжиною не менше 8 символів");
        }
        List<Path> roots = Args.all(o, "root").stream().map(r -> Path.of(r).toAbsolutePath().normalize()).toList();
        String ks = Args.first(o, "keystore");
        ServerConfig cfg = new ServerConfig(Args.firstOr(o, "host", "0.0.0.0"),
                Integer.parseInt(Args.firstOr(o, "port", String.valueOf(ServerConfig.DEFAULT_PORT))), token, roots,
                dataDir(o), ks == null ? null : Path.of(ks), Args.firstOr(o, "storepass", "").toCharArray());
        Files.createDirectories(cfg.dataDir());
        ShellServer server = new ShellServer(cfg);
        int port = server.start();
        System.out.println("Сервер запущено на " + cfg.host() + ":" + port + (cfg.tls() ? " (TLS)" : " (без шифрування)"));
        System.out.println("Дозволені каталоги: " + (roots.isEmpty() ? "усі" : roots));
        Runtime.getRuntime().addShutdownHook(new Thread(server::stop));
    }

    private static void runLocal(Map<String, List<String>> o) throws IOException, ShellException {
        byte[] b = new byte[16];
        new SecureRandom().nextBytes(b);
        String token = HexFormat.of().formatHex(b);
        Path data = dataDir(o);
        Files.createDirectories(data);
        ShellServer server = new ShellServer(new ServerConfig("127.0.0.1", 0, token, List.of(), data, null, null));
        int port = server.start();
        ShellClient client = ShellClient.connect("127.0.0.1", port, token, false, null, null);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            client.close();
            server.stop();
        }));
        show(client, "Локальний режим · сервер 127.0.0.1:" + port);
    }

    private static void runClient(Map<String, List<String>> o) throws IOException, ShellException {
        String addr = Args.first(o, "connect");
        int i = addr.lastIndexOf(':');
        if (i < 0) {
            throw new IllegalArgumentException("Адреса має вигляд host:port");
        }
        String host = addr.substring(0, i);
        int port = Integer.parseInt(addr.substring(i + 1));
        String token = Args.first(o, "token");
        if (token == null) {
            throw new IllegalArgumentException("Не вказано --token");
        }
        boolean tls = o.containsKey("tls");
        String ts = Args.first(o, "truststore");
        ShellClient client = ShellClient.connect(host, port, token, tls, ts == null ? null : Path.of(ts),
                Args.firstOr(o, "storepass", "").toCharArray());
        show(client, "Віддалений сервер " + host + ":" + port + (tls ? " · TLS" : ""));
    }

    private static void show(ShellClient client, String mode) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
            } catch (Exception ignored) {
                // залишається вигляд за замовчуванням
            }
            MainFrame f = new MainFrame(client, mode);
            f.setVisible(true);
            f.start();
        });
    }

    private static void fatal(String message) {
        System.err.println(message);
        try {
            JOptionPane.showMessageDialog(null, message, "Shell", JOptionPane.ERROR_MESSAGE);
        } catch (Exception ignored) {
            // немає графічного середовища
        }
        System.exit(1);
    }
}
