-- Starter keywords (normalized: upper case, no accents). Your corrections add USER rules on top.
INSERT INTO category_rule (keyword, category_id, source, created_at)
SELECT v.keyword, c.id, 'SYSTEM', CURRENT_TIMESTAMP
FROM (VALUES
    ('MERCADONA', 'Groceries'), ('CARREFOUR', 'Groceries'), ('LIDL', 'Groceries'), ('ALDI', 'Groceries'),
    ('EROSKI', 'Groceries'), ('CONSUM', 'Groceries'), ('ALCAMPO', 'Groceries'), ('HIPERCOR', 'Groceries'),
    ('GLOVO', 'Food'), ('JUST EAT', 'Food'), ('UBER EATS', 'Food'), ('MCDONALDS', 'Food'),
    ('BURGER KING', 'Food'), ('TELEPIZZA', 'Food'), ('STARBUCKS', 'Food'), ('RESTAURANTE', 'Food'),
    ('NETFLIX', 'Subscriptions'), ('SPOTIFY', 'Subscriptions'), ('HBO', 'Subscriptions'), ('MAX.COM', 'Subscriptions'),
    ('DISNEY PLUS', 'Subscriptions'), ('DISNEYPLUS', 'Subscriptions'), ('AMAZON PRIME', 'Subscriptions'),
    ('YOUTUBE PREMIUM', 'Subscriptions'), ('APPLE.COM/BILL', 'Subscriptions'), ('ICLOUD', 'Subscriptions'),
    ('IBERDROLA', 'Services'), ('ENDESA', 'Services'), ('NATURGY', 'Services'), ('MOVISTAR', 'Services'),
    ('VODAFONE', 'Services'), ('ORANGE', 'Services'), ('DIGI', 'Services'), ('CANAL DE ISABEL', 'Services'),
    ('CINESA', 'Entertainment'), ('YELMO', 'Entertainment'), ('CINE', 'Entertainment'),
    ('TICKETMASTER', 'Entertainment'), ('STEAM', 'Entertainment'), ('PLAYSTATION', 'Entertainment'),
    ('UBER', 'Transport'), ('CABIFY', 'Transport'), ('RENFE', 'Transport'), ('METRO', 'Transport'),
    ('REPSOL', 'Transport'), ('CEPSA', 'Transport'), ('GALP', 'Transport'), ('BP', 'Transport'),
    ('AMAZON', 'Shopping'), ('ZARA', 'Shopping'), ('PRIMARK', 'Shopping'), ('DECATHLON', 'Shopping'),
    ('EL CORTE INGLES', 'Shopping'), ('IKEA', 'Shopping'),
    ('FARMACIA', 'Health'),
    ('ALQUILER', 'Housing'),
    ('NOMINA', 'Income'),
    ('TRANSFERENCIA', 'Transfers'), ('BIZUM', 'Transfers')
) AS v (keyword, category_name)
JOIN category c ON c.name = v.category_name;
