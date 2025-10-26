package com.chandra.jirascraper;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class TransformerTest {
    @Test
    void sanity() {
        // Simple smoke test to ensure classes load
        Config cfg = new Config();
        assertNotNull(cfg.baseUrl);
    }
}
