package io.github.danieltuerk.selectrix4java.bus;

import io.github.danieltuerk.selectrix4java.bus.consumption.AbstractBusDataConsumer;
import io.github.danieltuerk.selectrix4java.bus.consumption.AllBusDataConsumer;
import io.github.danieltuerk.selectrix4java.bus.consumption.BusAddressData;
import io.github.danieltuerk.selectrix4java.bus.consumption.BusAddressDataConsumer;
import io.github.danieltuerk.selectrix4java.bus.consumption.BusBitConsumer;
import io.github.danieltuerk.selectrix4java.bus.consumption.BusMultiAddressDataConsumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The dispatcher stores all values for each address of the SX bus channels. To receive the values it implements {@link
 * BusDataReceiver}. For each value which has changed, the registered {@link AbstractBusDataConsumer}s are informed.
 * <p>
 * The consumers are called asynchronously. Each consumer gets its calls one after another in the order the values were
 * received, starting with the initial state, so the newest value is always the last one. A slow consumer only delays
 * its own calls.
 *
 * @author Daniel Tuerk
 */
public class BusDataDispatcher implements BusDataReceiver {

    private static final Logger log = LoggerFactory.getLogger(BusDataDispatcher.class);
    /**
     * Service to call the consumers asynchronously.
     */
    private final ExecutorService executorService;
    /**
     * Hold the actual data of the bus. Used to compare old and new bit data for each bus to identify changes.
     */
    private final Map<Integer, byte[]> busData = new ConcurrentHashMap<>();

    /**
     * Consumers to call for bus data changes.
     */
    private final List<AbstractBusDataConsumer> consumers = new CopyOnWriteArrayList<>();

    /**
     * Queue to call each consumer in order. Consumers which are equal share the queue. The number of queues is limited
     * by the number of different consumers.
     */
    private final Map<AbstractBusDataConsumer, ConsumerQueue> consumerQueues = new ConcurrentHashMap<>();

    /**
     * Create dispatcher with an executor service which uses a virtual thread for the calls of a consumer.
     */
    public BusDataDispatcher() {
        executorService = Executors.newVirtualThreadPerTaskExecutor();
    }

    /**
     * Return the registered consumers of the given type.
     *
     * @param type class of type for consumers to return
     * @param <T> type of {@link AbstractBusDataConsumer}
     * @return collection of consumers for the given type or empty collection
     */
    private <T extends AbstractBusDataConsumer> Collection<T> getConsumersOfType(
        Collection<AbstractBusDataConsumer> consumers, final Class<? extends T> type) {
        List<T> filtered = new ArrayList<>();
        for (AbstractBusDataConsumer consumer : consumers) {
            if (type.isAssignableFrom(consumer.getClass())) {
                filtered.add((type.cast(consumer)));
            }
        }
        return Collections.unmodifiableList(filtered);
    }

    /**
     * Return the current values of all addresses for the given SX bus.
     *
     * @param busNr number of the SX bus (e.g.0 or 1)
     * @return byte array which represents the address as index with the byte value of the address.
     */
    public byte[] getData(int busNr) {
        if (busData.containsKey(busNr)) {
            return busData.get(busNr);
        }
        throw new RuntimeException(String.format("no bus found for number '%d'", busNr));
    }

    /**
     * Register a new consumer to get state changed of for the values of an address from an SX bus. To get the values
     * of all addresses use the {@link io.github.danieltuerk.selectrix4java.bus.consumption.AllBusDataConsumer}. Consumer is called
     * initially with the actual data values after registration. The initial call is done when this method returns,
     * except if it's called from a consumer call, which can't wait for the other consumers.
     *
     * @param consumer {@link AbstractBusDataConsumer}
     */
    public void registerConsumer(final AbstractBusDataConsumer consumer) {
        registerConsumers(List.of(consumer));
    }

    /**
     * Register given list of {@link AbstractBusDataConsumer}s.
     *
     * @param consumers list of {@link AbstractBusDataConsumer} to register
     * @see #registerConsumer(AbstractBusDataConsumer)
     */
    public void registerConsumers(List<AbstractBusDataConsumer> consumers) {
        final List<CompletableFuture<Void>> initialCalls = new ArrayList<>();

        // same lock as received(): the initial state is queued before any change which is received afterwards,
        // otherwise a change could overtake the initial state, which would then overwrite the newer value
        synchronized (this) {
            this.consumers.addAll(consumers);

            for (Map.Entry<Integer, byte[]> bus : busData.entrySet()) {
                callConsumers(consumers, bus.getKey(), bus.getValue(), bus.getValue(), true, initialCalls);
            }
        }

        // wait outside of the lock, the consumers must not block the receiving of data
        if (!ConsumerQueue.isInConsumerCall()) {
            initialCalls.forEach(CompletableFuture::join);
        }
    }

