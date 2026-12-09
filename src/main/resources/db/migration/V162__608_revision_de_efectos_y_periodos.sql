-- A displayed cancellation plan must also expire when a period or related operational effect changes.
DO $$ DECLARE tabla TEXT; BEGIN
 FOREACH tabla IN ARRAY ARRAY['periodos_fiscales','retencion_aplicada','retencion_reversion','sales_payment_application',
 'sales_return','sales_return_line','sales_debit_note_line','customer_accounts_receivable','inventory_movement'] LOOP
 EXECUTE format('CREATE TRIGGER trg_revision_608 AFTER INSERT OR UPDATE OR DELETE ON %I FOR EACH ROW EXECUTE FUNCTION revisar_fuentes_608()',tabla);
 END LOOP;
END $$;
