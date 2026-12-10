package ua.kpi.shell.common;

/** Імена команд протоколу та службові ключі повідомлень. */
public final class Commands {
    private Commands() {
    }

    public static final String HELLO = "Hello";
    public static final String LIST_DRIVES = "ListDrives";
    public static final String LIST_DIRECTORY = "ListDirectory";
    public static final String MAKE_DIRECTORY = "MakeDirectory";
    public static final String COPY = "Copy";
    public static final String MOVE = "Move";
    public static final String DELETE = "Delete";
    public static final String SEARCH = "Search";
    public static final String CANCEL = "Cancel";
    public static final String GET_FAVORITES = "GetFavorites";
    public static final String ADD_FAVORITE = "AddFavorite";
    public static final String REMOVE_FAVORITE = "RemoveFavorite";
    public static final String GET_JOURNAL = "GetJournal";
    public static final String GET_SEARCH_HISTORY = "GetSearchHistory";
    public static final String GET_SETTINGS = "GetSettings";
    public static final String SAVE_SETTINGS = "SaveSettings";

    /** Коди помилок. */
    public static final String ERR_AUTH = "AUTH";
    public static final String ERR_FORBIDDEN = "FORBIDDEN";
    public static final String ERR_NOT_FOUND = "NOT_FOUND";
    public static final String ERR_INVALID = "INVALID";
    public static final String ERR_SYNTAX = "SYNTAX";
    public static final String ERR_IO = "IO";
    public static final String ERR_UNKNOWN_COMMAND = "UNKNOWN_COMMAND";
    public static final String ERR_INTERNAL = "INTERNAL";
}
