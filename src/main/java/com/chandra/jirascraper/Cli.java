package com.chandra.jirascraper;

import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.concurrent.Callable;

@Command(name = "jira-scraper", mixinStandardHelpOptions = true, version = "0.1.0",
        description = "Apache Jira → JSONL pipeline (Java)",
        subcommands = {Cli.Scrape.class, Cli.Transform.class, Cli.MergeJsonl.class})
public class Cli implements Callable<Integer> {

    public static void main(String[] args) {
        int code = new CommandLine(new Cli()).execute(args);
        System.exit(code);
    }

    @Override
    public Integer call() {
        new CommandLine(this).usage(System.out);
        return 0;
    }

    @Command(name = "scrape", description = "Scrape Apache Jira projects")
    static class Scrape implements Callable<Integer> {
        @Option(names="--projects", required = true, description = "Comma-separated project keys, e.g., KAFKA,SPARK,HADOOP")
        String projects;
        @Option(names="--since", description = "ISO date like 2022-01-01; used when no checkpoint exists")
        String since;
        @Option(names="--page-size", defaultValue = "100", description = "Max results per page (<=100 recommended)")
        int pageSize;
        @Option(names="--out-dir", defaultValue = "data", description = "Output base directory")
        String outDir;

        @Override public Integer call() throws Exception {
            Config cfg = new Config();
            Path base = Path.of(outDir);
            Path raw = base.resolve("raw");
            Path checkpoints = base.resolve("checkpoints");
            Files.createDirectories(raw);
            Files.createDirectories(checkpoints);

            int total = 0;
            for (String prj : projects.split(",")) {
                prj = prj.trim().toUpperCase();
                if (prj.isBlank()) continue;
                int n = Scraper.scrapeProject(prj, base, checkpoints, since, pageSize, cfg);
                total += n;
            }
            System.out.println("Scraped " + total + " issues across " + Arrays.stream(projects.split(",")).filter(s->!s.isBlank()).count() + " projects.");
            return 0;
        }
    }

    @Command(name = "transform", description = "Transform raw → JSONL per project")
    static class Transform implements Callable<Integer> {
        @Option(names="--projects", required = true, description = "Comma-separated project keys")
        String projects;
        @Option(names="--in-dir", defaultValue = "data/raw", description = "Input raw dir")
        String inDir;
        @Option(names="--out-dir", defaultValue = "data/processed", description = "Output dir for JSONL")
        String outDir;

        @Override public Integer call() throws Exception {
            Path in = Path.of(inDir);
            Path out = Path.of(outDir);
            Files.createDirectories(out);

            int total = 0;
            for (String prj : projects.split(",")) {
                prj = prj.trim().toUpperCase();
                if (prj.isBlank()) continue;
                Path outPath = out.resolve(prj + ".jsonl");
                int n = Transformer.transformProject(in, outPath);
                System.out.println("Transformed " + n + " issues for " + prj + " → " + outPath);
                total += n;
            }
            System.out.println("Transformed total: " + total);
            return 0;
        }
    }

    @Command(name = "merge-jsonl", description = "Merge JSONL files → one")
    static class MergeJsonl implements Callable<Integer> {
        @Option(names="--inputs", required = true, split = " ", description = "Input JSONL files")
        Path[] inputs;
        @Option(names="--output", required = true, description = "Merged JSONL file path")
        Path output;

        @Override public Integer call() throws Exception {
            Files.createDirectories(output.getParent()==null? Path.of(".") : output.getParent());
            int lines = 0;
            try (var w = Files.newBufferedWriter(output)) {
                for (Path p : inputs) {
                    for (String line : Files.readAllLines(p)) {
                        w.write(line);
                        w.newLine();
                        lines++;
                    }
                }
            }
            System.out.println("Merged " + inputs.length + " files → " + output + " (" + lines + " lines)");
            return 0;
        }
    }
}
