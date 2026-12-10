package ua.kpi.shell.client.net;

/** Хід виконання операції на сервері. total = 0 означає невідомий обсяг. */
public record ProgressInfo(long done, long total, long itemsDone, long itemsTotal, String current) {

    /** Частка виконання від 0 до 1 або -1, якщо обсяг невідомий. */
    public double fraction() {
        if (total > 0) {
            return Math.min(1.0, (double) done / total);
        }
        if (itemsTotal > 0) {
            return Math.min(1.0, (double) itemsDone / itemsTotal);
        }
        return -1;
    }
}
