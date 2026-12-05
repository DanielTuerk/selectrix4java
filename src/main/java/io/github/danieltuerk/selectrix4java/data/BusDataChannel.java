package io.github.danieltuerk.selectrix4java.data;

import io.github.danieltuerk.selectrix4java.bus.BusDataReceiver;
import io.github.danieltuerk.selectrix4java.data.recording.BusDataRecorder;
import io.github.danieltuerk.selectrix4java.device.DeviceAccessException;
import io.github.danieltuerk.selectrix4java.device.serial.SerialPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collections;
import java.util.Deque;
import java.util.LinkedList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * The channel communicate with the device to execute read and write operations. Each operation is an {@link
 * io.github.danieltuerk.selectrix4java.data.AbstractSerialAccessTask}. The tasks can be put into the queue to execute by calling
 * {@link io.github.danieltuerk.selectrix4java.data.BusDataChannel#send(BusData)}. The queue is polled after a delay to execute a
 * task. If no task is present in the queue, the channel send the {@link ReadBlockTask} to read the actual values from
 * the SX bus. State changes of the values are published to the given {@link io.github.danieltuerk.selectrix4java.bus.BusDataReceiver}.
 *
 * @author Daniel Tuerk
 */
public class BusDataChannel {

    /**
     * Delay between each task.
     */
    public static final long DELAY_IN_MS = 77L;
    //public static final long DELAY_IN_MS = 55L;

    private static final Logger log = LoggerFactory.getLogger(BusDataChannel.class);
    /**
     * Max errors to receive until shutdown channel.
     */
    private static final int MAX_ERROR_COUNT = 2;
    /**
     * Queue to execute the tasks as FIFO.
     */
    private final Deque<AbstractSerialAccessTask> queue = new LinkedBlockingDeque<>();
    private final ScheduledExecutorService scheduledExecutorService;
    private final ExecutorService serialTaskExecutor;

    /**
     * Connected device to read and write.
     */
    private final SerialPort serialPort;

    /**
     * Receivers which are called by reading the input stream of the device by the {@link
     * io.github.danieltuerk.selectrix4java.data.ReadBlockTask}.
     */
    private final List<BusDataReceiver> receivers = Collections.synchronizedList(new LinkedList<>());
    /**
     * Callback for the state of the channel to open and close the channel.
     */
    private ChannelStateCallback callback;
    /**
     * Flag to pause the channel.
     */
    private volatile boolean paused = false;

    /**
     * Count of bus communication errors in a row.
     */
    private int errorCount = 0;

    /**
     * Create a new channel for the given IO streams of the connected device. Default {@link
     * io.github.danieltuerk.selectrix4java.bus.BusDataReceiver} must be set. Additional receivers can be added at runtime. {@link
     * #addBusDataReceiver}
     *
     * @param serialPort opened {@link SerialPort}
     * @param receiver {@link io.github.danieltuerk.selectrix4java.bus.BusDataReceiver} to receive the values of the read operations
     */
    public BusDataChannel(SerialPort serialPort, BusDataReceiver receiver) {
        this.serialPort = serialPort;
        this.receivers.add(receiver);

        scheduledExecutorService = Executors.newSingleThreadScheduledExecutor();
        serialTaskExecutor = Executors.newSingleThreadExecutor();
    }

    /**
     * Start the channel to schedule to read the stream with the {@link #DELAY_IN_MS}.
     * Or execute a queued send operation.
     */
    public void start() {
        errorCount = 0;

        /*
         * Establish a deterministic initial state before the first real read: dispatch an
         * all-zeros block for both buses so every consumer receives its initial callback
         * (e.g. rail voltage off, blocks free). The first real block then arrives as plain
         * data changes against this zero baseline. Historically this zero baseline was
         * delivered by accident - the first read returned no/partial data and the stale
         * zero-filled reply buffer was dispatched anyway - which broke once the serial
         * implementations delivered a complete block on the first read.
         */
        for (BusDataReceiver receiver : receivers) {
            receiver.received(0, new byte[ReadBlockTask.LENGTH_OF_DATA_REPLY / 2]);
            receiver.received(1, new byte[ReadBlockTask.LENGTH_OF_DATA_REPLY / 2]);
        }

        final ReadBlockTask readBlockTask = new ReadBlockTask(serialPort);
        // poll the queue
        scheduledExecutorService.scheduleWithFixedDelay(() -> {
            if (!paused) {
                AbstractSerialAccessTask task;
                // check for the next task to execute
                if (!queue.isEmpty()) {
                    task = queue.poll();
                } else {
                    // as default: execute the read task
                    task = readBlockTask;
                    task.setReceivers(receivers);
                }
                try {
                    if (serialTaskExecutor.submit(task).get()) {
                        errorCount = 0;
                    } else {
                        errorCount++;
                        if (errorCount >= MAX_ERROR_COUNT) {
                            log.warn("close channel by reaching error count: {}", errorCount);
                            shutdownNow();
                        }
                    }
                } catch (InterruptedException e) {
                    log.error("serial access interrupted", e);
                    shutdownNow();
                } catch (ExecutionException e) {
                    log.error("execution error of serial access", e);
                    shutdownNow();
                }
            }
        }, 200, DELAY_IN_MS, TimeUnit.MILLISECONDS);
    }

    /**
     * Pause the running channel.
     */
    public void pause() {
        paused = true;
        log.info("bus data channel paused");
    }

    /**
     * Resume the paused channel.
     */
    public void resume() {
        if (paused) {
            paused = false;
            log.info("bus data channel resumed");
        } else {
            log.warn("can't resume bus data channel, it's not paused!");
        }
    }

    /**
     * Send the given {@link io.github.danieltuerk.selectrix4java.data.BusData} to the output of the device. This call is
     * asynchronously executed from the queue.
     *
     * @param busData {@link io.github.danieltuerk.selectrix4java.data.BusData} to send
     */
    public void send(BusData busData) {
        queue.offer(new BusDataWriteTask(serialPort, busData));
    }

    /**
     * Send the given byte array to the output of the device. This call is asynchronously executed from the queue.
     *
     * @param data bytes to send
     * @param expectedAnswer expected reply bytes
     */
    public void send(byte[] data, byte[] expectedAnswer) {
        queue.offer(new WriteTask(serialPort, data, expectedAnswer));
    }

    /**
     * Execute the given access on the thread which also executes the read and write tasks. Waits for a running task
     * to finish, so that only one request is open on the device at a time. Also works while the channel is paused.
     *
     * @param access access to execute
     * @return result of the access
     * @throws DeviceAccessException if the channel is closed or the access fails
     */
    public <T> T executeExclusive(Callable<T> access) throws DeviceAccessException {
        try {
            return serialTaskExecutor.submit(access).get();
        } catch (RejectedExecutionException e) {
            throw new DeviceAccessException("bus data channel is closed", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new DeviceAccessException("serial access interrupted", e);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof DeviceAccessException cause) {
                throw cause;
            }
            throw new DeviceAccessException("serial access failed", e);
        }
    }

    /**
     * Stop the async executions.
     */
    public void shutdownNow() {
        serialTaskExecutor.shutdownNow();
        scheduledExecutorService.shutdownNow();
        if (callback != null) {
            callback.channelClosed();
        }
    }

    /**
     * Set the callback to be informed about the state of the channel.
     *
     * @param callback {@link ChannelStateCallback}
     */
    public void setCallback(ChannelStateCallback callback) {
        this.callback = callback;
    }

    /**
     * Add the given recorder to receive read data.
     *
     * @param busDataRecorder recorder to add
     */
    public void addBusDataReceiver(BusDataRecorder busDataRecorder) {
        receivers.add(busDataRecorder);
    }

    /**
     * Remove the given, already registered recorder.
     *
     * @param busDataRecorder recorder to remove
     */
    public void removeBusDataReceiver(BusDataRecorder busDataRecorder) {
        receivers.remove(busDataRecorder);
    }

    /**
     * Check whether the given recorder is registered.
     *
     * @param busDataRecorder recorder to check
     * @return {@code true} if registered
     */
    public boolean containsBusDataReceiver(BusDataRecorder busDataRecorder) {
        return receivers.contains(busDataRecorder);
    }

    /**
     * Registered receivers.
     *
     * @return receivers
     */
    protected List<BusDataReceiver> getReceivers() {
        return receivers;
    }

    /**
     * Callback for the state of the channel.
     */
    public interface ChannelStateCallback {

        /**
         * The channel was closed.
         */
        void channelClosed();
    }
}
