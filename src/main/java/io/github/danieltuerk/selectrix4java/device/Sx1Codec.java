package io.github.danieltuerk.selectrix4java.device;

/**
 * Conversion of the SX1 base settings to the two data bytes of the FCC programmer protocol.
 * <pre>
 * AS:  bit 0-6 address, bit 7 two part stop section
 * VAI: bit 0-2 vmax, bit 3-5 acceleration/braking (AFB), bit 6-7 pulse width - 1
 * </pre>
 * Value ranges are taken from the Doehler &amp; Haass vehicle decoder manual.
 *
 * @author Daniel Tuerk
 */
final class Sx1Codec {

    private static final int TWO_PART_STOP_BIT = 0x80;

    private Sx1Codec() {
    }

    static Sx1Decoder decode(byte as, byte vai) {
        int asValue = Byte.toUnsignedInt(as);
        int vaiValue = Byte.toUnsignedInt(vai);
        return new Sx1Decoder(
                asValue & 0x7F,
                (asValue & TWO_PART_STOP_BIT) != 0,
                vaiValue & 0x07,
                (vaiValue >> 3) & 0x07,
                ((vaiValue >> 6) & 0x03) + 1);
    }

    static byte encodeAs(Sx1Decoder decoder) {
        checkRange("address", decoder.address(), 1, 111);
        return (byte) (decoder.address() | (decoder.twoPartStop() ? TWO_PART_STOP_BIT : 0));
    }

    static byte encodeVai(Sx1Decoder decoder) {
        checkRange("vmax", decoder.vmax(), 1, 7);
        checkRange("afb", decoder.afb(), 1, 7);
        checkRange("pulseWidth", decoder.pulseWidth(), 1, 4);
        return (byte) (decoder.vmax() | (decoder.afb() << 3) | ((decoder.pulseWidth() - 1) << 6));
    }

    private static void checkRange(String name, int value, int min, int max) {
        if (value < min || value > max) {
            throw new IllegalArgumentException(
                    "%s must be between %d and %d, but was %d".formatted(name, min, max, value));
        }
    }
}
