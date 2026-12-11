import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;

public final class Protocol {
    private static final int VERSION = 1;
    private static final int MAX_FRAME_SIZE = 1024 * 1024;
    private static final int MAX_ARGUMENTS = 16;

    public enum MessageType {
        REQUEST(1),
        RESPONSE(2),
        ERROR(3);

        private final int code;

        MessageType(int code) {
            this.code = code;
        }

        private static MessageType fromCode(int code) throws IOException {
            for (MessageType type : values()) {
                if (type.code == code) {
                    return type;
                }
            }
            throw new IOException("Unknown message type");
        }
    }

    public static final class Request {
        private final long requestId;
        private final int operationId;
        private final String[] arguments;

        private Request(long requestId, int operationId, String[] arguments) {
            this.requestId = requestId;
            this.operationId = operationId;
            this.arguments = arguments;
        }

        public long getRequestId() {
            return requestId;
        }

        public int getOperationId() {
            return operationId;
        }

        public String[] getArguments() {
            return arguments.clone();
        }
    }

    public static final class Response {
        private final MessageType type;
        private final long requestId;
        private final String payload;

        private Response(MessageType type, long requestId, String payload) {
            this.type = type;
            this.requestId = requestId;
            this.payload = payload;
        }

        public MessageType getType() {
            return type;
        }

        public long getRequestId() {
            return requestId;
        }

        public String getPayload() {
            return payload;
        }
    }

    private Protocol() {
    }

    public static void writeRequest(DataOutputStream output, long requestId, int operationId,
                                    String[] arguments) throws IOException {
        if (arguments == null || arguments.length > MAX_ARGUMENTS) {
            throw new IOException("Invalid request arguments");
        }

        writeFrame(output, new FrameWriter() {
            @Override
            public void write(DataOutputStream frame) throws IOException {
                frame.writeByte(VERSION);
                frame.writeByte(MessageType.REQUEST.code);
                frame.writeLong(requestId);
                frame.writeInt(operationId);
                frame.writeInt(arguments.length);
                for (String argument : arguments) {
                    writeString(frame, argument);
                }
            }
        });
    }

    public static Request readRequest(DataInputStream input) throws IOException {
        byte[] frame = readFrame(input);
        if (frame == null) {
            return null;
        }

        DataInputStream data = new DataInputStream(new ByteArrayInputStream(frame));
        readHeader(data, MessageType.REQUEST);
        long requestId = data.readLong();
        int operationId = data.readInt();
        int argumentCount = data.readInt();
        if (argumentCount < 0 || argumentCount > MAX_ARGUMENTS) {
            throw new IOException("Invalid argument count");
        }
        String[] arguments = new String[argumentCount];
        for (int i = 0; i < argumentCount; i++) {
            arguments[i] = readString(data);
        }
        ensureFullyRead(data);
        return new Request(requestId, operationId, arguments);
    }

    public static void writeResponse(DataOutputStream output, MessageType type, long requestId,
                                    String payload) throws IOException {
        if (type != MessageType.RESPONSE && type != MessageType.ERROR) {
            throw new IOException("Invalid response type");
        }

        writeFrame(output, new FrameWriter() {
            @Override
            public void write(DataOutputStream frame) throws IOException {
                frame.writeByte(VERSION);
                frame.writeByte(type.code);
                frame.writeLong(requestId);
                writeString(frame, payload);
            }
        });
    }

    public static Response readResponse(DataInputStream input) throws IOException {
        byte[] frame = readFrame(input);
        if (frame == null) {
            throw new IOException("Server disconnected before replying");
        }

        DataInputStream data = new DataInputStream(new ByteArrayInputStream(frame));
        int version = data.readUnsignedByte();
        if (version != VERSION) {
            throw new IOException("Unsupported protocol version");
        }
        MessageType type = MessageType.fromCode(data.readUnsignedByte());
        if (type != MessageType.RESPONSE && type != MessageType.ERROR) {
            throw new IOException("Expected a response message");
        }
        long requestId = data.readLong();
        String payload = readString(data);
        ensureFullyRead(data);
        return new Response(type, requestId, payload);
    }

    private static void writeFrame(DataOutputStream output, FrameWriter writer) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream frame = new DataOutputStream(bytes);
        writer.write(frame);
        frame.flush();
        byte[] data = bytes.toByteArray();
        if (data.length > MAX_FRAME_SIZE) {
            throw new IOException("Message exceeds maximum frame size");
        }
        writeIntFully(output, data.length);
        writeBytesFully(output, data);
        output.flush();
    }

    private static void writeIntFully(DataOutputStream output, int value) throws IOException {
        output.write((value >>> 24) & 0xff);
        output.write((value >>> 16) & 0xff);
        output.write((value >>> 8) & 0xff);
        output.write(value & 0xff);
    }

    private static void writeBytesFully(DataOutputStream output, byte[] data) throws IOException {
        for (byte value : data) {
            output.write(value);
        }
    }

    private static byte[] readFrame(DataInputStream input) throws IOException {
        int firstByte = input.read();
        if (firstByte == -1) {
            return null;
        }

        byte[] remainingLength = new byte[3];
        try {
            input.readFully(remainingLength);
        } catch (EOFException e) {
            throw new IOException("Truncated frame length", e);
        }
        int frameLength = (firstByte << 24)
                | ((remainingLength[0] & 0xff) << 16)
                | ((remainingLength[1] & 0xff) << 8)
                | (remainingLength[2] & 0xff);
        if (frameLength < 0 || frameLength > MAX_FRAME_SIZE) {
            throw new IOException("Invalid frame length");
        }

        byte[] frame = new byte[frameLength];
        try {
            input.readFully(frame);
        } catch (EOFException e) {
            throw new IOException("Truncated message frame", e);
        }
        return frame;
    }

    private static void readHeader(DataInputStream data, MessageType expectedType) throws IOException {
        int version = data.readUnsignedByte();
        if (version != VERSION) {
            throw new IOException("Unsupported protocol version");
        }
        MessageType type = MessageType.fromCode(data.readUnsignedByte());
        if (type != expectedType) {
            throw new IOException("Expected a request message");
        }
    }

    private static void writeString(DataOutputStream output, String value) throws IOException {
        if (value == null) {
            throw new IOException("Message fields cannot be null");
        }
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_FRAME_SIZE) {
            throw new IOException("String field exceeds maximum frame size");
        }
        writeIntFully(output, bytes.length);
        writeBytesFully(output, bytes);
    }

    private static String readString(DataInputStream input) throws IOException {
        int length = input.readInt();
        if (length < 0 || length > MAX_FRAME_SIZE) {
            throw new IOException("Invalid string length");
        }
        byte[] bytes = new byte[length];
        try {
            input.readFully(bytes);
        } catch (EOFException e) {
            throw new IOException("Truncated string field", e);
        }
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
        } catch (CharacterCodingException e) {
            throw new IOException("Invalid UTF-8 string field", e);
        }
    }

    private static void ensureFullyRead(DataInputStream input) throws IOException {
        if (input.read() != -1) {
            throw new IOException("Unexpected trailing frame data");
        }
    }

    private interface FrameWriter {
        void write(DataOutputStream frame) throws IOException;
    }
}
