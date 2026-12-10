package ua.kpi.shell;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.runner.JUnitCore;
import org.junit.runner.Result;
import org.junit.runner.notification.Failure;

/**
 * Запуск усіх модульних тестів: знаходить у каталозі скомпільованих тестів класи, назва яких
 * закінчується на «Test», і виконує їх за допомогою JUnit. Код виходу 0 – усі тести пройдено.
 */
public final class RunTests {
    public static void main(String[] args) throws Exception {
        Path root = Paths.get(args.length > 0 ? args[0] : "outtest");
        List<Class<?>> classes = new ArrayList<>();
        try (Stream<Path> s = Files.walk(root)) {
            for (Path p : (Iterable<Path>) s.sorted()::iterator) {
                String rel = root.relativize(p).toString();
                if (rel.endsWith("Test.class")) {
                    String name = rel.substring(0, rel.length() - ".class".length())
                            .replace('/', '.').replace('\\', '.');
                    classes.add(Class.forName(name));
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("Не вдалося прочитати " + root, e);
        }
        int total = 0;
        int failed = 0;
        for (Class<?> c : classes) {
            Result r = JUnitCore.runClasses(c);
            total += r.getRunCount();
            failed += r.getFailureCount();
            System.out.printf("%-60s run=%-3d failed=%d%n", c.getName(), r.getRunCount(), r.getFailureCount());
            for (Failure f : r.getFailures()) {
                System.out.println("    FAIL " + f.getTestHeader() + ": " + f.getMessage());
            }
        }
        System.out.println("----");
        System.out.println("Tests run: " + total + ", failed: " + failed);
        System.exit(failed == 0 && total > 0 ? 0 : 1);
    }
}
