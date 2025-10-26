package com.chandra.jirascraper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

public class JiraClient implements AutoCloseable {
    private final Config cfg;
    private final HttpClient http;
    private final ObjectMapper mapper = new ObjectMapper();

    public JiraClient(Config cfg) {
        this.cfg = cfg;
        this.http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(cfg.timeoutSeconds))
            .build();
    }

    public JsonNode search(String jql, String fields, String expand, int startAt, int maxResults) throws IOException, InterruptedException {
        String url = cfg.baseUrl + "/rest/api/2/search"
            + "?jql=" + Urls.encode(jql)
            + "&fields=" + Urls.encode(fields)
            + (expand != null && !expand.isBlank() ? "&expand=" + Urls.encode(expand) : "")
            + "&startAt=" + startAt
            + "&maxResults=" + maxResults;

        return getWithRetries(url);
    }

    private JsonNode getWithRetries(String url) throws IOException, InterruptedException {
        int attempt = 0;
        while (true) {
            attempt++;
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .GET()
                    .timeout(Duration.ofSeconds(cfg.timeoutSeconds))
                    .header("Accept", "application/json")
                    .header("User-Agent", "apache-jira-scraper-java/0.1")
                    .build();
            HttpResponse<String> resp;
            try {
                resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            } catch (IOException | InterruptedException e) {
                if (attempt >= cfg.maxRetries) throw e;
                sleepBackoff(attempt, null);
                continue;
            }

            int code = resp.statusCode();
            if (code == 200) {
                return mapper.readTree(resp.body());
            }
            if (code == 429) {
                String ra = resp.headers().firstValue("Retry-After").orElse("5");
                sleepBackoff(attempt, ra);
            } else if (code >= 500 && code < 600) {
                sleepBackoff(attempt, null);
            } else {
                throw new IOException("HTTP " + code + ": " + truncate(resp.body(), 200) + " for " + url);
            }
            if (attempt >= cfg.maxRetries) {
                throw new IOException("Max retries reached for " + url);
            }
        }
    }

    private static String truncate(String s, int n) {
        if (s == null) return null;
        return s.length() <= n ? s : s.substring(0, n);
    }

    private void sleepBackoff(int attempt, String retryAfterHeader) throws InterruptedException {
        if (retryAfterHeader != null) {
            try {
                long secs = Long.parseLong(retryAfterHeader.trim());
                Thread.sleep(secs * 1000L);
                return;
            } catch (NumberFormatException ignore) {}
        }
        double exp = Math.min(cfg.backoffMaxSeconds, Math.pow(2, attempt - 1) * cfg.backoffBaseSeconds);
        // jitter 0.5x..1.5x
        double jitter = 0.5 + ThreadLocalRandom.current().nextDouble();
        long sleepMs = (long) (exp * jitter * 1000);
        Thread.sleep(sleepMs);
    }

    @Override public void close() { /* nothing */ }
}
