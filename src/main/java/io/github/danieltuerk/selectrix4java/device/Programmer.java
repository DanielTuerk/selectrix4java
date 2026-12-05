package io.github.danieltuerk.selectrix4java.device;

/**
 * Programming of locomotive decoders on the programming track of the central unit, see {@link Device#programmer()}.
 * <p>
 * The first read or write enables the programmer mode, which pauses the regular bus communication. The mode stays
 * enabled for further commands until {@link #leaveMode()} is called or the device gets disconnected:
 * <pre>{@code
 * var programmer = device.programmer();
 * try {
 *     var decoder = programmer.sx1().read();
 *     programmer.sx1().write(decoder.withAddress(5));
 * } finally {
 *     programmer.leaveMode();
 * }
 * }</pre>
 */
public interface Programmer {

    /**
     * @return access to decoders in the SX1 format
     */
    Sx1Programmer sx1();

    /**
     * @return access to decoders in the SX2 format
     */
    Sx2Programmer sx2();

    /**
     * @return {@code true} while the programmer mode is enabled and the bus communication is paused
     */
    boolean isModeEnabled();

    /**
     * Leave the programmer mode and resume the bus communication. Does nothing if the mode isn't enabled.
     *
     * @throws ProgrammerException   if the central unit rejects the command or doesn't reply properly. The mode stays
     *                               enabled, so that leaving can be retried.
     * @throws DeviceAccessException if the device can't be accessed
     */
    void leaveMode() throws DeviceAccessException;

    void addModeListener(ModeListener listener);

    void removeModeListener(ModeListener listener);

    interface ModeListener {
        void programmerModeEnabled();

        void programmerModeDisabled();
    }
}
