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

import static net.pistonmaster.stackanvil.realms.BedrockRealmHttp.Endpoint.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

/** Realm events and player posts share Xbox club comments and relationships. */
public final class BedrockRealmStories {
    private static final String TITLES =
            "1944307183;1739947436;1909043648;1810924247;1916611344;896928775;1828326430;1835298427;2047319603;1834660005;";
    private final BedrockRealmHttp.Transport transport;
    private StoryAccount account;
    private final String clubId;

    public BedrockRealmStories(final StoryAccount account, final String clubId) {
        this(BedrockRealmHttp.authenticated(account), clubId);
        this.account = account;
    }

    public BedrockRealmStories(final BedrockRealmHttp.Transport transport, final String clubId) {
        if (!clubId.matches("[0-9]{1,20}"))
            throw new IllegalArgumentException("Invalid Realm club");
        this.transport = transport;
        this.clubId = clubId;
    }

    public CompletableFuture<JsonObject> feed(final String continuation) {
        return this.send(
                ACTIVITY,
                "GET",
                "clubs/clubId("
                        + this.clubId
                        + ")/Activity/Feed?titleIds="
                        + TITLES
                        + "&imgSrc=Known"
                        + (continuation.isBlank() ? "" : "/&contToken=" + encode(continuation)),
                null);
    }

    public static CompletableFuture<Map<String, Integer>> unread(
            final StoryAccount account, final Collection<String> clubIds) {
        final JsonArray ids = new JsonArray();
        clubIds.stream().filter(id -> id.matches("[0-9]{1,20}")).distinct().forEach(ids::add);
        if (ids.isEmpty()) return CompletableFuture.completedFuture(Map.of());
        final JsonObject body = new JsonObject();
        body.add("timelineIds", ids);
        return BedrockRealmHttp.authenticated(account)
                .send(
                        new BedrockRealmHttp.Request(
                                ACTIVITY, "POST", "timelines/club/BulkUnreadCount", body))
                .thenApply(
                        json -> {
                            final Map<String, Integer> counts = new LinkedHashMap<>();
                            if (json.isJsonObject() && json.getAsJsonObject().has("UnreadCount")) {
                                final JsonElement values =
                                        json.getAsJsonObject().get("UnreadCount");
                                if (values.isJsonObject())
                                    values.getAsJsonObject()
                                            .entrySet()
                                            .forEach(
                                                    entry -> {
                                                        if (entry.getValue().isJsonPrimitive())
                                                            counts.put(
                                                                    entry.getKey(),
                                                                    Math.max(
                                                                            0,
                                                                            entry.getValue()
                                                                                    .getAsInt()));
                                                    });
                            }
                            return Map.copyOf(counts);
                        });
    }

    public CompletableFuture<JsonObject> comments(final String root) {
        return this.comments(root, "");
    }

    public CompletableFuture<JsonObject> comments(final String root, final String continuation) {
        return this.send(
                        COMMENTS,
                        "GET",
                        this.root(root)
                                + "/comments"
                                + (continuation.isBlank()
                                        ? ""
                                        : "?continuationToken=" + encode(continuation)),
                        null)
                .thenCompose(
                        response -> {
                            final var profile =
                                    this.account == null
                                            ? null
                                            : this.account.cachedPlayerId();
                            final JsonArray comments = BedrockRealmData.array(response, "comments");
                            if (profile == null || comments.isEmpty())
                                return CompletableFuture.completedFuture(response);
                            final JsonArray paths = new JsonArray();
                            for (final JsonElement item : comments) {
                                if (item.isJsonObject())
                                    paths.add(
                                            this.commentPath(
                                                    root, text(item.getAsJsonObject(), "id")));
                            }
                            if (paths.isEmpty()) return CompletableFuture.completedFuture(response);
                            final JsonObject body = new JsonObject();
                            body.add("rootPaths", paths);
                            return this.send(COMMENTS_WRITE, "POST", "summaries/batch", body)
                                    .thenCombine(
                                            this.send(
                                                    COMMENTS_WRITE,
                                                    "POST",
                                                    "users/xuid("
                                                            + playerId(profile)
                                                            + ")/likes/batch",
                                                    body),
                                            (summaries, likes) -> {
                                                applyCommentLikes(
                                                        comments, paths, summaries, likes);
                                                return response;
                                            })
                                    .exceptionally(_ -> response);
                        });
    }

    public CompletableFuture<JsonObject> deleteStory(final String root) {
        final String path = this.root(root);
        if (!path.startsWith("userposts.xboxlive.com/"))
            throw new IllegalArgumentException("Invalid player story root");
        return this.send(POSTS, "DELETE", path.substring("userposts.xboxlive.com/".length()), null);
    }

    public CompletableFuture<JsonObject> deleteComment(final String root, final String commentId) {
        return this.send(COMMENTS_DELETE, "DELETE", this.commentPath(root, commentId), null);
    }

    public CompletableFuture<JsonObject> likeComment(
            final String root, final String commentId, final boolean liked) {
        return this.send(
                COMMENTS_WRITE,
                liked ? "PUT" : "DELETE",
                this.commentPath(root, commentId) + "/likes/me",
                null);
    }

