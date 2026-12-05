package io.github.danieltuerk.selectrix4java.device;

import org.junit.Assert;
import org.junit.Test;

public class Sx1CodecTest {

    /**
     * Factory settings of the D&amp;H decoders: 01-532.
     */
    private static final Sx1Decoder FACTORY_SETTINGS = new Sx1Decoder(1, false, 5, 3, 2);

    @Test
    public void encodeFactorySettings() {
        Assert.assertEquals((byte) 0x01, Sx1Codec.encodeAs(FACTORY_SETTINGS));
        Assert.assertEquals((byte) 0x5D, Sx1Codec.encodeVai(FACTORY_SETTINGS));
    }

    @Test
    public void decodeFactorySettings() {
        Assert.assertEquals(FACTORY_SETTINGS, Sx1Codec.decode((byte) 0x01, (byte) 0x5D));
    }

    @Test
    public void roundTripWithAllHighBits() {
        var decoder = new Sx1Decoder(111, true, 7, 7, 4);

        Assert.assertEquals(decoder, Sx1Codec.decode(Sx1Codec.encodeAs(decoder), Sx1Codec.encodeVai(decoder)));
    }

    @Test
    public void rejectValuesOutOfRange() {
        Assert.assertThrows(IllegalArgumentException.class,
                () -> Sx1Codec.encodeAs(new Sx1Decoder(0, false, 5, 3, 2)));
        Assert.assertThrows(IllegalArgumentException.class,
                () -> Sx1Codec.encodeAs(new Sx1Decoder(112, false, 5, 3, 2)));
        Assert.assertThrows(IllegalArgumentException.class,
                () -> Sx1Codec.encodeVai(new Sx1Decoder(1, false, 8, 3, 2)));
        Assert.assertThrows(IllegalArgumentException.class,
                () -> Sx1Codec.encodeVai(new Sx1Decoder(1, false, 5, 0, 2)));
        Assert.assertThrows(IllegalArgumentException.class,
                () -> Sx1Codec.encodeVai(new Sx1Decoder(1, false, 5, 3, 5)));
    }
}
