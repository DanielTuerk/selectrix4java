package io.github.danieltuerk.selectrix4java.bus;

import io.github.danieltuerk.selectrix4java.bus.consumption.AllBusDataConsumer;
import io.github.danieltuerk.selectrix4java.bus.consumption.BusAddressData;
import io.github.danieltuerk.selectrix4java.bus.consumption.BusAddressDataConsumer;
import io.github.danieltuerk.selectrix4java.bus.consumption.BusMultiAddressDataConsumer;
import org.junit.Assert;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

/**
 * Tests for the order of the calls of the consumers of the {@link BusDataDispatcher}: a consumer has to get the
 * values in the order they were received, so that the newest value is always the last one.
 */
public class BusDataDispatcherTest {

    private static final int BUS = 1;
    private static final int ADDRESS = 2;

    /**
     * The initial state has to arrive before any change, even if the consumer is slow on the initial call. Otherwise
     * the initial state overwrites the newer value of the change.
     */
    @Test
    public void multiAddressConsumerReceivesInitialStateBeforeChanges() throws InterruptedException {
        var dispatcher = new BusDataDispatcher();
        dispatcher.received(BUS, new byte[112]);

        List<Integer> receivedValues = new CopyOnWriteArrayList<>();
        dispatcher.registerConsumer(new BusMultiAddressDataConsumer(BUS, ADDRESS) {
            @Override
            public void valueChanged(Collection<BusAddressData> data) {
                // the initial call has the same old and new value, only this call is slow
                boolean initialState = data.stream().allMatch(a -> a.oldDataValue() == a.newDataValue());
                if (initialState) {
                    sleep(300);
                }
                data.forEach(address -> receivedValues.add(address.newDataValue()));
            }
        });

        dispatcher.received(BUS, bus(ADDRESS, 10));

        await(() -> receivedValues.size() >= 2);
        Assert.assertEquals(List.of(0, 10), receivedValues);
    }

    /**
     * A slow call must not be overtaken by the following changes, the last call has the newest value.
     */
    @Test
    public void changesOfAConsumerArriveInTheOrderTheyWereReceived() throws InterruptedException {
        var dispatcher = new BusDataDispatcher();
        dispatcher.received(BUS, new byte[112]);

        List<Integer> receivedValues = new CopyOnWriteArrayList<>();
        var calls = new AtomicInteger();
        dispatcher.registerConsumer(new BusAddressDataConsumer(BUS, ADDRESS) {
            @Override
            public void valueChanged(int oldValue, int newValue) {
                // the first change is slow, the others are fast
                if (calls.incrementAndGet() == 2) {
                    sleep(200);
                }
                receivedValues.add(newValue);
            }
        });

        for (int value = 1; value <= 50; value++) {
            dispatcher.received(BUS, bus(ADDRESS, value));
        }

        await(() -> receivedValues.size() >= 51);
        var expected = new ArrayList<Integer>();
        for (int value = 0; value <= 50; value++) {
            expected.add(value);
        }
        Assert.assertEquals(expected, receivedValues);
    }

    /**
     * The order is kept for each type of consumer.
     */
    @Test
    public void allConsumerGetsTheChangesOfAnAddressInOrder() throws InterruptedException {
        var dispatcher = new BusDataDispatcher();
        dispatcher.received(BUS, new byte[112]);

        List<Integer> receivedValues = new CopyOnWriteArrayList<>();
        var calls = new AtomicInteger();
        dispatcher.registerConsumer(new AllBusDataConsumer() {
            @Override
            public void valueChanged(int bus, int address, int oldValue, int newValue) {
                if (bus == BUS && address == ADDRESS) {
                    if (calls.incrementAndGet() == 2) {
                        sleep(200);
                    }
                    receivedValues.add(newValue);
                }
            }
        });

        for (int value = 1; value <= 20; value++) {
            dispatcher.received(BUS, bus(ADDRESS, value));
        }

        await(() -> receivedValues.size() >= 21);
        Assert.assertEquals(20, (int) receivedValues.getLast());
        Assert.assertEquals(receivedValues.stream().sorted().toList(), receivedValues);
    }

    /**
     * A slow consumer doesn't delay the other consumers.
     */
    @Test
    public void slowConsumerDoesntBlockOthers() throws InterruptedException {
        var dispatcher = new BusDataDispatcher();
        dispatcher.received(BUS, new byte[112]);

        dispatcher.registerConsumer(new BusAddressDataConsumer(BUS, 3) {
            @Override
            public void valueChanged(int oldValue, int newValue) {
                if (newValue == 1) {
                    sleep(2000);
                }
            }
        });
        List<Integer> receivedValues = new CopyOnWriteArrayList<>();
        dispatcher.registerConsumer(new BusAddressDataConsumer(BUS, ADDRESS) {
            @Override
            public void valueChanged(int oldValue, int newValue) {
                receivedValues.add(newValue);
            }
        });

        var changed = bus(3, 1);
        changed[ADDRESS] = 7;
        dispatcher.received(BUS, changed);

        long start = System.currentTimeMillis();
        await(() -> receivedValues.size() >= 2);
        Assert.assertEquals(List.of(0, 7), receivedValues);
        Assert.assertTrue("other consumer was delayed", System.currentTimeMillis() - start < 1500);
    }

    /**
     * Consumers registered while data is received concurrently never end with an older value than the newest one.
     */
    @Test
    public void registrationDuringReceivingEndsWithTheNewestValue() throws InterruptedException {
        var dispatcher = new BusDataDispatcher();
        dispatcher.received(BUS, new byte[112]);
        int last = 3000;

        var receiver = new Thread(() -> {
            for (int value = 1; value <= last; value++) {
                dispatcher.received(BUS, bus(ADDRESS, value % 256));
                if (value % 100 == 0) {
                    sleep(1);
                }
            }
        });
        List<List<Integer>> allReceived = new ArrayList<>();
        receiver.start();
        for (int i = 0; i < 100; i++) {
            List<Integer> values = new CopyOnWriteArrayList<>();
            allReceived.add(values);
            dispatcher.registerConsumer(new BusAddressDataConsumer(BUS, ADDRESS) {
                @Override
                public void valueChanged(int oldValue, int newValue) {
                    values.add(newValue);
                }
            });
            sleep(1);
        }
        receiver.join();

        // the bus values are signed bytes
        int lastValue = (byte) (last % 256);
        await(() -> allReceived.stream().allMatch(values -> !values.isEmpty() && values.getLast() == lastValue));
        for (List<Integer> values : allReceived) {
            Assert.assertEquals("newest value has to be the last one", lastValue, (int) values.getLast());
        }
    }

    private static byte[] bus(int address, int value) {
        var data = new byte[112];
        data[address] = (byte) value;
        return data;
    }

    private static void await(BooleanSupplier condition) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 10000;
        while (!condition.getAsBoolean() && System.currentTimeMillis() < deadline) {
            Thread.sleep(10);
        }
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
