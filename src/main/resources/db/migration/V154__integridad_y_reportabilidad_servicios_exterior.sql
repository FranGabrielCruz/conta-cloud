-- Decisión compartida por las proyecciones 606 y 609; no depende del frontend.
CREATE FUNCTION fiscal_es_servicio_exterior(snapshot JSONB,ncf TEXT) RETURNS BOOLEAN
LANGUAGE SQL IMMUTABLE AS $$
 SELECT coalesce(snapshot->>'extranjero'='true',false) AND coalesce(trim(ncf),'')=''
$$;

CREATE FUNCTION validar_origen_hecho_609() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 IF NOT EXISTS(
  SELECT 1 FROM supplier_payment p JOIN purchase_invoice f
   ON f.tenant_id=p.tenant_id AND f.empresa_id=p.empresa_id AND f.supplier_id=p.supplier_id AND f.currency_id=p.currency_id
  WHERE p.tenant_id=NEW.tenant_id AND p.empresa_id=NEW.empresa_id AND p.id=NEW.pago_id
   AND f.id=NEW.documento_id AND f.supplier_id=NEW.proveedor_id AND f.branch_id IS NOT DISTINCT FROM NEW.sucursal_id
   AND p.fecha=NEW.fecha AND p.status NOT IN ('DRAFT','VOIDED') AND f.status='REGISTERED'
   AND (fiscal_es_servicio_exterior(f.fiscal_609_snapshot,f.fiscal_number) OR f.fiscal_609_snapshot IS NULL)
   AND ((p.purchase_invoice_id=f.id AND NEW.aplicacion_id=p.id) OR EXISTS(
    SELECT 1 FROM supplier_payment_application a WHERE a.tenant_id=p.tenant_id AND a.empresa_id=p.empresa_id
     AND a.id=NEW.aplicacion_id AND a.supplier_payment_id=p.id AND a.purchase_invoice_id=f.id AND NOT a.reversed))
 ) THEN RAISE EXCEPTION 'El hecho 609 requiere un pago y documento operativo del mismo ámbito'; END IF;
 IF (NEW.snapshot->>'id')::UUID IS DISTINCT FROM NEW.id
  OR (NEW.snapshot->>'pagoId')::UUID IS DISTINCT FROM NEW.pago_id
  OR (NEW.snapshot->>'documentoId')::UUID IS DISTINCT FROM NEW.documento_id
  OR (NEW.snapshot->>'proveedorId')::UUID IS DISTINCT FROM NEW.proveedor_id THEN
  RAISE EXCEPTION 'El histórico 609 debe corresponder a su origen';
 END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER trg_609_origen_coherente BEFORE INSERT ON fiscal_609_hecho FOR EACH ROW EXECUTE FUNCTION validar_origen_hecho_609();
