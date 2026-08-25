package gg.fotia.cosmetic.util;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

public final class SerialOperationQueue<K> {
    private final ConcurrentHashMap<K, CompletableFuture<Void>> tails = new ConcurrentHashMap<>();

    public <T> CompletableFuture<T> submit(K key, Supplier<CompletableFuture<T>> operation) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(operation, "operation");
        CompletableFuture<T> result = new CompletableFuture<>();
        AtomicReference<CompletableFuture<Void>> created = new AtomicReference<>();

        tails.compute(key, (ignored, previous) -> {
            CompletableFuture<Void> start = previous == null
                    ? CompletableFuture.completedFuture(null)
                    : previous.handle((value, throwable) -> null);
            CompletableFuture<Void> next = start.thenCompose(value -> invoke(operation))
                    .handle((operationResult, throwable) -> {
                        if (throwable == null) {
                            result.complete(operationResult);
                        } else {
                            result.completeExceptionally(throwable);
                        }
                        return null;
                    });
            created.set(next);
            return next;
        });
        CompletableFuture<Void> tail = created.get();
        tail.whenComplete((value, throwable) -> tails.remove(key, tail));
        return result;
    }

    private <T> CompletableFuture<T> invoke(Supplier<CompletableFuture<T>> operation) {
        try {
            return operation.get();
        } catch (Throwable throwable) {
            return CompletableFuture.failedFuture(throwable);
        }
    }
}
