CREATE FUNCTION proteger_snapshot_compra_606() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 IF OLD.status<>'DRAFT' AND NEW.fiscal_606_snapshot IS DISTINCT FROM OLD.fiscal_606_snapshot THEN
  RAISE EXCEPTION 'El snapshot fiscal de un documento confirmado es inmutable';
 END IF;
 IF TG_TABLE_NAME='purchase_invoice' THEN
  IF OLD.status<>'DRAFT' AND NEW.fiscal_606_config IS DISTINCT FROM OLD.fiscal_606_config THEN
   RAISE EXCEPTION 'La clasificación fiscal solo puede modificarse en borrador';
  END IF;
 END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER trg_proteger_compra_606 BEFORE UPDATE ON purchase_invoice FOR EACH ROW EXECUTE FUNCTION proteger_snapshot_compra_606();
CREATE TRIGGER trg_proteger_nota_606 BEFORE UPDATE ON supplier_credit_note FOR EACH ROW EXECUTE FUNCTION proteger_snapshot_compra_606();
