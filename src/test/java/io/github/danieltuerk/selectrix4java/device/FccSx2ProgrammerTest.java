package io.github.danieltuerk.selectrix4java.device;

import org.junit.Assert;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * Tests for {@link FccSx2Programmer}.
 */
public class FccSx2ProgrammerTest {

    private final List<byte[]> commands = new ArrayList<>();
    private byte[] reply = new byte[3];

    private final FccSx2Programmer programmer = new FccSx2Programmer((command, length) -> {
        commands.add(command);
        return reply;
    });

    @Test
    public void readSplitsTheParameterNumber() throws DeviceAccessException {
        reply = new byte[]{0x01, (byte) 0xC8, 0};

        Assert.assertEquals(200, programmer.read(1234));
        Assert.assertArrayEquals(new byte[]{(byte) 0x83, (byte) 0xC2, 12, 34, 0}, commands.getFirst());
    }

    @Test
    public void writeSendsTheValue() throws DeviceAccessException {
        programmer.write(999, 255);

        Assert.assertArrayEquals(new byte[]{(byte) 0x83, (byte) 0xCA, 9, 99, (byte) 0xFF}, commands.getFirst());
    }

    @Test
    public void errorReplyIsReported() {
        reply = new byte[]{(byte) 0xFF, (byte) 0xFF, (byte) 0xFF};

        Assert.assertThrows(ProgrammerException.class, () -> programmer.read(1));
        Assert.assertThrows(ProgrammerException.class, () -> programmer.write(1, 1));
    }

    @Test
    public void invalidValuesAreNotSent() {
        Assert.assertThrows(IllegalArgumentException.class, () -> programmer.read(0));
        Assert.assertThrows(IllegalArgumentException.class, () -> programmer.read(10000));
        Assert.assertThrows(IllegalArgumentException.class, () -> programmer.write(1, -1));
        Assert.assertThrows(IllegalArgumentException.class, () -> programmer.write(1, 256));

        Assert.assertTrue(commands.isEmpty());
    }
}
