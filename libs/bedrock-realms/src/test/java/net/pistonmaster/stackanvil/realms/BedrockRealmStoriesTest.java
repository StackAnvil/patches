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

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;

final class BedrockRealmStoriesTest {
    @Test
    void mergingRepeatedPagesPreservesEventMetadataAndStableIdentity() {
        final JsonObject post = new JsonObject();
        post.addProperty(
                "itemRoot", "userposts.xboxlive.com/users/xuid(1)/posts/post/timelines/Club/2");
        post.addProperty("date", "2026-01-01T00:00:00Z");
        final JsonArray posts = new JsonArray();
        posts.add(post);
        posts.add(post.deepCopy());
        final JsonObject event = new JsonObject();
        event.addProperty("id", "event");
        event.addProperty("clubsPostId", "post");
        final JsonArray events = new JsonArray();
        events.add(event);
        events.add(event.deepCopy());
        final var merged = BedrockRealmStories.merge(posts, events);
        assertEquals(1, merged.size());
        assertEquals(event, merged.getFirst().event());
    }

    @Test
    void interactionRootsCannotEscapeTheCurrentClub() {
        final var service =
                new BedrockRealmStories(
                        _ -> CompletableFuture.completedFuture(new JsonObject()), "2");
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        service.like(
                                "userposts.xboxlive.com/users/xuid(1)/posts/post/timelines/Club/3",
                                true));
        assertThrows(
                IllegalArgumentException.class,
                () -> service.comments("https://other.example/story"));
    }

    @Test
    void textLimitsCountTrailingLinesAndUtf16Units() {
        assertDoesNotThrow(() -> BedrockRealmStories.validateText("", true));
        assertThrows(
                IllegalArgumentException.class, () -> BedrockRealmStories.validateText("", false));
        assertDoesNotThrow(() -> BedrockRealmStories.validateText("a".repeat(350), false));
        assertThrows(
                IllegalArgumentException.class,
                () -> BedrockRealmStories.validateText("a".repeat(351), false));
        assertThrows(
                IllegalArgumentException.class,
                () -> BedrockRealmStories.validateText("a\n".repeat(10), false));
        assertThrows(
                IllegalArgumentException.class,
                () -> BedrockRealmStories.validateText("😀".repeat(176), false));
    }

    @Test
    void commentLikesStayAttachedToTheirFullPath() {
        final JsonArray comments = new JsonArray();
        final JsonObject first = new JsonObject();
        final JsonObject second = new JsonObject();
        comments.add(first);
        comments.add(second);
        final JsonArray paths = new JsonArray();
        paths.add("story-a/comments/shared-id");
        paths.add("story-b/comments/shared-id");
        final JsonArray summaries = new JsonArray();
        final JsonObject firstCount = new JsonObject();
        firstCount.addProperty("likeCount", 2);
        final JsonObject secondCount = new JsonObject();
        secondCount.addProperty("likeCount", 5);
        summaries.add(firstCount);
        summaries.add(secondCount);
        final JsonObject summary = new JsonObject();
        summary.add("summaries", summaries);
        final JsonObject liked = new JsonObject();
        liked.addProperty("parentPath", paths.get(1).getAsString());
        final JsonArray likedItems = new JsonArray();
        likedItems.add(liked);
        final JsonObject likes = new JsonObject();
        likes.add("likes", likedItems);
        BedrockRealmStories.applyCommentLikes(comments, paths, summary, likes);
        assertFalse(first.get("hasLiked").getAsBoolean());
        assertTrue(second.get("hasLiked").getAsBoolean());
        assertEquals(2, first.get("likeCount").getAsInt());
        assertEquals(5, second.get("likeCount").getAsInt());
    }

    @Test
    void screenshotFeedUsesTheFullImageBeforeThePreview() {
        final JsonObject post = new JsonObject();
        post.addProperty(
                "itemRoot", "userposts.xboxlive.com/users/xuid(1)/posts/post/timelines/Club/2");
        post.addProperty("screenshotUri", "https://images.example/full");
        post.addProperty("itemImage", "https://images.example/preview");
        final JsonArray posts = new JsonArray();
        posts.add(post);
        assertEquals(
                post.get("screenshotUri").getAsString(),
                BedrockRealmStories.merge(posts, new JsonArray()).getFirst().image());
        post.remove("screenshotUri");
        assertEquals(
                post.get("itemImage").getAsString(),
                BedrockRealmStories.merge(posts, new JsonArray()).getFirst().image());
    }

    @Test
    void credentialedRequestsRejectAuthorityAndTraversal() {
        for (final String path :
                new String[] {
                    "https://other.example/",
                    "//other.example/",
                    "/users/me",
                    "users/../me",
                    "users/me#fragment"
                }) {
            assertThrows(
                    IllegalArgumentException.class,
                    () ->
                            new BedrockRealmHttp.Request(
                                    BedrockRealmHttp.Endpoint.POSTS, "GET", path, null));
        }
    }
}
