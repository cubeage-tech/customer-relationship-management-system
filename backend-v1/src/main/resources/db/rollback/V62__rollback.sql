-- Manual rollback for V62__add_record_merges_and_protect_commissions.sql. The history of merges and
-- the "not a duplicate" decisions for contacts are lost, as are
-- the second campaign-recipient and redemption rows that merges kept; merged records are not split again.

BEGIN;
DELETE FROM campaign_recipients WHERE from_merge;
DROP INDEX IF EXISTS uq_campaign_recipients_customer;
ALTER TABLE campaign_recipients DROP COLUMN from_merge;
ALTER TABLE campaign_recipients ADD CONSTRAINT campaign_recipients_campaign_id_customer_id_key UNIQUE (campaign_id, customer_id);
DELETE FROM promotion_redemptions WHERE from_merge;
DROP INDEX IF EXISTS uq_promotion_redemptions_customer;
ALTER TABLE promotion_redemptions DROP COLUMN from_merge;
ALTER TABLE promotion_redemptions ADD CONSTRAINT promotion_redemptions_promotion_id_customer_id_key UNIQUE (promotion_id, customer_id);
DROP TABLE IF EXISTS record_merges;
DELETE FROM duplicate_dismissals WHERE record_type = 'contact';
ALTER TABLE duplicate_dismissals DROP CONSTRAINT duplicate_dismissals_record_type_check;
ALTER TABLE duplicate_dismissals ADD CONSTRAINT duplicate_dismissals_record_type_check CHECK (record_type IN ('customer'));
ALTER TABLE commission_entries DROP CONSTRAINT commission_entries_opportunity_id_fkey;
ALTER TABLE commission_entries ADD CONSTRAINT commission_entries_opportunity_id_fkey
    FOREIGN KEY (opportunity_id) REFERENCES opportunities(id) ON DELETE CASCADE;
DELETE FROM flyway_schema_history WHERE version = '62';
COMMIT;
