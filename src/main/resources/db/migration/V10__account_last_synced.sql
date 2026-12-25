-- The last day up to which an account's transactions were read and stored, so the next sync starts there
-- however long the app was off. Null until the first sync: the longest window is then read.
ALTER TABLE bank_account ADD COLUMN last_synced_on DATE;
