/*
 * This file is part of ViaFabricPlus Bedrock - https://github.com/ViaVersionAddons/viafabricplus-bedrock
 * Copyright (C) 2021-2026 the original authors
 *                         - Florian Reuth <git@florianreuth.de>
 *                         - RK_01/RaphiMC
 * Copyright (C) 2023-2026 ViaVersion and contributors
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

package net.pistonmaster.stackanvil.realms;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/** Keeps the Realms and Xbox credentials scoped to their native services. */
public final class BedrockRealmHttp {
    public enum Endpoint {
        REALMS("https://bedrock.frontendlegacy.realms.minecraft-services.net/", 0),
        MODERN("https://bedrock.frontend.realms.minecraft-services.net/api/v1.0/", 0),
        ACTIVITY("https://avty.xboxlive.com/", 18),
        COMMENTS("https://comments.xboxlive.com/", 3),
        COMMENTS_WRITE("https://comments.xboxlive.com/", 1),
        COMMENTS_DELETE("https://comments.xboxlive.com/", 2),
        POSTS("https://userposts.xboxlive.com/", 2),
        MEDIA_CREATE("https://mediahub.xboxlive.com/", 3),
        MEDIA_PUBLISH("https://mediahub.xboxlive.com/", 2),
        MODERATION("https://clubmoderation.xboxlive.com/", 1),
        FEEDBACK("https://feedback.xboxlive.com/", 101);

        final URI base;
        final int contract;

        Endpoint(final String base, final int contract) {
            this.base = URI.create(base);
            this.contract = contract;
        }
    }

    public record Request(Endpoint endpoint, String method, String path, JsonElement body) {
        public Request {
            final URI relative = URI.create(path);
            if (relative.isAbsolute()
                    || relative.getRawAuthority() != null
                    || path.startsWith("/")
                    || path.contains("..")
                    || relative.getFragment() != null) {
                throw new IllegalArgumentException("Invalid Realm request path");
            }
        }

        public URI uri() {
            return this.endpoint.base.resolve(this.path);
        }
    }

    @FunctionalInterface
    public interface Transport {
        CompletableFuture<JsonElement> send(Request request);
    }

    private static final HttpClient HTTP =
            HttpClient.newBuilder()
                    .version(HttpClient.Version.HTTP_1_1)
                    .connectTimeout(Duration.ofSeconds(10))
                    .build();

    private BedrockRealmHttp() {}

    public static Transport authenticated(final RealmAccount account) {
        return request ->
                CompletableFuture.supplyAsync(
                                () -> {
                                    try {
                                        return request.endpoint.contract == 0
                                                ? account.realmsAuthorization()
                                                : account.xboxAuthorization();
                                    } catch (IOException e) {
                                        throw new CompletionException(e);
                                    }
                                })
                        .thenCompose(
                                authorization -> {
                                    final HttpRequest.Builder builder =
                                            HttpRequest.newBuilder(request.uri())
                                                    .timeout(Duration.ofSeconds(30))
                                                    .header("Authorization", authorization)
                                                    .header("Accept", "application/json");
                                    if (request.endpoint.contract == 0) {
                                        builder.header(
                                                        "Client-Version",
                                                        account.clientVersion())
                                                .header("User-Agent", "MCPE/UWP");
                                    } else {
                                        builder.header(
                                                "x-xbl-contract-version",
                                                String.valueOf(request.endpoint.contract));
                                    }
                                    final HttpRequest.BodyPublisher body;
                                    if (request.body == null) {
                                        body = HttpRequest.BodyPublishers.noBody();
                                    } else {
                                        builder.header("Content-Type", "application/json");
                                        body =
                                                HttpRequest.BodyPublishers.ofString(
                                                        request.body.toString());
                                    }
                                    return HTTP.sendAsync(
                                            builder.method(request.method, body).build(),
                                            HttpResponse.BodyHandlers.ofString());
                                })
                        .thenApply(
                                response -> {
                                    if (response.statusCode() < 200
                                            || response.statusCode() >= 300) {
                                        throw new IllegalStateException(
                                                "Realm request returned HTTP "
                                                        + response.statusCode());
                                    }
                                    return response.body().isBlank()
                                            ? JsonNull.INSTANCE
                                            : JsonParser.parseString(response.body());
                                });
    }
}