    private String commentPath(final String root, final String commentId) {
        if (!commentId.matches("[A-Za-z0-9_-]{1,256}"))
            throw new IllegalArgumentException("Invalid comment ID");
        return this.root(root) + "/comments/" + commentId;
    }

    static void applyCommentLikes(
            final JsonArray comments,
            final JsonArray paths,
            final JsonObject summaries,
            final JsonObject likes) {
        final Set<String> likedPaths =
                BedrockRealmData.array(likes, "likes").asList().stream()
                        .filter(JsonElement::isJsonObject)
                        .map(JsonElement::getAsJsonObject)
                        .map(like -> text(like, "parentPath"))
                        .collect(Collectors.toSet());
        final JsonArray counts = BedrockRealmData.array(summaries, "summaries");
        int index = 0;
        for (final JsonElement item : comments) {
            if (!item.isJsonObject()) continue;
            final JsonObject comment = item.getAsJsonObject();
            comment.addProperty("hasLiked", likedPaths.contains(paths.get(index).getAsString()));
            if (index < counts.size() && counts.get(index).isJsonObject()) {
                comment.addProperty(
                        "likeCount",
                        BedrockRealmData.number(counts.get(index).getAsJsonObject(), "likeCount"));
            }
            index++;
        }
    }

    public CompletableFuture<JsonObject> reports() {
        return this.send(MODERATION, "GET", "clubs/" + this.clubId + "/reporteditems", null);
    }

    public CompletableFuture<JsonObject> dismissReport(final String id, final boolean deleted) {
        if (!id.matches("[A-Za-z0-9_-]{1,256}"))
            throw new IllegalArgumentException("Invalid report ID");
        final JsonObject body = new JsonObject();
        body.addProperty("reason", deleted ? "Deleted" : "Ignored");
        final JsonArray ids = new JsonArray();
        ids.add(id);
        body.add("reportedItemsDeleteRequests", ids);
        return this.send(
                MODERATION, "POST", "clubs/" + this.clubId + "/reporteditems/batch/delete", body);
    }

    public CompletableFuture<JsonObject> report(
            final String root,
            final String author,
            final String reason,
            final boolean xbox,
            final String commentId) {
        this.root(root);
        if (reason.isBlank() || reason.length() > 1000)
            throw new IllegalArgumentException("Enter a report reason");
        final boolean comment = !commentId.isBlank();
        if (comment && !commentId.matches("[A-Za-z0-9_-]{1,256}"))
            throw new IllegalArgumentException("Invalid comment ID");
        final String content =
                comment ? "comments.xboxlive.com/" + root + "/comments/" + commentId : root;
        final JsonObject body = new JsonObject();
        if (xbox) {
            body.addProperty(
                    "FeedbackType", comment ? "UserContentComment" : "UserContentActivityFeed");
            body.addProperty("TextReason", reason);
            body.addProperty("EvidenceId", content);
            body.addProperty("FeedbackContext", "Club");
            body.addProperty("ClubId", this.clubId);
            return this.send(
                    FEEDBACK, "POST", "users/xuid(" + playerId(author) + ")/feedback", body);
        }
        body.addProperty("contentType", comment ? "comment" : "activityFeedItem");
        body.addProperty("textReason", reason);
        body.addProperty("contentId", content);
        return this.send(MODERATION, "POST", "clubs/" + this.clubId + "/reporteditems", body);
    }

    public CompletableFuture<JsonObject> markRead(final String root) {
        return this.send(COMMENTS, "PUT", this.root(root) + "/relationships/view/me", null);
    }

    public CompletableFuture<JsonObject> like(final String root, final boolean liked) {
        return this.send(
                COMMENTS_WRITE, liked ? "PUT" : "DELETE", this.root(root) + "/likes/me", null);
    }

    public CompletableFuture<JsonObject> comment(
            final String root, final String xuid, final String text) {
        validateText(text, false);
        final JsonObject body = new JsonObject();
        body.addProperty("text", text);
        body.addProperty("xuid", playerId(xuid));
        return this.send(COMMENTS_WRITE, "POST", this.root(root) + "/comments/", body);
    }

    public CompletableFuture<JsonObject> post(final String xuid, final String text) {
        validateText(text, false);
        playerId(xuid);
        final JsonObject body = new JsonObject();
        body.addProperty("postType", "Text");
        body.addProperty("postText", text);
        final JsonObject timeline = new JsonObject();
        timeline.addProperty("timeLineType", "Club");
        timeline.addProperty("timeLineOwner", this.clubId);
        final JsonArray timelines = new JsonArray();
        timelines.add(timeline);
        body.add("timelines", timelines);
        return this.send(POSTS, "POST", "users/me/posts", body);
    }

