package ua.kpi.shell;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import ua.kpi.shell.client.net.OperationListener;
import ua.kpi.shell.client.net.ProgressInfo;
import ua.kpi.shell.client.net.RunningOperation;
import ua.kpi.shell.client.net.ShellClient;
import ua.kpi.shell.common.EntryInfo;
import ua.kpi.shell.server.transport.ServerConfig;
import ua.kpi.shell.server.transport.ShellServer;

/** Вимірювання для нефункціональних вимог. */
public final class Bench {
    public static void main(String[] a) throws Exception {
        Path tmp = Files.createTempDirectory("bench");
        Path data = Files.createDirectories(tmp.resolve("data"));
        Path root = Files.createDirectories(tmp.resolve("root"));
        ShellServer s = new ShellServer(new ServerConfig("127.0.0.1", 0, "bench-token-1", List.of(root), data, null, null));
        int port = s.start();
        ShellClient c = ShellClient.connect("127.0.0.1", port, "bench-token-1", false, null, null);
        Path big = Files.createDirectories(root.resolve("big"));
        for (int i = 0; i < 10_000; i++) {
            Files.writeString(big.resolve("file" + i + ".txt"), "x");
        }
        long best = Long.MAX_VALUE, sum = 0;
        for (int i = 0; i < 7; i++) {
            long t = System.nanoTime();
            int n = c.listDirectory(big.toString()).get().entries().size();
            long ms = (System.nanoTime() - t) / 1_000_000;
            if (i > 0) { best = Math.min(best, ms); sum += ms; }
            if (i == 0) System.out.println("first list (cold) " + ms + " ms, entries=" + n);
        }
        System.out.println("list 10000 entries: best " + best + " ms, avg " + sum / 6 + " ms");
        // дерево для пошуку: 200 каталогів x 100 файлів = 20000
        Path tree = Files.createDirectories(root.resolve("tree"));
        for (int d = 0; d < 200; d++) {
            Path dd = Files.createDirectories(tree.resolve("d" + d));
            for (int f = 0; f < 100; f++) Files.writeString(dd.resolve("f" + f + (f % 10 == 0 ? ".log" : ".dat")), "y");
        }
        List<EntryInfo> found = new CopyOnWriteArrayList<>();
        long t = System.nanoTime();
        var out = c.search(tree.toString(), "ext = log AND size < 10KB", new OperationListener() {
            public void onFound(List<EntryInfo> e) { found.addAll(e); }
        }).outcome().get(60, TimeUnit.SECONDS);
        System.out.println("search over 20200 nodes: " + (System.nanoTime() - t) / 1_000_000 + " ms, found=" + out.found());
        // копіювання 300 МБ: пропускна здатність, кількість подій прогресу, затримка скасування
        Path bigf = root.resolve("src/big.bin");
        Files.createDirectories(bigf.getParent());
        byte[] chunk = new byte[1 << 20];
        try (var o = Files.newOutputStream(bigf)) { for (int i = 0; i < 300; i++) o.write(chunk); }
        Path dst = Files.createDirectories(root.resolve("dst"));
        int[] events = {0};
        t = System.nanoTime();
        c.copy(List.of(bigf.toString()), dst.toString(), "OVERWRITE", new OperationListener() {
            public void onProgress(ProgressInfo i) { events[0]++; }
        }).outcome().get(120, TimeUnit.SECONDS);
        long ms = (System.nanoTime() - t) / 1_000_000;
        System.out.println("copy 300 MB: " + ms + " ms (" + 300_000 / Math.max(ms, 1) + " MB/s), progress events=" + events[0]);
        // скасування
        long[] cancelAt = {0};
        RunningOperation[] h = new RunningOperation[1];
        Path dst2 = Files.createDirectories(root.resolve("dst2"));
        h[0] = c.copy(List.of(bigf.toString()), dst2.toString(), "OVERWRITE", new OperationListener() {
            boolean sent;
            public void onProgress(ProgressInfo i) {
                if (!sent && i.done() > 30L << 20) { sent = true; cancelAt[0] = System.nanoTime(); c.cancel(h[0].id()); }
            }
        });
        var r = h[0].outcome().get(60, TimeUnit.SECONDS);
        System.out.println("cancel latency: " + (System.nanoTime() - cancelAt[0]) / 1_000_000 + " ms, cancelled=" + r.cancelled());
        Runtime rt = Runtime.getRuntime();
        System.gc();
        System.out.println("heap used MB: " + (rt.totalMemory() - rt.freeMemory()) / (1 << 20));
        System.exit(0);
    }
}
