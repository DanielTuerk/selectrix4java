package io.github.danieltuerk.selectrix4java.device;

import io.github.danieltuerk.selectrix4java.device.serial.ByteUtil;

import java.util.Arrays;

/**
 * Common parts of the programmer commands of the FCC interface protocol.
 */
final class FccProtocol {

    static final int REPLY_LENGTH = 3;

    private static final byte[] WRITE_SUCCESS = {0x00, 0x00, 0x00};
    private static final byte[] ERROR_REPLY = {(byte) 0xFF, (byte) 0xFF, (byte) 0xFF};

    /**
     * Exchange of a command in the programmer mode.
     */
    @FunctionalInterface
    interface CommandExchange {
        byte[] send(byte[] command, int replyLength) throws DeviceAccessException;
    }

    private FccProtocol() {
    }

    static void checkWriteReply(String message, byte[] reply) throws ProgrammerException {
        if (!Arrays.equals(reply, WRITE_SUCCESS)) {
            throw failedReply(message, reply);
        }
    }

    static ProgrammerException failedReply(String message, byte[] reply) {
        var reason = Arrays.equals(reply, ERROR_REPLY)
                ? "error reported by the central unit"
                : "invalid reply " + Arrays.toString(ByteUtil.toUnsigned(reply));
        return new ProgrammerException(message + ": " + reason);
    }
}
