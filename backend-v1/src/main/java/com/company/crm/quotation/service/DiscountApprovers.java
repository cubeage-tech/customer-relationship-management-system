package com.company.crm.quotation.service;

import com.company.crm.common.enums.AccountStatus;
import com.company.crm.common.enums.RoleType;
import com.company.crm.quotation.entity.Quotation;
import com.company.crm.rolepermission.RolePermissionService;
import com.company.crm.user.entity.User;
import com.company.crm.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * BR-3: who may approve a discount — active admins, sales managers and finance approvers, unless the
 * tenant switched that permission off for their role (ROLE-8) — and whether an approval would be
 * someone approving their own quotation.
 */
@Component
@RequiredArgsConstructor
public class DiscountApprovers {

    /** Approver roles and the permission that lets each approve (the admin always can). */
    private static final Map<RoleType, Set<String>> APPROVERS = Map.of(
            RoleType.ADMIN, Set.of(),
            RoleType.SALES_MANAGER, Set.of("quotations.approve"),
            RoleType.FINANCE_APPROVER, Set.of("quotations.approveDiscount"));

    private final UserRepository userRepository;
    private final RolePermissionService rolePermissions;

    /** The tenant's active approvers. */
    public List<User> of(Long tenantId) {
        return userRepository.findByTenantId(tenantId).stream()
                .filter(u -> u.getStatus() == AccountStatus.ACTIVE)
                .filter(u -> APPROVERS.containsKey(u.getRole().getName()))
                .filter(u -> {
                    Set<String> needed = APPROVERS.get(u.getRole().getName());
                    return needed.isEmpty() || !rolePermissions.revoked(tenantId, u.getRole().getName()).containsAll(needed);
                })
                .toList();
    }

    /** The quotation's owner or its author. */
    static boolean isOwn(User user, Quotation quotation) {
        return (quotation.getOwner() != null && quotation.getOwner().getId().equals(user.getId()))
                || (quotation.getCreatedBy() != null && quotation.getCreatedBy().getId().equals(user.getId()));
    }
}
