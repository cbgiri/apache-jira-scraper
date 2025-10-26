package com.chandra.jirascraper;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class ProjectState {
    public String last_updated;
    public int last_start_at;

    public static ProjectState read(Path path) {
        try {
            if (!Files.exists(path)) return new ProjectState();
            ObjectMapper m = new ObjectMapper();
            return m.readValue(Files.readString(path), ProjectState.class);
        } catch (IOException e) {
            return new ProjectState();
        }
    }

    public static void write(Path path, ProjectState s) throws IOException {
        Files.createDirectories(path.getParent());
        Path tmp = path.resolveSibling(path.getFileName() + ".tmp");
        ObjectMapper m = new ObjectMapper();
        Files.writeString(tmp, m.writerWithDefaultPrettyPrinter().writeValueAsString(s));
        Files.move(tmp, path, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
    }
}
