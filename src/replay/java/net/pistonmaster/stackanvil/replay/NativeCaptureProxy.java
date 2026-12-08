package net.pistonmaster.stackanvil.replay;

import com.google.gson.*;
import com.viaversion.viaversion.api.type.Types;
import io.jsonwebtoken.Jwts;
import io.netty.bootstrap.*;
import io.netty.buffer.*;
import io.netty.channel.*;
import io.netty.channel.group.ChannelGroup;
import io.netty.channel.group.DefaultChannelGroup;
import io.netty.channel.nio.NioIoHandler;
import io.netty.util.concurrent.ImmediateEventExecutor;
import net.raphimc.minecraftauth.MinecraftAuth;
import net.raphimc.minecraftauth.bedrock.BedrockAuthManager;
import net.raphimc.viabedrock.api.util.CryptUtil;
import net.raphimc.viabedrock.netty.*;
import net.raphimc.viabedrock.netty.nethernet.BedrockHttpSignaling;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;
import net.raphimc.viabedrock.protocol.storage.AuthData;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PacketCompressionAlgorithm;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import org.cloudburstmc.netty.channel.nethernet.NetherNetChannelFactory;
import org.cloudburstmc.netty.channel.nethernet.config.NetherChannelOption;
import org.cloudburstmc.netty.util.nethernet.OperatorIdentity;

import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/** Raw native-client relay. Gameplay never enters ViaBedrock's translation protocol. */
public final class NativeCaptureProxy {
    record Identity(KeyPair keys, String token, boolean online) {
        static Identity selfSigned(UUID nativeUuid) {
            AuthData auth = AuthData.createSelfSigned("NativeCapture");
            var properties = new LinkedHashMap<String, Object>(Jwts.parser().verifyWith(auth.getSessionKeyPair().getPublic())
                    .build().parseSignedClaims(auth.getMultiplayerToken()).getPayload());
            properties.put("leguuid", nativeUuid.toString());
            String token = Jwts.builder().header().add("x5u", Base64.getEncoder().encodeToString(auth.getSessionKeyPair().getPublic().getEncoded())).and()
                    .claims(properties).signWith(auth.getSessionKeyPair().getPrivate(), Jwts.SIG.ES384).compact();
            return new Identity(auth.getSessionKeyPair(), token, false);
        }

        OperatorIdentity signaling() {
            return OperatorIdentity.fromToken(keys, token, "https://authorization.franchise.minecraft-services.net/");
        }
    }
    private record LoginIdentity(Identity identity, PublicKey clientKey) { }
    private final InetSocketAddress target;
    private final String account;
    private final EventLoopGroup loops;
    private final AtomicBoolean used = new AtomicBoolean();
    private final boolean transfers;
    private final RecordingConnections recordings;
    /** The backend a transferred native client reconnects to; null while no transfer is pending. */
    private final AtomicReference<InetSocketAddress> transferred = new AtomicReference<>();
    /** Added one-way delay for each relayed game packet, in both directions; 0 relays at once. */
    long latencyMs;
    /** Percentage of relayed game packets that arrive one retransmission late, in both directions. */
    int lossPercent;
    private volatile int localPort;
    private final ChannelGroup connections = new DefaultChannelGroup(ImmediateEventExecutor.INSTANCE, true);

    NativeCaptureProxy(Path directory, InetSocketAddress target, String account, EventLoopGroup loops) {
        this(directory, target, account, loops, false);
    }

    NativeCaptureProxy(Path directory, InetSocketAddress target, String account, EventLoopGroup loops, boolean transfers) {
        this.target = target; this.account = account; this.loops = loops;
        this.transfers = transfers; this.recordings = new RecordingConnections(directory, transfers);
    }

