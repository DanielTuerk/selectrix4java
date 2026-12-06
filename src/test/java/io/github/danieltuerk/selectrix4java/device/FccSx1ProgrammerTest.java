package io.github.danieltuerk.selectrix4java.device;

import org.junit.Assert;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * Tests for the extended settings of {@link FccSx1Programmer}, commands see the FCC interface documentation.
 */
public class FccSx1ProgrammerTest {

    /**
     * Factory settings of the D&amp;H decoders: V=4 (rail swapped), A=1 (AFB, no aux channel), I=3.
     */
    private static final Sx1ExtendedDecoder FACTORY_SETTINGS = new Sx1ExtendedDecoder(
            false, false, true, true, Sx1ExtendedDecoder.AuxChannel.NONE, 3);

    private final List<byte[]> commands = new ArrayList<>();
    private byte[] reply = new byte[3];

    private final FccSx1Programmer programmer = new FccSx1Programmer((command, length) -> {
        commands.add(command);
        return reply;
    });

    @Test
    public void readExtendedDecodesTheParameterByte() throws DeviceAccessException {
        reply = new byte[]{0x02, 0x00, (byte) 0x8C};

        Assert.assertEquals(FACTORY_SETTINGS, programmer.readExtended());
        Assert.assertArrayEquals(new byte[]{(byte) 0x83, (byte) 0xC7, 0, 0, 0}, commands.getFirst());
    }

    @Test
    public void writeExtendedSendsTheParameterByte() throws DeviceAccessException {
        programmer.writeExtended(FACTORY_SETTINGS);

        Assert.assertArrayEquals(new byte[]{(byte) 0x83, (byte) 0xCF, (byte) 0x80, (byte) 0x8C, 0},
                commands.getFirst());
    }

    @Test
    public void errorReplyIsReported() {
        reply = new byte[]{(byte) 0xFF, (byte) 0xFF, (byte) 0xFF};

        Assert.assertThrows(ProgrammerException.class, programmer::readExtended);
        Assert.assertThrows(ProgrammerException.class, () -> programmer.writeExtended(FACTORY_SETTINGS));
    }

    @Test
    public void invalidReadReplyIsReported() {
        // a base settings reply or an unknown AFB value must not be decoded
        reply = new byte[]{0x02, 0x01, (byte) 0x8C};
        Assert.assertThrows(ProgrammerException.class, programmer::readExtended);

        reply = new byte[]{0x02, 0x00, (byte) 0x84};
        Assert.assertThrows(ProgrammerException.class, programmer::readExtended);
    }

    @Test
    public void invalidValuesAreNotSent() {
        Assert.assertThrows(IllegalArgumentException.class, () -> programmer.writeExtended(
                new Sx1ExtendedDecoder(false, false, false, true, Sx1ExtendedDecoder.AuxChannel.NONE, 0)));
        Assert.assertThrows(IllegalArgumentException.class, () -> programmer.writeExtended(
                new Sx1ExtendedDecoder(false, false, false, true, Sx1ExtendedDecoder.AuxChannel.NONE, 5)));
        Assert.assertThrows(IllegalArgumentException.class, () -> programmer.writeExtended(
                new Sx1ExtendedDecoder(false, false, false, false,
                        Sx1ExtendedDecoder.AuxChannel.MAPPING_WITHOUT_AUX, 3)));

        Assert.assertTrue(commands.isEmpty());
    }
}
