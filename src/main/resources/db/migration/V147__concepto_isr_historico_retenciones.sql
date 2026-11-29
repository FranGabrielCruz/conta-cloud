-- El concepto fiscal no se deduce del nombre ni de la tasa de la regla.
ALTER TABLE regla_retencion ADD COLUMN concepto_isr VARCHAR(2) CHECK(concepto_isr IS NULL OR concepto_isr ~ '^0[1-9]$');
ALTER TABLE retencion_aplicada ADD COLUMN concepto_isr_snapshot VARCHAR(2) CHECK(concepto_isr_snapshot IS NULL OR concepto_isr_snapshot ~ '^0[1-9]$');
