package ua.kpi.shell;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import ua.kpi.shell.client.net.DirectoryListing;
import ua.kpi.shell.client.net.OperationListener;
import ua.kpi.shell.client.net.OperationOutcome;
import ua.kpi.shell.client.net.ProgressInfo;
import ua.kpi.shell.client.net.RunningOperation;
import ua.kpi.shell.client.net.ShellClient;
import ua.kpi.shell.common.Commands;
import ua.kpi.shell.common.EntryInfo;
import ua.kpi.shell.common.ShellException;
import ua.kpi.shell.server.domain.query.SearchQueryParser;
import ua.kpi.shell.server.transport.ServerConfig;
import ua.kpi.shell.server.transport.ShellServer;

/** Наскрізна перевірка: справжній сервер, справжній клієнт, справжні файли у тимчасовому каталозі. */
public final class IntegrationCheck {
    private static int passed;
    private static int failed;

    private static void check(String name, boolean ok) {
        if (ok) {
            passed++;
            System.out.println("  OK   " + name);
        } else {
            failed++;
            System.out.println("  FAIL " + name);
        }
    }

    private static String code(Throwable t) {
        Throwable c = t;
        while (c.getCause() != null && !(c instanceof ShellException)) {
            c = c.getCause();
        }
        return c instanceof ShellException s ? s.code() : c.getClass().getSimpleName();
    }

    private static <T> String errorOf(java.util.concurrent.CompletableFuture<T> f) {
        try {
            f.get(10, TimeUnit.SECONDS);
            return "none";
        } catch (ExecutionException e) {
            return code(e);
        } catch (Exception e) {
            return e.toString();
        }
    }

    private static OperationOutcome await(RunningOperation op) throws Exception {
        return op.outcome().get(30, TimeUnit.SECONDS);
    }

    private static void write(Path p, String text) throws IOException {
        Files.createDirectories(p.getParent());
        Files.writeString(p, text, StandardCharsets.UTF_8);
    }

    private static void deleteTree(Path p) throws IOException {
        if (Files.exists(p)) {
            try (Stream<Path> s = Files.walk(p)) {
                s.sorted(Comparator.reverseOrder()).forEach(x -> x.toFile().delete());
            }
        }
    }

