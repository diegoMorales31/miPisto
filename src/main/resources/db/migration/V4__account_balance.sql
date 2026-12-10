-- Latest balance per account, refreshed on every sync (never fetched on page load).
ALTER TABLE bank_account ADD COLUMN balance            NUMERIC(15, 2);
ALTER TABLE bank_account ADD COLUMN balance_currency   VARCHAR(3);
ALTER TABLE bank_account ADD COLUMN balance_updated_at TIMESTAMP WITH TIME ZONE;
