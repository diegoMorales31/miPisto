-- Bank logins that shared no account used to be saved as active. They can never sync and only clutter
-- the Bank page, so they become FAILED (the login code now rejects them up front).
UPDATE bank_connection
SET status = 'FAILED'
WHERE status IN ('ACTIVE', 'EXPIRED')
  AND NOT EXISTS (SELECT 1 FROM bank_account a WHERE a.connection_id = bank_connection.id);
