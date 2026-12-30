package biz.craftline.server.feature.usermanagement.domain.service;

import biz.craftline.server.config.mail.AccountMailService;
import biz.craftline.server.feature.usermanagement.infra.entity.PasswordResetTokenEntity;
import biz.craftline.server.feature.usermanagement.infra.repository.PasswordResetTokenRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PasswordResetService {

    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final AccountMailService accountMailService;

    @Value("${app.frontend.reset-password-url:http://localhost:5173/reset-password}")
    private String resetPasswordUrl;

    @Transactional
    public void sendResetEmail(String email) {
        if (email == null || email.isBlank()) {
            return;
        }
        String normalized = email.trim();
        passwordResetTokenRepository.invalidateAllForEmail(normalized);
        String resetToken = UUID.randomUUID().toString();
        passwordResetTokenRepository.save(new PasswordResetTokenEntity(
                resetToken,
                normalized,
                LocalDateTime.now().plusHours(1)
        ));
        String link = resetPasswordUrl + (resetPasswordUrl.contains("?") ? "&" : "?") + "token=" + resetToken;
        accountMailService.sendPasswordReset(normalized, link);
    }
}
