package com.splitpay.expense.client;

import com.splitpay.expense.exception.ExternalServiceException;
import com.splitpay.expense.exception.GroupAccessException;
import com.splitpay.expense.exception.InvalidSplitException;
import com.splitpay.expense.exception.ResourceNotFoundException;
import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Verifie, via Group Service, que des membres appartiennent bien a un groupe. */
@Service
public class GroupMembershipService {

    private static final Logger log = LoggerFactory.getLogger(GroupMembershipService.class);

    private final GroupClient groupClient;
    private final boolean verificationEnabled;

    public GroupMembershipService(GroupClient groupClient,
                                  @Value("${app.group-service.verify-members:true}") boolean verificationEnabled) {
        this.groupClient = groupClient;
        this.verificationEnabled = verificationEnabled;
        if (!verificationEnabled) {
            log.warn("Verification des membres DESACTIVEE (app.group-service.verify-members=false)");
        }
    }

    /**
     * Controle d'acces : l'utilisateur connecte doit etre membre du groupe, sinon HTTP 403.
     * Account Service fait la verification a partir de l'identite relayee par Feign.
     */
    public void assertCallerIsMember(UUID groupId) {
        assertMembersBelongToGroup(groupId, List.of());
    }

    public void assertMembersBelongToGroup(UUID groupId, Collection<UUID> memberIds) {
        if (!verificationEnabled) {
            return;
        }
        List<UUID> groupMembers;
        try {
            groupMembers = groupClient.getMembers(groupId).stream().map(GroupClient.GroupMember::userId).toList();
        } catch (FeignException.NotFound e) {
            throw new ResourceNotFoundException("Groupe introuvable : " + groupId);
        } catch (FeignException.Forbidden e) {
            throw new GroupAccessException("Vous n'etes pas membre du groupe " + groupId);
        } catch (FeignException e) {
            throw new ExternalServiceException("Group Service a repondu avec une erreur (HTTP " + e.status()
                    + ") : impossible de verifier les membres du groupe " + groupId, e);
        } catch (RuntimeException e) {
            // Service absent d'Eureka, connexion refusee, delai depasse...
            throw new ExternalServiceException("Group Service est indisponible : impossible de verifier les membres du groupe "
                    + groupId, e);
        }

        Set<UUID> unknown = new LinkedHashSet<>(memberIds);
        groupMembers.forEach(unknown::remove);
        if (!unknown.isEmpty()) {
            throw new InvalidSplitException("Les membres " + unknown + " n'appartiennent pas au groupe " + groupId);
        }
    }
}
