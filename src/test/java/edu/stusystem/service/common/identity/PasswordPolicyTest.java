package edu.stusystem.service.common.identity;

import edu.stusystem.common.ApiException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PasswordPolicyTest {
    @Test
    void acceptsEightAndTwentyCharactersWithAnyThreeRequiredCategories() {
        assertDoesNotThrow(() -> PasswordPolicy.validate("aB1!qrst", "student"));
        assertDoesNotThrow(() -> PasswordPolicy.validate("Aa12345678901234567!", "student"));
        assertDoesNotThrow(() -> PasswordPolicy.validate("aB123456", "student"));
        assertDoesNotThrow(() -> PasswordPolicy.validate("aB!bcdef", "student"));
        assertDoesNotThrow(() -> PasswordPolicy.validate("ab12!cde", "student"));
        assertDoesNotThrow(() -> PasswordPolicy.validate("AB12!CDE", "student"));
    }

    @Test
    void rejectsOutOfRangeLengthsInsufficientCategoriesAndUsernameReuse() {
        for (String password : List.of(
                "aB1!rst",
                "Aa123456789012345678!",
                "abcdefgh",
                "ABCDEF12",
                "abcdef12")) {
            ApiException invalid = assertThrows(ApiException.class,
                    () -> PasswordPolicy.validate(password, "student"));
            assertEquals("INVALID_PASSWORD", invalid.code());
        }

        ApiException empty = assertThrows(ApiException.class,
                () -> PasswordPolicy.validate(null, "student"));
        assertEquals("INVALID_PASSWORD", empty.code());

        ApiException sameAsUsername = assertThrows(ApiException.class,
                () -> PasswordPolicy.validate("AB1!CDEF", "ab1!cdef"));
        assertEquals("INVALID_PASSWORD", sameAsUsername.code());
    }
}
