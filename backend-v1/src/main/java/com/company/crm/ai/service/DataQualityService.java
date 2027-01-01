package com.company.crm.ai.service;

import com.company.crm.common.crypto.DataEncryption;
import com.company.crm.common.exception.ApiException;
import com.company.crm.common.scope.DataScope;
import com.company.crm.common.scope.DataScopeResolver;
import com.company.crm.communication.service.PhoneNumbers;
import com.company.crm.user.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * FR-AI-9.3: stored customers, contact persons and open leads whose data looks wrong (an email,
 * phone number or website that can't be real, a placeholder such as "test") or is incomplete (no way
 * to reach them, no owner). Checks on entry catch new mistakes; this finds what is already there —
 * imported, synced or entered before the checks. Worked out inside the CRM from fixed rules. A user
 * sees only records they can open.
 */
@Service
@RequiredArgsConstructor
public class DataQualityService {

    public static final String INCORRECT = "incorrect";
    public static final String INCOMPLETE = "incomplete";
    private static final int MAX_ITEMS = 200;

    private static final Pattern EMAIL = Pattern.compile("[^\\s@<>,;]+@([a-z0-9-]+\\.)+[a-z]{2,}", Pattern.CASE_INSENSITIVE);
    private static final Pattern WEBSITE = Pattern.compile("(https?://)?([\\p{L}\\p{N}-]+\\.)+\\p{L}{2,}(:\\d+)?([/?#]\\S*)?", Pattern.CASE_INSENSITIVE);
    private static final Set<String> FAKE_DOMAINS = Set.of("example.com", "example.org", "example.net", "test.com", "email.com", "domain.com", "abc.com", "xyz.com");
    private static final Set<String> FAKE_NAMES = Set.of("test", "testing", "tests", "demo", "sample", "dummy", "abc", "abcd", "xyz", "asdf", "qwerty", "na", "none",
            "nil", "null", "unknown", "tbd", "temp", "noname", "customer", "company", "lead", "contact", "name");

    /** {@code recordType}: customer | contact | lead; {@code customerId}: whose contact it is. */
    public record Issue(String recordType, Long recordId, String recordName, Long customerId, String ownerName, String kind, String field,
                        String value, String problem) {}

    /** {@code items} is limited; the counts are complete. */
    public record DataQuality(int recordsChecked, int recordsWithIssues, int incorrect, int incomplete, List<Issue> items, boolean truncated) {}

    private record Rec(String type, Long id, String name, Long customerId, Long ownerId, String ownerName, String email, String phone, String website) {}

    private final JdbcTemplate jdbc;
    private final DataScopeResolver scopes;
    private final PhoneNumbers phoneNumbers;

    @Transactional(readOnly = true)
    public DataQuality check(User user, String recordType, String kind) {
        if (user.getTenant() == null) {
            throw ApiException.forbidden("Only tenant users can check data quality");
        }
        if (recordType != null && !Set.of("customer", "contact", "lead").contains(recordType)) {
            throw ApiException.badRequest("recordType must be customer, contact or lead");
        }
        if (kind != null && !Set.of(INCORRECT, INCOMPLETE).contains(kind)) {
            throw ApiException.badRequest("kind must be incorrect or incomplete");
        }
        Long tenantId = user.getTenant().getId();
        DataScope scope = scopes.resolve(user);
        List<Rec> records = new ArrayList<>();
        if (recordType == null || recordType.equals("customer")) {
            records.addAll(load("SELECT 'customer', c.id, c.company_name, c.id, c.owner_id, u.full_name, c.email, c.phone, c.website FROM customers c "
                    + "LEFT JOIN users u ON u.id = c.owner_id WHERE c.tenant_id = ? AND c.status = 'active' AND c.erased_at IS NULL", tenantId, scope));
        }
        if (recordType == null || recordType.equals("contact")) {
            records.addAll(load("SELECT 'contact', cc.id, cc.name, c.id, c.owner_id, u.full_name, cc.email, cc.phone, NULL FROM customer_contacts cc "
                    + "JOIN customers c ON c.id = cc.customer_id LEFT JOIN users u ON u.id = c.owner_id "
                    + "WHERE c.tenant_id = ? AND c.status = 'active' AND c.erased_at IS NULL", tenantId, scope));
        }
        if (recordType == null || recordType.equals("lead")) {
            records.addAll(load("SELECT 'lead', l.id, l.lead_name, NULL, l.owner_id, u.full_name, l.contact_email, l.contact_phone, NULL FROM leads l "
                    + "LEFT JOIN users u ON u.id = l.owner_id WHERE l.tenant_id = ? AND l.converted_customer_id IS NULL AND l.stage <> 'converted' "
                    + "AND l.erased_at IS NULL", tenantId, scope));
        }
        List<Issue> all = new ArrayList<>();
        int affected = 0;
        for (Rec r : records) {
            List<Issue> found = issues(r).stream().filter(i -> kind == null || i.kind().equals(kind)).toList();
            affected += found.isEmpty() ? 0 : 1;
            all.addAll(found);
        }
        int incorrect = (int) all.stream().filter(i -> i.kind().equals(INCORRECT)).count();
        List<Issue> shown = all.stream().sorted(Comparator.comparing((Issue i) -> i.kind().equals(INCORRECT) ? 0 : 1)).limit(MAX_ITEMS).toList();
        return new DataQuality(records.size(), affected, incorrect, all.size() - incorrect, shown, all.size() > shown.size());
    }

