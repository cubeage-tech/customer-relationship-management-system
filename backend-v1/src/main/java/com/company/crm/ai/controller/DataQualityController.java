package com.company.crm.ai.controller;

import com.company.crm.ai.controller.AiController.DismissReq;
import com.company.crm.ai.perf.AiLatency;
import com.company.crm.ai.service.DataQualityService;
import com.company.crm.ai.service.DataQualityService.DataQuality;
import com.company.crm.ai.service.DuplicateDetectionService;
import com.company.crm.ai.service.DuplicateDetectionService.ContactPair;
import com.company.crm.common.response.Response;
import com.company.crm.customer.service.RecordMergeService;
import com.company.crm.customer.service.RecordMergeService.MergeReq;
import com.company.crm.customer.service.RecordMergeService.MergeRes;
import com.company.crm.user.entity.User;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** FR-AI-9.2–9.4: duplicate contact persons, records with wrong or missing data, and guided merging. */
@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
public class DataQualityController {

    private static final String DATA_QUALITY_ROLES = "hasAnyRole('ADMIN', 'SALES_MANAGER', 'SALES_EXECUTIVE')";
    /** Merging deletes a record, so it is for the roles that may archive customers. */
    private static final String MERGE_ROLES = "hasAnyRole('ADMIN', 'SALES_MANAGER')";

    private final DuplicateDetectionService duplicates;
    private final DataQualityService dataQuality;
    private final RecordMergeService merges;
    private final AiLatency latency;

    @GetMapping("/duplicates/contacts")
    @PreAuthorize(DATA_QUALITY_ROLES)
    @Operation(summary = "FR-AI-9.2: probable duplicate contact persons of the customers I can see, with a score and the reasons")
    public Response<List<ContactPair>> duplicateContacts(@AuthenticationPrincipal User currentUser) {
        return Response.ok(latency.time("duplicate_contacts", AiLatency.Kind.STATISTICAL, () -> duplicates.contacts(currentUser)));
    }

    @PostMapping("/duplicates/contacts/dismiss")
    @PreAuthorize(DATA_QUALITY_ROLES)
    @Operation(summary = "FR-AI-9.2: mark a suggested contact pair as not duplicates, so it isn't suggested again")
    public Response<Void> dismissContacts(@AuthenticationPrincipal User currentUser, @RequestBody DismissReq req) {
        duplicates.dismissContacts(currentUser, req.firstId(), req.secondId());
        return Response.ok("Marked as not duplicates", null);
    }

    @GetMapping("/data-quality")
    @PreAuthorize(DATA_QUALITY_ROLES)
    @Operation(summary = "FR-AI-9.3: customers, contacts and open leads I can see whose data looks incorrect or is incomplete")
    public Response<DataQuality> dataQuality(@AuthenticationPrincipal User currentUser, @RequestParam(required = false) String recordType,
                                             @RequestParam(required = false) String kind) {
        return Response.ok(latency.time("data_quality", AiLatency.Kind.STATISTICAL, () -> dataQuality.check(currentUser, recordType, kind)));
    }

    @GetMapping("/duplicates/customers/merge-preview")
    @PreAuthorize(MERGE_ROLES)
    @Operation(summary = "FR-AI-9.4: both customers side by side, and what would move to the one that is kept (changes nothing)")
    public Response<MergeRes> previewCustomers(@AuthenticationPrincipal User currentUser, @RequestParam Long keepId, @RequestParam Long mergeId) {
        return Response.ok(merges.previewCustomers(currentUser, keepId, mergeId));
    }

    @PostMapping("/duplicates/customers/merge")
    @PreAuthorize(MERGE_ROLES)
    @Operation(summary = "FR-AI-9.4: merge one customer into another — its records move, then it is deleted (can't be undone)")
    public Response<MergeRes> mergeCustomers(@AuthenticationPrincipal User currentUser, @RequestBody MergeReq req) {
        return Response.ok("Customers merged", merges.mergeCustomers(currentUser, req));
    }

    @GetMapping("/duplicates/contacts/merge-preview")
    @PreAuthorize(MERGE_ROLES)
    @Operation(summary = "FR-AI-9.4: both contact persons of a customer side by side (changes nothing)")
    public Response<MergeRes> previewContacts(@AuthenticationPrincipal User currentUser, @RequestParam Long keepId, @RequestParam Long mergeId) {
        return Response.ok(merges.previewContacts(currentUser, keepId, mergeId));
    }

    @PostMapping("/duplicates/contacts/merge")
    @PreAuthorize(MERGE_ROLES)
    @Operation(summary = "FR-AI-9.4: merge two contact persons of one customer (can't be undone)")
    public Response<MergeRes> mergeContacts(@AuthenticationPrincipal User currentUser, @RequestBody MergeReq req) {
        return Response.ok("Contacts merged", merges.mergeContacts(currentUser, req));
    }
}
