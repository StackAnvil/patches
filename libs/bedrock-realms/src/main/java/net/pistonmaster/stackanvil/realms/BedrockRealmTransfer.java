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

import static net.pistonmaster.stackanvil.realms.BedrockRealmData.*;

import com.google.gson.JsonObject;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.zip.ZipFile;

/** Streams world archives with the short-lived transfer token returned by Realms. */
public record BedrockRealmTransfer(String clientVersion, int protocolVersion) {
    private static final HttpClient HTTP =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();

    public CompletableFuture<Path> download(
            final JsonObject response, final Path destination) {
        return CompletableFuture.supplyAsync(
                () -> {
                    Path temporary = null;
                    try {
                        final Path target = destination.toAbsolutePath().normalize();
                        if (Files.exists(target))
                            throw new IOException("Choose a filename that does not already exist");
                        Files.createDirectories(target.getParent());
                        temporary =
                                Files.createTempFile(
                                        target.getParent(), ".realm-download-", ".part");
                        final var request = request(result(response), "downloadUrl").GET().build();
                        final var download =
                                HTTP.send(request, HttpResponse.BodyHandlers.ofInputStream());
                        try (InputStream source = download.body();
                                OutputStream output = Files.newOutputStream(temporary)) {
                            check(download.statusCode());
                            source.transferTo(output);
                        }
                        Files.move(temporary, target);
                        return target;
                    } catch (IOException | InterruptedException error) {
                        if (error instanceof InterruptedException)
                            Thread.currentThread().interrupt();
                        throw new CompletionException(error);
                    } finally {
                        if (temporary != null)
                            try {
                                Files.deleteIfExists(temporary);
                            } catch (IOException ignored) {
                            }
                    }
                });
    }

    public CompletableFuture<Void> upload(final JsonObject response, final Path source) {
        return upload(response, source, true);
    }

    public CompletableFuture<Void> uploadPack(final JsonObject response, final Path source) {
        return upload(response, source, false);
    }

    private CompletableFuture<Void> upload(
            final JsonObject response, final Path source, final boolean world) {
        return CompletableFuture.runAsync(
                () -> {
                    try {
                        if (world) validateWorld(source);
                        else BedrockRealmPack.read(source);
                        final var request =
                                request(result(response), "uploadUrl")
                                        .header("Content-Type", "application/octet-stream")
                                        .POST(HttpRequest.BodyPublishers.ofFile(source))
                                        .build();
                        final var upload =
                                HTTP.send(request, HttpResponse.BodyHandlers.discarding());
                        check(upload.statusCode());
                    } catch (IOException | InterruptedException error) {
                        if (error instanceof InterruptedException)
                            Thread.currentThread().interrupt();
                        throw new CompletionException(error);
                    }
                });
    }

    static void validateWorld(final Path source) throws IOException {
        if (!Files.isRegularFile(source))
            throw new IOException("Choose an exported Bedrock world archive");
        try (ZipFile archive = new ZipFile(source.toFile())) {
            if (archive.getEntry("level.dat") == null
                    || archive.stream().noneMatch(entry -> entry.getName().startsWith("db/")))
                throw new IOException("This archive does not contain a Bedrock world");
            if (archive.stream()
                    .anyMatch(
                            entry ->
                                    entry.getName().startsWith("/")
                                            || entry.getName().contains("../")
                                            || entry.getName().contains("\\")))
                throw new IOException("The world archive contains an invalid path");
        }
    }

    private HttpRequest.Builder request(final JsonObject data, final String key) {
        final URI uri = URI.create(text(data, key));
        if (!"https".equalsIgnoreCase(uri.getScheme())
                || uri.getHost() == null
                || uri.getUserInfo() != null
                || uri.getFragment() != null)
            throw new IllegalArgumentException("Realms returned an invalid transfer address");
        final String token = text(data, "token");
        if (token.isBlank())
            throw new IllegalArgumentException("Realms returned no transfer token");
        return HttpRequest.newBuilder(uri)
                .timeout(Duration.ofMinutes(15))
                .header("Authorization", "Bearer " + token)
                .header("Client-Version", clientVersion)
                .header("X-ClientPlatform", "Windows")
                .header(
                        "X-NetworkProtocolVersion",
                        Integer.toString(protocolVersion));
    }

    private static void check(final int status) throws IOException {
        if (status / 100 != 2) throw new IOException("Realm transfer returned HTTP " + status);
    }
}
