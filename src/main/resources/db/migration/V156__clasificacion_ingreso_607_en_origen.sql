-- Fiscal classification belongs to the operational document, never an editable 607 row.
ALTER TABLE sales_invoice ADD COLUMN fiscal_607_income_type VARCHAR(1) CHECK(fiscal_607_income_type IN ('1','2','3','4','5','6')),ADD COLUMN fiscal_607_income_revision BIGINT NOT NULL DEFAULT 0;
ALTER TABLE sales_return ADD COLUMN fiscal_607_income_type VARCHAR(1) CHECK(fiscal_607_income_type IN ('1','2','3','4','5','6')),ADD COLUMN fiscal_607_income_revision BIGINT NOT NULL DEFAULT 0;
ALTER TABLE sales_debit_note ADD COLUMN fiscal_607_income_type VARCHAR(1) CHECK(fiscal_607_income_type IN ('1','2','3','4','5','6')),ADD COLUMN fiscal_607_income_revision BIGINT NOT NULL DEFAULT 0;
CREATE TABLE fiscal_607_clasificacion_origen (
 id UUID PRIMARY KEY,tenant_id UUID NOT NULL,empresa_id UUID NOT NULL,document_kind VARCHAR(20) NOT NULL,document_id UUID NOT NULL,
 anterior VARCHAR(1),nuevo VARCHAR(1) NOT NULL,revision BIGINT NOT NULL,motivo VARCHAR(500) NOT NULL,
 usuario_id UUID NOT NULL,fecha TIMESTAMPTZ NOT NULL DEFAULT current_timestamp,trace_id VARCHAR(64) NOT NULL,
 UNIQUE(tenant_id,empresa_id,document_kind,document_id,revision),FOREIGN KEY(tenant_id,empresa_id) REFERENCES empresas(tenant_id,id)
);
CREATE TRIGGER trg_607_origen_inmutable BEFORE UPDATE OR DELETE ON fiscal_607_clasificacion_origen FOR EACH ROW EXECUTE FUNCTION proteger_historial_607();
