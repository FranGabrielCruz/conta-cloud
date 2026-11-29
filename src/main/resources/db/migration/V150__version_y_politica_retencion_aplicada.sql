ALTER TABLE retencion_aplicada
 ADD COLUMN regla_version_snapshot BIGINT,
 ADD COLUMN politica_snapshot VARCHAR(20) CHECK(politica_snapshot IN ('NO_PARCIALES','PROPORCIONAL'));
CREATE INDEX idx_retencion_cobertura_regla ON retencion_aplicada(tenant_id,empresa_id,documento_id,regla_id,regla_version_snapshot);
