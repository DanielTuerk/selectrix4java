package io.github.danieltuerk.selectrix4java.device;

/**
 * Programming of decoders in the SX2 format. Every parameter of the decoder is read and written on its own.
 */
public interface Sx2Programmer {

    /**
     * Read a parameter of the decoder on the programming track.
     *
     * @param parameter number of the parameter, 1 to 9999
     * @return value of the parameter, 0 to 255
     * @throws IllegalArgumentException if the parameter is out of range, nothing is sent in this case
     * @throws ProgrammerException      if the parameter can't be read
     * @throws DeviceAccessException    if the device can't be accessed
     */
    int read(int parameter) throws DeviceAccessException;

    /**
     * Write a parameter to the decoder on the programming track.
     *
     * @param parameter number of the parameter, 1 to 9999
     * @param value     value to write, 0 to 255
     * @throws IllegalArgumentException if the parameter or value is out of range, nothing is sent in this case
     * @throws ProgrammerException      if the parameter can't be written
     * @throws DeviceAccessException    if the device can't be accessed
     */
    void write(int parameter, int value) throws DeviceAccessException;
}
