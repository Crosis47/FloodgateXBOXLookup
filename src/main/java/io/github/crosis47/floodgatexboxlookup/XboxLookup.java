package io.github.crosis47.floodgatexboxlookup;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

final class XboxLookup {
    private static final Duration TIMEOUT = Duration.ofSeconds(8);
    private static final String GEYSER = "https://api.geysermc.org/v2/xbox/xuid/";
    private static final String PLAYER_DB = "https://playerdb.co/api/player/xbox/";
    private static final String OPEN_XBL = "https://api.xbl.io/v2/search/";

    private final HttpClient client = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
    private final String apiKey;

    XboxLookup(String apiKey) {
        this.apiKey = apiKey;
    }

    CompletableFuture<Result> find(String gamertag) {
        String encoded = URLEncoder.encode(gamertag, StandardCharsets.UTF_8).replace("+", "%20");
        return request(GEYSER + encoded, "")
                .handle((response, error) -> error == null ? readGeyserXuid(response) : null)
                .thenCompose(xuid -> xuid == null ? findXbox(gamertag, encoded)
                        : CompletableFuture.completedFuture(new Result(xuid, "Geyser")));
    }

    private CompletableFuture<Result> findXbox(String gamertag, String encoded) {
        boolean useOpenXbl = !apiKey.isEmpty();
        return request((useOpenXbl ? OPEN_XBL : PLAYER_DB) + encoded, apiKey)
                .thenApply(response -> {
                    Long xuid = readResponse(response, gamertag, useOpenXbl);
                    return xuid == null ? null : new Result(xuid, useOpenXbl ? "OpenXBL" : "PlayerDB");
                });
    }

    private CompletableFuture<HttpResponse<String>> request(String url, String authorization) {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(url))
                .timeout(TIMEOUT)
                .header("Accept", "application/json")
                .header("User-Agent", "FloodgateXBOXLookup");
        if (!authorization.isEmpty()) {
            request.header("X-Authorization", authorization);
        }
        return client.sendAsync(request.build(), HttpResponse.BodyHandlers.ofString())
                .orTimeout(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
    }

    void close() {
        client.shutdownNow();
    }

    private static Long readGeyserXuid(HttpResponse<String> response) {
        if (response.statusCode() != 200) {
            return null;
        }
        try {
            JsonObject profile = JsonParser.parseString(response.body()).getAsJsonObject();
            return profile.has("xuid") ? readXuid(profile, "xuid") : null;
        } catch (JsonParseException | IllegalStateException | NumberFormatException malformed) {
            return null;
        }
    }

    private static Long readResponse(HttpResponse<String> response, String gamertag, boolean useOpenXbl) {
        String service = useOpenXbl ? "OpenXBL" : "PlayerDB";
        return switch (response.statusCode()) {
            case 200 -> readProfile(response.body(), gamertag, useOpenXbl, service);
            case 400 -> {
                if (!useOpenXbl && playerDbProfileMissing(response.body())) {
                    yield null;
                }
                throw new LookupException(service + " rejected the Gamertag (HTTP 400).");
            }
            case 404 -> null;
            case 429 -> throw new LookupException(useOpenXbl
                    ? "OpenXBL is rate limited. Try again later."
                    : "PlayerDB is rate limited. Try again later or configure an OpenXBL API key.");
            case 401, 403 -> throw new LookupException(useOpenXbl
                    ? "OpenXBL denied the lookup. Check the API key in the plugin config."
                    : "PlayerDB denied the lookup. Try again later or configure an OpenXBL API key.");
            default -> throw new LookupException(service + " lookup failed (HTTP " + response.statusCode() + ").");
        };
    }

    private static boolean playerDbProfileMissing(String body) {
        try {
            JsonElement response = JsonParser.parseString(body);
            return response.isJsonObject()
                    && new JsonPrimitive("xbox.not_found").equals(response.getAsJsonObject().get("code"));
        } catch (JsonParseException malformed) {
            return false;
        }
    }

    private static Long readProfile(String body, String gamertag, boolean useOpenXbl, String service) {
        try {
            JsonObject response = JsonParser.parseString(body).getAsJsonObject();
            if (useOpenXbl) {
                return readOpenXbl(response, gamertag);
            }
            JsonObject player = response.getAsJsonObject("data").getAsJsonObject("player");
            if (matches(player, gamertag, "username")) {
                return readXuid(player, "id");
            }
            return null;
        } catch (JsonParseException | IllegalStateException | NullPointerException |
                 ClassCastException | NumberFormatException malformed) {
            throw new LookupException(service + " returned an invalid Xbox profile response.");
        }
    }

    private static Long readOpenXbl(JsonObject response, String gamertag) {
        Long match = null;
        for (JsonElement result : response.getAsJsonObject("content").getAsJsonArray("people")) {
            JsonObject player = result.getAsJsonObject();
            if (matches(player, gamertag, "gamertag")) {
                long xuid = readXuid(player, "xuid");
                if (match != null && match != xuid) {
                    throw new LookupException("More than one Xbox profile matched. Use the exact Gamertag and #suffix.");
                }
                match = xuid;
            }
        }
        return match;
    }

    private static boolean matches(JsonObject player, String gamertag, String nameField) {
        if (gamertag.equalsIgnoreCase(readString(player, nameField))) {
            return true;
        }
        String unique = readString(player, "uniqueModernGamertag");
        if (gamertag.equalsIgnoreCase(unique)) {
            return true;
        }
        String suffix = readString(player, "modernGamertagSuffix");
        String modern = readString(player, "modernGamertag");
        return !modern.isEmpty() && !suffix.isEmpty() && gamertag.equalsIgnoreCase(modern + "#" + suffix);
    }

    private static String readString(JsonObject profile, String field) {
        JsonElement value = profile.get(field);
        if (value == null || value.isJsonNull()) {
            return "";
        }
        JsonPrimitive primitive = value.getAsJsonPrimitive();
        if (primitive.isBoolean()) {
            throw new IllegalStateException("Unexpected boolean for " + field);
        }
        return primitive.getAsString();
    }

    private static long readXuid(JsonObject profile, String field) {
        String decimal = readString(profile, field);
        if (!decimal.matches("[0-9]{1,20}")) {
            throw new NumberFormatException("Invalid Xbox user ID");
        }
        long xuid = Long.parseUnsignedLong(decimal);
        if (xuid == 0) {
            throw new NumberFormatException("Empty Xbox user ID");
        }
        return xuid;
    }

    record Result(long xuid, String source) {
    }

    static final class LookupException extends RuntimeException {
        LookupException(String message) {
            super(message);
        }
    }
}