    public CompletableFuture<JsonObject> post(
            final String xuid, final String text, final Path screenshot) {
        if (screenshot == null) return this.post(xuid, text);
        validateText(text, true);
        playerId(xuid);
        if (this.account == null)
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Screenshot upload requires an account"));
        return BedrockRealmScreenshot.upload(this.account, screenshot, xuid, this.transport)
                .thenCompose(
                        locator -> {
                            final JsonObject body = new JsonObject();
                            body.addProperty("postType", "XboxLink");
                            body.addProperty("postText", text);
                            final JsonObject data = new JsonObject();
                            data.addProperty("locator", locator);
                            body.add("postTypeData", data);
                            final JsonObject timeline = new JsonObject();
                            timeline.addProperty("timeLineType", "Club");
                            timeline.addProperty("timeLineOwner", this.clubId);
                            final JsonArray timelines = new JsonArray();
                            timelines.add(timeline);
                            body.add("timelines", timelines);
                            return this.send(POSTS, "POST", "users/me/posts", body);
                        });
    }

    static void validateText(final String text, final boolean screenshot) {
        if ((!screenshot && text.isBlank())
                || text.length() > 350
                || text.split("\\R", -1).length > 10)
            throw new IllegalArgumentException("Use up to 350 characters and 10 lines");
    }

    private static String playerId(final String xuid) {
        if (!xuid.matches("[0-9]{1,20}")) throw new IllegalArgumentException("Invalid Xbox player");
        return xuid;
    }

    private String root(final String value) {
        if (!value.matches(
                "userposts\\.xboxlive\\.com/users/xuid\\([0-9]{1,20}\\)/posts/[A-Za-z0-9_-]{1,256}/timelines/Club/"
                        + this.clubId))
            throw new IllegalArgumentException(
                    "Story belongs to another club or has an invalid path");
        return value;
    }

    private CompletableFuture<JsonObject> send(
            final BedrockRealmHttp.Endpoint endpoint,
            final String method,
            final String path,
            final JsonElement body) {
        return this.transport
                .send(new BedrockRealmHttp.Request(endpoint, method, path, body))
                .thenApply(json -> json.isJsonObject() ? json.getAsJsonObject() : new JsonObject());
    }

    /** Merge by the stable club post ID, including events outside the loaded club page. */
    public static List<Story> merge(final JsonArray posts, final JsonArray events) {
        final Map<String, JsonObject> eventPosts = new LinkedHashMap<>();
        for (final JsonElement element : events) {
            if (!element.isJsonObject()) continue;
            final JsonObject event = element.getAsJsonObject();
            if (!text(event, "clubsPostId").isBlank())
                eventPosts.put(text(event, "clubsPostId"), event);
        }
        final Map<String, Story> merged = new LinkedHashMap<>();
        for (final JsonElement element : posts) {
            if (!element.isJsonObject()) continue;
            final JsonObject post = element.getAsJsonObject();
            final String root = text(post, "itemRoot");
            final String id =
                    root.contains("/posts/")
                            ? root.substring(root.indexOf("/posts/") + 7).split("/")[0]
                            : "";
            if (id.isBlank()) continue;
            final JsonObject event = eventPosts.get(id);
            final JsonObject author =
                    post.has("authorInfo") && post.get("authorInfo").isJsonObject()
                            ? post.getAsJsonObject("authorInfo")
                            : new JsonObject();
            final String body =
                    !text(post, "itemText").isBlank()
                            ? text(post, "itemText")
                            : text(post, "ugcCaption");
            String image = text(post, "screenshotUri");
            if (image.isBlank()) image = text(post, "itemImage");
            if (image.isBlank()
                    && post.has("postContentLocators")
                    && post.get("postContentLocators").isJsonArray()) {
                for (final JsonElement locator : post.getAsJsonArray("postContentLocators")) {
                    if (locator.isJsonObject()
                            && text(locator.getAsJsonObject(), "locatorUri")
                                    .startsWith("https://")) {
                        image = text(locator.getAsJsonObject(), "locatorUri");
                        break;
                    }
                }
            }
            merged.put(
                    id,
                    new Story(
                            id,
                            root,
                            text(post, "userXuid"),
                            text(author, "name"),
                            body,
                            image,
                            text(post, "date"),
                            event,
                            post.has("hasLiked") && post.get("hasLiked").getAsBoolean()));
        }
        for (final JsonElement element : events) {
            if (!element.isJsonObject()) continue;
            final JsonObject event = element.getAsJsonObject();
            final String postId = text(event, "clubsPostId");
            if (!postId.isBlank() && merged.containsKey(postId)) continue;
            final String id = postId.isBlank() ? text(event, "id") : postId;
            if (id.isBlank()) continue;
            merged.putIfAbsent(
                    id,
                    new Story(
                            id,
                            "",
                            "",
                            "Realm event",
                            "",
                            "",
                            text(event, "timestamp"),
                            event,
                            false));
        }
        return merged.values().stream()
                .sorted(Comparator.comparing(Story::time).reversed())
                .toList();
    }

    public record Story(
            String id,
            String root,
            String authorId,
            String author,
            String body,
            String image,
            String timestamp,
            JsonObject event,
            boolean liked) {
        Instant time() {
            try {
                return Instant.parse(this.timestamp);
            } catch (RuntimeException ignored) {
                return Instant.EPOCH;
            }
        }
    }

    private static String text(final JsonObject object, final String key) {
        final JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : "";
    }

    private static String encode(final String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
