package io.github.danieltuerk.selectrix4java.device.serial;

import io.github.danieltuerk.selectrix4java.block.FeedbackBlockModule;
import io.github.danieltuerk.selectrix4java.bus.BusAddress;
import io.github.danieltuerk.selectrix4java.bus.BusAddressBitListener;
import io.github.danieltuerk.selectrix4java.bus.BusAddressListener;
import io.github.danieltuerk.selectrix4java.bus.BusDataDispatcher;
import io.github.danieltuerk.selectrix4java.data.BusDataChannel;
import io.github.danieltuerk.selectrix4java.device.AbstractDevice;
import io.github.danieltuerk.selectrix4java.device.DeviceAccessException;
import io.github.danieltuerk.selectrix4java.device.ProgrammerException;
import io.github.danieltuerk.selectrix4java.device.RailVoltageListener;
import io.github.danieltuerk.selectrix4java.device.serial.ffm.Parity;
import io.github.danieltuerk.selectrix4java.device.serial.ffm.SerialConfig;
import io.github.danieltuerk.selectrix4java.device.serial.ffm.SerialPortImpl;
import io.github.danieltuerk.selectrix4java.device.serial.ffm.SerialPortService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.List;
import java.util.Scanner;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

/**
 * {@link io.github.danieltuerk.selectrix4java.device.Device} implementation for serial access like COM or USB.
 *
 * @author Daniel Tuerk
 */
public class SerialDevice extends AbstractDevice {

    private static final Logger log = LoggerFactory.getLogger(SerialDevice.class);

    /**
     * Default address for the rail voltage.
     */
    private static final int RAILVOLTAGE_ADDRESS = 109;
    private static final int RAILVOLTAGE_BIT = 8;

    /**
     * Default baud rate for the FCC.
     */
    public static final int DEFAULT_BAUD_RATE_FCC = 230400;

    /**
     * Default baud rate for the Staerz Interface.
     */
    public static final int DEFAULT_BAUD_RATE_STAERZ_INTERFACE = 19200;
    /**
     * Timeout in ms for the reply of a programmer command. The central unit answers after the decoder was
     * programmed: reading the SX1 base settings takes about 1.5 s, the extended settings about 11 s (measured with
     * firmware 1.14). The interface documentation warns that DCC and MM take "very long".
     */
    private static final int PROGRAMMER_TIMEOUT_MS = 30000;
    private static final byte[] LEAVE_PROGRAMMER_MODE = {(byte) 0x83, 0, 0, 0, 0};

    /**
     * OS port for the device to handle the I/O operations.
     */
    private SerialPort serialPort = null;

    /**
     * ID of the device in the OS. (e.g. COM4)
     */
    private final String deviceId;

    /**
     * Baud rate of the device.
     */
    private final int baudRate;

    /**
     * Create device to connect to a serial interface.
     *
     * @param deviceId {@link java.lang.String} OS device id
     * @param baudRate baud rate of the device
     */
    public SerialDevice(String deviceId, int baudRate) {
        this.deviceId = deviceId;
        this.baudRate = baudRate;
    }

    @Override
    public String getDeviceId() {
        return deviceId;
    }

    @Override
    protected BusDataChannel doConnect(BusDataDispatcher busDataDispatcher) throws DeviceAccessException {
        try {
            SerialPortService service = SerialServiceFactory.create();
            serialPort = SerialPortImpl.open(service, deviceId,
                SerialConfig.builder()
                    .baudRate(baudRate)
                    .dataBits(8)
                    .stopBits(1)
                    .parity(Parity.NONE)
                    .build()
            );
            return new BusDataChannel(serialPort, busDataDispatcher);
        } catch (Exception e) {
            throw new DeviceAccessException("can't connect to device for id %s".formatted(deviceId), e);
        }
    }

    /**
     * @see io.github.danieltuerk.selectrix4java.device.Device#disconnect()
     */
    @Override
    public void doDisconnect() {
        if (serialPort != null) {
            serialPort.close();
            serialPort = null;
        }
    }

    @Override
    public boolean isConnected() {
        return serialPort != null;
    }

