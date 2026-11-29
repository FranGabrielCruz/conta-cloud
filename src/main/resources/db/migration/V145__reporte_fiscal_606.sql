-- No reconstruir snapshots de documentos históricos desde maestros actuales.
ALTER TABLE purchase_invoice ADD COLUMN fiscal_606_config JSONB, ADD COLUMN fiscal_606_snapshot JSONB;
ALTER TABLE supplier_credit_note ADD COLUMN fiscal_606_snapshot JSONB;

CREATE FUNCTION capturar_snapshot_606() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE proveedor JSONB; importes JSONB; configuracion JSONB;
BEGIN
 IF TG_TABLE_NAME='purchase_invoice' THEN
  IF NEW.status<>'REGISTERED' OR (TG_OP='UPDATE' AND OLD.status<>'DRAFT') THEN RETURN NEW; END IF;
  configuracion:=NEW.fiscal_606_config;
  SELECT jsonb_build_object('bienes',sum(CASE WHEN p.product_type='PRODUCT' THEN l.line_subtotal-l.discount_amount ELSE 0 END),
   'servicios',sum(CASE WHEN p.product_type='SERVICE' THEN l.line_subtotal-l.discount_amount ELSE 0 END)) INTO importes
  FROM purchase_invoice_line l JOIN product p ON p.tenant_id=l.tenant_id AND p.empresa_id=l.empresa_id AND p.id=l.product_id
  WHERE l.tenant_id=NEW.tenant_id AND l.empresa_id=NEW.empresa_id AND l.purchase_invoice_id=NEW.id;
 ELSE
  IF NEW.status<>'CONFIRMED' OR (TG_OP='UPDATE' AND OLD.status<>'DRAFT') THEN RETURN NEW; END IF;
  SELECT fiscal_606_config INTO configuracion FROM purchase_invoice WHERE tenant_id=NEW.tenant_id AND empresa_id=NEW.empresa_id AND id=NEW.related_invoice_id;
  SELECT jsonb_build_object('bienes',sum(CASE WHEN p.product_type='PRODUCT' THEN l.line_subtotal-l.discount_amount ELSE 0 END),
   'servicios',sum(CASE WHEN p.product_type='SERVICE' THEN l.line_subtotal-l.discount_amount ELSE 0 END)) INTO importes
  FROM supplier_credit_note_line l LEFT JOIN product p ON p.tenant_id=l.tenant_id AND p.empresa_id=l.empresa_id AND p.id=l.product_id
  WHERE l.tenant_id=NEW.tenant_id AND l.empresa_id=NEW.empresa_id AND l.supplier_credit_note_id=NEW.id;
 END IF;
 SELECT jsonb_build_object('identificacion',tax_identification_normalized,'nombre',coalesce(legal_name,trade_name)) INTO proveedor
 FROM supplier WHERE tenant_id=NEW.tenant_id AND empresa_id=NEW.empresa_id AND id=NEW.supplier_id;
 NEW.fiscal_606_snapshot:=coalesce(proveedor,'{}')||coalesce(importes,'{}')||jsonb_build_object('configuracion',configuracion);
 RETURN NEW;
END $$;
CREATE TRIGGER trg_compra_snapshot_606 BEFORE INSERT OR UPDATE OF status ON purchase_invoice FOR EACH ROW EXECUTE FUNCTION capturar_snapshot_606();
CREATE TRIGGER trg_nota_compra_snapshot_606 BEFORE INSERT OR UPDATE OF status ON supplier_credit_note FOR EACH ROW EXECUTE FUNCTION capturar_snapshot_606();

CREATE TABLE fiscal_606_generacion (
 id UUID PRIMARY KEY,tenant_id UUID NOT NULL,empresa_id UUID NOT NULL,periodo VARCHAR(7) NOT NULL,
 version_formato VARCHAR(60) NOT NULL,fecha TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,usuario_id UUID NOT NULL,
 registros INTEGER NOT NULL CHECK(registros>0),hash VARCHAR(64) NOT NULL,trace_id VARCHAR(64) NOT NULL,
 archivo BYTEA NOT NULL,origen_hash VARCHAR(64) NOT NULL,identificacion_emisor VARCHAR(11) NOT NULL,
 UNIQUE(tenant_id,empresa_id,id),FOREIGN KEY(tenant_id,empresa_id) REFERENCES empresas(tenant_id,id)
);
CREATE INDEX idx_606_historial ON fiscal_606_generacion(tenant_id,empresa_id,periodo,fecha DESC);
CREATE INDEX idx_606_compras_periodo ON purchase_invoice(tenant_id,empresa_id,invoice_date,id) WHERE status='REGISTERED';
CREATE INDEX idx_606_notas_periodo ON supplier_credit_note(tenant_id,empresa_id,credit_date,id) WHERE status='CONFIRMED';
CREATE FUNCTION proteger_generacion_606() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN RAISE EXCEPTION 'Las generaciones fiscales son inmutables'; END $$;
CREATE TRIGGER trg_generacion_606_inmutable BEFORE UPDATE OR DELETE ON fiscal_606_generacion FOR EACH ROW EXECUTE FUNCTION proteger_generacion_606();
INSERT INTO permisos(codigo,nombre,descripcion,modulo,recurso,accion) VALUES
 ('fiscal_606.generar','Generar 606','Validar y generar archivo fiscal de compras','FISCAL','fiscal_606','generar') ON CONFLICT(codigo) DO NOTHING;
INSERT INTO rol_permisos(empresa_id,rol_id,permiso_id)
SELECT r.empresa_id,r.id,p.id FROM roles r JOIN empresas e ON e.id=r.empresa_id CROSS JOIN permisos p
WHERE upper(e.codigo)='DEMO' AND upper(r.codigo)='ADMINISTRADOR' AND p.recurso='fiscal_606' ON CONFLICT(rol_id,permiso_id) DO NOTHING;
INSERT INTO empresa_modulos(tenant_id,empresa_id,module_key,enabled) SELECT tenant_id,id,'FISCAL',true FROM empresas WHERE upper(codigo)='DEMO'
ON CONFLICT(empresa_id,module_key) DO UPDATE SET enabled=true;
