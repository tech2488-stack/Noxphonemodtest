package dev.phonemod.relay;

import com.google.gson.JsonObject;

/**
 * What the moderation dashboard (Dashboard) can see and do. Implemented by Moderation. Every method returns the JSON
 * body of one dashboard API response, in the shapes documented in relay/MODERATION.md, and is safe to call from any
 * thread. Bad input throws ApiException with the HTTP status to answer.
 */
public interface ModerationApi {
    /** reputation runs from 0 (everyone starts here) to MAX_REP; a decision raises it by one or resets it to 0 */
    int MAX_REP = 50;
    /** open reports on one item whose reporters' reputation adds up to this hide it until a moderator decides */
    int HIDE_THRESHOLD = 100;

    /** a signed-in moderator: their Discord user id and display name, recorded in the moderation log */
    record Moderator(String id, String name) {}

    /** a request the dashboard must refuse: status is the HTTP status (400, 404, 409), error a short message */
    final class ApiException extends RuntimeException {
        public final int status;

        public ApiException(int status, String error) {
            super(error);
            this.status = status;
        }
    }

    /** GET /api/stats */
    JsonObject stats();

    /** GET /api/queue: items with open reports, escalated first */
    JsonObject queue();

    /** POST /api/decide: decision is "approve", "reject" or "dismiss" for every open report on the item */
    JsonObject decide(String key, String decision, Moderator by);

    /** GET /api/posts: newest first, ts strictly before {@code before}; filter is "all", "hidden" or "stories" */
    JsonObject posts(long before, int limit, String query, String filter);

    /** GET /api/post?id= */
    JsonObject post(String id);

    /** POST /api/post/hide: a moderator takes a post down (hidden=true) or restores it */
    JsonObject hidePost(String id, boolean hidden, Moderator by);

    /** POST /api/post/delete: removes a post for good, with its pictures and video */
    JsonObject deletePost(String id, Moderator by);

    /** POST /api/comment/hide */
    JsonObject hideComment(String postId, String commentId, boolean hidden, Moderator by);

    /** GET /api/players: sort is "rep" (highest first) or "name" */
    JsonObject players(String query, String sort, int limit);

    /** POST /api/player/ban: stops (or allows again) posting and commenting on Instacraft */
    JsonObject ban(String uuid, boolean banned, Moderator by);

    /** GET /api/log: newest first */
    JsonObject log(int limit);

    /** GET /img/{postId}/{k}: the k-th picture of a post (0 = the first) as JPEG bytes, hidden posts too; null if none */
    byte[] image(String postId, int k);
}
