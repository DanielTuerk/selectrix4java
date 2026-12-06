package io.github.danieltuerk.selectrix4java.device;

import java.util.Objects;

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

    private static final int SWAP_MOTOR = 1;
    private static final int SWAP_LIGHT = 2;
    private static final int SWAP_RAIL = 4;
    private static final int AFB_AUX_MAPPING_WITHOUT_AUX = 7;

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

    /**
     * Extended settings: the parameter byte (PAR) has the layout of the VAI byte, the three digits "VAI" of the decoder
     * manual are stored the same way:
     * <pre>
     * PAR: bit 0-2 V = swapped connections (1 motor, 2 light, 4 rail),
     *      bit 3-5 A = AFB and auxiliary channel (1 to 7, see {@link #encodeAfbAux}),
     *      bit 6-7 I = control variant - 1
     * </pre>
     */
    static Sx1ExtendedDecoder decodeExtended(byte par) throws ProgrammerException {
        int value = Byte.toUnsignedInt(par);
        int swapped = value & 0x07;
        int afbAux = (value >> 3) & 0x07;
        if (afbAux == 0) {
            throw new ProgrammerException("invalid extended settings of the decoder: " + value);
        }
        var auxChannel = afbAux == AFB_AUX_MAPPING_WITHOUT_AUX
                ? Sx1ExtendedDecoder.AuxChannel.MAPPING_WITHOUT_AUX
                : Sx1ExtendedDecoder.AuxChannel.values()[(afbAux - 1) / 2];
        return new Sx1ExtendedDecoder(
                (swapped & SWAP_MOTOR) != 0,
                (swapped & SWAP_LIGHT) != 0,
                (swapped & SWAP_RAIL) != 0,
                afbAux % 2 == 1,
                auxChannel,
                ((value >> 6) & 0x03) + 1);
    }

    static byte encodeExtended(Sx1ExtendedDecoder decoder) {
        checkRange("controlVariant", decoder.controlVariant(), 1, 4);
        int swapped = (decoder.swapMotor() ? SWAP_MOTOR : 0)
                | (decoder.swapLight() ? SWAP_LIGHT : 0)
                | (decoder.swapRail() ? SWAP_RAIL : 0);
        return (byte) (swapped | (encodeAfbAux(decoder) << 3) | ((decoder.controlVariant() - 1) << 6));
    }

    /**
     * Values of the manual: 1 = no aux channel, 3 = aux channel without mapping, 5 = aux channel with mapping, each
     * with AFB and the next value without AFB. 7 = function mapping without aux channel, only with AFB.
     */
    private static int encodeAfbAux(Sx1ExtendedDecoder decoder) {
        return switch (Objects.requireNonNull(decoder.auxChannel(), "auxChannel")) {
            case NONE -> decoder.afb() ? 1 : 2;
            case AUX_WITHOUT_MAPPING -> decoder.afb() ? 3 : 4;
            case AUX_WITH_MAPPING -> decoder.afb() ? 5 : 6;
            case MAPPING_WITHOUT_AUX -> {
                if (!decoder.afb()) {
                    throw new IllegalArgumentException("function mapping without auxiliary channel requires AFB");
                }
                yield AFB_AUX_MAPPING_WITHOUT_AUX;
            }
        };
    }

    private static void checkRange(String name, int value, int min, int max) {
        if (value < min || value > max) {
            throw new IllegalArgumentException(
                    "%s must be between %d and %d, but was %d".formatted(name, min, max, value));
        }
    }
}
