package edu.stusystem.service;

import edu.stusystem.common.ApiException;
import edu.stusystem.common.AccountContactConflictException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.mapper.identity.IdentityRepository;
import edu.stusystem.mapper.student.StudentProfileRepository;
import edu.stusystem.mapper.teaching.TeachingDataMapper;
import edu.stusystem.service.admin.DomainCreateService;
import edu.stusystem.service.admin.StudentService;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DomainCreateServiceContactUniquenessTest {
    private static final CurrentUser ADMIN = new CurrentUser(1, "admin", "Admin", "ADMIN", 1, null);

    @Test
    void concurrentEmailUniqueIndexCollisionUsesTypedIndexClassificationWithoutFollowupLocks() {
        IdentityRepository identities = mock(IdentityRepository.class);
        PasswordEncoder passwords = mock(PasswordEncoder.class);
        when(passwords.encode(anyString())).thenReturn("synthetic-hash");
        when(identities.identityExists("STAFF-EMAIL-RACE", "email-racer")).thenReturn(false);
        when(identities.emailTaken(-1, "race@example.edu")).thenReturn(false);
        when(identities.insertAccount(any(IdentityRepository.NewAccount.class)))
                .thenThrow(new AccountContactConflictException(AccountContactConflictException.Field.EMAIL, null));

        ApiException failure = assertThrows(ApiException.class, () -> service(identities, passwords)
                .createTemporaryAccount(ADMIN, account("STAFF-EMAIL-RACE", "email-racer",
                        "race@example.edu", "15500000013")));

        assertThat(failure.code()).isEqualTo("EMAIL_TAKEN");
        verify(identities, never()).loginIdentifierExistsCurrent("STAFF-EMAIL-RACE", "email-racer");
    }

    @Test
    void concurrentPhoneUniqueIndexCollisionUsesTypedIndexClassificationWithoutFollowupLocks() {
        IdentityRepository identities = mock(IdentityRepository.class);
        PasswordEncoder passwords = mock(PasswordEncoder.class);
        when(passwords.encode(anyString())).thenReturn("synthetic-hash");
        when(identities.identityExists("STAFF-PHONE-RACE", "phone-racer")).thenReturn(false);
        when(identities.phoneTaken(-1, "15500000012")).thenReturn(false);
        when(identities.insertAccount(any(IdentityRepository.NewAccount.class)))
                .thenThrow(new AccountContactConflictException(AccountContactConflictException.Field.PHONE, null));

        ApiException failure = assertThrows(ApiException.class, () -> service(identities, passwords)
                .createTemporaryAccount(ADMIN, account("STAFF-PHONE-RACE", "phone-racer",
                        "phone-racer@example.edu", "15500000012")));

        assertThat(failure.code()).isEqualTo("PHONE_TAKEN");
        verify(identities, never()).loginIdentifierExistsCurrent("STAFF-PHONE-RACE", "phone-racer");
    }

    private static DomainCreateService service(IdentityRepository identities, PasswordEncoder passwords) {
        return new DomainCreateService(mock(TeachingDataMapper.class), identities,
                mock(StudentProfileRepository.class), passwords, mock(StudentService.class));
    }

    private static Map<String, Object> account(String businessNo, String username, String email, String phone) {
        return Map.of("businessNo", businessNo, "username", username, "password", "Syn-Temp!234",
                "realName", "Synthetic Staff", "role", "TEACHER", "email", email, "phone", phone,
                "status", "ACTIVE");
    }
}