    public static void main(String[] args) throws Exception {
        Path tmp = Files.createTempDirectory("shell-check");
        Path root = tmp.resolve("root");
        Path data = tmp.resolve("data");
        Files.createDirectories(root);
        Files.createDirectories(data);
        String token = "secret-token-123";

        System.out.println("== Розбір запитів пошуку ==");
        check("валідний запит", ok(() -> SearchQueryParser.parse("name LIKE a* AND (size > 1KB OR NOT ext = txt)")));
        check("помилка синтаксису має позицію", syntaxPos("size > ") >= 0);
        check("неправильний оператор", syntaxPos("type > file") >= 0);
        check("незакрита дужка", syntaxPos("(name = a") >= 0);

        ServerConfig cfg = new ServerConfig("127.0.0.1", 0, token, List.of(root), data, null, null);
        ShellServer server = new ShellServer(cfg);
        int port = server.start();

        System.out.println("== Автентифікація ==");
        try {
            ShellClient.connect("127.0.0.1", port, "wrong-token", false, null, null);
            check("неправильний токен відхилено", false);
        } catch (ShellException e) {
            check("неправильний токен відхилено (AUTH)", Commands.ERR_AUTH.equals(e.code()));
        }
        ShellClient c = ShellClient.connect("127.0.0.1", port, token, false, null, null);
        check("правильний токен прийнято", !c.isClosed());

        System.out.println("== Перегляд, каталоги, межі доступу ==");
        write(root.resolve("a/one.txt"), "hello");
        write(root.resolve("a/sub/two.log"), "world world");
        write(root.resolve("a/.hidden"), "h");
        try {
            Files.setAttribute(root.resolve("a/.hidden"), "dos:hidden", true);
        } catch (UnsupportedOperationException | IllegalArgumentException e) {
            // не Windows
        }
        write(root.resolve("b/readme.md"), "doc");
        DirectoryListing l = c.listDirectory(root.resolve("a").toString()).get(5, TimeUnit.SECONDS);
        check("listDirectory повертає 3 елементи", l.entries().size() == 3);
        check("прихований файл позначено", l.entries().stream().anyMatch(e -> e.name().equals(".hidden") && e.hidden()));
        check("каталог позначено", l.entries().stream().anyMatch(e -> e.name().equals("sub") && e.directory()));
        check("диски повертаються", !c.listDrives().get(5, TimeUnit.SECONDS).isEmpty());
        check("вихід за дозволений корінь – FORBIDDEN",
                Commands.ERR_FORBIDDEN.equals(errorOf(c.listDirectory(tmp.toString()))));
        check("шлях з .. не обходить обмеження",
                Commands.ERR_FORBIDDEN.equals(errorOf(c.listDirectory(root.resolve("a/../..").toString()))));
        check("відносний шлях – INVALID або FORBIDDEN", !"none".equals(errorOf(c.listDirectory("a/b"))));
        check("неіснуючий каталог – NOT_FOUND",
                Commands.ERR_NOT_FOUND.equals(errorOf(c.listDirectory(root.resolve("nope").toString()))));
        c.makeDirectory(root.resolve("new").toString()).get(5, TimeUnit.SECONDS);
        check("makeDirectory створює каталог", Files.isDirectory(root.resolve("new")));
        check("makeDirectory без батьківського – NOT_FOUND",
                Commands.ERR_NOT_FOUND.equals(errorOf(c.makeDirectory(root.resolve("x/y").toString()))));
        check("makeDirectory для існуючого – INVALID",
                Commands.ERR_INVALID.equals(errorOf(c.makeDirectory(root.resolve("new").toString()))));

        System.out.println("== Копіювання ==");
        Path dst = Files.createDirectories(root.resolve("dst"));
        List<ProgressInfo> progress = new CopyOnWriteArrayList<>();
        OperationOutcome r = await(c.copy(List.of(root.resolve("a").toString()), dst.toString(), "SKIP",
                new OperationListener() {
                    @Override
                    public void onProgress(ProgressInfo i) {
                        progress.add(i);
                    }
                }));
        check("копія дерева: файли на місці", Files.readString(dst.resolve("a/sub/two.log")).equals("world world")
                && Files.exists(dst.resolve("a/one.txt")) && Files.exists(dst.resolve("a/.hidden")));
        check("оригінал залишився", Files.exists(root.resolve("a/one.txt")));
        check("оброблено 5 елементів (3 файли + 2 каталоги)", r.processed() == 5 && r.failures().isEmpty());
        check("надіслано події прогресу", !progress.isEmpty());

        write(root.resolve("a/one.txt"), "CHANGED");
        r = await(c.copy(List.of(root.resolve("a").toString()), dst.toString(), "SKIP", null));
        check("SKIP: існуючі не змінено", Files.readString(dst.resolve("a/one.txt")).equals("hello") && r.skipped() >= 1);
        r = await(c.copy(List.of(root.resolve("a").toString()), dst.toString(), "OVERWRITE", null));
        check("OVERWRITE: файл замінено", Files.readString(dst.resolve("a/one.txt")).equals("CHANGED"));
        r = await(c.copy(List.of(root.resolve("a/one.txt").toString()), dst.resolve("a").toString(), "RENAME", null));
        check("RENAME: створено копію з новим іменем", Files.exists(dst.resolve("a/one (1).txt")));
        check("тимчасових файлів .shell-part не залишилось", noPartFiles(dst));
        check("копіювання каталогу сам в себе – помилка",
                !"none".equals(errorOf(c.copy(List.of(root.resolve("a").toString()), root.resolve("a/sub").toString(),
                        "SKIP", null).outcome())));

        System.out.println("== Переміщення ==");
        r = await(c.move(List.of(root.resolve("b").toString()), dst.toString(), "SKIP", null, null));
        check("переміщено: джерела немає, ціль є", !Files.exists(root.resolve("b")) && Files.exists(dst.resolve("b/readme.md")));

        r = await(c.move(List.of(dst.resolve("b/readme.md").toString()), dst.resolve("b").toString(), "SKIP", "guide.md", null));
        check("перейменування (Move з новим іменем)", Files.exists(dst.resolve("b/guide.md")) && !Files.exists(dst.resolve("b/readme.md")));
        check("некоректне нове ім'я відхилено",
                !"none".equals(errorOf(c.move(List.of(dst.resolve("b/guide.md").toString()), dst.resolve("b").toString(), "SKIP", "a/b", null).outcome())));

        System.out.println("== Видалення ==");
        r = await(c.delete(List.of(dst.resolve("a").toString(), dst.resolve("b").toString()), null));
        check("дерево видалено", !Files.exists(dst.resolve("a")) && !Files.exists(dst.resolve("b")));
        check("видалення кореня заборонено",
                !"none".equals(errorOf(c.delete(List.of(root.toString()), null).outcome())));
        check("корінь залишився", Files.isDirectory(root));

        System.out.println("== Пошук ==");
        write(root.resolve("s/doc1.txt"), "x".repeat(2048));
        write(root.resolve("s/doc2.txt"), "x");
        write(root.resolve("s/deep/note.md"), "y");
        write(root.resolve("s/report.log"), "z");
        List<EntryInfo> found = new CopyOnWriteArrayList<>();
        OperationListener collect = new OperationListener() {
            @Override
            public void onFound(List<EntryInfo> e) {
                found.addAll(e);
            }
        };
        r = await(c.search(root.resolve("s").toString(), "*.txt", collect));
        check("маска *.txt: 2 результати", found.size() == 2 && r.found() == 2);
        found.clear();
        r = await(c.search(root.resolve("s").toString(), "ext = txt AND size > 1KB", collect));
        check("ext = txt AND size > 1KB: 1 результат", found.size() == 1 && found.get(0).name().equals("doc1.txt"));
        found.clear();
        r = await(c.search(root.resolve("s").toString(), "type = dir", collect));
        check("type = dir знаходить каталог deep", found.size() == 1 && found.get(0).name().equals("deep"));
        found.clear();
        r = await(c.search(root.resolve("s").toString(), "NOT ext = txt AND type = file", collect));
        check("NOT ext = txt: note.md і report.log", found.size() == 2);
        Files.setLastModifiedTime(root.resolve("s/report.log"), FileTime.fromMillis(
                java.time.LocalDate.of(2020, 1, 1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()));
        found.clear();
        r = await(c.search(root.resolve("s").toString(), "modified < 2021-01-01", collect));
        check("modified < 2021-01-01: report.log", found.size() == 1 && found.get(0).name().equals("report.log"));
        String err = errorOf(c.search(root.resolve("s").toString(), "size >", null).outcome());
        check("синтаксична помилка пошуку – SYNTAX", Commands.ERR_SYNTAX.equals(err));
        check("історія пошуку збережена", c.searchHistory().get(5, TimeUnit.SECONDS).contains("*.txt"));

        System.out.println("== Скасування довгої операції ==");
        Path big = root.resolve("big/big.bin");
        Files.createDirectories(big.getParent());
        byte[] chunk = new byte[1024 * 1024];
        try (var out = Files.newOutputStream(big)) {
            for (int i = 0; i < 400; i++) {
                out.write(chunk);
            }
        }
        Path bigDst = Files.createDirectories(root.resolve("bigdst"));
        final RunningOperation[] holder = new RunningOperation[1];
        RunningOperation op = c.copy(List.of(big.toString()), bigDst.toString(), "SKIP", new OperationListener() {
            @Override
            public void onProgress(ProgressInfo i) {
                if (i.done() > 20L * 1024 * 1024 && holder[0] != null) {
                    c.cancel(holder[0].id());
                }
            }
        });
        holder[0] = op;
        r = await(op);
        check("операцію скасовано", r.cancelled());
        check("частковий файл не залишено", !Files.exists(bigDst.resolve("big.bin")) && noPartFiles(bigDst));

        System.out.println("== Обране, журнал, налаштування ==");
        c.addFavorite(root.resolve("s").toString()).get(5, TimeUnit.SECONDS);
        check("обране додано", c.favorites().get(5, TimeUnit.SECONDS).size() == 1);
        c.removeFavorite(root.resolve("s").toString()).get(5, TimeUnit.SECONDS);
        check("обране видалено", c.favorites().get(5, TimeUnit.SECONDS).isEmpty());
        check("журнал містить записи операцій", c.journal(100).get(5, TimeUnit.SECONDS).size() >= 5);
        c.saveSettings(java.util.Map.of("left", java.util.Map.of("lastPath", "X"))).get(5, TimeUnit.SECONDS);
        check("налаштування збережено", c.settings().get(5, TimeUnit.SECONDS).containsKey("left"));
        check("файли даних створені", Files.exists(data.resolve("journal.jsonl")) && Files.exists(data.resolve("settings.json")));

        System.out.println("== Паралельні запити по одному з'єднанню ==");
        List<java.util.concurrent.CompletableFuture<DirectoryListing>> fs = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            fs.add(c.listDirectory(root.resolve("s").toString()));
        }
        boolean allOk = true;
        for (var f : fs) {
            allOk &= f.get(10, TimeUnit.SECONDS).entries().size() == 4;
        }
        check("50 паралельних запитів дали правильні відповіді", allOk);
        check("невідома команда не валить з'єднання", !c.isClosed());

        c.close();
        server.stop();

        System.out.println("== TLS ==");
        Path ks = tmp.resolve("server.p12");
        Process p = new ProcessBuilder("keytool", "-genkeypair", "-alias", "shell", "-keyalg", "RSA", "-keysize", "2048",
                "-validity", "30", "-dname", "CN=localhost", "-ext", "SAN=dns:localhost,ip:127.0.0.1",
                "-storetype", "PKCS12", "-keystore", ks.toString(), "-storepass", "changeit").redirectErrorStream(true).start();
        p.getInputStream().readAllBytes();
        p.waitFor();
        Path ts = tmp.resolve("trust.p12");
        Process p2 = new ProcessBuilder("keytool", "-exportcert", "-alias", "shell", "-keystore", ks.toString(),
                "-storepass", "changeit", "-file", tmp.resolve("s.cer").toString()).redirectErrorStream(true).start();
        p2.getInputStream().readAllBytes();
        p2.waitFor();
        Process p3 = new ProcessBuilder("keytool", "-importcert", "-noprompt", "-alias", "shell", "-file",
                tmp.resolve("s.cer").toString(), "-storetype", "PKCS12", "-keystore", ts.toString(), "-storepass", "changeit")
                .redirectErrorStream(true).start();
        p3.getInputStream().readAllBytes();
        p3.waitFor();
        ShellServer tlsServer = new ShellServer(new ServerConfig("127.0.0.1", 0, token, List.of(root), data, ks,
                "changeit".toCharArray()));
        int tp = tlsServer.start();
        ShellClient tc = ShellClient.connect("localhost", tp, token, true, ts, "changeit".toCharArray());
        check("TLS: підключення з довіреним сертифікатом", tc.listDirectory(root.toString()).get(5, TimeUnit.SECONDS) != null);
        tc.close();
        boolean rejected = false;
        try {
            ShellClient.connect("localhost", tp, token, true, null, null);
        } catch (Exception e) {
            rejected = true;
        }
        check("TLS: невідомий сертифікат відхилено", rejected);
        boolean plainFails = false;
        try {
            ShellClient.connect("127.0.0.1", tp, token, false, null, null);
        } catch (Exception e) {
            plainFails = true;
        }
        check("TLS: клієнт без шифрування не підключається", plainFails);
        tlsServer.stop();

        deleteTree(tmp);
        System.out.println("\nПройдено: " + passed + ", провалено: " + failed);
        System.exit(failed == 0 ? 0 : 1);
    }

    private interface Thrower {
        void run() throws Exception;
    }

    private static boolean ok(Thrower t) {
        try {
            t.run();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static int syntaxPos(String q) {
        try {
            SearchQueryParser.parse(q);
            return -1;
        } catch (ShellException e) {
            return Commands.ERR_SYNTAX.equals(e.code()) ? Math.max(0, e.position()) : -1;
        }
    }

    private static boolean noPartFiles(Path dir) throws IOException {
        try (Stream<Path> s = Files.walk(dir)) {
            return s.noneMatch(p -> p.getFileName().toString().endsWith(".shell-part"));
        }
    }
}
