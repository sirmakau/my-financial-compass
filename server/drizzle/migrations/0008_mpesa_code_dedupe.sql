-- Deduplicate the SMS inbox by M-Pesa transaction code instead of message text.
--
-- Nothing is deleted. Rows that already share a code keep their body, are linked
-- to the row that arrived first through duplicate_of, and have their parsed code
-- cleared so the unique index can be created. Any row that predates this
-- migration and is not a duplicate keeps its code.

ALTER TABLE public.sms_inbox ADD COLUMN IF NOT EXISTS mpesa_code text;
ALTER TABLE public.sms_inbox ADD COLUMN IF NOT EXISTS duplicate_of uuid;

-- Backfill the code from the leading token of standard confirmation messages
-- ("SKQ1ABC2DE Confirmed. Ksh1,000.00 sent to ...").
WITH parsed AS (
  SELECT
    id,
    substring(btrim(upper(body)) from '^([A-Z0-9]{10})(?:[^A-Z0-9]|$)') AS code
  FROM public.sms_inbox
  WHERE mpesa_code IS NULL
)
UPDATE public.sms_inbox AS inbox
SET mpesa_code = parsed.code
FROM parsed
WHERE inbox.id = parsed.id
  AND parsed.code IS NOT NULL
  AND parsed.code ~ '[A-Z]'
  AND parsed.code ~ '[0-9]';

-- Flag the existing duplicates rather than dropping them. The earliest row per
-- (user, code) stays canonical; later copies point at it.
WITH ranked AS (
  SELECT
    id,
    first_value(id) OVER (
      PARTITION BY user_id, mpesa_code
      ORDER BY received_at, id
    ) AS keeper
  FROM public.sms_inbox
  WHERE mpesa_code IS NOT NULL
)
UPDATE public.sms_inbox AS inbox
SET duplicate_of = ranked.keeper,
    mpesa_code = NULL
FROM ranked
WHERE inbox.id = ranked.id
  AND ranked.id <> ranked.keeper;

CREATE UNIQUE INDEX IF NOT EXISTS sms_inbox_user_mpesa_code_uq
  ON public.sms_inbox(user_id, mpesa_code)
  WHERE mpesa_code IS NOT NULL;
