package io.github.danieltuerk.selectrix4java.device;

/**
 * SX2 programming with the commands of the FCC interface protocol. The parameter number is sent in two bytes: the
 * thousands and hundreds digits, followed by the tens and units digits.
 */
final class FccSx2Programmer implements Sx2Programmer {

    private static final int MAX_PARAMETER = 9999;
    private static final int MAX_VALUE = 255;
    /**
     * First byte of a successful read reply.
     */
    private static final byte READ_SUCCESS = 0x01;

    private final FccProtocol.CommandExchange exchange;

    FccSx2Programmer(FccProtocol.CommandExchange exchange) {
        this.exchange = exchange;
    }

    @Override
    public int read(int parameter) throws DeviceAccessException {
        checkRange("parameter", parameter, 1, MAX_PARAMETER);
        var command = new byte[]{(byte) 0x83, (byte) 0xC2, high(parameter), low(parameter), 0};
        var reply = exchange.send(command, FccProtocol.REPLY_LENGTH);
        if (reply[0] != READ_SUCCESS) {
            throw FccProtocol.failedReply("can't read parameter " + parameter, reply);
        }
        return Byte.toUnsignedInt(reply[1]);
    }

    @Override
    public void write(int parameter, int value) throws DeviceAccessException {
        checkRange("parameter", parameter, 1, MAX_PARAMETER);
        checkRange("value", value, 0, MAX_VALUE);
        var command = new byte[]{(byte) 0x83, (byte) 0xCA, high(parameter), low(parameter), (byte) value};
        FccProtocol.checkWriteReply("can't write parameter " + parameter,
                exchange.send(command, FccProtocol.REPLY_LENGTH));
    }

    private static byte high(int parameter) {
        return (byte) (parameter / 100);
    }

    private static byte low(int parameter) {
        return (byte) (parameter % 100);
    }

    private static void checkRange(String name, int value, int min, int max) {
        if (value < min || value > max) {
            throw new IllegalArgumentException(
                    "%s must be between %d and %d, but was %d".formatted(name, min, max, value));
        }
    }
}
