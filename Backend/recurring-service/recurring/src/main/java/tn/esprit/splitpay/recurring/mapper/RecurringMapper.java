package tn.esprit.splitpay.recurring.mapper;

import org.springframework.stereotype.Component;
import tn.esprit.splitpay.recurring.dto.OccurrenceRequest;
import tn.esprit.splitpay.recurring.dto.RecurringOccurrenceResponse;
import tn.esprit.splitpay.recurring.dto.RecurringRequest;
import tn.esprit.splitpay.recurring.dto.RecurringResponse;
import tn.esprit.splitpay.recurring.entity.RecurringExpense;
import tn.esprit.splitpay.recurring.entity.RecurringOccurrence;

@Component
public class RecurringMapper {
    public RecurringExpense toEntity(RecurringRequest request) {
        RecurringExpense entity = new RecurringExpense();
        copyRequest(request, entity);
        entity.setActive(true);
        return entity;
    }

    public RecurringResponse toResponse(RecurringExpense entity) {
        return new RecurringResponse(
                entity.getId(),
                entity.getGroupId(),
                entity.getPayerId(),
                entity.getTitle(),
                entity.getDescription(),
                entity.getAmount(),
                entity.getCurrency(),
                entity.getSplitType(),
                entity.getFrequency(),
                entity.getNextDueDate(),
                entity.isActive(),
                entity.getCreatedAt()
        );
    }

    public void updateEntity(RecurringExpense entity, RecurringRequest request) {
        copyRequest(request, entity);
    }

    public RecurringOccurrence toOccurrenceEntity(OccurrenceRequest request) {
        RecurringOccurrence occurrence = new RecurringOccurrence();
        copyOccurrenceRequest(request, occurrence);
        return occurrence;
    }

    public void updateOccurrenceEntity(RecurringOccurrence occurrence, OccurrenceRequest request) {
        copyOccurrenceRequest(request, occurrence);
    }

    public RecurringOccurrenceResponse toOccurrenceResponse(RecurringOccurrence occurrence) {
        return new RecurringOccurrenceResponse(
                occurrence.getId(),
                occurrence.getRecurringExpenseId(),
                occurrence.getScheduledDate(),
                occurrence.getAmount(),
                occurrence.getStatus(),
                occurrence.getExpenseId(),
                occurrence.getObservations(),
                occurrence.getNotifiedAt(),
                occurrence.getTriggeredAt()
        );
    }

    private void copyRequest(RecurringRequest request, RecurringExpense entity) {
        entity.setGroupId(request.groupId());
        entity.setTitle(request.title().trim());
        entity.setDescription(request.description());
        entity.setAmount(request.amount());
        entity.setCurrency(request.currency() == null ? "TND" : request.currency());
        entity.setSplitType(request.splitType());
        entity.setFrequency(request.frequency());
        entity.setNextDueDate(request.nextDueDate());
    }

    private void copyOccurrenceRequest(OccurrenceRequest request, RecurringOccurrence occurrence) {
        occurrence.setScheduledDate(request.scheduledDate());
        occurrence.setAmount(request.amount());
        occurrence.setObservations(request.observations());
    }
}