    private List<Rec> load(String sql, Long tenantId, DataScope scope) {
        return jdbc.query(sql, (rs, i) -> new Rec(rs.getString(1), rs.getLong(2), rs.getString(3), (Long) rs.getObject(4), (Long) rs.getObject(5),
                rs.getString(6), decrypt(rs.getString(7)), decrypt(rs.getString(8)), rs.getString(9)), tenantId)
                .stream().filter(r -> scope.allows(r.ownerId())).toList();
    }

    private List<Issue> issues(Rec r) {
        List<Issue> out = new ArrayList<>();
        if (placeholderName(r.name())) {
            out.add(issue(r, INCORRECT, "name", r.name(), "The name looks like a placeholder"));
        }
        String email = trim(r.email());
        if (email != null) {
            if (!EMAIL.matcher(email).matches() || email.contains("..")) {
                out.add(issue(r, INCORRECT, "email", email, "Not a valid email address"));
            } else if (FAKE_DOMAINS.contains(email.substring(email.indexOf('@') + 1).toLowerCase(Locale.ROOT))) {
                out.add(issue(r, INCORRECT, "email", email, "The email address looks like a placeholder"));
            }
        }
        String phone = trim(r.phone());
        if (phone != null) {
            String digits = phone.replaceAll("\\D", "");
            if (!phoneNumbers.isValid(phone)) {
                out.add(issue(r, INCORRECT, "phone", phone, "Not a valid phone number"));
            } else if (digits.substring(Math.max(0, digits.length() - 10)).chars().distinct().count() == 1 || digits.endsWith("1234567890")) {
                out.add(issue(r, INCORRECT, "phone", phone, "The phone number looks like a placeholder"));
            }
        }
        String website = trim(r.website());
        if (website != null && !WEBSITE.matcher(website).matches()) {
            out.add(issue(r, INCORRECT, "website", website, "Not a valid website address"));
        }
        if (email == null && phone == null) {
            out.add(issue(r, INCOMPLETE, "contact", null, "No email address and no phone number"));
        }
        if (r.ownerId() == null && !r.type().equals("contact")) {
            out.add(issue(r, INCOMPLETE, "owner", null, "Nobody is responsible for it"));
        }
        return out;
    }

    private static Issue issue(Rec r, String kind, String field, String value, String problem) {
        return new Issue(r.type(), r.id(), r.name(), r.customerId(), r.ownerName(), kind, field, value, problem);
    }

    /** "Test", "test 2", "abc", "-", "xxxx". A real word inside a longer name is fine ("Test Equipment Ltd"). */
    static boolean placeholderName(String name) {
        String n = name == null ? "" : name.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{M}\\p{N}]", "");
        String letters = n.replaceAll("\\d+$", "");
        return letters.isEmpty() && !n.matches("\\d{2,}.*") || FAKE_NAMES.contains(letters)
                || (letters.length() >= 3 && letters.chars().distinct().count() == 1);
    }

    private static String trim(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }

    private static String decrypt(String stored) {
        try {
            return stored == null ? null : DataEncryption.get().decrypt(stored);
        } catch (RuntimeException e) {
            return null;
        }
    }
}
