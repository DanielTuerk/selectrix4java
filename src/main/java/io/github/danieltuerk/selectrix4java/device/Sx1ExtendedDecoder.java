package io.github.danieltuerk.selectrix4java.device;

/**
 * Extended settings of a SX1 decoder of Doehler &amp; Haass. The value ranges are checked on writing.
 * <p>
 * <b>Attention:</b> Reading and writing the extended settings overwrites the base settings ({@link Sx1Decoder}) of the
 * decoder. This is a behavior of the Doehler &amp; Haass decoder itself (see the decoder manual, SX1 programming), not
 * of the FCC, the Selectrix bus or this library. Write the base settings again afterwards.
 *
 * @param swapMotor      swap the motor connections
 * @param swapLight      swap the light connections
 * @param swapRail       swap the rail connections
 * @param afb            automatic acceleration and braking control (AFB) is active
 * @param auxChannel     use of the auxiliary channel, which always has the address of the locomotive + 1
 * @param controlVariant variant of the motor control, 1 to 4: 1 = set by parameter 56 ff, 2 = hard, 3 = soft, 4 = very
 *                       soft. The variant 4 is recommended for coreless motors.
 */
public record Sx1ExtendedDecoder(boolean swapMotor, boolean swapLight, boolean swapRail, boolean afb,
                                 AuxChannel auxChannel, int controlVariant) {

    /**
     * Use of the auxiliary channel together with the function mapping.
     */
    public enum AuxChannel {
        /**
         * Without auxiliary channel and without function mapping.
         */
        NONE,
        /**
         * With auxiliary channel, without function mapping.
         */
        AUX_WITHOUT_MAPPING,
        /**
         * With auxiliary channel and function mapping.
         */
        AUX_WITH_MAPPING,
        /**
         * Without auxiliary channel, with function mapping. Only available with AFB.
         */
        MAPPING_WITHOUT_AUX
    }
}