    @Override
    protected void initSystemFormatListener() throws DeviceAccessException {
        getBusAddress(1, (byte) 110).addListener(new BusAddressListener() {

            @Override
            public void dataChanged(byte oldValue, byte newValue) {

                var wrappedOldValue = BigInteger.valueOf(oldValue);
                var wrappedNewValue = BigInteger.valueOf(newValue);
                int oldSystemFormat = wrappedOldValue.clearBit(5).clearBit(6).clearBit(7).intValue() & 0xff;
                int newSystemFormat = wrappedNewValue.clearBit(5).clearBit(6).clearBit(7).intValue() & 0xff;

                if (oldSystemFormat != newSystemFormat) {
                    fireSystemFormat(convertSystemFormat(newSystemFormat));
                }
            }

            private void fireSystemFormat(final SYSTEM_FORMAT systemFormat) {
                getSystemFormatListeners().forEach(
                    listener -> listener.systemFormatChanged(systemFormat));
            }
        });
    }

    /**
     * Convert the given data value for bits 1-4 to the {@link io.github.danieltuerk.selectrix4java.device.Device.SYSTEM_FORMAT}.
     *
     * @param systemFormat integer value of the system format
     * @return {@link io.github.danieltuerk.selectrix4java.device.Device.SYSTEM_FORMAT}
     */
    private SYSTEM_FORMAT convertSystemFormat(int systemFormat) {
        return switch (systemFormat) {
            case 0 -> SYSTEM_FORMAT.ONLY_SX1;
            case 2 -> SYSTEM_FORMAT.SX1_SX2;
            case 4 -> SYSTEM_FORMAT.SX1_SX2_DCC;
            case 6 -> SYSTEM_FORMAT.ONLY_DCC;
            case 5 -> SYSTEM_FORMAT.SX1_SX2_MM;
            case 7 -> SYSTEM_FORMAT.ONLY_MM;
            case 11 -> SYSTEM_FORMAT.SX1_SX2_DCC_MM;
            default -> SYSTEM_FORMAT.UNKNOWN;
        };
    }

    @Override
    protected void initRailVoltageListener() throws DeviceAccessException {
        getRailVoltageAddress().addListener(new BusAddressBitListener(RAILVOLTAGE_BIT) {
            @Override
            public void bitChanged(boolean oldValue, boolean newValue) {
                if (newValue) {
                    railVoltageSwitchedOn();
                } else {
                    railVoltageSwitchedOff();
                }
                // inform listeners
                for (RailVoltageListener listener : getRailVoltageListeners()) {
                    listener.changed(newValue);
                }
            }
        });
    }

    /**
     * Handle turned on rail voltage.
     */
    private void railVoltageSwitchedOn() {
        for (FeedbackBlockModule feedbackBlockModule : getFeedbackBlockModules()) {
            feedbackBlockModule.requestNewFeedbackData();
        }
    }

    /**
     * Handle turned off rail voltage.
     */
    private void railVoltageSwitchedOff() {
        // reset FeedbackModules;
        getFeedbackBlockModules().forEach(FeedbackBlockModule::reset);
    }

    /**
     * Read the actual value of the rail voltage.
     *
     * @return state
     */
    @Override
    public boolean getRailVoltage() throws DeviceAccessException {
        return BigInteger.valueOf(getRailVoltageAddress().getData()).testBit(RAILVOLTAGE_BIT);
    }

    /**
     * Change rail voltage.
     *
     * @param state {@link java.lang.Boolean} state
     */
    public void setRailVoltage(boolean state) throws DeviceAccessException {
        BusAddress busAddress = getBusAddress(1, (byte) 255);
        if (state) {
            busAddress.sendData((byte) 1);
        } else {
            busAddress.sendData((byte) 0);
        }
    }


    @Override
    public BusAddress getRailVoltageAddress() throws DeviceAccessException {
        return getBusAddress(1, (byte) RAILVOLTAGE_ADDRESS);
    }

    @Override
    public void switchDeviceSystemFormat() {
        sendNative(new byte[]{(byte) 131, (byte) 160, (byte) 0, (byte) 0, (byte) 0},
                new byte[]{(byte) 0, (byte) 0, (byte) 0});
    }

