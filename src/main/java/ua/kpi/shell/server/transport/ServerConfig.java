package ua.kpi.shell.server.transport;

import java.nio.file.Path;
import java.util.List;

/**
 * Налаштування сервера.
 *
 * @param host         адреса прослуховування (127.0.0.1 для локального режиму)
 * @param port         порт; 0 – вибрати вільний
 * @param token        токен доступу
 * @param allowedRoots дозволені кореневі каталоги; порожній список – без обмежень
 * @param dataDir      каталог службових даних (журнал, обране, налаштування)
 * @param keyStore     файл сховища ключів PKCS12 для TLS або null (без шифрування)
 * @param keyStorePass пароль сховища ключів
 */
public record ServerConfig(String host, int port, String token, List<Path> allowedRoots, Path dataDir,
                           Path keyStore, char[] keyStorePass) {

    public static final int DEFAULT_PORT = 5050;

    public boolean tls() {
        return keyStore != null;
    }
}
