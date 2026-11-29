package org.convertit.core.worker.ipc;

import org.convertit.sdk.api.security.SecurityGuardrailException;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.ReadableByteChannel;
import java.nio.channels.WritableByteChannel;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Objects;

/**
 * Length-prefixed binary {@code CIT1} IPC Wire Protocol over Windows {@code AF_UNIX} domain sockets
 * ({@code Doc 4 Section 9}, {@code Doc 8 Section 3.3}, {@code UDP-002}).
 *
 * <p>Wire Format:
 * {@code [4-byte Magic 0x43495431 ("CIT1")][1-byte FrameType][4-byte Big-Endian PayloadLength (<= 4 MB)][Payload Bytes]}
 */
public final class Cit1IpcProtocol {

    public static final int MAGIC_CIT1 = 0x43495431; // "CIT1"
    public static final int MAX_FRAME_PAYLOAD_BYTES = 4 * 1024 * 1024; // 4 MB hard cap (Doc 8 Section 3.3)

    public static final byte FRAME_INIT_HANDSHAKE = 0x01;
    public static final byte FRAME_EXECUTE_JOB = 0x02;
    public static final byte FRAME_PROGRESS_EVENT = 0x03;
    public static final byte FRAME_PAUSE_SIGNAL = 0x04;
    public static final byte FRAME_RESUME_SIGNAL = 0x05;
    public static final byte FRAME_CANCEL_SIGNAL = 0x06;
    public static final byte FRAME_HEARTBEAT_PING = 0x07;
    public static final byte FRAME_HEARTBEAT_PONG = 0x08;
    public static final byte FRAME_JOB_RESULT = 0x09;

    public record Cit1Frame(byte frameType, byte[] payload) {
        public Cit1Frame {
            Objects.requireNonNull(payload, "payload must not be null");
            if (payload.length > MAX_FRAME_PAYLOAD_BYTES) {
                throw new SecurityGuardrailException(
                        "ERR_IPC_FRAME_TOO_LARGE",
                        "CIT1 IPC frame payload (" + payload.length + " bytes) exceeds 4 MB safety ceiling."
                );
            }
        }

        public String payloadUtf8() {
            return new String(payload, StandardCharsets.UTF_8);
        }
    }

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private Cit1IpcProtocol() {
    }

    /** Generates a 256-bit (64-hex-character) cryptographic session nonce for worker authentication. */
    public static String generate256BitSessionNonceHex() {
        byte[] nonce = new byte[32];
        SECURE_RANDOM.nextBytes(nonce);
        return HexFormat.of().formatHex(nonce);
    }

    /** Constant-time verification of the worker's {@code 0x01 INIT_HANDSHAKE} nonce frame. */
    public static boolean verifyHandshakeNonce(String expectedNonceHex, Cit1Frame firstFrame) {
        if (firstFrame == null || firstFrame.frameType() != FRAME_INIT_HANDSHAKE || expectedNonceHex == null) {
            return false;
        }
        byte[] expected = expectedNonceHex.getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, firstFrame.payload());
    }

    /** Writes a {@link Cit1Frame} atomically to a {@link WritableByteChannel} (e.g. {@code AF_UNIX} SocketChannel). */
    public static void writeFrame(WritableByteChannel channel, byte frameType, String utf8Payload) throws IOException {
        byte[] bytes = utf8Payload == null ? new byte[0] : utf8Payload.getBytes(StandardCharsets.UTF_8);
        writeFrame(channel, new Cit1Frame(frameType, bytes));
    }

    /** Writes a {@link Cit1Frame} atomically to a {@link WritableByteChannel}. */
    public static void writeFrame(WritableByteChannel channel, Cit1Frame frame) throws IOException {
        Objects.requireNonNull(channel, "channel must not be null");
        Objects.requireNonNull(frame, "frame must not be null");
        byte[] payload = frame.payload();

        ByteBuffer buf = ByteBuffer.allocate(9 + payload.length);
        buf.putInt(MAGIC_CIT1);
        buf.put(frame.frameType());
        buf.putInt(payload.length);
        buf.put(payload);
        buf.flip();

        while (buf.hasRemaining()) {
            channel.write(buf);
        }
    }

    /**
     * Reads and validates a single {@link Cit1Frame} from a {@link ReadableByteChannel}, rejecting
     * invalid magic bytes or frames exceeding {@link #MAX_FRAME_PAYLOAD_BYTES} prior to buffer allocation.
     */
    public static Cit1Frame readFrame(ReadableByteChannel channel) throws IOException {
        Objects.requireNonNull(channel, "channel must not be null");
        ByteBuffer header = ByteBuffer.allocate(9);
        readFully(channel, header);
        header.flip();

        int magic = header.getInt();
        if (magic != MAGIC_CIT1) {
            throw new SecurityGuardrailException(
                    "ERR_IPC_INVALID_MAGIC",
                    String.format("Invalid CIT1 IPC frame magic: 0x%08X", magic)
            );
        }
        byte frameType = header.get();
        int payloadLen = header.getInt();
        if (payloadLen < 0 || payloadLen > MAX_FRAME_PAYLOAD_BYTES) {
            throw new SecurityGuardrailException(
                    "ERR_IPC_FRAME_TOO_LARGE",
                    "Rejected IPC frame claiming payload length " + payloadLen + " bytes (max 4 MB)."
            );
        }

        ByteBuffer payloadBuf = ByteBuffer.allocate(payloadLen);
        readFully(channel, payloadBuf);
        payloadBuf.flip();
        byte[] bytes = new byte[payloadLen];
        payloadBuf.get(bytes);
        return new Cit1Frame(frameType, bytes);
    }

    private static void readFully(ReadableByteChannel channel, ByteBuffer dst) throws IOException {
        while (dst.hasRemaining()) {
            int r = channel.read(dst);
            if (r < 0) {
                throw new IOException("Unexpected EOF while reading CIT1 IPC frame");
            }
        }
    }
}
