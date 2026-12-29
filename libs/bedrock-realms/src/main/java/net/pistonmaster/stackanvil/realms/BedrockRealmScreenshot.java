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

import static net.pistonmaster.stackanvil.realms.BedrockRealmData.text;
import static net.pistonmaster.stackanvil.realms.BedrockRealmHttp.Endpoint.*;

import com.google.gson.JsonObject;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/** Native MediaHub create, Azure block upload, and publish sequence. */
final class BedrockRealmScreenshot {
    private static final int MAX_BYTES = 20 * 1024 * 1024;
    private static final String BLOCK = "&comp=block&blockId=QmxvY2tJZDAwMDAwMDE=";
    private static final HttpClient HTTP =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    private BedrockRealmScreenshot() {}

    static CompletableFuture<String> upload(
            final StoryAccount account,
            final Path path,
            final String xuid,
            final BedrockRealmHttp.Transport transport) {
        return CompletableFuture.supplyAsync(
                        () -> {
                            try {
                                final long size = Files.size(path);
                                if (size <= 0 || size > MAX_BYTES)
                                    throw new IOException("Choose a screenshot smaller than 20 MB");
                                final byte[] bytes;
                                try (var source = Files.newInputStream(path)) {
                                    bytes = source.readNBytes(MAX_BYTES + 1);
                                }
                                if (bytes.length > MAX_BYTES)
                                    throw new IOException("Screenshot is too large");
                                final JsonObject metadata = new JsonObject();
                                try (ImageInputStream input =
                                        ImageIO.createImageInputStream(
                                                new ByteArrayInputStream(bytes))) {
                                    final var readers = ImageIO.getImageReaders(input);
                                    if (!readers.hasNext())
                                        throw new IOException(
                                                "The screenshot is not a supported image");
                                    final ImageReader reader = readers.next();
                                    try {
                                        reader.setInput(input);
                                        final int width = reader.getWidth(0);
                                        final int height = reader.getHeight(0);
                                        if (width <= 0
                                                || height <= 0
                                                || (long) width * height > 16777216)
                                            throw new IOException(
                                                    "Screenshot dimensions are too large");
                                        metadata.addProperty("resolutionHeight", height);
                                        metadata.addProperty("resolutionWidth", width);
                                    } finally {
                                        reader.dispose();
                                    }
                                }
                                metadata.add(
                                        "titleId",
                                        account.titleId());
                                metadata.addProperty("creationType", "UserGenerated");
                                final JsonObject body = new JsonObject();
                                body.addProperty("expectedBlocks", 1);
                                body.addProperty("fileSize", bytes.length);
                                body.addProperty("thumbnailNumBlocks", 1);
                                body.addProperty("thumbnailFileSize", bytes.length);
                                body.add("initialMetadata", metadata);
                                return new Image(bytes, body);
                            } catch (IOException error) {
                                throw new CompletionException(error);
                            }
                        })
                .thenCompose(
                        image ->
                                transport
                                        .send(
                                                new BedrockRealmHttp.Request(
                                                        MEDIA_CREATE,
                                                        "POST",
                                                        "screenshots/create",
                                                        image.body()))
                                        .thenCompose(
                                                json -> {
                                                    final JsonObject response =
                                                            json.getAsJsonObject();
                                                    final String id = text(response, "contentId");
                                                    if (!id.matches("[A-Za-z0-9_-]{1,256}"))
                                                        throw new IllegalStateException(
                                                                "MediaHub returned an invalid screenshot ID");
                                                    final String publish =
                                                            publishPath(
                                                                    text(response, "publishUri"));
                                                    return CompletableFuture.allOf(
                                                                    block(
                                                                            text(
                                                                                    response,
                                                                                    "contentUploadUri"),
                                                                            image.bytes()),
                                                                    block(
                                                                            text(
                                                                                    response,
                                                                                    "thumbnailUploadUri"),
                                                                            image.bytes()))
                                                            .thenCompose(
                                                                    _ ->
                                                                            transport.send(
                                                                                    new BedrockRealmHttp
                                                                                            .Request(
                                                                                            MEDIA_PUBLISH,
                                                                                            "POST",
                                                                                            publish,
                                                                                            null)))
                                                            .thenApply(
                                                                    _ ->
                                                                            "screenshotsmetadata.xboxlive.com/users/xuid("
                                                                                    + xuid
                                                                                    + ")/scids/00000000-0000-0000-0000-000000000000/screenshots/"
                                                                                    + id);
                                                }));
    }

    static String publishPath(final String value) {
        final URI uri = URI.create(value);
        if (!"https".equals(uri.getScheme())
                || !"mediahub.xboxlive.com".equals(uri.getHost())
                || uri.getRawUserInfo() != null
                || uri.getPort() != -1
                || uri.getFragment() != null) {
            throw new IllegalArgumentException("Invalid screenshot publish service");
        }
        return MEDIA_PUBLISH.base.relativize(uri).toString();
    }

    static URI blockUri(final String value) {
        final URI uri = URI.create(value);
        if (!"https".equals(uri.getScheme())
                || uri.getHost() == null
                || !uri.getHost().endsWith(".blob.core.windows.net")
                || uri.getRawUserInfo() != null
                || uri.getPort() != -1
                || uri.getFragment() != null
                || uri.getRawQuery() == null) {
            throw new IllegalArgumentException("Invalid screenshot upload service");
        }
        return URI.create(value + BLOCK);
    }

    private static CompletableFuture<Void> block(final String url, final byte[] bytes) {
        final HttpRequest request =
                HttpRequest.newBuilder(blockUri(url))
                        .timeout(Duration.ofSeconds(60))
                        .header(
                                "x-ms-date",
                                DateTimeFormatter.RFC_1123_DATE_TIME.format(
                                        ZonedDateTime.now(ZoneOffset.UTC)))
                        .header("x-ms-version", "2015-12-11")
                        .header("x-xbl-contract-version", "3")
                        .PUT(HttpRequest.BodyPublishers.ofByteArray(bytes))
                        .build();
        return HTTP.sendAsync(request, HttpResponse.BodyHandlers.discarding())
                .thenAccept(
                        response -> {
                            if (response.statusCode() / 100 != 2)
                                throw new IllegalStateException(
                                        "Screenshot upload returned HTTP " + response.statusCode());
                        });
    }

    private record Image(byte[] bytes, JsonObject body) {}
}
