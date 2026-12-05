package io.github.danieltuerk.selectrix4java.device;

/**
 * Base settings of a SX1 decoder. The value ranges are checked on writing, a read decoder is passed on as it is.
 *
 * @param address     address of the locomotive, 1 to 111
 * @param twoPartStop two part stop section
 * @param vmax        maximum speed, 1 to 7
 * @param afb         acceleration and braking delay, 1 to 7
 * @param pulseWidth  pulse width, 1 to 4
 */
public record Sx1Decoder(int address, boolean twoPartStop, int vmax, int afb, int pulseWidth) {

    public Sx1Decoder withAddress(int newAddress) {
        return new Sx1Decoder(newAddress, twoPartStop, vmax, afb, pulseWidth);
    }
}
