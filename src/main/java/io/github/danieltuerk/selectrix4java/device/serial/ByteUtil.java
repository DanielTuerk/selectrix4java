package io.github.danieltuerk.selectrix4java.device.serial;

import java.util.stream.IntStream;

public final class ByteUtil {

    public static int[] toUnsigned(byte[] data) {
        return IntStream.range(0, data.length).map(i -> Byte.toUnsignedInt(data[i])).toArray();
    }
}
