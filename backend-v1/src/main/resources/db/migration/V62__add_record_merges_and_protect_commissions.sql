-- FR-8.5: deleting a deal must not silently delete the commission earned on it. The cascade is
-- replaced by a plain reference, so the database refuses too (the API already answers 409).
ALTER TABLE commission_entries DROP CONSTRAINT commission_entries_opportunity_id_fkey;
ALTER TABLE commission_entries ADD CONSTRAINT commission_entries_opportunity_id_fkey
    FOREIGN KEY (opportunity_id) REFERENCES opportunities(id);

-- FR-AI-9.2: "not a duplicate" decisions for contact persons as well as customers.
ALTER TABLE duplicate_dismissals DROP CONSTRAINT duplicate_dismissals_record_type_check;
ALTER TABLE duplicate_dismissals ADD CONSTRAINT duplicate_dismissals_record_type_check
    CHECK (record_type IN ('customer', 'contact'));

-- FR-AI-9.4: what was merged into what. The merged record is deleted; its own values are kept here
-- encrypted (personal data), and are cleared when the surviving customer's data is erased.
CREATE TABLE record_merges (
    id            BIGSERIAL    PRIMARY KEY,
    tenant_id     BIGINT       NOT NULL REFERENCES tenants(id),
    record_type   VARCHAR(20)  NOT NULL CHECK (record_type IN ('customer', 'contact')),
    customer_id   BIGINT       NOT NULL REFERENCES customers(id) ON DELETE CASCADE,
    kept_id       BIGINT       NOT NULL,
    merged_id     BIGINT       NOT NULL,
    merged_data   TEXT,
    moved         VARCHAR(1000),
    merged_by     BIGINT       REFERENCES users(id) ON DELETE SET NULL,
    merged_at     TIMESTAMP    NOT NULL DEFAULT now()
);
CREATE INDEX idx_record_merges_customer ON record_merges (tenant_id, customer_id);

-- When both merged customers received the same campaign or used the same offer, both rows are kept:
-- the links in the messages already sent (tracking, unsubscribe) must go on working. "One per
-- customer" still holds for every row that doesn't come from a merge.
ALTER TABLE campaign_recipients ADD COLUMN from_merge BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE campaign_recipients DROP CONSTRAINT campaign_recipients_campaign_id_customer_id_key;
CREATE UNIQUE INDEX uq_campaign_recipients_customer ON campaign_recipients (campaign_id, customer_id) WHERE NOT from_merge;
ALTER TABLE promotion_redemptions ADD COLUMN from_merge BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE promotion_redemptions DROP CONSTRAINT promotion_redemptions_promotion_id_customer_id_key;
CREATE UNIQUE INDEX uq_promotion_redemptions_customer ON promotion_redemptions (promotion_id, customer_id) WHERE NOT from_merge;
