package io.github.danieltuerk.selectrix4java.device.test;

import io.github.danieltuerk.selectrix4java.bus.BusAddress;
import io.github.danieltuerk.selectrix4java.bus.BusDataDispatcher;
import io.github.danieltuerk.selectrix4java.data.BusDataChannel;
import io.github.danieltuerk.selectrix4java.device.AbstractDevice;
import io.github.danieltuerk.selectrix4java.device.DeviceAccessException;

import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Simple test device which mock a connection. The bus is simulated by the {@link
 * TestSerialPort} for read and write operations.
 *
 * @author Daniel Tuerk
 */
public class TestDevice extends AbstractDevice {

    /**
     * ID of the simulated device.
     */
    private final String deviceId;
    /**
     * Simulated connection state.
     */
    private boolean connected = false;
    /**
     * Simulated rail voltage state.
     */
    private boolean railvoltage = false;
    /**
     * Simulated system format.
     */
    private SYSTEM_FORMAT actualSystemFormat = SYSTEM_FORMAT.ONLY_SX1;

    /**
     * Parameters of the simulated SX2 decoder, unknown parameters are zero. Preset with the address 1001 and the
     * identification of a Doehler &amp; Haass DH16A.
     */
    private final Map<Integer, Byte> sx2Parameters = new ConcurrentHashMap<>(Map.of(
            1, (byte) 1,
            2, (byte) 10,
            101, (byte) 97,
            102, (byte) 160));

    /**
     * Extended settings (PAR) of the simulated SX1 decoder, preset with the factory settings: V=4, A=1, I=3.
     */
    private volatile byte sx1ExtendedParameter = (byte) 0x8C;

    /**
     * Create test device with the given id.
     *
     * @param deviceId id of the simulated device
     */
    public TestDevice(String deviceId) {
        this.deviceId = deviceId;
    }

    @Override
    public boolean isConnected() {
        return connected;
    }

    @Override
    public String getDeviceId() {
        return deviceId;
    }

    @Override
    protected void initRailVoltageListener() {
        fireRailvoltage();
    }

    @Override
    protected void initSystemFormatListener() {
        fireSystemFormat();
    }

    @Override
    protected BusDataChannel doConnect(BusDataDispatcher busDataDispatcher) throws DeviceAccessException {
        if (isConnected()) {
            throw new DeviceAccessException("already connected");
        }
        connected = true;
        return new BusDataChannel(new TestSerialPort(), busDataDispatcher);
    }

    @Override
    public void doDisconnect() {
        connected = false;
    }

    @Override
    protected void tearDownProgrammerMode() throws DeviceAccessException {
        // the simulated central unit always leaves the mode
    }

    @Override
    public boolean getRailVoltage() {
        return railvoltage;
    }

    @Override
    public void setRailVoltage(boolean state) {
        this.railvoltage = state;

        fireRailvoltage();
    }

    @Override
    public BusAddress getRailVoltageAddress() {
        return null;
    }

    @Override
    public void switchDeviceSystemFormat() {
        var values = SYSTEM_FORMAT.values();
        int nextOrdinal = (actualSystemFormat.ordinal() + 1) % values.length;
        actualSystemFormat = values[nextOrdinal];

        fireSystemFormat();
    }

    private void fireSystemFormat() {
        getSystemFormatListeners().forEach(listener -> listener.systemFormatChanged(actualSystemFormat));
    }

    private void fireRailvoltage() {
        getRailVoltageListeners().forEach(listener -> listener.changed(railvoltage));
    }

    @Override
    public SYSTEM_FORMAT getActualSystemFormat() {
        return actualSystemFormat;
    }

    @Override
    public String toString() {
        return "TestDevice{deviceId=%s, connected=%s}".formatted(getDeviceId(), connected);
    }

    @Override
    protected byte[] queryFirmwareVersion() {
        // example of the interface documentation: firmware 1.05
        return new byte[]{0x61, 0x00, 0x01, 0x00, 0x05, 0x01, (byte) 0xE0};
    }

    @Override
    protected byte[] sendProgrammerCommand(byte[] data, int expectedLength) {
        // read of a SX1 decoder: reply the factory settings (address 01, one part stop, vmax 5, afb 3, impulse 2)
        if (data.length > 1 && data[1] == (byte) 0xC1) {
            return Arrays.copyOf(new byte[]{0x02, 0x01, 0x5D}, expectedLength);
        }
        // read and write of the extended settings of a SX1 decoder
        if (data.length == 5 && data[1] == (byte) 0xC7) {
            return Arrays.copyOf(new byte[]{0x02, 0x00, sx1ExtendedParameter}, expectedLength);
        }
        if (data.length == 5 && data[1] == (byte) 0xCF) {
            sx1ExtendedParameter = data[3];
        }
        // read and write of a SX2 parameter
        if (data.length == 5 && data[1] == (byte) 0xC2) {
            var value = sx2Parameters.getOrDefault(sx2Parameter(data), (byte) 0);
            return Arrays.copyOf(new byte[]{0x01, value}, expectedLength);
        }
        if (data.length == 5 && data[1] == (byte) 0xCA) {
            sx2Parameters.put(sx2Parameter(data), data[4]);
        }
        // everything else: success
        return new byte[expectedLength];
    }

    private static int sx2Parameter(byte[] command) {
        return command[2] * 100 + command[3];
    }
}
