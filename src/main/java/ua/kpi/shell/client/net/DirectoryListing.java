package ua.kpi.shell.client.net;

import java.util.List;
import ua.kpi.shell.common.EntryInfo;

/** Вміст каталогу, отриманий від сервера (path – нормалізований шлях). */
public record DirectoryListing(String path, List<EntryInfo> entries) {
}
