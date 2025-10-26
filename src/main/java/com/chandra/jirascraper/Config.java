package com.chandra.jirascraper;

public final class Config {
    public final String baseUrl = getEnvOrProp("JIRA_BASE_URL", "https://issues.apache.org/jira").replaceAll("/+$","");
    public final int timeoutSeconds = Integer.parseInt(getEnvOrProp("HTTP_TIMEOUT_SECONDS", "20"));
    public final int maxRetries = Integer.parseInt(getEnvOrProp("HTTP_MAX_RETRIES", "5"));
    public final double backoffBaseSeconds = Double.parseDouble(getEnvOrProp("HTTP_BACKOFF_BASE_SECONDS", "1.0"));
    public final double backoffMaxSeconds = Double.parseDouble(getEnvOrProp("HTTP_BACKOFF_MAX_SECONDS", "60.0"));

    private static String getEnvOrProp(String key, String def) {
        String v = System.getenv(key);
        if (v == null || v.isBlank()) v = System.getProperty(key);
        return (v == null || v.isBlank()) ? def : v;
    }
}
