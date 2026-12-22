-- What money in a category means: spending, income, or neither (moving your own money, Bizum).
ALTER TABLE category ADD COLUMN type VARCHAR(10) NOT NULL DEFAULT 'SPENDING';
UPDATE category SET type = CASE WHEN name = 'Income' THEN 'INCOME' ELSE 'IGNORED' END WHERE counts_as_spending = FALSE;
ALTER TABLE category DROP COLUMN counts_as_spending;

-- The category a built-in rule came with, so deleting your version of it gives the original back.
ALTER TABLE category_rule ADD COLUMN default_category_id BIGINT REFERENCES category (id);
UPDATE category_rule SET default_category_id = category_id WHERE source = 'SYSTEM';

-- Purchase refunds no rule recognised were filed as income; they reduce spending instead.
UPDATE transactions SET category_id = (SELECT id FROM category WHERE name = 'Other')
WHERE category_manually_set = FALSE AND amount > 0 AND UPPER(description) LIKE 'DEVOLUCION COMPRA%'
  AND category_id = (SELECT id FROM category WHERE name = 'Income');

-- Lets an outdated edit form be refused instead of overwriting newer data.
ALTER TABLE saving_plan ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
