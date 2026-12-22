package com.splitpay.budget.service;

import com.splitpay.budget.config.BudgetProperties;
import com.splitpay.budget.dto.AvailabilityResponse;
import com.splitpay.budget.dto.BudgetResponse;
import com.splitpay.budget.dto.CategoryRequest;
import com.splitpay.budget.dto.CategoryResponse;
import com.splitpay.budget.dto.CreateBudgetRequest;
import com.splitpay.budget.dto.UpdateBudgetRequest;
import com.splitpay.budget.entity.Budget;
import com.splitpay.budget.entity.BudgetCategory;
import com.splitpay.budget.entity.BudgetStatus;
import com.splitpay.budget.exception.ApiException;
import com.splitpay.budget.exception.BadRequestException;
import com.splitpay.budget.exception.ConflictException;
import com.splitpay.budget.exception.ErrorCode;
import com.splitpay.budget.exception.ResourceNotFoundException;
import com.splitpay.budget.repository.BudgetCategoryRepository;
import com.splitpay.budget.repository.BudgetRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Logique metier des budgets : CRUD, categories et plafonds, consultation des
 * depenses par categorie. Toute operation exige que l'appelant soit membre du
 * groupe du budget (verifie par {@link GroupGateway}).
 */
@Service
@RequiredArgsConstructor
public class BudgetService {

    /** Sentinelle "aucun budget a exclure" pour {@code existsActiveOverlap}. */
    private static final UUID NO_BUDGET = new UUID(0L, 0L);

    private final BudgetRepository budgetRepository;
    private final BudgetCategoryRepository categoryRepository;
    private final GroupGateway groupGateway;
    private final ThresholdNotifier thresholdNotifier;
    private final BudgetProperties properties;

    /* ===================== Budgets ===================== */

    @Transactional
    public BudgetResponse create(CreateBudgetRequest request, UUID userId) {
        groupGateway.requireMember(request.groupId(), userId);
        requirePeriod(request.startDate(), request.endDate());
        if (budgetRepository.existsActiveOverlap(request.groupId(), request.startDate(), request.endDate(), NO_BUDGET)) {
            throw overlap();
        }

        Budget budget = new Budget();
        budget.setGroupId(request.groupId());
        budget.setCreatedBy(userId);
        budget.setName(request.name().trim());
        budget.setTotalAmount(money(request.totalAmount()));
        budget.setStartDate(request.startDate());
        budget.setEndDate(request.endDate());
        budget.setStatus(BudgetStatus.ACTIVE);
        budget.setAlertThresholdPercent(thresholdOrDefault(request.alertThresholdPercent()));

        if (request.categories() != null) {
            for (CategoryRequest c : request.categories()) {
                requireUniqueName(budget, c.categoryName(), null);
                budget.addCategory(newCategory(c));
            }
        }
        requireWithinTotal(budget.getTotalAmount(), budget.allocatedTotal());
        return BudgetResponse.from(budgetRepository.save(budget));
    }

