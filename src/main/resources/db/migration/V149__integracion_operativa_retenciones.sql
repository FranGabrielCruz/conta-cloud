ALTER TABLE regla_retencion
 ADD COLUMN momento VARCHAR(20) CHECK(momento IN ('DOCUMENTO','PAGO','COBRO')),
 ADD COLUMN politica_parcial VARCHAR(20) CHECK(politica_parcial IN ('NO_PARCIALES','PROPORCIONAL'));
ALTER TABLE retencion_aplicada
 ADD COLUMN documento_tipo VARCHAR(20) CHECK(documento_tipo IN ('COMPRA','VENTA')),
 ADD COLUMN documento_id UUID,
 ADD COLUMN momento_snapshot VARCHAR(20) CHECK(momento_snapshot IN ('DOCUMENTO','PAGO','COBRO')),
 ADD COLUMN codigo_snapshot VARCHAR(30),
 ADD COLUMN cobertura_snapshot NUMERIC(19,4) CHECK(cobertura_snapshot>=0),
 ADD COLUMN fecha_fiscal DATE,
 ADD COLUMN asiento_id UUID;
ALTER TABLE retencion_aplicada ADD CONSTRAINT uk_retencion_aplicada_ambito UNIQUE(tenant_id,empresa_id,id);
DO $$ DECLARE restriccion RECORD; BEGIN
 FOR restriccion IN SELECT conname FROM pg_constraint WHERE conrelid='retencion_aplicada'::regclass AND contype='u'
 AND pg_get_constraintdef(oid) LIKE '%origen_tipo, origen_id, regla_id%' LOOP
  EXECUTE format('ALTER TABLE retencion_aplicada DROP CONSTRAINT %I',restriccion.conname);
 END LOOP;
END $$;
CREATE UNIQUE INDEX uk_retencion_evento_documento ON retencion_aplicada(tenant_id,empresa_id,origen_tipo,origen_id,regla_id,documento_tipo,documento_id) WHERE documento_id IS NOT NULL;
CREATE UNIQUE INDEX uk_retencion_evento_legacy ON retencion_aplicada(tenant_id,empresa_id,origen_tipo,origen_id,regla_id) WHERE documento_id IS NULL;
CREATE INDEX idx_retencion_documento ON retencion_aplicada(tenant_id,empresa_id,documento_tipo,documento_id);
CREATE INDEX idx_retencion_fecha_fiscal ON retencion_aplicada(tenant_id,empresa_id,fecha_fiscal);
CREATE TABLE retencion_seleccion (
 id UUID PRIMARY KEY DEFAULT gen_random_uuid(),tenant_id UUID NOT NULL,empresa_id UUID NOT NULL,
 origen_tipo VARCHAR(20) NOT NULL CHECK(origen_tipo IN ('COMPRA','VENTA','PAGO')),
 origen_id UUID NOT NULL,documento_tipo VARCHAR(20) NOT NULL CHECK(documento_tipo IN ('COMPRA','VENTA')),
 documento_id UUID NOT NULL,regla_id UUID NOT NULL,regla_version BIGINT NOT NULL,
 seleccionada_por UUID NOT NULL,seleccionada_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
 UNIQUE(tenant_id,empresa_id,origen_tipo,origen_id,documento_id,regla_id),
 FOREIGN KEY(tenant_id,empresa_id,regla_id) REFERENCES regla_retencion(tenant_id,empresa_id,id)
);
CREATE TABLE retencion_reversion (
 id UUID PRIMARY KEY DEFAULT gen_random_uuid(),tenant_id UUID NOT NULL,empresa_id UUID NOT NULL,
 aplicada_id UUID NOT NULL,fecha DATE NOT NULL,motivo VARCHAR(500) NOT NULL,usuario_id UUID NOT NULL,
 trace_id VARCHAR(64) NOT NULL,revertida_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
 UNIQUE(tenant_id,empresa_id,aplicada_id),
 FOREIGN KEY(tenant_id,empresa_id,aplicada_id) REFERENCES retencion_aplicada(tenant_id,empresa_id,id)
);
CREATE TRIGGER trg_retencion_reversion_inmutable BEFORE UPDATE OR DELETE ON retencion_reversion FOR EACH ROW EXECUTE FUNCTION proteger_retencion_historica();
ALTER TABLE sales_invoice ADD COLUMN retencion_servicios_snapshot NUMERIC(19,4);
-- Las reglas previas requieren configurar momento y política explícitos antes de su uso operativo.
-- No se reinterpretan ni se reescriben hechos fiscales históricos.
