package io.github.danieltuerk.selectrix4java;

import java.util.Collection;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Dispatcher for calls of the registered listeners.
 * <p>
 * Listeners are called from the consumer threads of the bus while others are added or removed, so the collection is
 * thread-safe and a call iterates a snapshot of the listeners.
 *
 * @param <T> type of the registered listeners
 * @author Daniel Tuerk
 */
public class AbstractModuleDataDispatcher<T> {

    private final Collection<T> listeners = new CopyOnWriteArrayList<>();

    /**
     * Create new dispatcher without registered listeners.
     */
    public AbstractModuleDataDispatcher() {
    }

    /**
     * Register the given listener.
     *
     * @param listener listener to add
     */
    public void addListener(T listener) {
        listeners.add(listener);
    }

    /**
     * Remove the given listener.
     *
     * @param listener listener to remove
     */
    public void removeListener(T listener) {
        listeners.remove(listener);
    }

    /**
     * Remove all registered listeners.
     */
    public void removeAllListeners() {
        listeners.clear();
    }

    /**
     * Registered listeners.
     *
     * @return listeners
     */
    protected Collection<T> getListeners() {
        return listeners;
    }

}
