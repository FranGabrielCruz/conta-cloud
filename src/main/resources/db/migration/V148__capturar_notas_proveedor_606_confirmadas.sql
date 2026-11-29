CREATE OR REPLACE FUNCTION capturar_snapshot_606() RETURNS trigger LANGUAGE plpgsql AS $$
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
  IF NEW.status NOT IN ('AVAILABLE','PARTIALLY_APPLIED','APPLIED') OR (TG_OP='UPDATE' AND OLD.status<>'DRAFT') THEN RETURN NEW; END IF;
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
