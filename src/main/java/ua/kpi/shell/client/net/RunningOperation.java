package ua.kpi.shell.client.net;

import java.util.concurrent.CompletableFuture;

/** Запущена на сервері операція: ідентифікатор для скасування та майбутній підсумок. */
public record RunningOperation(long id, CompletableFuture<OperationOutcome> outcome) {
}
