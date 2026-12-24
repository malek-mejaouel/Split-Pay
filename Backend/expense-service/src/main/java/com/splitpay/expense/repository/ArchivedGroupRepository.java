package com.splitpay.expense.repository;

import com.splitpay.expense.domain.ArchivedGroup;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ArchivedGroupRepository extends JpaRepository<ArchivedGroup, UUID> {
}
