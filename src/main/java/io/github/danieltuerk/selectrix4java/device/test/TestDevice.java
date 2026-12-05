package io.github.danieltuerk.selectrix4java.device.test;

import io.github.danieltuerk.selectrix4java.bus.BusAddress;
import io.github.danieltuerk.selectrix4java.bus.BusDataDispatcher;
import io.github.danieltuerk.selectrix4java.data.BusDataChannel;
import io.github.danieltuerk.selectrix4java.device.AbstractDevice;
import io.github.danieltuerk.selectrix4java.device.DeviceAccessException;

import java.util.Arrays;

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
    protected byte[] sendProgrammerCommand(byte[] data, int expectedLength) {
        // read of a SX1 decoder: reply the factory settings (address 01, one part stop, vmax 5, afb 3, impulse 2)
        if (data.length > 1 && data[1] == (byte) 0xC1) {
            return Arrays.copyOf(new byte[]{0x02, 0x01, 0x5D}, expectedLength);
        }
        // everything else: success
        return new byte[expectedLength];
    }
}