    public static void main(String[] args) {
        try {
            if (args.length < 5) {
                throw new IllegalArgumentException("NativeCaptureProxy <private-directory> <loopback-port> <host> <port> <account-json|offline> [--ice-address <local-ip>] [--allow-transfers] [--latency-ms <1-1000>] [--loss-percent <1-50>]");
            }
            InetAddress iceAddress = null;
            boolean transfers = false;
            long latency = 0;
            int loss = 0;
            for (int index = 5; index < args.length; index++) {
                if (args[index].equals("--ice-address") && iceAddress == null && index + 1 < args.length)
                    iceAddress = InetAddress.ofLiteral(args[++index]);
                else if (args[index].equals("--allow-transfers") && !transfers) transfers = true;
                else if (args[index].equals("--latency-ms") && latency == 0 && index + 1 < args.length) {
                    latency = Long.parseLong(args[++index]);
                    if (latency < 1 || latency > 1000) throw new IllegalArgumentException("Latency must be 1 to 1000 ms");
                }
                else if (args[index].equals("--loss-percent") && loss == 0 && index + 1 < args.length) {
                    loss = Integer.parseInt(args[++index]);
                    if (loss < 1 || loss > 50) throw new IllegalArgumentException("Loss must be 1 to 50 percent");
                }
                else throw new IllegalArgumentException("Unknown or repeated native capture option");
            }
            Path directory = Path.of(args[0]).toAbsolutePath();
            Files.createDirectories(directory);
            PrivateFiles.protectDirectory(directory);
            InetSocketAddress target = new InetSocketAddress(args[2], Integer.parseInt(args[3]));
            if (target.isUnresolved()) throw new IllegalArgumentException("Unresolved target");
            if (args[4].equals("offline") && !target.getAddress().isLoopbackAddress()) throw new IllegalArgumentException("Offline identity is restricted to a local backend");
            EventLoopGroup loops = new MultiThreadIoEventLoopGroup(2, NioIoHandler.newFactory());
            try {
                NativeCaptureProxy proxy = new NativeCaptureProxy(directory, target, args[4], loops, transfers);
                proxy.latencyMs = latency;
                proxy.lossPercent = loss;
                Channel server = proxy.bind(Integer.parseInt(args[1]), iceAddress);
                Runtime.getRuntime().addShutdownHook(new Thread(() -> closeCapture(server, proxy.connections, loops), "native-capture-shutdown"));
                System.out.println("StackAnvil native capture ready on " + server.localAddress());
                server.closeFuture().sync();
            } finally { loops.shutdownGracefully().sync(); }
        } catch (Throwable error) {
            // SDK exceptions can contain signed tokens or CDN URLs. Never print their messages.
            System.err.println("Native capture failed: " + describe(error));
            System.exit(1);
        }
    }

    Channel bind(int port, InetAddress iceAddress) throws Exception {
        localPort = port;
        return LocalBedrockServer.bootstrap(loops, "StackAnvil native recorder", account.equals("offline"), iceAddress)
                .childHandler(new ChannelInitializer<Channel>() {
                    @Override protected void initChannel(Channel channel) {
                        connections.add(channel);
                        pipeline(channel);
                        channel.pipeline().addLast("native-capture", new Session());
                    }
                }).bind("127.0.0.1", port).sync().channel();
    }

    static void closeCapture(Channel server, ChannelGroup connections, EventLoopGroup loops) {
        server.close().syncUninterruptibly();
        connections.close().awaitUninterruptibly();
        // Channel close futures can complete before channelInactive finishes pack export.
        // Keep the JVM alive until those event-loop callbacks and the journal close finish.
        loops.shutdownGracefully().syncUninterruptibly();
    }

    static void pipeline(Channel channel) {
        channel.pipeline().addLast("batch", new BatchLengthCodec());
    }

    static String resignClient(String original, KeyPair keys, String destination, PublicKey clientKey) {
        var claims = NativeCaptureIdentity.clientClaims(original, clientKey);
        Map<String, Object> properties = new LinkedHashMap<>(claims);
        // This is the original native client's device, input, platform, skin and rendering data.
        properties.put("ServerAddress", destination);
        return Jwts.builder().header().add("x5u", Base64.getEncoder().encodeToString(keys.getPublic().getEncoded())).and()
                .claims(properties).signWith(keys.getPrivate(), Jwts.SIG.ES384).compact();
    }

    static ByteBuf login(Identity identity, String clientJwt) {
        JsonObject auth = new JsonObject();
        auth.addProperty("AuthenticationType", identity.online() ? 0 : 2);
        auth.addProperty("Certificate", "{\"chain\":[\"..\"]}\n");
        auth.addProperty("Token", identity.token());
        ByteBuf payload = Unpooled.buffer();
        ByteBuf packet = Unpooled.buffer();
        try {
            BedrockTypes.ASCII_STRING.write(payload, auth.toString());
            BedrockTypes.ASCII_STRING.write(payload, clientJwt);
            Types.VAR_INT.writePrimitive(packet, 1);
            packet.writeInt(ProtocolConstants.BEDROCK_PROTOCOL_VERSION);
            BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(packet, payload.readableBytes());
            packet.writeBytes(payload);
            return packet;
        } catch (Throwable error) { packet.release(); throw error; }
        finally { payload.release(); }
    }

