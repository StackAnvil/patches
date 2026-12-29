/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.pistonmaster.stackanvil.nethernet;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import org.cloudburstmc.netty.channel.nethernet.NetherNetConstants;
import org.cloudburstmc.netty.channel.nethernet.signaling.IceServerInfo;
import org.cloudburstmc.netty.channel.nethernet.signaling.NetherNetClientSignaling;

import javax.net.ssl.SSLException;
import java.security.cert.CertificateException;
import java.security.cert.CertPathValidatorException;
import java.net.ConnectException;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ThreadLocalRandom;

/** Complete non-trickle HTTP signaling shared by direct clients and proxies. */
public class HttpSignaling implements NetherNetClientSignaling {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final String USER_AGENT = "libhttpclient/1.0.0.0";
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(TIMEOUT).version(HttpClient.Version.HTTP_1_1).build();
    private final String localNetworkId = Long.toUnsignedString(ThreadLocalRandom.current().nextLong());
    private InetSocketAddress address;
    private boolean secure;
    private boolean closed;
    private volatile String nonce;
    private String connectionId;
    private SignalHandler handler;
    private FailureHandler failure;
    private CompletableFuture<?> pending;

    @Override
    public boolean usesTrickleIce() {
        return false;
    }

    @Override
    public synchronized CompletableFuture<List<IceServerInfo>> connect(final SocketAddress remoteAddress) {
        if (this.closed || this.address != null) {
            return CompletableFuture.failedFuture(new IllegalStateException("Create HTTP signaling for each connection"));
        }
        if (!(remoteAddress instanceof InetSocketAddress endpoint)) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("HTTP signaling requires an internet socket address"));
        }
        this.address = endpoint;
        return this.probe(true).handle((response, error) -> {
            if (error == null) {
                return this.acceptProbe(response, true);
            }
            final Throwable cause = unwrap(error);
            if (!plaintextFallback(cause)) {
                return CompletableFuture.<List<IceServerInfo>>failedFuture(cause);
            }
            return this.probe(false).thenCompose(fallback -> this.acceptProbe(fallback, false));
        }).thenCompose(result -> result);
    }

    /**
     * Requests the server's join information with the rule a join uses: HTTPS first, then plaintext
     * only when the TLS handshake itself is rejected. Server lists and version detection use this so
     * that TLS-only servers answer them the same way they answer a join.
     */
    public static CompletableFuture<HttpResponse<String>> requestJoinInfo(final InetSocketAddress address) {
        return joinInfo(address, true).handle((response, error) -> {
            if (error == null) {
                return CompletableFuture.completedFuture(response);
            }
            final Throwable cause = unwrap(error);
            if (!plaintextFallback(cause)) {
                return CompletableFuture.<HttpResponse<String>>failedFuture(cause);
            }
            return joinInfo(address, false);
        }).thenCompose(result -> result);
    }

    private static CompletableFuture<HttpResponse<String>> joinInfo(final InetSocketAddress address, final boolean secure) {
        final HttpRequest request = HttpRequest.newBuilder(uri(address, secure, "/v1/join"))
                .timeout(TIMEOUT).header("User-Agent", USER_AGENT).GET().build();
        return HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString());
    }

    /**
     * Native BDS can reject the TLS ClientHello with a fatal handshake alert and then serve plaintext.
     * Certificate validation failures must not downgrade HTTPS to plaintext.
     */
    private static boolean plaintextFallback(final Throwable cause) {
        return cause instanceof SSLException && !certificateFailure(cause);
    }

    private synchronized CompletableFuture<HttpResponse<String>> probe(final boolean secure) {
        if (this.closed) {
            return CompletableFuture.failedFuture(new IllegalStateException("HTTP signaling is closed"));
        }
        final HttpRequest request = HttpRequest.newBuilder(uri(this.address, secure, "/v1/join"))
                .timeout(TIMEOUT).header("User-Agent", USER_AGENT).GET().build();
        final CompletableFuture<HttpResponse<String>> future = HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString());
        this.pending = future;
        return future;
    }

    private synchronized CompletableFuture<List<IceServerInfo>> acceptProbe(final HttpResponse<String> response, final boolean secure) {
        if (this.closed) {
            return CompletableFuture.failedFuture(new IllegalStateException("HTTP signaling is closed"));
        }
        if (response.statusCode() / 100 != 2) {
            return CompletableFuture.failedFuture(new ConnectException("NetherNet capability check returned HTTP " + response.statusCode()));
        }
        // The capability status determines support. BDS 1.26.51.1 can return an
        // empty metadata body, which the native client accepts before posting its offer.
        this.secure = secure;
        this.nonce = parseNonce(response.body());
        return CompletableFuture.completedFuture(List.of());
    }

    /** The nonce returned by the last successful capability probe, if the server supplied one. */
    public String getNonce() {
        return this.nonce;
    }

    private static String parseNonce(final String body) {
        if (body == null || body.isBlank()) {
            return null;
        }
        try {
            final JsonElement json = JsonParser.parseString(body);
            if (!json.isJsonObject()) {
                return null;
            }
            final JsonElement nonce = json.getAsJsonObject().get("nonce");
            return nonce != null && nonce.isJsonPrimitive() && nonce.getAsJsonPrimitive().isString()
                    ? nonce.getAsString() : null;
        } catch (final RuntimeException ignored) {
            return null;
        }
    }

    @Override
    public synchronized void sendDescription(final String targetNetworkId, final String offer) {
        if (this.closed) {
            return;
        }
        if (this.address == null || this.connectionId == null) {
            throw new IllegalStateException("Connect and register a signal handler before sending an offer");
        }
        final HttpRequest request = HttpRequest.newBuilder(uri(this.address, this.secure, "/v1/join/" + this.localNetworkId))
                .timeout(TIMEOUT).header("Content-Type", "application/sdp").header("User-Agent", USER_AGENT)
                .POST(HttpRequest.BodyPublishers.ofString(offer)).build();
        final CompletableFuture<HttpResponse<String>> future = HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString());
        this.pending = future;
        future.whenComplete(this::answer);
    }

    private synchronized void answer(final HttpResponse<String> response, final Throwable error) {
        if (this.closed) {
            return;
        }
        if (error != null) {
            this.fail("NetherNet signaling failed: " + unwrap(error).getClass().getSimpleName());
        } else if (response.statusCode() / 100 != 2) {
            this.fail("NetherNet offer returned HTTP " + response.statusCode());
        } else if (!response.body().startsWith("v=0\r\n") && !response.body().startsWith("v=0\n")) {
            this.fail("NetherNet signaling did not return an SDP answer");
        } else if (this.handler != null) {
            // The transport verifies the answer's identity and DTLS fingerprints.
            this.handler.onSignal(NetherNetConstants.buildSignalConnectResponse(this.connectionId, response.body()));
        }
    }

    private void fail(final String reason) {
        if (this.failure != null) {
            this.failure.onFailure(reason);
        }
    }

    private static URI uri(final InetSocketAddress address, final boolean secure, final String path) {
        final String host = secure || address.isUnresolved() ? address.getHostString() : address.getAddress().getHostAddress();
        return URI.create((secure ? "https://" : "http://") + (host.contains(":") ? "[" + host + "]" : host) + ":" + address.getPort() + path);
    }

    private static boolean certificateFailure(final Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof CertificateException || cause instanceof CertPathValidatorException) {
                return true;
            }
        }
        return false;
    }

    private static Throwable unwrap(final Throwable error) {
        return error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
    }

    @Override
    public synchronized void setSignalHandler(final String connectionId, final SignalHandler handler) {
        this.connectionId = connectionId;
        this.handler = handler;
    }

    @Override
    public synchronized void removeSignalHandler(final String connectionId) {
        if (connectionId.equals(this.connectionId)) {
            this.handler = null;
        }
    }

    @Override
    public synchronized void setFailureHandler(final FailureHandler handler) {
        this.failure = handler;
    }

    @Override
    public String getLocalNetworkId() {
        return this.localNetworkId;
    }

    @Override
    public synchronized boolean isActive() {
        return !this.closed;
    }

    @Override
    public synchronized void close() {
        this.closed = true;
        this.handler = null;
        this.failure = null;
        if (this.pending != null) {
            this.pending.cancel(true);
        }
    }

}
