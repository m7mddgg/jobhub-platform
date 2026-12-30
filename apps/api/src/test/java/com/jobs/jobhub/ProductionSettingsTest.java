package com.jobs.jobhub;

import com.jobs.jobhub.Config.ProductionSettings;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.*;

class ProductionSettingsTest {
    private MockEnvironment settings() {
        return new MockEnvironment()
                .withProperty("JOBHUB_JWT_SECRET", "test-only")
                .withProperty("JOBHUB_DB_USER", "test-only")
                .withProperty("JOBHUB_DB_PASSWORD", "test-only")
                .withProperty("JOBHUB_DB_URL", "jdbc:sqlserver://sql.example.org;encrypt=true;trustServerCertificate=false")
                .withProperty("JOBHUB_COOKIE_SECURE", "true")
                .withProperty("JOBHUB_WEB_ORIGIN", "https://web.example.org");
    }

    @Test
    void rejectsMissingProductionSettings() {
        assertDoesNotThrow(() -> new ProductionSettings(settings()));
        for (String name : new String[]{"JOBHUB_JWT_SECRET", "JOBHUB_DB_USER", "JOBHUB_DB_PASSWORD",
                "JOBHUB_DB_URL", "JOBHUB_COOKIE_SECURE", "JOBHUB_WEB_ORIGIN"}) {
            assertThrows(IllegalStateException.class, () -> new ProductionSettings(settings().withProperty(name, "")));
        }
    }

    @Test
    void rejectsLocalAndInsecureSettings() {
        for (String url : new String[]{"http://web.example.org", "https://web.example.org/path", "https://web.example.invalid"}) {
            assertThrows(IllegalStateException.class,
                    () -> new ProductionSettings(settings().withProperty("JOBHUB_WEB_ORIGIN", url)));
        }
        assertThrows(IllegalStateException.class,
                () -> new ProductionSettings(settings().withProperty("JOBHUB_COOKIE_SECURE", "false")));
        assertThrows(IllegalStateException.class, () -> new ProductionSettings(settings()
                .withProperty("JOBHUB_DB_URL", "jdbc:sqlserver://localhost;encrypt=true;trustServerCertificate=true")));
    }
}
