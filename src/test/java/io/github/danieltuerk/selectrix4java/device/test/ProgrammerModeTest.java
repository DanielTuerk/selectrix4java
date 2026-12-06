package io.github.danieltuerk.selectrix4java.device.test;

import io.github.danieltuerk.selectrix4java.device.DeviceAccessException;
import io.github.danieltuerk.selectrix4java.device.FirmwareVersion;
import io.github.danieltuerk.selectrix4java.device.ProgrammerException;
import io.github.danieltuerk.selectrix4java.device.Sx1Decoder;
import io.github.danieltuerk.selectrix4java.device.Sx1ExtendedDecoder;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

/**
 * Tests for the programmer of {@link io.github.danieltuerk.selectrix4java.device.AbstractDevice}.
 */
public class ProgrammerModeTest {

    private static final Sx1Decoder FACTORY_SETTINGS = new Sx1Decoder(1, false, 5, 3, 2);

    private static final Sx1ExtendedDecoder FACTORY_EXTENDED_SETTINGS =
            new Sx1ExtendedDecoder(false, false, true, true, Sx1ExtendedDecoder.AuxChannel.NONE, 3);

    private RejectingProgrammerDevice device;

    @Before
    public void connect() throws DeviceAccessException {
        device = new RejectingProgrammerDevice();
        device.connect();
    }

    @After
    public void disconnect() {
        if (device.isConnected()) {
            device.disconnect();
        }
    }

    @Test
    public void readEnablesModeUntilItIsLeft() throws DeviceAccessException {
        var programmer = device.programmer();
        Assert.assertFalse(programmer.isModeEnabled());

        Assert.assertEquals(FACTORY_SETTINGS, programmer.sx1().read());
        Assert.assertTrue(programmer.isModeEnabled());

        programmer.leaveMode();
        Assert.assertFalse(programmer.isModeEnabled());
    }

    @Test
    public void writtenExtendedSettingsCanBeRead() throws DeviceAccessException {
        var sx1 = device.programmer().sx1();
        Assert.assertEquals(FACTORY_EXTENDED_SETTINGS, sx1.readExtended());

        var changed = new Sx1ExtendedDecoder(true, true, false, false, Sx1ExtendedDecoder.AuxChannel.AUX_WITH_MAPPING, 4);
        sx1.writeExtended(changed);

        Assert.assertEquals(changed, sx1.readExtended());
        Assert.assertTrue(device.programmer().isModeEnabled());
    }

    @Test
    public void firmwareVersionCanBeReadWithoutProgrammerMode() throws DeviceAccessException {
        Assert.assertEquals(new FirmwareVersion(1, 5), device.programmer().readFirmwareVersion());
        Assert.assertFalse(device.programmer().isModeEnabled());
    }

    @Test
    public void writtenSx2ParameterCanBeRead() throws DeviceAccessException {
        var sx2 = device.programmer().sx2();
        Assert.assertEquals(10, sx2.read(2));

        sx2.write(401, 200);

        Assert.assertEquals(200, sx2.read(401));
        Assert.assertTrue(device.programmer().isModeEnabled());
    }

    @Test
    public void invalidValuesDontEnableMode() {
        Assert.assertThrows(IllegalArgumentException.class,
                () -> device.programmer().sx1().write(FACTORY_SETTINGS.withAddress(0)));

        Assert.assertFalse(device.programmer().isModeEnabled());
    }

    @Test
    public void errorReplyIsReported() {
        device.setRejecting(true);

        Assert.assertThrows(ProgrammerException.class, () -> device.programmer().sx1().read());
        Assert.assertThrows(ProgrammerException.class, () -> device.programmer().sx1().write(FACTORY_SETTINGS));
    }

    @Test
    public void failedLeaveKeepsModeForRetry() throws DeviceAccessException {
        device.programmer().sx1().read();
        device.setRejecting(true);

        Assert.assertThrows(ProgrammerException.class, () -> device.programmer().leaveMode());
        Assert.assertTrue(device.programmer().isModeEnabled());

        device.setRejecting(false);
        device.programmer().leaveMode();
        Assert.assertFalse(device.programmer().isModeEnabled());
    }

    @Test
    public void disconnectLeavesModeEvenIfRejected() throws DeviceAccessException {
        device.programmer().sx1().read();
        device.setRejecting(true);

        device.disconnect();
        Assert.assertFalse(device.programmer().isModeEnabled());

        device.connect();
        Assert.assertFalse(device.programmer().isModeEnabled());
    }

    @Test(expected = DeviceAccessException.class)
    public void readRequiresConnection() throws DeviceAccessException {
        device.disconnect();

        device.programmer().sx1().read();
    }
}