    @Transactional(readOnly = true)
    public List<BudgetResponse> list(UUID groupId, BudgetStatus status, UUID userId) {
        groupGateway.requireMember(groupId, userId);
        List<Budget> budgets = status == null
                ? budgetRepository.findByGroupIdOrderByStartDateDesc(groupId)
                : budgetRepository.findByGroupIdAndStatusOrderByStartDateDesc(groupId, status);
        return budgets.stream().map(BudgetResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public BudgetResponse get(UUID budgetId, UUID userId) {
        return BudgetResponse.from(loadForMember(budgetId, userId));
    }

    @Transactional
    public BudgetResponse update(UUID budgetId, UpdateBudgetRequest request, UUID userId) {
        Budget budget = loadForMember(budgetId, userId);
        requireEditable(budget);
        requirePeriod(request.startDate(), request.endDate());
        if (budgetRepository.existsActiveOverlap(budget.getGroupId(), request.startDate(), request.endDate(), budget.getId())) {
            throw overlap();
        }
        BigDecimal newTotal = money(request.totalAmount());
        requireWithinTotal(newTotal, budget.allocatedTotal());

        budget.setName(request.name().trim());
        budget.setTotalAmount(newTotal);
        budget.setStartDate(request.startDate());
        budget.setEndDate(request.endDate());
        if (request.alertThresholdPercent() != null) {
            budget.setAlertThresholdPercent(request.alertThresholdPercent());
            // un nouveau seuil peut declencher ou rearmer des alertes
            budget.getCategories().forEach(c -> thresholdNotifier.evaluate(budget, c));
        }
        return BudgetResponse.from(budget);
    }

    @Transactional
    public BudgetResponse updateStatus(UUID budgetId, BudgetStatus status, UUID userId) {
        Budget budget = loadForMember(budgetId, userId);
        if (budget.getStatus() == status) {
            return BudgetResponse.from(budget);
        }
        if (status == BudgetStatus.ACTIVE
                && budgetRepository.existsActiveOverlap(budget.getGroupId(), budget.getStartDate(),
                budget.getEndDate(), budget.getId())) {
            throw overlap();
        }
        budget.setStatus(status);
        return BudgetResponse.from(budget);
    }

    @Transactional
    public void delete(UUID budgetId, UUID userId) {
        Budget budget = loadForMember(budgetId, userId);
        budgetRepository.delete(budget);
    }

    /* ===================== Categories ===================== */

    @Transactional(readOnly = true)
    public List<CategoryResponse> listCategories(UUID budgetId, UUID userId) {
        Budget budget = loadForMember(budgetId, userId);
        // categories les plus consommees d'abord : l'ecart au plafond saute aux yeux
        return budget.getCategories().stream()
                .sorted(Comparator.comparing(BudgetCategory::usagePercent).reversed())
                .map(CategoryResponse::from)
                .toList();
    }

    @Transactional
    public CategoryResponse addCategory(UUID budgetId, CategoryRequest request, UUID userId) {
        Budget budget = loadForMember(budgetId, userId);
        requireEditable(budget);
        requireUniqueName(budget, request.categoryName(), null);

        BudgetCategory category = newCategory(request);
        requireWithinTotal(budget.getTotalAmount(), budget.allocatedTotal().add(category.getAllocatedAmount()));
        budget.addCategory(category);
        budgetRepository.flush();
        return CategoryResponse.from(category);
    }

    @Transactional
    public CategoryResponse updateCategory(UUID budgetId, UUID categoryId, CategoryRequest request, UUID userId) {
        Budget budget = loadForMember(budgetId, userId);
        requireEditable(budget);
        BudgetCategory category = categoryRepository.findByIdAndBudget_Id(categoryId, budgetId)
                .orElseThrow(() -> new ResourceNotFoundException("Categorie introuvable."));
        requireUniqueName(budget, request.categoryName(), categoryId);

        BigDecimal newCeiling = money(request.allocatedAmount());
        BigDecimal othersAllocated = budget.allocatedTotal().subtract(category.getAllocatedAmount());
        requireWithinTotal(budget.getTotalAmount(), othersAllocated.add(newCeiling));

        category.setCategoryName(request.categoryName().trim());
        category.setAllocatedAmount(newCeiling);
        category.setDescription(blankToNull(request.description()));
        thresholdNotifier.evaluate(budget, category);
        return CategoryResponse.from(category);
    }

    @Transactional
    public void deleteCategory(UUID budgetId, UUID categoryId, UUID userId) {
        Budget budget = loadForMember(budgetId, userId);
        requireEditable(budget);
        BudgetCategory category = categoryRepository.findByIdAndBudget_Id(categoryId, budgetId)
                .orElseThrow(() -> new ResourceNotFoundException("Categorie introuvable."));
        budget.getCategories().remove(category);
    }

    /* ===================== Disponibilite (appel de l'expense-service) ===================== */

    /**
     * Montant encore disponible dans la categorie du budget actif du groupe a la date
     * donnee. Absence de budget ou de categorie : {@code budgetDefined = false}, pas d'erreur.
     */
    @Transactional(readOnly = true)
    public AvailabilityResponse availability(UUID groupId, String categoryName, LocalDate date,
                                             BigDecimal amount, UUID userId) {
        groupGateway.requireMember(groupId, userId);
        LocalDate day = date == null ? LocalDate.now() : date;

        Optional<Budget> budget = budgetRepository.findActiveCovering(groupId, day);
        if (budget.isEmpty()) {
            return AvailabilityResponse.undefined(groupId, categoryName);
        }
        Optional<BudgetCategory> category = budget.get().getCategories().stream()
                .filter(c -> c.getCategoryName().equalsIgnoreCase(categoryName.trim()))
                .findFirst();
        if (category.isEmpty()) {
            return AvailabilityResponse.undefined(groupId, categoryName);
        }

        BudgetCategory c = category.get();
        BigDecimal available = c.remaining();
        Boolean within = amount == null ? null : money(amount).compareTo(available) <= 0;
        return new AvailabilityResponse(groupId, c.getCategoryName(), true, budget.get().getId(),
                c.getAllocatedAmount(), c.getSpentAmount(), available, within);
    }

    /* ===================== Helpers ===================== */

    private Budget loadForMember(UUID budgetId, UUID userId) {
        Budget budget = budgetRepository.findById(budgetId)
                .orElseThrow(() -> new ResourceNotFoundException("Budget introuvable."));
        groupGateway.requireMember(budget.getGroupId(), userId);
        return budget;
    }

    private BudgetCategory newCategory(CategoryRequest request) {
        BudgetCategory category = new BudgetCategory();
        category.setCategoryName(request.categoryName().trim());
        category.setAllocatedAmount(money(request.allocatedAmount()));
        category.setSpentAmount(BigDecimal.ZERO.setScale(2));
        category.setDescription(blankToNull(request.description()));
        return category;
    }

    private void requireEditable(Budget budget) {
        if (budget.getStatus() != BudgetStatus.ACTIVE) {
            throw new ConflictException(ErrorCode.BUDGET_NOT_EDITABLE,
                    "Seul un budget ACTIVE peut etre modifie (statut actuel : " + budget.getStatus() + ").");
        }
    }

    private void requirePeriod(LocalDate start, LocalDate end) {
        if (end.isBefore(start)) {
            throw BadRequestException.invalidPeriod("La date de fin doit etre posterieure ou egale a la date de debut.");
        }
    }

    private void requireUniqueName(Budget budget, String name, UUID ignoredCategoryId) {
        String wanted = name.trim();
        boolean duplicate = budget.getCategories().stream()
                .filter(c -> ignoredCategoryId == null || !ignoredCategoryId.equals(c.getId()))
                .anyMatch(c -> c.getCategoryName().equalsIgnoreCase(wanted));
        if (duplicate) {
            throw new ConflictException(ErrorCode.CATEGORY_NAME_DUPLICATE,
                    "Une categorie nommee '" + wanted + "' existe deja dans ce budget.");
        }
    }

    private void requireWithinTotal(BigDecimal total, BigDecimal allocated) {
        if (allocated.compareTo(total) > 0) {
            throw new ConflictException(ErrorCode.ALLOCATION_EXCEEDS_TOTAL,
                    "La somme des plafonds (" + allocated + ") depasse le montant total du budget (" + total + ").");
        }
    }

    private ApiException overlap() {
        return new ConflictException(ErrorCode.BUDGET_PERIOD_OVERLAP,
                "Ce groupe a deja un budget actif sur tout ou partie de cette periode.");
    }

    private int thresholdOrDefault(Integer value) {
        return value != null ? value : properties.getDefaults().getAlertThresholdPercent();
    }

    private static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
