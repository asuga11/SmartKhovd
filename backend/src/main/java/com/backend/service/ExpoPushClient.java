package com.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

@Component
class ExpoPushClient {
    private static final String API = "https://exp.host/--/api/v2/push/";
    private final ObjectMapper json;
    private final String accessToken;

    ExpoPushClient(ObjectMapper json, @Value("${app.push.access-token:}") String accessToken) {
        this.json = json;
        this.accessToken = accessToken;
    }

    JsonNode send(Map<String, Object> payload) throws IOException, InterruptedException, Rejected {
        return post("send", payload);
    }

    JsonNode receipt(String ticket) throws IOException, InterruptedException, Rejected {
        return post("getReceipts", Map.of("ids", List.of(ticket))).path(ticket);
    }

    private JsonNode post(String endpoint, Object payload) throws IOException, InterruptedException, Rejected {
        var request = HttpRequest.newBuilder(URI.create(API + endpoint)).timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json").header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload)));
        if (!accessToken.isBlank()) request.header("Authorization", "Bearer " + accessToken);
        var response = Connection.HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
        int status = response.statusCode();
        if (status == 429 || status == 408 || status >= 500) throw new IOException("Transient Expo HTTP " + status);
        if (status != 200) throw new Rejected(status);
        JsonNode data = json.readTree(response.body()).path("data");
        if (!data.isObject()) throw new IOException("Invalid Expo response");
        return data;
    }

    static class Rejected extends Exception {
        Rejected(int status) { super("Expo HTTP " + status); }
    }

    private static class Connection {
        private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    }
}