    /**
     * Unregister the given consumer.
     *
     * @param consumer {@link AbstractBusDataConsumer}
     */
    public void unregisterConsumer(AbstractBusDataConsumer consumer) {
        consumers.remove(consumer);
    }

    /**
     * Unregister all given consumers.
     *
     * @param consumers list of {@link AbstractBusDataConsumer}
     */
    public void unregisterConsumers(List<AbstractBusDataConsumer> consumers) {
        this.consumers.removeAll(consumers);
    }

    /**
     * Reset to initial state by unregister all consumers and clear the data cache.
     */
    public synchronized void reset() {
        consumers.clear();
        busData.clear();
        consumerQueues.clear();
    }

    @Override
    public synchronized void received(final int busNr, byte[] data) {
        final boolean initialCall;
        final byte[] oldData;

        if (busData.containsKey(busNr)) {
            initialCall = false;
            oldData = busData.get(busNr);

        } else {
            initialCall = true;
            // first received data of the bus nr; set initial states to 0 for each address
            oldData = new byte[data.length];
            Arrays.fill(oldData, (byte) 0);
        }

        // call registered consumer
        callConsumers(consumers, busNr, data, oldData, initialCall, new ArrayList<>());

        // store actual data to compare as old data by next call
        busData.put(busNr, data);
    }

