package io.github.danieltuerk.selectrix4java.device;

/**
 * SX1 programming with the commands of the FCC interface protocol.
 */
final class FccSx1Programmer implements Sx1Programmer {

    /**
     * First byte of a successful read reply.
     */
    private static final byte READ_SUCCESS = 0x02;

    private final FccProtocol.CommandExchange exchange;

    FccSx1Programmer(FccProtocol.CommandExchange exchange) {
        this.exchange = exchange;
    }

    @Override
    public Sx1Decoder read() throws DeviceAccessException {
        var reply = exchange.send(new byte[]{(byte) 0x83, (byte) 0xC1, 0, 0, 0}, FccProtocol.REPLY_LENGTH);
        if (reply[0] != READ_SUCCESS) {
            throw FccProtocol.failedReply("can't read the decoder", reply);
        }
        return Sx1Codec.decode(reply[1], reply[2]);
    }

    @Override
    public void write(Sx1Decoder decoder) throws DeviceAccessException {
        // encode first to reject invalid values before the bus communication gets paused
        var command = new byte[]{(byte) 0x83, (byte) 0xC9,
                Sx1Codec.encodeAs(decoder), Sx1Codec.encodeVai(decoder), 0};
        FccProtocol.checkWriteReply("can't write the decoder", exchange.send(command, FccProtocol.REPLY_LENGTH));
    }

    @Override
    public Sx1ExtendedDecoder readExtended() throws DeviceAccessException {
        var reply = exchange.send(new byte[]{(byte) 0x83, (byte) 0xC7, 0, 0, 0}, FccProtocol.REPLY_LENGTH);
        if (reply[0] != READ_SUCCESS || reply[1] != 0) {
            throw FccProtocol.failedReply("can't read the extended settings of the decoder", reply);
        }
        return Sx1Codec.decodeExtended(reply[2]);
    }

    @Override
    public void writeExtended(Sx1ExtendedDecoder decoder) throws DeviceAccessException {
        // encode first to reject invalid values before the bus communication gets paused
        var command = new byte[]{(byte) 0x83, (byte) 0xCF, (byte) 0x80, Sx1Codec.encodeExtended(decoder), 0};
        FccProtocol.checkWriteReply("can't write the extended settings of the decoder",
                exchange.send(command, FccProtocol.REPLY_LENGTH));
    }
}
