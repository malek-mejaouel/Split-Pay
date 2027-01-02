package com.splitpay.expense.client;

import com.splitpay.expense.exception.ExternalServiceException;
import com.splitpay.expense.exception.GroupAccessException;
import org.springframework.stereotype.Service;

import java.util.UUID;

/** Un portefeuille ne peut etre debite qu'a la demande de son proprietaire, jamais d'un autre membre. */
@Service
public class WalletConsentService {

    private final UserClient userClient;

    public WalletConsentService(UserClient userClient) {
        this.userClient = userClient;
    }

    /** Refuse (403) si l'utilisateur connecte n'est pas {@code payerId}. */
    public void requireCallerIsPayer(UUID payerId, String message) {
        UserClient.CurrentUser caller;
        try {
            caller = userClient.getCurrentUser();
        } catch (RuntimeException e) {
            throw new ExternalServiceException(
                    "Account Service est indisponible : impossible de verifier le payeur", e);
        }
        if (caller == null || !payerId.equals(caller.id())) {
            throw new GroupAccessException(message);
        }
    }
}
