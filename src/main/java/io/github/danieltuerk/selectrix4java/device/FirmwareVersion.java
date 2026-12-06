package io.github.danieltuerk.selectrix4java.device;

import io.github.danieltuerk.selectrix4java.device.serial.ByteUtil;

import java.util.Arrays;

/**
 * Firmware version of the FCC central unit, e.g. 1.05.
 *
 * @param major main version number
 * @param minor secondary version number
 */
public record FirmwareVersion(int major, int minor) {

    /**
     * Number of bytes of the reply to the version query.
     */
    static final int REPLY_LENGTH = 7;

    /**
     * Index of the secondary version number in the reply (byte 5 of the interface documentation).
     */
    private static final int MINOR_INDEX = 4;
    /**
     * Index of the main version number in the reply (byte 6 of the interface documentation).
     */
    private static final int MAJOR_INDEX = 5;

    /**
     * Read the version from the reply of the central unit. Example of the interface documentation: the reply
     * {@code 61 00 01 00 05 01 E0} is the version 1.05.
     *
     * @param reply the seven reply bytes
     * @return version
     * @throws ProgrammerException if the reply doesn't have seven bytes
     */
    static FirmwareVersion fromReply(byte[] reply) throws ProgrammerException {
        if (reply == null || reply.length != REPLY_LENGTH) {
            throw new ProgrammerException("invalid version reply %s".formatted(
                    reply == null ? "null" : Arrays.toString(ByteUtil.toUnsigned(reply))));
        }
        return new FirmwareVersion(reply[MAJOR_INDEX] & 0xFF, reply[MINOR_INDEX] & 0xFF);
    }

    /**
     * @param major main version number to compare with
     * @param minor secondary version number to compare with
     * @return {@code true} if this version is the given one or newer
     */
    public boolean isAtLeast(int major, int minor) {
        return this.major > major || (this.major == major && this.minor >= minor);
    }

    @Override
    public String toString() {
        return "%d.%02d".formatted(major, minor);
    }
}