    /**
     * Call the registered consumers for the given bus data. Changes of bus data can be checked from the new and old
     * data to call consumers.
     *
     * @param consumers consumers to call
     * @param busNr number of bus
     * @param data new data of the bus
     * @param oldData old data of the bus
     * @param initialCall indicate the first call of the given consumers
     * @param calls collects the futures of the queued calls, they complete after the consumer was called
     */
    private void callConsumers(List<AbstractBusDataConsumer> consumers, int busNr, byte[] data, byte[] oldData,
                               boolean initialCall, Collection<CompletableFuture<Void>> calls) {
        final Collection<AbstractBusDataConsumer> consumersToCall = new ArrayList<>(consumers);

        // call the multi address consumers
        Collection<BusMultiAddressDataConsumer> multiAddressConsumers = getConsumersOfType(consumersToCall,
            BusMultiAddressDataConsumer.class);
        for (final BusMultiAddressDataConsumer multiAddressDataConsumer : multiAddressConsumers) {
            fireMultiAddressChange(multiAddressDataConsumer, busNr, oldData, data, initialCall, calls);
        }
        consumersToCall.removeAll(multiAddressConsumers);

        // fire changes one after another for each address
        for (int address = 0; address < data.length; address++) {
            // skip the multiplex counter of FCC (address 111) TODO refactor to FCCImpl
            if (address != 111) {
                if (initialCall || data[address] != oldData[address]) {
                    if (log.isTraceEnabled()
                        // TODO what is 112?
                        && (address > 0 && address != 112)
                        // only non-zero values for data change
                        && (oldData[address] >0 && data[address] > 0)) {
                        log.trace("data changed (initial: {}) - bus: {}, address: {}, old: {}, new: {}",
                            initialCall, busNr, address, oldData[address], data[address]);
                    }
                    for (AbstractBusDataConsumer consumer : consumersToCall) {
                        switch (consumer) {
                            case AllBusDataConsumer allBusDataConsumer ->
                                callAllBusDataConsumers(busNr, address, oldData[address], data[address],
                                        allBusDataConsumer, calls);
                            case BusBitConsumer busBitConsumer ->
                                callBitAddressConsumer(busBitConsumer, busNr, address, oldData[address],
                                        data[address], initialCall, calls);
                            case BusAddressDataConsumer busAddressDataConsumer ->
                                callBusAddressDataConsumer(busAddressDataConsumer, busNr, address,
                                        oldData[address], data[address], calls);
                            default -> {
                                String errorMsg = "unknown consumer: " + consumer.getClass().getName();
                                log.error(errorMsg);
                                throw new RuntimeException(errorMsg);
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * Queue the call of the consumer, which is done asynchronously after the earlier calls of the same consumer.
     *
     * @param consumer consumer to call
     * @param call     call of the consumer
     * @param calls    collects the future of the queued call
     */
    private void queueCall(AbstractBusDataConsumer consumer, Runnable call,
                           Collection<CompletableFuture<Void>> calls) {
        calls.add(consumerQueues.computeIfAbsent(consumer, key -> new ConsumerQueue(executorService)).submit(call));
    }

    /**
     * Call the {@link AllBusDataConsumer}.
     *
     * @param busNr number of bus
     * @param address address of bus
     * @param oldData old data of address
     * @param newData new data of address
     * @param consumer consumer to call
     * @param calls collects the future of the queued call
     */
    private void callAllBusDataConsumers(final int busNr, final int address, final int oldData, final int newData,
                                         final AllBusDataConsumer consumer, Collection<CompletableFuture<Void>> calls) {
        queueCall(consumer, () -> consumer.valueChanged(busNr, address, oldData, newData), calls);
    }

    /**
     * Call the {@link BusBitConsumer}.
     *
     * @param busNr number of bus
     * @param address address of bus
     * @param oldData old data of address
     * @param newData new data of address
     * @param consumer consumer to call
     * @param initialCall indicate the first call for the given consumer
     * @param calls collects the future of the queued call
     */
    private void callBitAddressConsumer(final BusBitConsumer consumer, final int busNr, final int address,
                                        final int oldData, final int newData, boolean initialCall, Collection<CompletableFuture<Void>> calls) {
        // detect change of bit
        if (consumer.getAddress() == address && consumer.getBus() == busNr) {
            final boolean oldBitState = BigInteger.valueOf(oldData).testBit(consumer.getBit() - 1);
            final boolean newBitState = BigInteger.valueOf(newData).testBit(consumer.getBit() - 1);
            if (initialCall || oldBitState != newBitState) {
                queueCall(consumer, () -> consumer.valueChanged(oldBitState ? 1 : 0, newBitState ? 1 : 0), calls);
            }
        }
    }

    /**
     * Call the {@link BusAddressDataConsumer}.
     *
     * @param busNr number of bus
     * @param address address of bus
     * @param oldData old data of address
     * @param newData new data of address
     * @param consumer consumer to call
     * @param calls collects the future of the queued call
     */
    private void callBusAddressDataConsumer(final BusAddressDataConsumer consumer, final int busNr, final int address,
                                            final int oldData, final int newData,
                                            Collection<CompletableFuture<Void>> calls) {
        if (consumer.getAddress() == address && consumer.getBus() == busNr) {
            queueCall(consumer, () -> consumer.valueChanged(oldData, newData), calls);
        }
    }

    /**
     * Call the {@link io.github.danieltuerk.selectrix4java.bus.consumption.BusMultiAddressDataConsumer} s for data value
     * changes of at least one of the addresses.
     *
     * @param multiAddressDataConsumer consumer to call
     * @param busNr number of bus
     * @param oldData old data of bus
     * @param data new data of bus
     * @param initialCall {@code true} to fire instead of same old and new data value
     * @param calls collects the future of the queued call
     */
    private void fireMultiAddressChange(final BusMultiAddressDataConsumer multiAddressDataConsumer, int busNr,
                                        byte[] oldData, byte[] data, boolean initialCall, Collection<CompletableFuture<Void>> calls) {
        boolean anyAddressDataChanged = false;
        if (busNr == multiAddressDataConsumer.getBus()) {
            // detect change of any address of consumer
            for (int addressIndex = 0; addressIndex < multiAddressDataConsumer.getAddresses().length; addressIndex++) {
                int busAddress = multiAddressDataConsumer.getAddresses()[addressIndex];
                if (data[busAddress] != oldData[busAddress]) {
                    anyAddressDataChanged = true;
                }
            }
            if (anyAddressDataChanged || initialCall) {
                // collect data for all addresses to send data
                final Set<BusAddressData> busAddressData = new HashSet<>();
                // iterate again to avoid creation of endless address data objects
                for (int addressIndex = 0; addressIndex < multiAddressDataConsumer.getAddresses().length;
                    addressIndex++) {
                    int busAddress = multiAddressDataConsumer.getAddresses()[addressIndex];
                    busAddressData.add(new BusAddressData(busNr, busAddress, oldData[busAddress], data[busAddress]));
                }
                queueCall(multiAddressDataConsumer, () -> multiAddressDataConsumer.valueChanged(busAddressData),
                        calls);
            }
        }
    }
}
