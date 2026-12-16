package edu.stusystem;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StudentSystemApplicationTest {
    @Test
    void adminRecoveryProfileGuardAcceptsOnlyLocalActiveOrDefaultProfile() {
        MockEnvironment activeLocal = new MockEnvironment();
        activeLocal.setActiveProfiles("local");
        assertTrue(StudentSystemApplication.isLocalProfile(activeLocal));

        MockEnvironment defaultLocal = new MockEnvironment();
        defaultLocal.setDefaultProfiles("local");
        assertTrue(StudentSystemApplication.isLocalProfile(defaultLocal));

        MockEnvironment test = new MockEnvironment();
        test.setActiveProfiles("test");
        assertFalse(StudentSystemApplication.isLocalProfile(test));

        MockEnvironment prod = new MockEnvironment();
        prod.setActiveProfiles("prod");
        assertFalse(StudentSystemApplication.isLocalProfile(prod));
    }
}