    @Override
    public SYSTEM_FORMAT getActualSystemFormat() throws DeviceAccessException {
        BigInteger wrappedData = BigInteger.valueOf(getBusAddress(0, (byte) 110).getData());
        return convertSystemFormat(wrappedData.clearBit(5).clearBit(6).clearBit(7).intValue() & 0xff);
    }

    @Override
    protected byte[] sendProgrammerCommand(byte[] data, int expectedLength) throws DeviceAccessException {
        return executeExclusive(() -> writeAndAwaitReply(data, expectedLength));
    }

    @Override
    protected byte[] queryFirmwareVersion() throws DeviceAccessException {
        // exclusive on the serial thread: no bus read can interleave, also not while the bus isn't paused
        return executeExclusive(() -> writeAndAwaitReply(new byte[]{(byte) 0x81}, 7));
    }

    @Override
    protected void tearDownProgrammerMode() throws DeviceAccessException {
        var reply = executeExclusive(() -> writeAndAwaitReply(LEAVE_PROGRAMMER_MODE, 3));
        if (!Arrays.equals(reply, new byte[3])) {
            throw new ProgrammerException("can't leave the programmer mode, reply: %s"
                    .formatted(Arrays.toString(ByteUtil.toUnsigned(reply))));
        }
    }

    private byte[] writeAndAwaitReply(byte[] data, int expectedLength) throws ProgrammerException {
        discardPendingInput();

        log.debug("programmer write: {}", ByteUtil.toUnsigned(data));
        serialPort.write(data);

        var buf = new byte[expectedLength];
        int reply = serialPort.read(buf, PROGRAMMER_TIMEOUT_MS);
        if (reply != expectedLength) {
            throw new ProgrammerException("incomplete programmer reply: received %d of %d bytes"
                    .formatted(reply, expectedLength));
        }
        log.debug("programmer reply: {}", ByteUtil.toUnsigned(buf));
        return buf;
    }

    /**
     * Drop bytes of a late reply, which would otherwise be taken as the answer of the next command.
     */
    private void discardPendingInput() {
        var buf = new byte[256];
        int discarded = serialPort.readNonBlocking(buf);
        if (discarded > 0) {
            log.warn("discarded {} pending bytes", discarded);
        }
    }

    @Override
    public String toString() {
        return "SerialDevice{deviceId='%s', connected='%s'}".formatted(deviceId, isConnected());
    }

    /**
     * Test main method to send commands by console and print the output.
     *
     * @param ignoredArgs ignored
     */
    static void main(String[] ignoredArgs) {
        List<SerialPortLister.PortInfo> list = SerialPortLister.list();
        var i = new AtomicInteger(1);
        log.info("available serial devices:\n{}",
            list.stream()
                .map(x -> String.format("%d\t%s\t%s", i.getAndIncrement(), x.path(), x.name()))
                .collect(Collectors.joining("\n")));


        Scanner scanner = new Scanner(System.in);

        log.info("Enter device ID (or number from list): ");
        var input = scanner.nextLine();

        String deviceId;
        try {
            int i1 = Integer.parseInt(input);
            deviceId = list.get(i1 - 1).path();
        } catch (NumberFormatException e) {
            deviceId = input;
        }

        log.info("connect to: {}", deviceId);
        SerialDevice serialDevice = new SerialDevice(deviceId, SerialDevice.DEFAULT_BAUD_RATE_FCC);
        try {
            serialDevice.connect();

            BufferedReader console = new BufferedReader(new InputStreamReader(System.in));
            log.info("Please enter command with <bus> <address> <value>: ");
            String line;
            try {
                boolean running = true;
                while (running) {
                    line = console.readLine();
                    switch (line) {
                        case "exit":
                            running = false;
                            break;
                        case "fcc 1":
                            serialDevice.setRailVoltage(true);
                            break;
                        case "fcc 0":
                            serialDevice.setRailVoltage(false);
                            break;
                        default:
                            String[] parts = line.split(" ");
                            serialDevice.getBusAddress(Integer.parseInt(parts[0]), (byte) Integer.parseInt(parts[1]))
                                    .sendData((byte) Integer.parseInt(parts[2]));
                            break;
                    }
                }
                serialDevice.disconnect();
            } catch (IOException e) {
                log.error("I/O error", e);
            }
        } catch (DeviceAccessException e) {
            log.error("device connection error", e);
        }
    }
}
