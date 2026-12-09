-- Business facts are independent of report applicability and internal engine versions.
CREATE TABLE empresa_situacion_fiscal (
 id UUID PRIMARY KEY DEFAULT gen_random_uuid(), tenant_id UUID NOT NULL, empresa_id UUID NOT NULL,
 desde DATE NOT NULL, regimen VARCHAR(30) NOT NULL CHECK(regimen IN ('GENERAL','RST','OTRO')),
 emisor_electronico BOOLEAN NOT NULL, inicio_emisor_electronico DATE,
 ingreso_operativo VARCHAR(1) CHECK(ingreso_operativo IN ('1','2','3','4','5','6')),
 referencia VARCHAR(1000) NOT NULL CHECK(length(trim(referencia))>0),
 registrada_por UUID NOT NULL, registrada_en TIMESTAMPTZ NOT NULL DEFAULT current_timestamp,
 FOREIGN KEY(tenant_id,empresa_id) REFERENCES empresas(tenant_id,id),
 CHECK(emisor_electronico OR inicio_emisor_electronico IS NULL)
);
CREATE INDEX idx_situacion_fiscal_vigencia ON empresa_situacion_fiscal(tenant_id,empresa_id,desde DESC,registrada_en DESC,id);
CREATE TRIGGER trg_situacion_fiscal_inmutable BEFORE UPDATE OR DELETE ON empresa_situacion_fiscal
 FOR EACH ROW EXECUTE FUNCTION proteger_historial_607();
CREATE TRIGGER trg_revision_607 AFTER INSERT ON empresa_situacion_fiscal
 FOR EACH ROW EXECUTE FUNCTION revisar_fuentes_607();
-- Preserve legacy evidence without treating a manually selected 607 policy as company facts.
-- Existing snapshots/generations and policies remain immutable and readable for audit.
CREATE TABLE fiscal_607_formato (
 version VARCHAR(60) PRIMARY KEY, desde DATE NOT NULL, hasta DATE,
 activo BOOLEAN NOT NULL DEFAULT true, referencia TEXT NOT NULL,
 CHECK(hasta IS NULL OR hasta>=desde)
);
INSERT INTO fiscal_607_formato VALUES ('DGII-607-2018-NG05-2019','2018-05-01',NULL,true,
 'https://dgii.gov.do/publicacionesOficiales/bibliotecaVirtual/contribuyentes/formatoEnvioDatos/Documents/5-InstructivoLlenadoyenvioFomato607.pdf');
ALTER TABLE fiscal_607_regla ADD CONSTRAINT fk_607_formato FOREIGN KEY(formato) REFERENCES fiscal_607_formato(version);
CREATE FUNCTION revisar_catalogo_607() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 UPDATE fiscal_607_revision SET revision=revision+1;
 UPDATE fiscal_607_dataset SET estado='STALE' WHERE estado IN ('VALID','INVALID','DRAFT');
 RETURN NULL;
END $$;
CREATE TRIGGER trg_revision_catalogo_607 AFTER INSERT OR UPDATE OR DELETE ON fiscal_607_regla
 FOR EACH STATEMENT EXECUTE FUNCTION revisar_catalogo_607();
CREATE TRIGGER trg_revision_catalogo_607 AFTER INSERT OR UPDATE OR DELETE ON fiscal_607_formato
 FOR EACH STATEMENT EXECUTE FUNCTION revisar_catalogo_607();
-- Invalidate former manual resolutions once; never rewrite historical snapshots or TXT files.
UPDATE fiscal_607_revision SET revision=revision+1;
UPDATE fiscal_607_dataset SET estado='STALE' WHERE estado IN ('VALID','INVALID','DRAFT');
UPDATE permisos SET nombre='Clasificar impuestos fiscales',descripcion='Clasificación semántica de impuestos de origen; no modifica aplicabilidad ni versiones fiscales'
 WHERE codigo='fiscal_607.configurar';
