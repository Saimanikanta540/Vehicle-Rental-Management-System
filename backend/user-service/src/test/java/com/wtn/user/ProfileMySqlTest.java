package com.wtn.user;

import com.wtn.user.repository.ProfileRepository;
import jakarta.persistence.EntityManager;
import java.security.interfaces.RSAPublicKey;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "USER_TEST_DB", matches = "user_db_test")
@SpringBootTest(properties = {"spring.datasource.url=jdbc:mysql://${DB_HOST:localhost}:${DB_PORT:3306}/user_db_test",
    "eureka.client.enabled=false", "services.internal-key=${random.uuid}"})
@Transactional
class ProfileMySqlTest {
    @Autowired ProfileRepository profiles;
    @Autowired EntityManager entityManager;
    @TestBean(methodName = "com.wtn.user.ProfileHttpTest#verificationKey") RSAPublicKey verificationKey;

    @Test
    void repeatedCreationPreservesEditsAndVersion() {
        long id = ThreadLocalRandom.current().nextLong(1, Long.MAX_VALUE);
        profiles.createIfMissing(id, "Original", "1234567890");
        var profile = profiles.findById(id).orElseThrow();
        assertEquals(0, profile.getVersion());
        profile.edit("Edited", "9876543210");
        profiles.saveAndFlush(profile);
        profiles.createIfMissing(id, "Original", "1234567890");
        entityManager.clear();
        var actual = profiles.findById(id).orElseThrow();
        assertEquals("Edited", actual.getName());
        assertEquals("9876543210", actual.getPhone());
        assertEquals(1, actual.getVersion());
    }
}
