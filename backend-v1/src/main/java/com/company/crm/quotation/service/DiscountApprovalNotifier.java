package com.company.crm.quotation.service;

import com.company.crm.notification.service.StaffNotifier;
import com.company.crm.notification.settings.NotificationEvent;
import com.company.crm.quotation.entity.Quotation;
import com.company.crm.quotation.event.DiscountApprovalRequestedEvent;
import com.company.crm.quotation.repository.QuotationRepository;
import com.company.crm.tenant.service.TenantSettingsService;
import com.company.crm.user.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;

/**
 * NOT-5: when a quotation's discount goes above the tenant's threshold, the people who can approve
 * it ({@link DiscountApprovers}) are told, in-app and/or by email as the tenant chose (NOT-6).
 */
@Service
@RequiredArgsConstructor
public class DiscountApprovalNotifier {

    private final QuotationRepository quotationRepository;
    private final DiscountApprovers discountApprovers;
    private final TenantSettingsService tenantSettings;
    private final StaffNotifier staffNotifier;

    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onDiscountApprovalRequested(DiscountApprovalRequestedEvent event) {
        Quotation q = quotationRepository.findByIdAndTenantId(event.quotationId(), event.tenantId()).orElse(null);
        if (q == null) {
            return;
        }
        List<User> approvers = discountApprovers.of(event.tenantId()).stream()
                .filter(u -> !u.getId().equals(event.requestedById()))
                .toList();
        if (approvers.isEmpty()) {
            return;
        }
        String requester = q.getOwner() != null ? q.getOwner().getFullName() : q.getCreatedBy() != null ? q.getCreatedBy().getFullName() : null;
        String body = String.format("%s · discount up to %s%% (approval above %s%%) · total Rs %,.2f%s",
                q.getCustomer().getCompanyName(), q.getMaxDiscountPercent().stripTrailingZeros().toPlainString(),
                tenantSettings.discountApprovalThreshold(event.tenantId()).stripTrailingZeros().toPlainString(), q.getGrandTotal(),
                requester != null ? " · by " + requester : "");
        staffNotifier.notify(event.tenantId(), NotificationEvent.DISCOUNT_APPROVAL_REQUESTED, approvers,
                "Discount approval needed: " + q.getQuotationNumber(), body, "quotation", q.getId(), event.requestedById(),
                "/quotations/" + q.getId());
    }
}
