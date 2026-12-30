package biz.craftline.server.config.mail;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Account lifecycle emails. Local mode writes the message to the application log.
 * Temporary passwords stay in the invite email and are not written to other logs.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AccountMailService {

    private final MailService mailService;

    @Value("${app.frontend.login-url:http://localhost:5173/}")
    private String loginUrl;

    public void afterCommit(Runnable send) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send.run();
                }
            });
            return;
        }
        send.run();
    }

    public void sendAccountCreated(String email, String name) {
        send(email, "Your Clapp account is ready",
                "Hello " + displayName(name) + ",\n\n"
                        + "Your Clapp account has been created.\n"
                        + "Email: " + email + "\n"
                        + "Sign in: " + loginUrl + "\n");
    }

    public void sendInvite(String email, String name, String temporaryPassword) {
        send(email, "Your Clapp invite",
                "Hello " + displayName(name) + ",\n\n"
                        + "An account was created for you.\n"
                        + "Email: " + email + "\n"
                        + "Temporary password: " + temporaryPassword + "\n\n"
                        + "Sign in at " + loginUrl + " and set a new password before using Clapp.\n");
    }

    public void sendPasswordReset(String email, String resetLink) {
        send(email, "Password reset",
                "Use this link to reset your password. It is valid for 1 hour:\n"
                        + resetLink + "\n");
    }

    public void sendAccountStatus(String email, String name, boolean enabled) {
        String state = enabled ? "activated" : "deactivated";
        send(email, "Your Clapp account was " + state,
                "Hello " + displayName(name) + ",\n\n"
                        + "Your Clapp account was " + state + ".\n"
                        + (enabled
                        ? "You can sign in again at " + loginUrl + ".\n"
                        : "You can no longer sign in until the account is activated again.\n"));
    }

    public void sendMembershipStatus(String email, String name, boolean active) {
        String state = active ? "activated" : "deactivated";
        send(email, "Your Clapp staff access was " + state,
                "Hello " + displayName(name) + ",\n\n"
                        + "Your staff access was " + state + ".\n"
                        + (active
                        ? "You can sign in at " + loginUrl + ".\n"
                        : "That staff access is paused until it is activated again.\n"));
    }

    private void send(String email, String subject, String body) {
        if (email == null || email.isBlank()) {
            return;
        }
        try {
            mailService.sendText(email.trim(), subject, body);
        } catch (Exception ex) {
            log.warn("Failed to send account email to {}", email.trim());
        }
    }

    private static String displayName(String name) {
        return name == null || name.isBlank() ? "there" : name.trim();
    }
}
