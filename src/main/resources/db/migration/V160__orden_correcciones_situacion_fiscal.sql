-- Corrections recorded within one transaction still need a deterministic historical order.
ALTER TABLE empresa_situacion_fiscal ALTER COLUMN registrada_en SET DEFAULT clock_timestamp();
