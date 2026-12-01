package com.aegis.vessel;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
@EnabledIfEnvironmentVariable(named = "RUN_INTEGRATION_TESTS", matches = "true")
class VesselServiceApplicationTests {

    @Test
    void contextLoads() {
        // Eseguito solo quando RUN_INTEGRATION_TESTS=true (con vessel-db PostGIS
        // acceso)
    }
}