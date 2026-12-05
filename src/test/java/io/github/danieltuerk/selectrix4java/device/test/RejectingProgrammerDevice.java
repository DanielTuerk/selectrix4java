package io.github.danieltuerk.selectrix4java.device.test;

import io.github.danieltuerk.selectrix4java.device.DeviceAccessException;
import io.github.danieltuerk.selectrix4java.device.ProgrammerException;

import java.util.Arrays;

/**
 * {@link TestDevice} whose central unit can be set to reject all programmer commands.
 */
class RejectingProgrammerDevice extends TestDevice {

    private volatile boolean rejecting = false;

    RejectingProgrammerDevice() {
        super("programmer-test");
    }

    void setRejecting(boolean rejecting) {
        this.rejecting = rejecting;
    }

    @Override
    protected byte[] sendProgrammerCommand(byte[] data, int expectedLength) {
        if (rejecting) {
            var errorReply = new byte[expectedLength];
            Arrays.fill(errorReply, (byte) 0xFF);
            return errorReply;
        }
        return super.sendProgrammerCommand(data, expectedLength);
    }

    @Override
    protected void tearDownProgrammerMode() throws DeviceAccessException {
        if (rejecting) {
            throw new ProgrammerException("can't leave the programmer mode");
        }
        super.tearDownProgrammerMode();
    }
}
