package com.splitpay.budget.wallet.service;

import com.splitpay.budget.client.UserClient;
import com.splitpay.budget.wallet.config.WalletProperties;
import com.splitpay.budget.wallet.config.WalletRabbitConfig;
import com.splitpay.budget.wallet.dto.MemberTransferRequest;
import com.splitpay.budget.wallet.dto.RepaymentTransferRequest;
import com.splitpay.budget.wallet.dto.WalletSummaryResponse;
import com.splitpay.budget.wallet.entity.WalletTransaction;
import com.splitpay.budget.exception.ApiException;
import com.splitpay.budget.exception.ErrorCode;
import com.splitpay.budget.messaging.EventPublisher;
import com.splitpay.budget.wallet.messaging.WalletEventTypes;
import com.splitpay.budget.wallet.messaging.payload.TransferResultEvent;
import java.math.BigDecimal;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Steps around a movement that must stay outside its database transaction: calls to user-service, and the
 * result sent to settlement-service. Deliberately not {@code @Transactional}.
 */
@Service
@RequiredArgsConstructor
public class WalletOperations {

    private final WalletService walletService;
    private final UserClient userClient;
    private final EventPublisher events;
    private final WalletProperties properties;

    public WalletSummaryResponse topUp(UUID userId, BigDecimal amount, String idempotencyKey) {
        // KYC unknown (user-service down) counts as not verified.
        boolean verified = userClient.getKycStatus(userId).validated();
        BigDecimal max = verified ? properties.topUp().maxVerified() : properties.topUp().maxUnverified();
        if (amount.compareTo(max) > 0) {
            throw new ApiException(ErrorCode.TOP_UP_LIMIT_EXCEEDED, "A top-up is limited to "
                    + max.toPlainString() + " " + properties.currency()
                    + (verified ? "." : " until your identity is verified."));
        }
        walletService.topUp(userId, amount, idempotencyKey);
        return walletService.summary(userId);
    }

    public WalletSummaryResponse transferToMember(UUID userId, MemberTransferRequest request,
                                                  String idempotencyKey) {
        String toName = userClient.getContact(request.toUserId()).fullName();
        String fromName = userClient.getContact(userId).fullName();
        walletService.transferToMember(userId, fromName, request.toUserId(), toName, request.amount(),
                request.note(), idempotencyKey);
        return walletService.summary(userId);
    }

    /**
     * Debt repayment. The result is always sent as an event too: when settlement-service did not get the
     * HTTP answer in time, the event is what closes the repayment. A replay sends it again.
     */
    public UUID repay(UUID callerId, RepaymentTransferRequest request) {
        if (!callerId.equals(request.fromUserId())) {
            throw new ApiException(ErrorCode.FORBIDDEN, "You can only pay from your own wallet.");
        }
        WalletTransaction paid;
        try {
            paid = walletService.repay(request.fromUserId(), request.toUserId(), request.amount(),
                    request.currency(), request.reference(), request.idempotencyKey());
        } catch (ApiException ex) {
            if (ex.getStatus() == HttpStatus.UNPROCESSABLE_ENTITY) {
                sendResult(WalletEventTypes.TRANSFER_FAILED,
                        TransferResultEvent.failed(request.reference(), request.amount(), ex.getCode().name()));
            }
            throw ex;
        }
        sendResult(WalletEventTypes.TRANSFER_COMPLETED, TransferResultEvent.completed(paid.getId(),
                paid.getReference(), paid.getAmount(), paid.getCreatedAt()));
        return paid.getId();
    }

    private void sendResult(String routingKey, TransferResultEvent event) {
        events.sendNow(WalletRabbitConfig.WALLET_EXCHANGE, routingKey, event.eventId(), event);
    }
}
