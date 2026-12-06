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

    @Test
    public void extendedFactorySettings() throws ProgrammerException {
        // decoder manual: V=4 (rail swapped), A=1 (AFB without aux channel), I=3 (soft control)
        var factory = new Sx1ExtendedDecoder(false, false, true, true, Sx1ExtendedDecoder.AuxChannel.NONE, 3);

        Assert.assertEquals((byte) 0x8C, Sx1Codec.encodeExtended(factory));
        Assert.assertEquals(factory, Sx1Codec.decodeExtended((byte) 0x8C));
    }

    @Test
    public void extendedSwapBits() throws ProgrammerException {
        var motor = new Sx1ExtendedDecoder(true, false, false, true, Sx1ExtendedDecoder.AuxChannel.NONE, 1);
        var light = new Sx1ExtendedDecoder(false, true, false, true, Sx1ExtendedDecoder.AuxChannel.NONE, 1);
        var rail = new Sx1ExtendedDecoder(false, false, true, true, Sx1ExtendedDecoder.AuxChannel.NONE, 1);

        Assert.assertEquals((byte) 0x09, Sx1Codec.encodeExtended(motor));
        Assert.assertEquals((byte) 0x0A, Sx1Codec.encodeExtended(light));
        Assert.assertEquals((byte) 0x0C, Sx1Codec.encodeExtended(rail));
        Assert.assertEquals(motor, Sx1Codec.decodeExtended((byte) 0x09));
    }

    @Test
    public void extendedRoundTripOfAllAfbAndAuxValues() throws ProgrammerException {
        // table of the manual: 1/2 no aux, 3/4 aux without mapping, 5/6 aux with mapping (with/without AFB), 7 only with AFB
        int[] expected = {1, 2, 3, 4, 5, 6, 7};
        int index = 0;
        for (var aux : Sx1ExtendedDecoder.AuxChannel.values()) {
            for (boolean afb : new boolean[]{true, false}) {
                var decoder = new Sx1ExtendedDecoder(true, true, true, afb, aux, 4);
                if (aux == Sx1ExtendedDecoder.AuxChannel.MAPPING_WITHOUT_AUX && !afb) {
                    Assert.assertThrows(IllegalArgumentException.class, () -> Sx1Codec.encodeExtended(decoder));
                    continue;
                }
                var par = Sx1Codec.encodeExtended(decoder);
                Assert.assertEquals(expected[index++], (par >> 3) & 0x07);
                Assert.assertEquals(decoder, Sx1Codec.decodeExtended(par));
            }
        }
        Assert.assertEquals(expected.length, index);
    }

    @Test
    public void extendedRejectsControlVariantOutOfRange() {
        Assert.assertThrows(IllegalArgumentException.class, () -> Sx1Codec.encodeExtended(
                new Sx1ExtendedDecoder(false, false, false, true, Sx1ExtendedDecoder.AuxChannel.NONE, 0)));
        Assert.assertThrows(IllegalArgumentException.class, () -> Sx1Codec.encodeExtended(
                new Sx1ExtendedDecoder(false, false, false, true, Sx1ExtendedDecoder.AuxChannel.NONE, 5)));
    }

    @Test
    public void extendedDecodeRejectsUnknownAfbValue() {
        Assert.assertThrows(ProgrammerException.class, () -> Sx1Codec.decodeExtended((byte) 0x84));
    }
}
