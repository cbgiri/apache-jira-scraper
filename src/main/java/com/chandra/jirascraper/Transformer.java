package com.chandra.jirascraper;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.*;
import java.util.Iterator;

public class Transformer {
    private static final ObjectMapper M = new ObjectMapper();

    private static String toPlain(String s) {
        if (s == null) return "";
        return s.replaceAll("\\s+", " ").trim();
    }

    public static int transformProject(Path rawDir, Path outPath) throws IOException {
        String fileName = outPath.getFileName().toString();
        String project = fileName.endsWith(".jsonl") ? fileName.substring(0, fileName.length()-6) : fileName;
        Path src = rawDir.resolve(project);
        if (!Files.exists(src)) return 0;
        Files.createDirectories(outPath.getParent());

        int count = 0;
        try (var writer = Files.newBufferedWriter(outPath)) {
            DirectoryStream<Path> stream = Files.newDirectoryStream(src, "*.json");
            for (Path p : stream) {
                try {
                    JsonNode issue = M.readTree(Files.readString(p));
                    JsonNode norm = normalizeIssue(issue);
                    writer.write(M.writeValueAsString(norm));
                    writer.write("\n");

                    for (JsonNode t : deriveTasks(norm)) {
                        writer.write(M.writeValueAsString(t));
                        writer.write("\n");
                    }
                    count++;
                } catch (Exception e) {
                    System.err.println("[WARN] Failed to transform " + p.getFileName() + ": " + e.getMessage());
                }
            }
        }
        return count;
    }

    private static JsonNode normalizeIssue(JsonNode issue) {
        var f = issue.path("fields");
        var obj = M.createObjectNode();
        obj.put("record_type", "issue");
        obj.put("project", f.path("project").path("key").asText(null));
        obj.put("issue_key", issue.path("key").asText(null));
        obj.put("issue_id", issue.path("id").asText(null));
        obj.put("issue_type", f.path("issuetype").path("name").asText(null));
        obj.put("title", f.path("summary").asText(null));
        obj.put("status", f.path("status").path("name").asText(null));
        obj.put("priority", f.path("priority").path("name").asText(null));

        var labelsArr = M.createArrayNode();
        if (f.has("labels") && f.get("labels").isArray()) {
            for (JsonNode l : f.get("labels")) labelsArr.add(l.asText());
        }
        obj.set("labels", labelsArr);

        obj.put("assignee", nameOf(f.get("assignee")));
        obj.put("reporter", nameOf(f.get("reporter")));
        obj.put("created", f.path("created").asText(null));
        obj.put("updated", f.path("updated").asText(null));
        obj.put("description_text", toPlain(f.path("description").asText(null)));

        var comments = M.createArrayNode();
        JsonNode commentBlock = f.path("comment").path("comments");
        if (commentBlock.isArray()) {
            for (JsonNode c : commentBlock) {
                var cobj = M.createObjectNode();
                cobj.put("author", nameOf(c.get("author")));
                cobj.put("created", c.path("created").asText(null));
                cobj.put("body", toPlain(c.path("body").asText(null)));
                comments.add(cobj);
            }
        }
        obj.set("comments_text", comments);
        return obj;
    }

    private static String nameOf(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) return null;
        String[] fields = {"displayName", "name", "key", "accountId"};
        for (String f : fields) {
            JsonNode v = node.get(f);
            if (v != null && !v.isNull() && !v.isMissingNode()) return v.asText();
        }
        return null;
    }

    private static JsonNode deriveTasks(JsonNode n) {
        var arr = M.createArrayNode();
        String title = n.path("title").asText("");
        String desc = n.path("description_text").asText("");
        // Join comments
        StringBuilder comments = new StringBuilder();
        if (n.has("comments_text") && n.get("comments_text").isArray()) {
            for (JsonNode c : n.get("comments_text")) {
                String b = c.path("body").asText("");
                if (!b.isBlank()) {
                    if (comments.length() > 0) comments.append("\n");
                    comments.append(b);
                }
            }
        }
        String joined = (title + "\n\n" + desc + (comments.length()>0 ? "\n\n" + comments : "")).trim();

        // Summarize
        var s = M.createObjectNode();
        s.put("record_type", "task_summarize");
        s.put("issue_key", n.path("issue_key").asText());
        s.put("input", joined);
        s.putNull("target");
        arr.add(s);

        // Classify
        var c = M.createObjectNode();
        c.put("record_type", "task_classify");
        c.put("issue_key", n.path("issue_key").asText());
        c.put("input", title + (desc.isBlank() ? "" : "\n\n" + desc));
        String lbl = n.path("issue_type").asText(null);
        if (lbl == null || lbl.isBlank()) c.putNull("label"); else c.put("label", lbl);
        var labelSpace = M.createArrayNode().add("Bug").add("Task").add("Improvement").add("New Feature").add("Wish").add("Test").add("Sub-task");
        c.set("label_space", labelSpace);
        arr.add(c);

        // Q&A
        var qa = M.createObjectNode();
        qa.put("record_type", "task_qa");
        qa.put("issue_key", n.path("issue_key").asText());
        qa.put("question", "What is the main problem described in " + n.path("issue_key").asText() + "?");
        qa.put("answer", desc.isBlank() ? title : desc.substring(0, Math.min(600, desc.length())));
        arr.add(qa);

        return arr;
    }
}