    private Identity identity(String nativeToken) throws Exception {
        if (account.equals("offline")) {
            return Identity.selfSigned(NativeCaptureIdentity.offlinePlayerId(nativeToken));
        }
        KeyPair keys = CryptUtil.generateEcdsa384KeyPair();
        JsonObject saved = JsonParser.parseString(Files.readString(Path.of(account))).getAsJsonObject();
        BedrockAuthManager previous = BedrockAuthManager.fromJson(MinecraftAuth.createHttpClient(), ProtocolConstants.BEDROCK_VERSION_NAME, saved);
        BedrockAuthManager fresh = BedrockAuthManager.create(MinecraftAuth.createHttpClient(), ProtocolConstants.BEDROCK_VERSION_NAME)
                .msaApplicationConfig(previous.getMsaApplicationConfig()).deviceType(previous.getDeviceType())
                .deviceKeyPair(previous.getDeviceKeyPair()).deviceId(previous.getDeviceId()).sessionKeyPair(keys)
                .login(previous.getMsaToken().getUpToDate());
        return new Identity(keys, fresh.getMinecraftMultiplayerToken().getUpToDate().getToken(), true);
    }

    /** The cause chain without tokens: verifier and transport messages name the failed check, not credentials. */
    static String describe(Throwable error) {
        StringBuilder text = new StringBuilder();
        int depth = 0;
        for (Throwable cause = error; cause != null && depth < 8; cause = cause.getCause(), depth++) {
            if (depth > 0) text.append(" <- ");
            text.append(cause.getClass().getSimpleName());
            String message = cause.getMessage();
            if (message != null && !message.isBlank() && !message.contains("eyJ")) {
                text.append(": ").append(message.length() > 200 ? message.substring(0, 200) : message);
            }
            if (cause.getCause() == cause) break;
        }
        return text.toString();
    }
    /**
     * Points a TransferPacket at this recorder and returns the backend it named. The native client then
     * reconnects here, and the next session relays to that backend. The remaining fields stay unchanged.
     */
    static InetSocketAddress redirectTransfer(ByteBuf packet, int localPort, ByteBuf output) {
        ByteBuf view = packet.duplicate();
        int header = BedrockTypes.UNSIGNED_VAR_INT.readPrimitive(view);
        String address = BedrockTypes.STRING.read(view);
        int port = view.readUnsignedShortLE();
        BedrockTypes.UNSIGNED_VAR_INT.writePrimitive(output, header);
        BedrockTypes.STRING.write(output, "127.0.0.1");
        output.writeShortLE(localPort);
        output.writeBytes(view);
        return new InetSocketAddress(address, port);
    }

    private final class Session extends SimpleChannelInboundHandler<ByteBuf> {
        private Channel upstream;
        private volatile Channel downstream;
        private PacketJournal journal;
        private RecordingReadiness readiness;
        private NativeCapturePacks packs;
        private boolean packObservationFailed;
        private volatile int phase;
        private boolean closing;
        private InetSocketAddress backend = target;
        private final NetworkDelay toServer = new NetworkDelay(latencyMs, lossPercent, 1);
        private final NetworkDelay toClient = new NetworkDelay(latencyMs, lossPercent, 2);

        @Override public void handlerAdded(ChannelHandlerContext ctx) throws Exception {
            upstream = ctx.channel();
        }

