package io.github.danieltuerk.selectrix4java.device;

/**
 * Programming of decoders in the SX1 format.
 */
public interface Sx1Programmer {

    /**
     * Read the settings of the decoder on the programming track.
     *
     * @return settings of the decoder
     * @throws ProgrammerException   if the decoder can't be read
     * @throws DeviceAccessException if the device can't be accessed
     */
    Sx1Decoder read() throws DeviceAccessException;

    /**
     * Write the settings to the decoder on the programming track.
     *
     * @param decoder settings to write
     * @throws IllegalArgumentException if a value is out of range, nothing is sent in this case
     * @throws ProgrammerException      if the decoder can't be written
     * @throws DeviceAccessException    if the device can't be accessed
     */
    void write(Sx1Decoder decoder) throws DeviceAccessException;

    /**
     * Read the extended settings of the decoder on the programming track.
     * <p>
     * Reading the extended settings overwrites the base settings of the decoder, see {@link Sx1ExtendedDecoder}.
     *
     * @return extended settings of the decoder
     * @throws ProgrammerException   if the decoder can't be read
     * @throws DeviceAccessException if the device can't be accessed
     */
    Sx1ExtendedDecoder readExtended() throws DeviceAccessException;

    /**
     * Write the extended settings to the decoder on the programming track.
     * <p>
     * Writing the extended settings overwrites the base settings of the decoder, see {@link Sx1ExtendedDecoder}.
     *
     * @param decoder extended settings to write
     * @throws IllegalArgumentException if a value is out of range or not combinable, nothing is sent in this case
     * @throws ProgrammerException      if the decoder can't be written
     * @throws DeviceAccessException    if the device can't be accessed
     */
    void writeExtended(Sx1ExtendedDecoder decoder) throws DeviceAccessException;
}
