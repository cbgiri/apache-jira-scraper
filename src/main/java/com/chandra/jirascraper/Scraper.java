package com.chandra.jirascraper;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class Scraper {

    private static final String DEFAULT_FIELDS = String.join(",",
            "summary","issuetype","status","priority","labels","assignee","reporter",
            "created","updated","description","comment","project"
    );

    public static String buildJql(String project, String since, String lastUpdated) {
        if (lastUpdated != null && !lastUpdated.isBlank()) {
            return "project = \"" + project + "\" AND updated >= \"" + lastUpdated + "\" ORDER BY updated ASC";
        }
        if (since != null && !since.isBlank()) {
            return "project = \"" + project + "\" AND updated >= \"" + since + "\" ORDER BY updated ASC";
        }
        return "project = \"" + project + "\" ORDER BY updated ASC";
    }

    public static int scrapeProject(
            String project, Path outDir, Path checkpointsDir,
            String since, int pageSize, Config cfg
    ) throws IOException, InterruptedException {
        Path statePath = checkpointsDir.resolve(project + ".state.json");
        ProjectState state = ProjectState.read(statePath);
        int totalWritten = 0;
        try (JiraClient client = new JiraClient(cfg)) {
            String jql = buildJql(project, since, state.last_updated);
            int startAt = Math.max(0, state.last_start_at);
            String latestUpdated = state.last_updated;

            while (true) {
                JsonNode resp = client.search(
                        jql, DEFAULT_FIELDS, null, startAt, pageSize
                );
                JsonNode issues = resp.get("issues");
                if (issues == null || !issues.isArray() || issues.size() == 0) break;

                for (JsonNode issue : issues) {
                    writeIssueRaw(outDir.resolve("raw"), issue);
                    totalWritten++;
                    JsonNode updated = issue.at("/fields/updated");
                    if (!updated.isMissingNode()) {
                        String u = updated.asText();
                        if (latestUpdated == null || u.compareTo(latestUpdated) > 0) latestUpdated = u;
                    }
                }
                startAt += issues.size();
                int total = resp.path("total").asInt(0);
                if (startAt >= total) break;

                state.last_start_at = startAt;
                state.last_updated = latestUpdated;
                ProjectState.write(statePath, state);
            }
            // Finalize checkpoint
            state.last_start_at = 0;
            state.last_updated = latestUpdated;
            ProjectState.write(statePath, state);
        }
        return totalWritten;
    }

    private static void writeIssueRaw(Path rawBase, JsonNode issue) throws IOException {
        String project = issue.at("/fields/project/key").asText();
        String issueKey = issue.path("key").asText();
        Path dir = rawBase.resolve(project);
        Files.createDirectories(dir);
        Path file = dir.resolve(issueKey + ".json");
        ObjectMapper m = new ObjectMapper();
        Files.writeString(file, m.writeValueAsString(issue));
    }
}
