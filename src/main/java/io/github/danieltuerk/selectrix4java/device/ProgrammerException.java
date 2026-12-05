package io.github.danieltuerk.selectrix4java.device;

/**
 * The central unit or the decoder didn't execute a programmer command.
 */
public class ProgrammerException extends DeviceAccessException {

    public ProgrammerException(String message) {
        super(message);
    }
}
