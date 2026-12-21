package net.pistonmaster.stackanvil.replay;

import com.sun.net.httpserver.HttpServer;
import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.*;
import io.netty.channel.*;
import io.netty.channel.nio.NioIoHandler;
import net.raphimc.viabedrock.netty.*;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** A recorded scene server. It never opens a connection to the captured host. */
public final class ReplayServer {
    public static void main(String[] args) throws Exception {
        boolean inBand = args.length == 3 && args[2].equals("--in-band-packs");
        if (args.length != 2 && !inBand)
            throw new IllegalArgumentException("ReplayServer <recording-directory> <port> [--in-band-packs]");
        Path directory = Path.of(args[0]).toAbsolutePath();
        List<PacketJournal.Entry> entries = PacketJournal.read(directory.resolve("packets.sbr"), ProtocolConstants.BEDROCK_PROTOCOL_VERSION);
        byte[] info = entries.stream().filter(e -> e.clientbound() && e.id() == 6).findFirst().orElseThrow().payload();
        PacketJournal.Entry stack = entries.stream().filter(e -> e.clientbound() && e.id() == 7).findFirst().orElseThrow();
        long sceneOrigin = ScenePlayback.origin(entries, stack);
        if (entries.stream().noneMatch(e -> e.clientbound() && e.id() == 11)) throw new IllegalStateException("Recording did not reach StartGame");
        List<PacketJournal.Entry> scene = entries.stream().filter(e -> e.clientbound() && !Set.of(3, 5, 6, 7, 82, 83, 85, 143).contains(e.id()))
                .filter(e -> !(e.id() == 2 && e.payload().length == 5 && e.payload()[4] == 0)).toList();
        HttpServer http = inBand ? null : packServer(directory);
        Map<String, ReplayPack> packs = new HashMap<>();
        byte[] localInfo = ReplayPackets.resourceInfo(info, directory.resolve("packs"), inBand ? 0 : http.getAddress().getPort(), inBand ? packs : null);
        byte[] localStack = ReplayPackets.resourceStack(stack.payload());
        if (http != null) http.start();
        EventLoopGroup loops = new MultiThreadIoEventLoopGroup(2, NioIoHandler.newFactory());
        try {
            Channel server = LocalBedrockServer.bootstrap(loops, "StackAnvil recorded scene", true, null)
                    .childHandler(new ChannelInitializer<Channel>() {
                        @Override protected void initChannel(Channel channel) {
                            channel.pipeline().addLast("batch", new BatchLengthCodec());
                            channel.pipeline().addLast("packet", new PacketCodec());
                            channel.pipeline().addLast("replay", new SimpleChannelInboundHandler<ByteBuf>() {
                                private final Set<String> requested = new HashSet<>();
                                private int phase;
                                private ScheduledFuture<?> playback;
                                private ScheduledFuture<?> heartbeat;
                                private ScenePlayback timeline;
                                @Override protected void channelRead0(ChannelHandlerContext ctx, ByteBuf input) throws IOException {
                                    int id = Types.VAR_INT.readPrimitive(input);
                                    if (phase == 0 && id == 193) {
                                        if (input.readInt() != ProtocolConstants.BEDROCK_PROTOCOL_VERSION) { ctx.close(); return; }
                                        LocalBedrockServer.sendNetworkSettings(ctx);
                                        phase = 1;
                                    } else if (phase == 1 && id == 1) {
                                        // Offline loopback session: no recorded JWT or encryption keys.
                                        phase = 2;
                                        ctx.writeAndFlush(Unpooled.buffer().writeByte(2).writeInt(0));
                                        ctx.writeAndFlush(Unpooled.wrappedBuffer(localInfo));
                                    } else if (phase == 4 && id == 175) {
                                        timeline.request(input);
                                    } else if (phase == 2 && id == 84 && inBand) {
                                        String key = BedrockTypes.STRING.read(input);
                                        if (!requested.contains(key)) throw new IOException("Unrequested replay pack");
                                        ctx.writeAndFlush(packs.get(key).chunk(input.readIntLE()));
                                    } else if (id == 8 && input.isReadable()) {
                                        int variant = BedrockTypes.UNSIGNED_VAR_INT.readPrimitive(input);
                                        String response = BedrockTypes.STRING.read(input);
                                        if (phase == 2 && inBand && response.equals("downloading")) {
                                            if (variant != 1) throw new IOException("Invalid download response variant");
                                            int count = BedrockTypes.UNSIGNED_VAR_INT.readPrimitive(input);
                                            if (count < 0 || count > packs.size()) throw new IOException("Invalid replay pack count");
                                            for (int i = 0; i < count; i++) {
                                                String key = BedrockTypes.STRING.read(input);
                                                ReplayPack pack = packs.get(key);
                                                if (pack == null || !requested.add(key)) throw new IOException("Invalid replay pack selection");
                                                ctx.writeAndFlush(pack.descriptor());
                                            }
                                        } else if (phase == 2 && response.equals("downloadingfinished")) {
                                            phase = 3;
                                            ctx.writeAndFlush(Unpooled.wrappedBuffer(localStack));
                                        } else if (phase == 3 && response.equals("resourcepackstackfinished")) {
                                            phase = 4;
                                            timeline = new ScenePlayback(scene, System.nanoTime(), sceneOrigin);
                                            playback = ctx.executor().scheduleAtFixedRate(() -> {
                                                try {
                                                    boolean complete = timeline.advance(System.nanoTime(), payload -> ctx.write(Unpooled.wrappedBuffer(payload)));
                                                    ctx.flush();
                                                    if (complete) {
                                                        playback.cancel(false);
                                                        System.out.println("StackAnvil replay scene complete");
                                                        heartbeat = ctx.executor().scheduleAtFixedRate(() -> {
                                                            ByteBuf ping = ctx.alloc().buffer();
                                                            Types.VAR_INT.writePrimitive(ping, 115);
                                                            ping.writeLongLE(System.currentTimeMillis()).writeBoolean(true);
                                                            ctx.writeAndFlush(ping);
                                                        }, 1, 5, TimeUnit.SECONDS);
                                                    }
                                                } catch (Throwable error) {
                                                    if (error instanceof ScenePlayback.RequestTimeout) System.err.println("Replay scene timed out waiting for matching local subchunk requests");
                                                    ctx.fireExceptionCaught(error); ctx.close();
                                                }
                                            }, 10, 10, TimeUnit.MILLISECONDS);
                                        }
                                    }
                                }
                                @Override public void channelInactive(ChannelHandlerContext ctx) throws Exception {
                                    if (playback != null) playback.cancel(false);
                                    if (heartbeat != null) heartbeat.cancel(false);
                                    super.channelInactive(ctx);
                                }
                                @Override public void exceptionCaught(ChannelHandlerContext ctx, Throwable error) {
                                    System.err.println("Replay connection failed: " + error.getClass().getSimpleName());
                                    ctx.close();
                                }
                            });
                        }
                    }).bind("127.0.0.1", Integer.parseInt(args[1])).sync().channel();
            System.out.println("StackAnvil replay ready on " + server.localAddress());
            server.closeFuture().sync();
        } finally {
            if (http != null) http.stop(0);
            loops.shutdownGracefully().sync();
        }
    }

    private static HttpServer packServer(Path directory) throws IOException {
        HttpServer http = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        http.createContext("/", exchange -> {
            String name = exchange.getRequestURI().getPath().substring(1);
            if (!Set.of("GET", "HEAD").contains(exchange.getRequestMethod()) || !name.matches("[0-9a-fA-F-]{36}_[0-9]+(?:\\.[0-9]+)*\\.mcpack")) {
                exchange.sendResponseHeaders(404, -1); exchange.close(); return;
            }
            Path file = directory.resolve("packs").resolve(name);
            if (!Files.isRegularFile(file)) { exchange.sendResponseHeaders(404, -1); exchange.close(); return; }
            exchange.getResponseHeaders().set("Content-Type", "application/zip");
            exchange.getResponseHeaders().set("Content-Length", Long.toString(Files.size(file)));
            if (exchange.getRequestMethod().equals("HEAD")) { exchange.sendResponseHeaders(200, -1); exchange.close(); return; }
            exchange.sendResponseHeaders(200, Files.size(file));
            try (var output = exchange.getResponseBody()) { Files.copy(file, output); }
        });
        return http;
    }
}
