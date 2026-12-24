package tn.esprit.splitpay.user.mapper;

import org.springframework.stereotype.Component;
import tn.esprit.splitpay.user.dto.CurrentUserResponse;
import tn.esprit.splitpay.user.dto.UserContactResponse;
import tn.esprit.splitpay.user.dto.UserResponse;
import tn.esprit.splitpay.user.entity.User;

import java.math.BigDecimal;

/** Entity -> DTO conversion for users. Keeps entities out of the web layer. */
@Component
public class UserMapper {

    public UserResponse toResponse(User user) {
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getFirstName(),
                user.getLastName(),
                user.getPhone(),
                user.getStatus(),
                user.getKycStatus(),
                user.getCreatedAt(),
                user.getUpdatedAt()
        );
    }

    public UserContactResponse toContact(User user) {
        return new UserContactResponse(
                user.getId(),
                user.getFirstName(),
                user.getLastName(),
                user.getEmail(),
                user.getPhone()
        );
    }

    /** @param walletBalance null when the wallet service could not be reached. */
    public CurrentUserResponse toCurrentUser(User user, BigDecimal walletBalance, boolean admin) {
        return new CurrentUserResponse(
                user.getId(),
                user.getEmail(),
                user.getFirstName(),
                user.getLastName(),
                user.getPhone(),
                user.getStatus().name(),
                user.getKycStatus().name(),
                user.getCreatedAt(),
                user.getUpdatedAt(),
                walletBalance,
                admin
        );
    }
}
