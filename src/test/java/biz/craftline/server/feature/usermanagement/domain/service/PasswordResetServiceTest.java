package biz.craftline.server.feature.usermanagement.domain.service;

import biz.craftline.server.config.mail.AccountMailService;
import biz.craftline.server.feature.usermanagement.infra.entity.PasswordResetTokenEntity;
import biz.craftline.server.feature.usermanagement.infra.repository.PasswordResetTokenRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class PasswordResetServiceTest {

    @Mock private PasswordResetTokenRepository passwordResetTokenRepository;
    @Mock private AccountMailService accountMailService;

    @InjectMocks
    private PasswordResetService passwordResetService;

    @Test
    void sendResetEmail_storesTokenAndMailsLink() {
        ReflectionTestUtils.setField(passwordResetService, "resetPasswordUrl", "http://localhost:5173/reset-password");

        passwordResetService.sendResetEmail("user@test.com");

        verify(passwordResetTokenRepository).invalidateAllForEmail("user@test.com");
        ArgumentCaptor<PasswordResetTokenEntity> token = ArgumentCaptor.forClass(PasswordResetTokenEntity.class);
        verify(passwordResetTokenRepository).save(token.capture());
        ArgumentCaptor<String> link = ArgumentCaptor.forClass(String.class);
        verify(accountMailService).sendPasswordReset(org.mockito.ArgumentMatchers.eq("user@test.com"), link.capture());
        assertTrue(link.getValue().startsWith("http://localhost:5173/reset-password?token="));
        assertTrue(link.getValue().contains(token.getValue().getToken()));
    }
}
