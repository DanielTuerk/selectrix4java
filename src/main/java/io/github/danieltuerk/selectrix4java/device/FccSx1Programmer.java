package io.github.danieltuerk.selectrix4java.device;

import io.github.danieltuerk.selectrix4java.device.serial.ByteUtil;

import java.util.Arrays;

/**
 * SX1 programming with the commands of the FCC interface protocol.
 */
final class FccSx1Programmer implements Sx1Programmer {

    private static final int REPLY_LENGTH = 3;
    /**
     * First byte of a successful read reply.
     */
    private static final byte READ_SUCCESS = 0x02;
    private static final byte[] WRITE_SUCCESS = {0x00, 0x00, 0x00};
    private static final byte[] ERROR_REPLY = {(byte) 0xFF, (byte) 0xFF, (byte) 0xFF};

    /**
     * Exchange of a command in the programmer mode.
     */
    @FunctionalInterface
    interface CommandExchange {
        byte[] send(byte[] command, int replyLength) throws DeviceAccessException;
    }

    private final CommandExchange exchange;

    FccSx1Programmer(CommandExchange exchange) {
        this.exchange = exchange;
    }

    @Override
    public Sx1Decoder read() throws DeviceAccessException {
        var reply = exchange.send(new byte[]{(byte) 0x83, (byte) 0xC1, 0, 0, 0}, REPLY_LENGTH);
        if (reply[0] != READ_SUCCESS) {
            throw failedReply("can't read the decoder", reply);
        }
        return Sx1Codec.decode(reply[1], reply[2]);
    }

    @Override
    public void write(Sx1Decoder decoder) throws DeviceAccessException {
        // encode first to reject invalid values before the bus communication gets paused
        var command = new byte[]{(byte) 0x83, (byte) 0xC9,
                Sx1Codec.encodeAs(decoder), Sx1Codec.encodeVai(decoder), 0};
        var reply = exchange.send(command, REPLY_LENGTH);
        if (!Arrays.equals(reply, WRITE_SUCCESS)) {
            throw failedReply("can't write the decoder", reply);
        }
    }

    private ProgrammerException failedReply(String message, byte[] reply) {
        var reason = Arrays.equals(reply, ERROR_REPLY)
                ? "error reported by the central unit"
                : "invalid reply " + Arrays.toString(ByteUtil.toUnsigned(reply));
        return new ProgrammerException(message + ": " + reason);
    }
}