        @Override protected void channelRead0(ChannelHandlerContext ctx, ByteBuf input) throws Exception {
            ByteBuf view = input.duplicate();
            int id = BedrockTypes.UNSIGNED_VAR_INT.readPrimitive(view) & 1023;
            if (phase == 0 && id == 193) {
                if (view.readInt() != ProtocolConstants.BEDROCK_PROTOCOL_VERSION) throw new IllegalArgumentException("Native version differs from journal protocol");
                // A failed RTC handshake or a cancelled trust prompt must not consume the recording.
                if (!used.compareAndSet(false, true)) {
                    InetSocketAddress next = transferred.getAndSet(null);
                    if (next == null) { ctx.close(); return; }
                    backend = next;
                }
                Path connection = recordings.next();
                journal = new PacketJournal(connection.resolve("packets.sbr"), ProtocolConstants.BEDROCK_PROTOCOL_VERSION);
                readiness = new RecordingReadiness(connection);
                packs = new NativeCapturePacks(connection);
                ByteBuf settings = ctx.alloc().buffer();
                Types.VAR_INT.writePrimitive(settings, 143);
                settings.writeShortLE(0).writeShortLE(0).writeBoolean(false).writeByte(0).writeFloatLE(0);
                ctx.writeAndFlush(settings);
                ctx.pipeline().addBefore("batch", "compression", new CompressionCodec(PacketCompressionAlgorithm.ZLib, 0));
                phase = 1;
            } else if (phase == 1 && id == 1) {
                if (view.readInt() != ProtocolConstants.BEDROCK_PROTOCOL_VERSION) throw new IllegalArgumentException("Invalid native login version");
                int length = BedrockTypes.UNSIGNED_VAR_INT.readPrimitive(view);
                if (length != view.readableBytes() || length > PacketJournal.MAX_PACKET_BYTES) throw new IllegalArgumentException("Invalid native login length");
                JsonObject nativeAuth = JsonParser.parseString(BedrockTypes.ASCII_STRING.read(view)).getAsJsonObject();
                String nativeToken = nativeAuth.get("Token").getAsString(); // Authentication stays out of the journal.
                String clientJwt = BedrockTypes.ASCII_STRING.read(view);
                if (view.isReadable()) throw new IllegalArgumentException("Unexpected native login fields");
                phase = 2;
                CompletableFuture.supplyAsync(() -> {
                    try {
                        NativeCaptureIdentity verifier = account.equals("offline") ? null : NativeCaptureIdentity.official();
                        PublicKey clientKey = verifier == null ? NativeCaptureIdentity.offlineClientKey(clientJwt)
                                : verifier.nativeClientKey(nativeToken, clientJwt);
                        Identity identity = identity(nativeToken);
                        if (verifier != null) verifier.sameAccount(nativeToken, clientJwt, identity.token(), identity.keys().getPublic());
                        return new LoginIdentity(identity, clientKey);
                    }
                    catch (Exception error) { throw new CompletionException(error); }
                }).whenComplete((identity, error) -> ctx.executor().execute(() -> {
                    if (error != null) { fail(error); return; }
                    if (!upstream.isActive()) return;
                    try {
                        Identity relay = identity.identity();
                        connect(relay, resignClient(clientJwt, relay.keys(), backend.getHostString() + ":" + backend.getPort(), identity.clientKey()));
                    }
                    catch (Throwable failure) { fail(failure); }
                }));
            } else if (phase >= 3 && downstream != null && downstream.isActive()) {
                if (id == 129) {
                    ByteBuf cache = input.copy();
                    cache.setBoolean(view.readerIndex(), false);
                    try {
                        record(false, cache);
                    } catch (Throwable failure) {
                        cache.release();
                        throw failure;
                    }
                    relay(downstream, cache);
                } else {
                    record(false, input);
                    relay(downstream, input.retainedDuplicate());
                }
            }
        }

        /** Forwards a game packet; the emulated network keeps each direction's packet order. */
        private void relay(Channel to, ByteBuf packet) {
            NetworkDelay delay = to == upstream ? toClient : toServer;
            if (!delay.active()) to.writeAndFlush(packet);
            else delay.send(to.eventLoop(), () -> to.writeAndFlush(packet));
        }

