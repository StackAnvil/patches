package net.pistonmaster.stackanvil.replay;

import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PackType;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** An advertised local archive. Never resolve a path from a client request. */
final class ReplayPack {
    private static final int CHUNK_SIZE = 32 * 1024;
    private final String key;
    private final Path file;
    private final long size;
    private final int chunks;
    private final byte[] hash;

    ReplayPack(String key, Path file) throws IOException {
        this.key = key;
        this.file = file;
        this.size = Files.size(file);
        if (size == 0 || size > Integer.MAX_VALUE) throw new IOException("Invalid replay pack size");
        this.chunks = (int) Math.ceilDiv(size, CHUNK_SIZE);
        try (var stream = new DigestInputStream(Files.newInputStream(file), MessageDigest.getInstance("SHA-256"))) {
            stream.transferTo(OutputStream.nullOutputStream());
            this.hash = stream.getMessageDigest().digest();
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    ByteBuf descriptor() {
        ByteBuf output = Unpooled.buffer();
        Types.VAR_INT.writePrimitive(output, 82);
        BedrockTypes.STRING.write(output, key);
        output.writeIntLE(CHUNK_SIZE).writeIntLE(chunks).writeLongLE(size);
        BedrockTypes.BYTE_ARRAY.write(output, hash);
        return output.writeBoolean(false).writeByte(PackType.Resources.getValue());
    }

    ByteBuf chunk(int index) throws IOException {
        if (index < 0 || index >= chunks) throw new IOException("Invalid replay pack chunk");
        long offset = (long) index * CHUNK_SIZE;
        byte[] bytes = new byte[(int) Math.min(CHUNK_SIZE, size - offset)];
        try (var input = new RandomAccessFile(file.toFile(), "r")) {
            input.seek(offset);
            input.readFully(bytes);
        }
        ByteBuf output = Unpooled.buffer();
        Types.VAR_INT.writePrimitive(output, 83);
        BedrockTypes.STRING.write(output, key);
        output.writeIntLE(index).writeLongLE(offset);
        BedrockTypes.BYTE_ARRAY.write(output, bytes);
        return output;
    }
}
