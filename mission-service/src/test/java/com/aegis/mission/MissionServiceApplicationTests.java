package com.aegis.mission;

import com.aegis.mission.repository.AssetRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class MissionServiceApplicationTests {

    @Autowired
    private AssetRepository assetRepository;

    @Test
    void contextLoads() {
        assertThat(assetRepository).isNotNull();
    }

    @Test
    void defaultAssetsAreSeededOnStartup() {
        assertThat(assetRepository.count()).isEqualTo(6);
    }
}