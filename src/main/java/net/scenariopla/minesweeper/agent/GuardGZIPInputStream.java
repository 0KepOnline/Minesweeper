package net.scenariopla.minesweeper.agent;

import net.scenariopla.minesweeper.agent.GuardState.InflateLimitExceeded;

import java.io.IOException;
import java.io.InputStream;
import java.util.zip.GZIPInputStream;

public final class GuardGZIPInputStream extends GZIPInputStream {
    private final long inflatedBytesLimit;
    private long inflatedBytes;

    public GuardGZIPInputStream(InputStream inputStream) throws IOException {
        super(inputStream);
        inflatedBytesLimit = GuardState.getMaxInflatedBytes();
    }



    private int castrate() throws IOException {
        // the limit is reached: either the stream really ended, or there is more data than allowed
        if (super.read(new byte[1], 0, 1) == -1) {
            return -1;
        }
        throw new InflateLimitExceeded("NBT inflated size exceeded: " + inflatedBytesLimit);
    }



    @Override
    public int read(byte[] buffer, int offset, int length) throws IOException {
        if (length == 0) {
            return 0;
        }
        long remainingBytes = inflatedBytesLimit - inflatedBytes;
        if (remainingBytes <= 0) {
            return castrate();
        }

        int allowedLength = (int) Math.min(length, remainingBytes);
        int readCount = super.read(buffer, offset, allowedLength);
        if (readCount > 0) {
            inflatedBytes += readCount;
        }
        return readCount;
    }
}
