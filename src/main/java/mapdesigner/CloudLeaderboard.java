package mapdesigner;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

// talks to Firebase to sign in, read rankings, and store a player's best run.
final class CloudLeaderboard {
    // a record keeps the three values the leaderboard displays for each player.
    record Entry(String username, int score, int seconds) {
        // one point is always worth more than any difference in time
        //more points > less time taken
        long rank() {
            return score * 1_000_000L + 999_999 - seconds;
        }
    }

    // Firebase sends proof that we are signed in. save that proof, the account information, and when it expires.
    private record Session(String username, String uid, String idToken, String refreshToken, Instant expiresAt) {}

    private final URI database;
    private final String key;
    private final HttpClient http;
    private volatile Session session;

    // read the online settings if provided. the rest of the game can run without a leaderboard connection.
    CloudLeaderboard() {
        Properties config = new Properties();
        Path file = Path.of("leaderboard.properties");
        if (Files.isRegularFile(file)) {
            try (var input = Files.newInputStream(file)) {
                config.load(input);
            } catch (IOException | IllegalArgumentException ignored) {
                // guest play is available if cloud configuration can't be loaded
            }
        }
        database = databaseUrl(setting("ROBOTS_FIREBASE_DATABASE_URL", config.getProperty("firebase.databaseUrl", "")));
        key = setting("ROBOTS_FIREBASE_API_KEY", config.getProperty("firebase.apiKey", ""));
        http = isConfigured() ? HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6)).build() : null;
    }


    private static String setting(String environment, String fallback) {
        String value = System.getenv(environment);
        return (value == null ? fallback : value).strip();
    }

    // only accept the HTTPS address of a Firebase Realtime Database
    private static URI databaseUrl(String address) {
        try {
            URI uri = URI.create(address);
            String host = uri.getHost();
            if ("https".equals(uri.getScheme()) && host != null && uri.getPort() == -1
                    && (host.endsWith(".firebaseio.com") || host.endsWith(".firebasedatabase.app"))
                    && uri.getUserInfo() == null && uri.getQuery() == null && uri.getFragment() == null
                    && (uri.getPath().isEmpty() || "/".equals(uri.getPath()))) {
                return uri;
            }
        } catch (IllegalArgumentException ignored) {
            // invalid configuration is treated as offline mode
        }
        return null;
    }


    boolean isConfigured() {
        return database != null && key.matches("AIza[A-Za-z0-9_-]{35}");
    }


    String username() {
        Session account = session;
        return account == null ? "" : account.username();
    }

    // discard the local session so its credentials are no longer used by the game.
    void signOut() {
        session = null;
    }

    // validate the form and then ask Firebase to create the account or check its password.
    // a CompletableFuture represents a result that will arrive later, so the game window can keep responding.
    CompletableFuture<Void> signIn(String username, String password, boolean create) {
        if (!isConfigured()) {
            return CompletableFuture.failedFuture(new IllegalStateException("Online play needs a Firebase project."));
        }
        String account = username.strip().toLowerCase(Locale.ROOT);
        if (!account.matches("[a-z0-9_]{3,20}")) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Use 3-20 letters, digits, or underscores."));
        }
        if (password.length() < 8 || password.length() > 64) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Use a password with 8-64 characters."));
        }

        var credentials = new JsonObject();
        credentials.addProperty("email", account + "@robots.example.com");
        credentials.addProperty("password", password);
        credentials.addProperty("returnSecureToken", true);
        String endpoint = create ? "signUp" : "signInWithPassword";
        URI uri = URI.create("https://identitytoolkit.googleapis.com/v1/accounts:" + endpoint + "?key=" + key);
        return post(uri, "application/json", credentials.toString()).thenAccept(response -> {
            requireSuccess(response, create ? "Could not create account. Try another username or sign in."
                    : "Could not sign in. Check your username and password.");
            JsonObject body = JsonParser.parseString(response.body()).getAsJsonObject();
            session = new Session(account, body.get("localId").getAsString(), body.get("idToken").getAsString(),
                    body.get("refreshToken").getAsString(), Instant.now().plusSeconds(body.get("expiresIn").getAsLong()));
        });
    }

    // ask for the best eight entries on the selected difficulty, then put the highest ranks first for display.
    CompletableFuture<List<Entry>> rankings(Difficulty difficulty) {
        return currentSession().thenCompose(account -> {
            var request = databaseRequest(account, board(difficulty) + ".json", "orderBy=%22rank%22&limitToLast=8");
            return send(request.GET().build());
        }).thenApply(response -> {
            requireSuccess(response, "Could not load scores. Check the Firebase database rules.");
            var rows = JsonParser.parseString(response.body());
            List<Entry> entries = new ArrayList<>();
            // an empty leaderboard is returned as JSON null. otherwise each entry is inside an object keyed by player ID.
            if (!rows.isJsonNull()) {
                for (var value : rows.getAsJsonObject().asMap().values()) {
                    JsonObject row = value.getAsJsonObject();
                    entries.add(new Entry(row.get("username").getAsString(), row.get("score").getAsInt(),
                            row.get("active_seconds").getAsInt()));
                }
            }
            entries.sort(Comparator.comparingLong(Entry::rank).reversed().thenComparing(Entry::username));
            return entries;
        });
    }

    // ignore runs that used debug shortcuts or earned no points and write to the signed-in player's own entry.
    CompletableFuture<Void> save(Difficulty difficulty, RunStats stats) {
        if (stats.isPractice() || stats.score() <= 0) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("This run isn't eligible for the leaderboard."));
        }
        int score = stats.score();
        int seconds = Math.min(stats.seconds(), 999_999);
        return currentSession().thenCompose(account ->
                saveBest(account, board(difficulty) + "/" + encode(account.uid()) + ".json",
                        new Entry(account.username(), score, seconds), 3));
    }

    // read the saved version first. only replace it if the new run has a better rank.
    private CompletableFuture<Void> saveBest(Session account, String path, Entry run, int attempts) {
        var read = databaseRequest(account, path, "").header("X-Firebase-ETag", "true").GET().build();
        return send(read).thenCompose(response -> {
            requireSuccess(response, "Could not read your best score. Check the Firebase database rules.");
            var existing = JsonParser.parseString(response.body());
            if (!existing.isJsonNull() && existing.getAsJsonObject().get("rank").getAsLong() >= run.rank()) {
                return CompletableFuture.completedFuture(null);
            }

            // the ETag is an identifier for the exact version we read. If-Match makes the write conditional on that version still being current.
            String version = response.headers().firstValue("ETag").orElseThrow();
            var data = new JsonObject();
            data.addProperty("username", run.username());
            data.addProperty("score", run.score());
            data.addProperty("active_seconds", run.seconds());
            data.addProperty("rank", run.rank());
            var write = databaseRequest(account, path, "").header("If-Match", version)
                    .header("Content-Type", "application/json")
                    .PUT(HttpRequest.BodyPublishers.ofString(data.toString())).build();
            return send(write).thenCompose(reply -> {
                // another request changed the result first. read it again and decide whether this score is still better.
                if (reply.statusCode() == 412 && attempts > 1) {
                    return saveBest(account, path, run, attempts - 1);
                }
                requireSuccess(reply, "Could not save your score. Try again.");
                return CompletableFuture.completedFuture(null);
            });
        });
    }

    // Easy and Hard each have their own location in the same database.
    private static String board(Difficulty difficulty) {
        return "/robots_leaderboard/" + difficulty.name().toLowerCase(Locale.ROOT);
    }

    // send Firebase the session's ID token so the server can apply its read and write rules.
    private HttpRequest.Builder databaseRequest(Session account, String path, String query) {
        String suffix = query.isEmpty() ? "" : "&" + query;
        return request(database.resolve(path + "?auth=" + encode(account.idToken()) + suffix));
    }

    // reuse the existing session if it has time left. otherwise ask Firebase for a new token before using the database.
    private CompletableFuture<Session> currentSession() {
        Session account = session;
        if (account == null) {
            return CompletableFuture.failedFuture(new IllegalStateException("Sign in to use the leaderboard."));
        }
        if (Instant.now().plusSeconds(30).isBefore(account.expiresAt())) {
            return CompletableFuture.completedFuture(account);
        }

        URI uri = URI.create("https://securetoken.googleapis.com/v1/token?key=" + key);
        String body = "grant_type=refresh_token&refresh_token=" + encode(account.refreshToken());
        return post(uri, "application/x-www-form-urlencoded", body).thenApply(response -> {
            if ((response.statusCode() == 400 || response.statusCode() == 401) && session == account) {
                signOut();
            }
            requireSuccess(response, "Your session expired. Sign in again.");
            // | !session.uid().equals(account.uid()))|a delayed reply should not replace the session after the player signs out or switches accounts.
            if (session == null || !session.uid().equals(account.uid())) {
                throw new IllegalStateException("Sign in again to continue.");
            }
            JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
            Session refreshed = new Session(account.username(), account.uid(), json.get("id_token").getAsString(),
                    json.get("refresh_token").getAsString(), Instant.now().plusSeconds(json.get("expires_in").getAsLong()));
            session = refreshed;
            return refreshed;
        });
    }

    // send a request with a text body and tell the server what format it is in.
    private CompletableFuture<HttpResponse<String>> post(URI uri, String contentType, String body) {
        return send(request(uri).header("Content-Type", contentType)
                .POST(HttpRequest.BodyPublishers.ofString(body)).build());
    }

    // stop waiting for a stalled online request rather than leaving the loading screen spinning forever.
    private static HttpRequest.Builder request(URI uri) {
        return HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(10));
    }

    // send off the request and let the game handle the reply when it is ready.
    private CompletableFuture<HttpResponse<String>> send(HttpRequest request) {
        return http.sendAsync(request, HttpResponse.BodyHandlers.ofString());
    }

    // escape characters that otherwise have special meanings inside a URL.
    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    // HTTP status codes in the 200s are successful. report rate limits or the relevant action's fallback message for failures.
    private static void requireSuccess(HttpResponse<String> response, String fallback) {
        if (response.statusCode() >= 200 && response.statusCode() < 300) {
            return;
        }
        if (response.statusCode() == 429) {
            throw new IllegalStateException("Too many requests. Wait a moment and try again.");
        }
        throw new IllegalStateException(fallback);
    }

    // show a readable message when possible, with a general connection message for other errors.
    static String errorMessage(Throwable error) {
        Throwable cause = error instanceof CompletionException ? error.getCause() : error;
        if (cause instanceof IllegalArgumentException || cause instanceof IllegalStateException) {
            return cause.getMessage();
        }
        return "Online service unavailable. Check your connection and try again.";
    }
}
