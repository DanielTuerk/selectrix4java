package io.github.danieltuerk.selectrix4java.device;

import org.junit.Assert;
import org.junit.Test;

public class FirmwareVersionTest {

    @Test
    public void exampleOfTheInterfaceDocumentationIsVersion1_05() throws ProgrammerException {
        var version = FirmwareVersion.fromReply(
                new byte[]{0x61, 0x00, 0x01, 0x00, 0x05, 0x01, (byte) 0xE0});

        Assert.assertEquals(new FirmwareVersion(1, 5), version);
        Assert.assertEquals("1.05", version.toString());
    }

    @Test
    public void twoDigitMinorVersion() throws ProgrammerException {
        var version = FirmwareVersion.fromReply(new byte[]{0x61, 0, 0, 0, 12, 2, 0});

        Assert.assertEquals("2.12", version.toString());
    }

    @Test(expected = ProgrammerException.class)
    public void shortReplyIsRejected() throws ProgrammerException {
        FirmwareVersion.fromReply(new byte[]{0x61, 0x00, 0x01});
    }

    @Test
    public void comparison() {
        var version = new FirmwareVersion(1, 5);

        Assert.assertTrue(version.isAtLeast(1, 5));
        Assert.assertTrue(version.isAtLeast(1, 4));
        Assert.assertTrue(version.isAtLeast(0, 99));
        Assert.assertFalse(version.isAtLeast(1, 6));
        Assert.assertFalse(version.isAtLeast(2, 0));
    }
}
