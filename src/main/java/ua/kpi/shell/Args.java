package ua.kpi.shell;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Розбір аргументів командного рядка виду --ключ [значення]. */
final class Args {
    static final String USAGE = """
            Використання:
              Shell                                     локальний режим (вікно програми)
              Shell --connect host:port --token T [--tls --truststore файл.p12 --storepass пароль]
              Shell --server --token T [--host 0.0.0.0] [--port 5050] [--root КАТАЛОГ]... [--data КАТАЛОГ]
                    [--keystore файл.p12 --storepass пароль]
            """;
    private static final List<String> FLAGS = List.of("server", "tls", "help");

    private Args() {
    }

    static Map<String, List<String>> parse(String[] args) {
        Map<String, List<String>> m = new LinkedHashMap<>();
        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            if (!a.startsWith("--")) {
                throw new IllegalArgumentException("Невідомий аргумент: " + a);
            }
            String key = a.substring(2);
            List<String> values = m.computeIfAbsent(key, k -> new ArrayList<>());
            if (!FLAGS.contains(key)) {
                if (i + 1 >= args.length) {
                    throw new IllegalArgumentException("Для --" + key + " потрібне значення");
                }
                values.add(args[++i]);
            }
        }
        return m;
    }

    static String first(Map<String, List<String>> m, String key) {
        List<String> l = m.get(key);
        return l == null || l.isEmpty() ? null : l.get(0);
    }

    static String firstOr(Map<String, List<String>> m, String key, String def) {
        String v = first(m, key);
        return v == null ? def : v;
    }

    static List<String> all(Map<String, List<String>> m, String key) {
        return m.getOrDefault(key, List.of());
    }
}
