package com.splitpay.expense.service;

import com.splitpay.expense.client.BudgetCheckService;
import com.splitpay.expense.client.GroupMembershipService;
import com.splitpay.expense.client.WalletConsentService;
import com.splitpay.expense.domain.Expense;
import com.splitpay.expense.domain.ExpenseShare;
import com.splitpay.expense.domain.ExpenseStatus;
import com.splitpay.expense.dto.BudgetCheck;
import com.splitpay.expense.dto.ExpenseRequest;
import com.splitpay.expense.dto.ExpenseResponse;
import com.splitpay.expense.dto.ShareRequest;
import com.splitpay.expense.dto.ShareResponse;
import com.splitpay.expense.dto.SplitRequest;
import com.splitpay.expense.exception.ExpenseStateException;
import com.splitpay.expense.exception.InvalidSplitException;
import com.splitpay.expense.exception.ResourceNotFoundException;
import com.splitpay.expense.mapper.ExpenseMapper;
import com.splitpay.expense.messaging.ExpenseEventPublisher;
import com.splitpay.expense.repository.ArchivedGroupRepository;
import com.splitpay.expense.repository.ExpenseRepository;
import com.splitpay.expense.strategy.Money;
import com.splitpay.expense.strategy.ParticipantInput;
import com.splitpay.expense.strategy.ShareAllocation;
import com.splitpay.expense.strategy.SplitStrategyFactory;
import com.splitpay.expense.strategy.SplitType;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class ExpenseService {

    private static final String ONLY_YOUR_WALLET =
            "You can only pay from your own wallet: choose yourself as the payer.";

    private final ExpenseRepository expenseRepository;
    private final ArchivedGroupRepository archivedGroupRepository;
    private final SplitStrategyFactory strategyFactory;
    private final GroupMembershipService groupMembership;
    private final BudgetCheckService budgetCheck;
    private final WalletConsentService walletConsent;
    private final ExpenseEventPublisher events;

    public ExpenseService(ExpenseRepository expenseRepository,
                          ArchivedGroupRepository archivedGroupRepository,
                          SplitStrategyFactory strategyFactory,
                          GroupMembershipService groupMembership,
                          BudgetCheckService budgetCheck,
                          WalletConsentService walletConsent,
                          ExpenseEventPublisher events) {
        this.expenseRepository = expenseRepository;
        this.archivedGroupRepository = archivedGroupRepository;
        this.strategyFactory = strategyFactory;
        this.groupMembership = groupMembership;
        this.budgetCheck = budgetCheck;
        this.walletConsent = walletConsent;
        this.events = events;
    }

    // ------------------------------------------------------------------ CRUD depense

    public ExpenseResponse create(ExpenseRequest request) {
        if (archivedGroupRepository.existsById(request.groupId())) {
            throw new ExpenseStateException("Le groupe " + request.groupId()
                    + " est archive : impossible d'y creer une nouvelle depense");
        }
        groupMembership.assertMembersBelongToGroup(request.groupId(), List.of(request.payerId()));
        boolean paidFromWallet = Boolean.TRUE.equals(request.paidFromWallet());
        if (paidFromWallet) {
            walletConsent.requireCallerIsPayer(request.payerId(), ONLY_YOUR_WALLET);
        }

        Expense expense = new Expense();
        expense.setPaidFromWallet(paidFromWallet);
        expense.setGroupId(request.groupId());
        applyFields(expense, request);
        // L'origine recurrente est fixee a la creation, une modification ne la change pas.
        expense.setRecurringId(request.recurringId());
        expense.setOccurrenceId(request.occurrenceId());
        expense.setStatus(ExpenseStatus.DRAFT);

        // Avant l'enregistrement : le cumul du budget ne contient pas encore cette depense.
        BudgetCheck check = budgetCheck.check(expense.getGroupId(), expense.getCategory(), expense.getExpenseDate(),
                expense.getAmount());
        Expense saved = expenseRepository.save(expense);
        events.publishExpenseCreated(saved);
        return ExpenseMapper.toResponse(saved).withBudgetCheck(check);
    }

    @Transactional(readOnly = true)
    public ExpenseResponse findById(Long id) {
        return ExpenseMapper.toResponse(getExpense(id));
    }

    /** Historique des depenses d'un groupe, avec filtres optionnels. */
    @Transactional(readOnly = true)
    public List<ExpenseResponse> search(UUID groupId, String category, ExpenseStatus status,
                                        LocalDate from, LocalDate to) {
        groupMembership.assertCallerIsMember(groupId);
        Specification<Expense> spec = (root, query, cb) -> cb.equal(root.get("groupId"), groupId);
        if (category != null && !category.isBlank()) {
            String wanted = category.trim().toLowerCase();
            spec = spec.and((root, query, cb) -> cb.equal(cb.lower(root.get("category")), wanted));
        }
        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        if (from != null) {
            spec = spec.and((root, query, cb) -> cb.greaterThanOrEqualTo(root.<LocalDate>get("expenseDate"), from));
        }
        if (to != null) {
            spec = spec.and((root, query, cb) -> cb.lessThanOrEqualTo(root.<LocalDate>get("expenseDate"), to));
        }
        return expenseRepository.findAll(spec, Sort.by(Sort.Direction.DESC, "expenseDate", "id"))
                .stream().map(ExpenseMapper::toResponse).toList();
    }

    /**
     * Modifie une depense non confirmee. Si le montant ou la methode de repartition change,
     * les parts existantes ne sont plus valables : elles sont supprimees et la depense repasse en DRAFT.
     */
    public ExpenseResponse update(Long id, ExpenseRequest request) {
        Expense expense = getExpense(id);
        assertEditable(expense);
        if (!expense.getGroupId().equals(request.groupId())) {
            throw new ExpenseStateException("Le groupe d'une depense ne peut pas etre modifie");
        }
        if (!expense.getPayerId().equals(request.payerId())) {
            groupMembership.assertMembersBelongToGroup(expense.getGroupId(), List.of(request.payerId()));
        }

        BigDecimal newAmount = Money.normalize(request.amount(), "amount");
        boolean splitInvalidated = expense.getAmount().compareTo(newAmount) != 0
                || expense.getSplitType() != request.splitType();

        BigDecimal previousAmount = expense.getAmount();
        String previousCategory = expense.getCategory();
        boolean previouslyFromWallet = expense.isPaidFromWallet();
        boolean paidFromWallet = walletChoice(expense, request, newAmount);
        LocalDate previousDate = expense.getExpenseDate();

        applyFields(expense, request);
        expense.setPaidFromWallet(paidFromWallet);
        if (splitInvalidated && !expense.getShares().isEmpty()) {
            clearShares(expense);
        }
        Expense saved = expenseRepository.save(expense);
        if (previousAmount.compareTo(saved.getAmount()) != 0
                || !previousCategory.equals(saved.getCategory())
                || !previousDate.equals(saved.getExpenseDate())
                // Toujours annonce quand le portefeuille paie : enregistrer a nouveau relance un debit
                // refuse faute de solde. Le portefeuille vise un montant, il ne debite jamais deux fois.
                || previouslyFromWallet || paidFromWallet) {
            events.publishExpenseUpdated(saved, previousAmount, previousCategory, previousDate);
        }
        return ExpenseMapper.toResponse(saved);
    }

    public void delete(Long id) {
        Expense expense = getExpense(id);
        assertEditable(expense);
        expenseRepository.delete(expense);
        events.publishExpenseCancelled(expense);
    }

    // ------------------------------------------------------------------ repartition

    /** Modifie la methode de repartition : les parts existantes sont supprimees, il faut regenerer. */
    public ExpenseResponse changeSplitType(Long id, SplitType newType) {
        Expense expense = getExpense(id);
        assertEditable(expense);
        if (expense.getSplitType() != newType) {
            expense.setSplitType(newType);
            clearShares(expense);
        }
        return ExpenseMapper.toResponse(expenseRepository.save(expense));
    }

    /** Action explicite de l'utilisateur : calcule les parts avec la strategie de la depense (remplace les parts existantes). */
    public ExpenseResponse generateSplit(Long id, SplitRequest request) {
        Expense expense = getExpense(id);
        assertEditable(expense);

        List<ParticipantInput> inputs = request.participants().stream()
                .map(p -> new ParticipantInput(p.memberId(), p.percentage(), p.amount(), p.description()))
                .toList();
        groupMembership.assertMembersBelongToGroup(expense.getGroupId(),
                inputs.stream().map(ParticipantInput::memberId).toList());

        List<ShareAllocation> allocations = strategyFactory.get(expense.getSplitType())
                .allocate(expense.getAmount(), inputs);

        expense.getShares().clear();
        expenseRepository.saveAndFlush(expense); // supprime les anciennes parts avant d'inserer les nouvelles
        for (ShareAllocation a : allocations) {
            ExpenseShare share = new ExpenseShare();
            share.setExpense(expense);
            share.setMemberId(a.memberId());
            share.setAmountDue(a.amountDue());
            share.setPercentage(a.percentage());
            share.setDescription(a.description());
            expense.getShares().add(share);
        }
        expense.setStatus(ExpenseStatus.SPLIT_GENERATED);
        return ExpenseMapper.toResponse(expenseRepository.saveAndFlush(expense));
    }

    /**
     * Validation par l'utilisateur : verifie la coherence des parts selon la strategie, passe la depense
     * en CONFIRMED (elle n'est plus modifiable) puis publie l'evenement ExpenseSplitConfirmed.
     */
    public ExpenseResponse confirm(Long id) {
        Expense expense = getExpense(id);
        if (expense.getStatus() == ExpenseStatus.CONFIRMED) {
            throw new ExpenseStateException("La depense " + id + " est deja confirmee");
        }
        if (expense.getShares().isEmpty()) {
            throw new InvalidSplitException("Aucune part definie : generez la repartition avant de confirmer");
        }
        List<ShareAllocation> current = expense.getShares().stream()
                .map(s -> new ShareAllocation(s.getMemberId(), s.getAmountDue(), s.getPercentage(), s.getDescription()))
                .toList();
        strategyFactory.get(expense.getSplitType()).validateShares(expense.getAmount(), current);

        expense.setStatus(ExpenseStatus.CONFIRMED);
        expense.setConfirmedAt(LocalDateTime.now());
        Expense saved = expenseRepository.save(expense);
        events.publishSplitConfirmed(saved);
        return ExpenseMapper.toResponse(saved);
    }

    // ------------------------------------------------------------------ parts individuelles

    @Transactional(readOnly = true)
    public List<ShareResponse> getShares(Long expenseId) {
        return getExpense(expenseId).getShares().stream().map(ExpenseMapper::toShareResponse).toList();
    }

    /** Ajoute un membre concerne par la depense avec sa part. La coherence de la somme est verifiee a la confirmation. */
    public ShareResponse addShare(Long expenseId, ShareRequest request) {
        Expense expense = getExpense(expenseId);
        assertEditable(expense);
        boolean exists = expense.getShares().stream().anyMatch(s -> s.getMemberId().equals(request.memberId()));
        if (exists) {
            throw new ExpenseStateException("Le membre " + request.memberId() + " a deja une part dans cette depense");
        }
        groupMembership.assertMembersBelongToGroup(expense.getGroupId(), List.of(request.memberId()));

        ExpenseShare share = new ExpenseShare();
        share.setExpense(expense);
        fillShare(share, expense, request);
        expense.getShares().add(share);
        expense.setStatus(ExpenseStatus.DRAFT);
        expenseRepository.saveAndFlush(expense);
        return ExpenseMapper.toShareResponse(share);
    }

    public ShareResponse updateShare(Long expenseId, Long shareId, ShareRequest request) {
        Expense expense = getExpense(expenseId);
        assertEditable(expense);
        ExpenseShare share = getShare(expense, shareId);

        if (!share.getMemberId().equals(request.memberId())) {
            boolean exists = expense.getShares().stream().anyMatch(s -> s.getMemberId().equals(request.memberId()));
            if (exists) {
                throw new ExpenseStateException("Le membre " + request.memberId() + " a deja une part dans cette depense");
            }
            groupMembership.assertMembersBelongToGroup(expense.getGroupId(), List.of(request.memberId()));
        }
        fillShare(share, expense, request);
        expense.setStatus(ExpenseStatus.DRAFT);
        expenseRepository.saveAndFlush(expense);
        return ExpenseMapper.toShareResponse(share);
    }

    public void deleteShare(Long expenseId, Long shareId) {
        Expense expense = getExpense(expenseId);
        assertEditable(expense);
        ExpenseShare share = getShare(expense, shareId);
        expense.getShares().remove(share);
        expense.setStatus(ExpenseStatus.DRAFT);
        expenseRepository.save(expense);
    }

    // ------------------------------------------------------------------ utilitaires

    /**
     * Le portefeuille debite est celui du payeur : lui seul peut l'activer, ou changer le montant d'une depense
     * qu'il paie ainsi. Passer la depense a un autre payeur arrete le debit (le premier est rembourse).
     */
    private boolean walletChoice(Expense expense, ExpenseRequest request, BigDecimal newAmount) {
        boolean samePayer = expense.getPayerId().equals(request.payerId());
        boolean current = expense.isPaidFromWallet() && samePayer;
        boolean wanted = request.paidFromWallet() == null ? current : request.paidFromWallet();
        if (wanted && !current) {
            walletConsent.requireCallerIsPayer(request.payerId(), ONLY_YOUR_WALLET);
        } else if (expense.isPaidFromWallet()
                && (!wanted || expense.getAmount().compareTo(newAmount) != 0)) {
            walletConsent.requireCallerIsPayer(expense.getPayerId(),
                    "This expense was paid from a wallet: only its owner can change the payment or the amount.");
        }
        return wanted;
    }

    private void applyFields(Expense expense, ExpenseRequest request) {
        expense.setPayerId(request.payerId());
        expense.setTitle(request.title().trim());
        expense.setDescription(request.description());
        expense.setAmount(Money.normalize(request.amount(), "amount"));
        expense.setCategory(request.category().trim());
        expense.setExpenseDate(request.expenseDate());
        expense.setSplitType(request.splitType());
    }

    private void fillShare(ExpenseShare share, Expense expense, ShareRequest request) {
        BigDecimal amount = Money.normalize(request.amountDue(), "amountDue");
        if (amount.compareTo(expense.getAmount()) > 0) {
            throw new InvalidSplitException("La part (" + amount.toPlainString()
                    + ") ne peut pas depasser le montant de la depense (" + expense.getAmount().toPlainString() + ")");
        }
        share.setMemberId(request.memberId());
        share.setAmountDue(amount);
        share.setPercentage(request.percentage() == null ? null : Money.normalize(request.percentage(), "percentage"));
        share.setDescription(request.description());
    }

    private void clearShares(Expense expense) {
        expense.getShares().clear();
        expense.setStatus(ExpenseStatus.DRAFT);
        expenseRepository.saveAndFlush(expense);
    }

    private void assertEditable(Expense expense) {
        if (expense.getStatus() == ExpenseStatus.CONFIRMED) {
            throw new ExpenseStateException("La depense " + expense.getId()
                    + " est confirmee : elle ne peut plus etre modifiee ni supprimee");
        }
    }

    /** Point de passage unique pour lire ou modifier une depense : seuls les membres du groupe y ont acces. */
    private Expense getExpense(Long id) {
        Expense expense = expenseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Depense introuvable : " + id));
        groupMembership.assertCallerIsMember(expense.getGroupId());
        return expense;
    }

    private ExpenseShare getShare(Expense expense, Long shareId) {
        return expense.getShares().stream()
                .filter(s -> s.getId().equals(shareId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Part " + shareId + " introuvable dans la depense " + expense.getId()));
    }
}
