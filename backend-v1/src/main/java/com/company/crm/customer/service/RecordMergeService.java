package com.company.crm.customer.service;

import com.company.crm.common.audit.AuditAction;
import com.company.crm.common.audit.AuditService;
import com.company.crm.common.crypto.DataEncryption;
import com.company.crm.common.enums.CustomerStatus;
import com.company.crm.common.exception.ApiException;
import com.company.crm.common.scope.DataScope;
import com.company.crm.common.scope.DataScopeResolver;
import com.company.crm.customer.entity.Customer;
import com.company.crm.customer.entity.CustomerContact;
import com.company.crm.customer.repository.CustomerRepository;
import com.company.crm.user.entity.User;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * FR-AI-9.4: guided merge of two customers, or of two contact persons of one customer. The user
 * first sees both records side by side with what would move ({@link #previewCustomers}), chooses
 * which one to keep and which values to take from the other, then merges. Everything linked to the
 * other record — deals, quotations, tickets, messages, meetings, documents and so on — moves to the
 * kept one, blank fields are filled from the other, and the other record is deleted. It happens in
 * one transaction, is audited, and the deleted record's own values are kept encrypted in
 * record_merges. It can't be undone.
 *
 * <p>A "no" to being contacted or to AI use given on either record holds for the merged one.
 */
@Service
@RequiredArgsConstructor
public class RecordMergeService {

    /** Tables whose customer_id simply moves. RecordMergeIntegrationTest compares this with the database's foreign keys. */
    static final Map<String, String> MOVED = new LinkedHashMap<>();
    /** Linked tables with their own rules below: one row per customer, or a differently named column. */
    static final Set<String> SPECIAL = Set.of("campaign_recipients", "promotion_redemptions", "leads", "record_merges");

    static {
        MOVED.put("opportunities", "deals");
        MOVED.put("quotations", "quotations");
        MOVED.put("service_tickets", "service requests");
        MOVED.put("communication_logs", "messages and calls");
        MOVED.put("meetings", "meetings");
        MOVED.put("follow_up_tasks", "follow-up tasks");
        MOVED.put("sales_activities", "sales activities");
        MOVED.put("customer_documents", "documents");
        MOVED.put("customer_assets", "assets");
        MOVED.put("customer_contacts", "contact persons");
    }

    private static final ObjectMapper JSON = new ObjectMapper();

    /** A field the user can choose; {@code text} is how it is shown. */
    private record Field<T>(String key, String label, Function<T, String> text, BiConsumer<T, T> copy) {}

    private static final List<Field<Customer>> CUSTOMER_FIELDS = List.of(
            new Field<>("companyName", "Company name", Customer::getCompanyName, (to, from) -> to.setCompanyName(from.getCompanyName())),
            new Field<>("industry", "Industry", Customer::getIndustry, (to, from) -> to.setIndustry(from.getIndustry())),
            new Field<>("email", "Email", Customer::getEmail, (to, from) -> to.setEmail(from.getEmail())),
            new Field<>("phone", "Phone", Customer::getPhone, (to, from) -> to.setPhone(from.getPhone())),
            new Field<>("website", "Website", Customer::getWebsite, (to, from) -> to.setWebsite(from.getWebsite())),
            new Field<>("address", "Address", Customer::getAddress, (to, from) -> to.setAddress(from.getAddress())),
            new Field<>("owner", "Owner", c -> c.getOwner() == null ? null : c.getOwner().getFullName(), (to, from) -> to.setOwner(from.getOwner())),
            new Field<>("erpCode", "ERP code", Customer::getErpCode, (to, from) -> to.setErpCode(from.getErpCode())));

    private static final List<Field<CustomerContact>> CONTACT_FIELDS = List.of(
            new Field<>("name", "Name", CustomerContact::getName, (to, from) -> to.setName(from.getName())),
            new Field<>("designation", "Designation", CustomerContact::getDesignation, (to, from) -> to.setDesignation(from.getDesignation())),
            new Field<>("email", "Email", CustomerContact::getEmail, (to, from) -> to.setEmail(from.getEmail())),
            new Field<>("phone", "Phone", CustomerContact::getPhone, (to, from) -> to.setPhone(from.getPhone())));

    public record MergeReq(Long keepId, Long mergeId, List<String> takeFromOther) {}

    /** {@code filled}: the kept record has nothing here, so the other's value is used. */
    public record FieldChoice(String field, String label, String kept, String other, boolean same, boolean filled) {}

    public record Moved(String what, long count) {}

    /** {@code mergedId} is the record that would be (or was) deleted. */
    public record MergeRes(String recordType, Long keptId, String keptName, Long mergedId, String mergedName, Long customerId,
                           List<FieldChoice> fields, List<Moved> moves, List<String> notes) {}

    private final CustomerRepository customerRepository;
    private final DataScopeResolver scopes;
    private final AuditService auditService;
    private final JdbcTemplate jdbc;

    @PersistenceContext
    private EntityManager em;

    // ==================== customers ====================

    @Transactional(readOnly = true)
    public MergeRes previewCustomers(User user, Long keepId, Long mergeId) {
        Long tenantId = tenant(user);
        requireTwo(keepId, mergeId);
        Customer keep = customer(user, tenantId, keepId);
        Customer other = customer(user, tenantId, mergeId);
        return new MergeRes("customer", keepId, keep.getCompanyName(), mergeId, other.getCompanyName(), keepId, choices(CUSTOMER_FIELDS, keep, other),
                count(tenantId, mergeId), customerNotes(keep, other));
    }

    @Transactional
    public MergeRes mergeCustomers(User user, MergeReq req) {
        Long tenantId = tenant(user);
        requireTwo(req.keepId(), req.mergeId());
        // Both rows locked, always in the same order, so nothing is linked to the other one meanwhile.
        jdbc.queryForList("SELECT id FROM customers WHERE tenant_id = ? AND id IN (?, ?) ORDER BY id FOR UPDATE", tenantId, req.keepId(), req.mergeId());
        Customer keep = customer(user, tenantId, req.keepId());
        Customer other = customer(user, tenantId, req.mergeId());
        Long keepId = keep.getId();
        Long otherId = other.getId();
        if (jdbc.queryForObject("SELECT count(*) FROM data_requests WHERE tenant_id = ? AND subject_type = 'customer' AND subject_id IN (?, ?) "
                + "AND status NOT IN ('completed', 'rejected')", Integer.class, tenantId, keepId, otherId) > 0) {
            throw ApiException.conflict("One of these customers has an open data-protection request — finish it before merging");
        }
        Set<String> take = chosen(CUSTOMER_FIELDS, req.takeFromOther());
        List<FieldChoice> fields = choices(CUSTOMER_FIELDS, keep, other);
        List<String> notes = customerNotes(keep, other);
        List<Moved> moves = count(tenantId, otherId);
        String mergedName = other.getCompanyName();
        String snapshot = snapshot(CUSTOMER_FIELDS, other, other.getNotes());

        String keptEmail = keep.getEmail();
        String keptPhone = keep.getPhone();
        combineConsent(keep, other, take.contains("phone"));
        apply(CUSTOMER_FIELDS, keep, other, take);
        keep.setNotes(joined(keep.getNotes(), other.getNotes(), mergedName));
        if (other.getStatus() == CustomerStatus.ACTIVE) {
            keep.setStatus(CustomerStatus.ACTIVE);
        }
        String spareEmail = spare(keep.getEmail(), keptEmail, other.getEmail(), DataEncryption.get()::emailIndex);
        String sparePhone = spare(keep.getPhone(), keptPhone, other.getPhone(), DataEncryption.get()::phoneIndex);

        jdbc.update("UPDATE customers SET erp_code = NULL WHERE id = ?", otherId); // unique per company
        customerRepository.saveAndFlush(keep);
        em.clear(); // from here on in SQL; nothing stale may be written back
        jdbc.update("UPDATE customers k SET created_at = LEAST(k.created_at, o.created_at) FROM customers o WHERE k.id = ? AND o.id = ?", keepId, otherId);

        for (String table : MOVED.keySet()) {
            jdbc.update("UPDATE " + table + " SET customer_id = ? WHERE customer_id = ?", keepId, otherId);
        }
        jdbc.update("UPDATE leads SET converted_customer_id = ? WHERE converted_customer_id = ?", keepId, otherId);
        // One per customer: where both have a row, the second is kept and marked (its links were already sent out).
        jdbc.update("UPDATE campaign_recipients o SET from_merge = TRUE, status = CASE WHEN o.status = 'queued' THEN 'skipped' ELSE o.status END "
                + "WHERE o.customer_id = ? AND EXISTS (SELECT 1 FROM campaign_recipients k WHERE k.customer_id = ? AND k.campaign_id = o.campaign_id)", otherId, keepId);
        jdbc.update("UPDATE campaign_recipients SET customer_id = ? WHERE customer_id = ?", keepId, otherId);
        jdbc.update("UPDATE promotion_redemptions o SET from_merge = TRUE WHERE o.customer_id = ? "
                + "AND EXISTS (SELECT 1 FROM promotion_redemptions k WHERE k.customer_id = ? AND k.promotion_id = o.promotion_id)", otherId, keepId);
        jdbc.update("UPDATE promotion_redemptions SET customer_id = ? WHERE customer_id = ?", keepId, otherId);
        moveLooseLinks(tenantId, keepId, otherId);
        addSpareContact(keepId, mergedName, spareEmail, sparePhone);

        jdbc.update("UPDATE record_merges SET customer_id = ? WHERE customer_id = ?", keepId, otherId); // what had been merged into it earlier
        jdbc.update("DELETE FROM customers WHERE id = ? AND tenant_id = ?", otherId, tenantId);
        return finish(user, tenantId, "customer", keepId, keepId, otherId, mergedName, snapshot, take, fields, moves, notes);
    }

    /** Links by type and id, without a foreign key. */
    private void moveLooseLinks(Long tenantId, Long keepId, Long otherId) {
        // Industry details: the kept customer's values win, the other's fill the gaps.
        jdbc.update("UPDATE custom_field_values k SET field_values = o.field_values || jsonb_strip_nulls(k.field_values) FROM custom_field_values o "
                + "WHERE k.tenant_id = ? AND o.tenant_id = k.tenant_id AND k.entity_type = 'customer' AND o.entity_type = 'customer' "
                + "AND k.record_id = ? AND o.record_id = ?", tenantId, keepId, otherId);
        jdbc.update("DELETE FROM custom_field_values WHERE tenant_id = ? AND entity_type = 'customer' AND record_id = ? AND EXISTS "
                + "(SELECT 1 FROM custom_field_values k WHERE k.tenant_id = ? AND k.entity_type = 'customer' AND k.record_id = ?)", tenantId, otherId, tenantId, keepId);
        jdbc.update("UPDATE custom_field_values SET record_id = ? WHERE tenant_id = ? AND entity_type = 'customer' AND record_id = ?", keepId, tenantId, otherId);
        jdbc.update("UPDATE data_requests SET subject_id = ? WHERE tenant_id = ? AND subject_type = 'customer' AND subject_id = ?", keepId, tenantId, otherId);
        jdbc.update("UPDATE notifications SET entity_id = ? WHERE tenant_id = ? AND entity_type = 'customer' AND entity_id = ?", keepId, tenantId, otherId);
        jdbc.update("UPDATE notification_deliveries SET recipient_id = ? WHERE tenant_id = ? AND recipient_type = 'customer' AND recipient_id = ?",
                keepId, tenantId, otherId);
        moveDismissals(tenantId, "customer", keepId, otherId);
    }

    /** "Not a duplicate of X" said about the merged record holds for the kept one. */
    private void moveDismissals(Long tenantId, String type, Long keepId, Long otherId) {
        jdbc.update("INSERT INTO duplicate_dismissals (tenant_id, record_type, first_id, second_id, dismissed_by, created_at) "
                + "SELECT tenant_id, record_type, LEAST(x, ?), GREATEST(x, ?), dismissed_by, created_at FROM (SELECT d.*, CASE WHEN first_id = ? "
                + "THEN second_id ELSE first_id END AS x FROM duplicate_dismissals d WHERE tenant_id = ? AND record_type = ? AND ? IN (first_id, second_id)) s "
                + "WHERE x <> ? ON CONFLICT DO NOTHING", keepId, keepId, otherId, tenantId, type, otherId, keepId);
        jdbc.update("DELETE FROM duplicate_dismissals WHERE tenant_id = ? AND record_type = ? AND ? IN (first_id, second_id)", tenantId, type, otherId);
    }

    /** The email or phone that lost stays as a contact person, so messages from it are still recognised. */
    private void addSpareContact(Long keepId, String name, String email, String phone) {
        DataEncryption enc = DataEncryption.get();
        String e = known(keepId, "email_hash", enc.emailIndex(email)) ? null : email;
        String p = known(keepId, "phone_hash", enc.phoneIndex(phone)) ? null : phone;
        if (e == null && p == null) {
            return;
        }
        CustomerContact contact = new CustomerContact();
        contact.setCustomer(em.getReference(Customer.class, keepId));
        contact.setName(name);
        contact.setDesignation("Other contact details (from a merged record)");
        contact.setEmail(e);
        contact.setPhone(p);
        em.persist(contact);
        em.flush();
    }

    private boolean known(Long customerId, String column, String hash) {
        return hash != null && jdbc.queryForObject("SELECT count(*) FROM customer_contacts WHERE customer_id = ? AND " + column + " = ?",
                Integer.class, customerId, hash) > 0;
    }

    /** Of the two old values, the one that isn't the final one; null if there is none or it is the same address or number. */
    private static String spare(String chosen, String kept, String other, Function<String, String> index) {
        for (String value : new String[]{kept, other}) {
            if (value != null && !value.isBlank() && !value.equals(chosen)
                    && (index.apply(value) == null || !Objects.equals(index.apply(value), index.apply(chosen)))) {
                return value;
            }
        }
        return null;
    }

    /** SEC-6 / NOT-7: a refusal on either record holds; WhatsApp consent belongs to the phone number that stays. */
    private static void combineConsent(Customer keep, Customer other, boolean phoneFromOther) {
        boolean changed = false;
        if (other.isMarketingOptOut() && !keep.isMarketingOptOut()) {
            keep.setMarketingOptOut(true);
            keep.setMarketingOptOutAt(other.getMarketingOptOutAt());
            changed = true;
        }
        if (other.isSmsOptOut() && !keep.isSmsOptOut()) {
            keep.setSmsOptOut(true);
            keep.setSmsOptOutAt(other.getSmsOptOutAt());
            changed = true;
        }
        DataEncryption enc = DataEncryption.get();
        boolean samePhone = enc.phoneIndex(keep.getPhone()) != null && Objects.equals(enc.phoneIndex(keep.getPhone()), enc.phoneIndex(other.getPhone()));
        boolean usesOthers = phoneFromOther || keep.getPhone() == null || keep.getPhone().isBlank();
        boolean optIn;
        if (samePhone) { // one yes is enough, unless the other record shows the customer decided otherwise
            optIn = (keep.isWhatsappOptIn() && (other.isWhatsappOptIn() || other.getConsentUpdatedAt() == null))
                    || (other.isWhatsappOptIn() && keep.getConsentUpdatedAt() == null);
        } else {
            optIn = usesOthers ? other.isWhatsappOptIn() : keep.isWhatsappOptIn();
        }
        if (optIn != keep.isWhatsappOptIn()) {
            keep.setWhatsappOptIn(optIn);
            keep.setWhatsappOptInAt(optIn ? other.getWhatsappOptInAt() : null);
            changed = true;
        }
        if (changed) {
            keep.setConsentUpdatedAt(LocalDateTime.now());
            keep.setConsentSource("merge");
        }
        keep.setAiExcluded(keep.isAiExcluded() || other.isAiExcluded());
    }

    private static List<String> customerNotes(Customer keep, Customer other) {
        List<String> notes = new ArrayList<>();
        if (keep.isMarketingOptOut() != other.isMarketingOptOut()) {
            notes.add("One of them unsubscribed from marketing — the merged customer stays unsubscribed.");
        }
        if (keep.isSmsOptOut() != other.isSmsOptOut()) {
            notes.add("One of them asked not to get SMS — the merged customer won't get SMS.");
        }
        if (keep.isWhatsappOptIn() != other.isWhatsappOptIn()) {
            notes.add("WhatsApp consent belongs to a phone number — check it after merging.");
        }
        if (keep.isAiExcluded() != other.isAiExcluded()) {
            notes.add("One of them is excluded from AI — the merged customer stays excluded.");
        }
        if (keep.getErpCode() != null && other.getErpCode() != null) {
            notes.add("They have different ERP codes. Only the chosen one stays; merge them in the ERP too, or its next sync creates the other one again.");
        }
        if (keep.getStatus() != other.getStatus()) {
            notes.add("One of them is archived — the merged customer will be active.");
        }
        notes.add("An email or phone number that isn't chosen is kept as an extra contact person. Notes are joined.");
        return notes;
    }

    private List<Moved> count(Long tenantId, Long otherId) {
        List<Moved> moves = new ArrayList<>();
        MOVED.forEach((table, label) -> add(moves, label, "SELECT count(*) FROM " + table + " WHERE customer_id = ?", otherId));
        add(moves, "original leads", "SELECT count(*) FROM leads WHERE converted_customer_id = ?", otherId);
        add(moves, "campaign messages", "SELECT count(*) FROM campaign_recipients WHERE customer_id = ?", otherId);
        add(moves, "used offers", "SELECT count(*) FROM promotion_redemptions WHERE customer_id = ?", otherId);
        return moves;
    }

    private void add(List<Moved> moves, String label, String sql, Long id) {
        long n = jdbc.queryForObject(sql, Long.class, id);
        if (n > 0) {
            moves.add(new Moved(label, n));
        }
    }

    // ==================== contact persons ====================

    @Transactional(readOnly = true)
    public MergeRes previewContacts(User user, Long keepId, Long mergeId) {
        requireTwo(keepId, mergeId);
        CustomerContact keep = contact(user, keepId);
        CustomerContact other = contact(user, mergeId);
        requireSameCustomer(keep, other);
        return new MergeRes("contact", keepId, keep.getName(), mergeId, other.getName(), keep.getCustomer().getId(), choices(CONTACT_FIELDS, keep, other),
                List.of(), contactNotes(keep, other));
    }

    @Transactional
    public MergeRes mergeContacts(User user, MergeReq req) {
        requireTwo(req.keepId(), req.mergeId());
        jdbc.queryForList("SELECT id FROM customer_contacts WHERE id IN (?, ?) ORDER BY id FOR UPDATE", req.keepId(), req.mergeId());
        CustomerContact keep = contact(user, req.keepId());
        CustomerContact other = contact(user, req.mergeId());
        requireSameCustomer(keep, other);
        Long tenantId = tenant(user);
        Long customerId = keep.getCustomer().getId();
        Set<String> take = chosen(CONTACT_FIELDS, req.takeFromOther());
        List<FieldChoice> fields = choices(CONTACT_FIELDS, keep, other);
        List<String> notes = contactNotes(keep, other);
        String mergedName = other.getName();
        String snapshot = snapshot(CONTACT_FIELDS, other, null);
        apply(CONTACT_FIELDS, keep, other, take);
        em.flush();
        em.clear();
        moveDismissals(tenantId, "contact", req.keepId(), req.mergeId());
        jdbc.update("DELETE FROM customer_contacts WHERE id = ?", req.mergeId());
        return finish(user, tenantId, "contact", customerId, req.keepId(), req.mergeId(), mergedName, snapshot, take, fields, List.of(), notes);
    }

    private static List<String> contactNotes(CustomerContact keep, CustomerContact other) {
        boolean losesAddress = (differ(keep.getEmail(), other.getEmail())) || (differ(keep.getPhone(), other.getPhone()));
        return losesAddress ? List.of("The email or phone number that isn't chosen is removed, and messages from it are no longer matched to this customer. "
                + "If it is still in use, mark the pair as not duplicates instead.") : List.of();
    }

    private static boolean differ(String a, String b) {
        return a != null && !a.isBlank() && b != null && !b.isBlank() && !a.trim().equalsIgnoreCase(b.trim());
    }

    private static void requireSameCustomer(CustomerContact a, CustomerContact b) {
        if (!a.getCustomer().getId().equals(b.getCustomer().getId())) {
            throw ApiException.badRequest("These contact persons belong to different customers. If it is one company, merge the customers first");
        }
    }

    // ==================== shared ====================

    private MergeRes finish(User user, Long tenantId, String type, Long customerId, Long keptId, Long mergedId, String mergedName, String snapshot,
                            Set<String> taken, List<FieldChoice> fields, List<Moved> moves, List<String> notes) {
        String moved = moves.isEmpty() ? null : moves.stream().map(m -> m.count() + " " + m.what()).collect(java.util.stream.Collectors.joining(", "));
        jdbc.update("INSERT INTO record_merges (tenant_id, record_type, customer_id, kept_id, merged_id, merged_data, moved, merged_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                tenantId, type, customerId, keptId, mergedId, DataEncryption.get().encrypt(snapshot), moved, user.getId());
        // No names here: the audit log outlives an erasure request.
        auditService.record(user, "customer".equals(type) ? AuditAction.CUSTOMERS_MERGED : AuditAction.CONTACTS_MERGED, "customer", customerId,
                type + " #" + mergedId + " merged into #" + keptId + (taken.isEmpty() ? "" : "; taken from it: " + String.join(", ", taken))
                        + (moved == null ? "" : "; moved " + moved));
        String keptName = jdbc.queryForObject("customer".equals(type) ? "SELECT company_name FROM customers WHERE id = ?"
                : "SELECT name FROM customer_contacts WHERE id = ?", String.class, keptId);
        return new MergeRes(type, keptId, keptName, mergedId, mergedName, customerId, fields, moves, notes);
    }

    private static <T> List<FieldChoice> choices(List<Field<T>> fields, T keep, T other) {
        return fields.stream().map(f -> {
            String a = blankToNull(f.text().apply(keep));
            String b = blankToNull(f.text().apply(other));
            return new FieldChoice(f.key(), f.label(), a, b, Objects.equals(a, b), a == null && b != null);
        }).toList();
    }

    private static <T> Set<String> chosen(List<Field<T>> fields, List<String> requested) {
        Set<String> take = new java.util.LinkedHashSet<>(requested == null ? List.of() : requested);
        if (!fields.stream().map(Field::key).collect(java.util.stream.Collectors.toSet()).containsAll(take)) {
            throw ApiException.badRequest("takeFromOther may contain: " + fields.stream().map(Field::key).collect(java.util.stream.Collectors.joining(", ")));
        }
        return take;
    }

    /** The chosen values, and the other's wherever the kept record has none; a blank never replaces a value. */
    private static <T> void apply(List<Field<T>> fields, T keep, T other, Set<String> take) {
        for (Field<T> f : fields) {
            if (blankToNull(f.text().apply(other)) != null && (take.contains(f.key()) || blankToNull(f.text().apply(keep)) == null)) {
                f.copy().accept(keep, other);
            }
        }
    }

    private static <T> String snapshot(List<Field<T>> fields, T record, String notes) {
        Map<String, String> values = new LinkedHashMap<>();
        fields.forEach(f -> {
            String v = blankToNull(f.text().apply(record));
            if (v != null) {
                values.put(f.key(), v);
            }
        });
        if (blankToNull(notes) != null) {
            values.put("notes", notes);
        }
        try {
            return JSON.writeValueAsString(values);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not keep the merged record's values", e);
        }
    }

    /** The deleted record's values as stored by a merge; empty once erased. */
    public static Map<String, String> mergedValues(String stored) {
        if (stored == null) {
            return Map.of();
        }
        try {
            return JSON.readValue(DataEncryption.get().decrypt(stored), new TypeReference<LinkedHashMap<String, String>>() {});
        } catch (JsonProcessingException e) {
            return Map.of();
        }
    }

    static String mergedName(String stored) {
        Map<String, String> values = mergedValues(stored);
        return values.getOrDefault("companyName", values.get("name"));
    }

    private static String joined(String a, String b, String otherName) {
        if (blankToNull(b) == null || Objects.equals(a, b)) {
            return a;
        }
        return blankToNull(a) == null ? b : a + "\n\n— From the merged record \"" + otherName + "\" —\n" + b;
    }

    private static String blankToNull(String v) {
        return v == null || v.isBlank() ? null : v;
    }

    private static void requireTwo(Long keepId, Long mergeId) {
        if (keepId == null || mergeId == null || keepId.equals(mergeId)) {
            throw ApiException.badRequest("Give two different records: the one to keep and the one to merge into it");
        }
    }

    private Customer customer(User user, Long tenantId, Long id) {
        DataScope scope = scopes.resolve(user);
        Customer c = customerRepository.findById(id).filter(x -> x.getTenant().getId().equals(tenantId))
                .filter(x -> scope.allows(x.getOwner() == null ? null : x.getOwner().getId()))
                .orElseThrow(() -> ApiException.notFound("Customer not found"));
        if (c.getErasedAt() != null) {
            throw ApiException.badRequest("A customer whose personal data was erased can't be merged");
        }
        return c;
    }

    private CustomerContact contact(User user, Long id) {
        CustomerContact c = em.find(CustomerContact.class, id);
        if (c == null) {
            throw ApiException.notFound("Contact not found");
        }
        customer(user, tenant(user), c.getCustomer().getId()); // the customer's own access rules
        return c;
    }

    private static Long tenant(User user) {
        if (user.getTenant() == null) {
            throw ApiException.forbidden("Only tenant users can merge records");
        }
        return user.getTenant().getId();
    }
}
