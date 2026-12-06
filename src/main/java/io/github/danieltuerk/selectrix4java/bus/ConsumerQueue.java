package io.github.danieltuerk.selectrix4java.bus;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Runs the calls of a consumer one after another in the order they were submitted, on threads of the given executor.
 * The calls of different queues run concurrently, so a slow consumer doesn't delay the others. Without the order a
 * later call could overtake an earlier one and the consumer would end with an outdated value.
 *
 * @author Daniel Tuerk
 */
final class ConsumerQueue {

    private static final Logger log = LoggerFactory.getLogger(ConsumerQueue.class);

    /**
     * {@code true} while the current thread runs a consumer call, waiting for another call would block.
     */
    private static final ThreadLocal<Boolean> IN_CONSUMER_CALL = ThreadLocal.withInitial(() -> false);

    private record Call(Runnable action, CompletableFuture<Void> done) {
    }

    private final Executor executor;
    private final Queue<Call> calls = new ConcurrentLinkedQueue<>();
    /**
     * {@code true} while a thread of the executor drains the queue, there is never more than one.
     */
    private final AtomicBoolean draining = new AtomicBoolean();

    ConsumerQueue(Executor executor) {
        this.executor = executor;
    }

    /**
     * @return {@code true} if the current thread runs a consumer call
     */
    static boolean isInConsumerCall() {
        return IN_CONSUMER_CALL.get();
    }

    /**
     * Append the call to the queue.
     *
     * @param action call of the consumer
     * @return future which completes after the call was executed, also if the consumer failed
     */
    CompletableFuture<Void> submit(Runnable action) {
        var call = new Call(action, new CompletableFuture<>());
        calls.add(call);
        startDraining();
        return call.done();
    }

    private void startDraining() {
        if (draining.compareAndSet(false, true)) {
            executor.execute(this::drain);
        }
    }

    private void drain() {
        try {
            Call call;
            while ((call = calls.poll()) != null) {
                run(call);
            }
        } finally {
            draining.set(false);
            // a call could have been added after the last poll, but before the flag was reset
            if (!calls.isEmpty()) {
                startDraining();
            }
        }
    }

    private void run(Call call) {
        IN_CONSUMER_CALL.set(true);
        try {
            call.action().run();
        } catch (Throwable e) {
            // a failing consumer must neither stop the following calls nor kill the thread silently
            log.error("consumer call failed", e);
        } finally {
            IN_CONSUMER_CALL.set(false);
            call.done().complete(null);
        }
    }
}