        private void connect(Identity identity, String clientJwt) {
            Bootstrap bootstrap = new Bootstrap().group(loops);
            bootstrap.channelFactory(NetherNetChannelFactory.client(new BedrockHttpSignaling()))
                    .option(NetherChannelOption.NETHER_CLIENT_HANDSHAKE_TIMEOUT_MS, 10000)
                    .option(NetherChannelOption.NETHER_CLIENT_MAX_HANDSHAKE_ATTEMPTS, 1)
                    .option(NetherChannelOption.NETHER_CLIENT_IDENTITY, identity.signaling());
            bootstrap.handler(new ChannelInitializer<Channel>() {
                @Override protected void initChannel(Channel channel) {
                    connections.add(channel);
                    pipeline(channel);
                    channel.pipeline().addLast("native-relay", new SimpleChannelInboundHandler<ByteBuf>() {
                        @Override public void channelActive(ChannelHandlerContext ctx) {
                            downstream = ctx.channel();
                            System.out.println("Native backend transport connected");
                            ByteBuf request = ctx.alloc().buffer();
                            Types.VAR_INT.writePrimitive(request, 193);
                            request.writeInt(ProtocolConstants.BEDROCK_PROTOCOL_VERSION);
                            ctx.writeAndFlush(request).addListener(ChannelFutureListener.FIRE_EXCEPTION_ON_FAILURE);
                        }
                        @Override protected void channelRead0(ChannelHandlerContext ctx, ByteBuf input) throws Exception {
                            ByteBuf view = input.duplicate();
                            int id = BedrockTypes.UNSIGNED_VAR_INT.readPrimitive(view) & 1023;
                            if (id == 143) {
                                System.out.println("Native backend network settings received");
                                int threshold = view.readUnsignedShortLE();
                                PacketCompressionAlgorithm algorithm = PacketCompressionAlgorithm.getByValue(view.readUnsignedShortLE());
                                ctx.pipeline().addBefore("batch", "compression", new CompressionCodec(algorithm, threshold));
                                ByteBuf login = login(identity, clientJwt);
                                System.out.println("Native backend login bytes: " + login.readableBytes());
                                ctx.writeAndFlush(login).addListener(ChannelFutureListener.FIRE_EXCEPTION_ON_FAILURE);
                                phase = 3;
                            } else if (id == 3) {
                                System.out.println("Native backend encryption handshake received");
                                Jwts.parser().keyLocator(CryptUtil.X5U_KEY_LOCATOR).build().parseSignedClaims(BedrockTypes.STRING.read(view));
                                // NetherNet protects the data channel with DTLS. Verify the handshake without adding Bedrock AES.
                                ByteBuf answer = ctx.alloc().buffer(); Types.VAR_INT.writePrimitive(answer, 4); ctx.writeAndFlush(answer);
                            } else {
                                record(true, input);
                                if (id == 85) { transfer(ctx, input); return; }
                                if (!packObservationFailed) {
                                    try { packs.accept(id, view); }
                                    catch (Exception error) { packFailure(error); }
                                }
                                relay(upstream, input.retainedDuplicate());
                            }
                        }
                        @Override public void channelInactive(ChannelHandlerContext ctx) { upstream.close(); }
                        @Override public void exceptionCaught(ChannelHandlerContext ctx, Throwable error) { fail(error); }
                    });
                }
            }).connect(backend).addListener((ChannelFutureListener) future -> { if (!future.isSuccess()) fail(future.cause()); });
        }

        private void transfer(ChannelHandlerContext ctx, ByteBuf input) {
            if (!transfers) { fail(new IllegalStateException("Transfer ends this single-host capture; record with --allow-transfers")); return; }
            ByteBuf redirect = ctx.alloc().buffer();
            InetSocketAddress next;
            try { next = redirectTransfer(input, localPort, redirect); }
            catch (RuntimeException error) { redirect.release(); fail(error); return; }
            if (next.isUnresolved() || account.equals("offline") && !next.getAddress().isLoopbackAddress()) {
                redirect.release();
                fail(new IllegalArgumentException("Transfer target is unresolved or outside the offline loopback backend"));
                return;
            }
            transferred.set(next);
            System.out.println("Native transfer redirected through the recorder");
            upstream.writeAndFlush(redirect);
        }

        private synchronized void record(boolean clientbound, ByteBuf input) throws Exception {
            if (closing) return;
            byte[] payload = ReplayPackets.bytes(input);
            journal.append(clientbound, payload);
            readiness.record(clientbound, payload);
        }
        private void packFailure(Exception error) {
            packObservationFailed = true;
            // Preserve the raw scene for offline repair without interrupting native gameplay.
            System.err.println("Native pack observation failed: " + error.getClass().getSimpleName());
        }
        private void fail(Throwable error) {
            System.err.println("Native connection failed: " + describe(error));
            upstream.close();
            if (downstream != null) downstream.close();
        }
        @Override public void exceptionCaught(ChannelHandlerContext ctx, Throwable error) { fail(error); }
        @Override public void channelInactive(ChannelHandlerContext ctx) throws Exception { finishCapture(); }
        @Override public void handlerRemoved(ChannelHandlerContext ctx) throws Exception { finishCapture(); }

        private void finishCapture() throws Exception {
            synchronized (this) {
                if (closing) return;
                closing = true;
                // NetherNet can remove the handler after its data channel already became inactive.
                if (journal == null) return;
                journal.close();
            }
            if (downstream != null) downstream.close();
            if (packs != null) {
                try {
                    packs.close();
                    if (!packObservationFailed) System.out.println("StackAnvil native pack observation complete");
                }
                catch (Exception error) { packFailure(error); }
            }
            System.out.println("StackAnvil native capture connection closed");
        }
    }
}
