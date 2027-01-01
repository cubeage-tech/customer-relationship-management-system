package com.company.crm.quotation.repository;

import com.company.crm.common.enums.QuotationStatus;
import com.company.crm.quotation.entity.Quotation;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface QuotationRepository extends JpaRepository<Quotation, Long> {

    /** Tenant-scoped lookup: a record from another tenant is indistinguishable from a missing one. */
    Optional<Quotation> findByIdAndTenantId(Long id, Long tenantId);

    List<Quotation> findByTenantId(Long tenantId);

    List<Quotation> findByTenantIdAndOwnerId(Long tenantId, Long ownerId);

    List<Quotation> findByTenantIdAndOwnerIdIn(Long tenantId, Collection<Long> ownerIds);

    /** FR-1.3: a customer's quotations in one status (APPROVED = purchases). */
    List<Quotation> findByTenantIdAndCustomerIdAndStatus(Long tenantId, Long customerId, QuotationStatus status);

    /** Locks the row, so an edit, a send and the customer's answer can't overwrite one another. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select q from Quotation q where q.id = :id and q.tenant.id = :tenantId")
    Optional<Quotation> findForUpdate(@Param("id") Long id, @Param("tenantId") Long tenantId);

    /** FR-4.5: the quotation behind a customer view link, locked likewise (opening it records the view). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select q from Quotation q where q.viewToken = :viewToken")
    Optional<Quotation> findByViewTokenForUpdate(@Param("viewToken") String viewToken);

    /** FR-4.1: held until the transaction ends, so a tenant's quotations are numbered one at a time. */
    @Query(value = "SELECT 1 FROM (SELECT pg_advisory_xact_lock(hashtext('quotation_number'), CAST(:tenantId AS integer))) AS locked", nativeQuery = true)
    Integer lockNumbering(@Param("tenantId") Long tenantId);

    /** FR-4.1: the highest number used so far (0 for the first quotation). */
    @Query(value = "SELECT COALESCE(MAX(CAST(SUBSTRING(quotation_number FROM 5) AS bigint)), 0) FROM quotations"
            + " WHERE tenant_id = :tenantId AND quotation_number ~ '^QTN-[0-9]{1,15}$'", nativeQuery = true)
    long lastNumber(@Param("tenantId") Long tenantId);

    /** FR-4.5: moves sent-but-unanswered quotations past their valid-until date to EXPIRED. */
    @Modifying
    @Query("update Quotation q set q.status = :expired, q.updatedAt = :now"
            + " where q.status in :open and q.validUntil < :today")
    int expireOverdue(@Param("expired") QuotationStatus expired,
                      @Param("open") Collection<QuotationStatus> open,
                      @Param("today") LocalDate today,
                      @Param("now") LocalDateTime now);
}
