ALTER TABLE sales_invoice ADD COLUMN retenciones_total NUMERIC(19,4) NOT NULL DEFAULT 0;
ALTER TABLE sales_invoice ADD CONSTRAINT ck_sales_invoice_retenciones CHECK(retenciones_total>=0 AND retenciones_total<total);
ALTER TABLE sales_invoice DROP CONSTRAINT ck_sales_invoice_amounts;
ALTER TABLE sales_invoice ADD CONSTRAINT ck_sales_invoice_amounts CHECK(
 subtotal>=0 AND discount_total>=0 AND surcharge_total>=0 AND tax_total>=0 AND total>0
 AND (
  (payment_condition='Contado' AND received_amount>=total-retenciones_total AND change_amount=received_amount-(total-retenciones_total)
   AND payment_term_id IS NULL AND credit_days IS NULL AND due_date IS NULL)
  OR (payment_condition='Crédito' AND received_amount=0 AND change_amount=0 AND customer_id IS NOT NULL
   AND payment_term_id IS NOT NULL AND credit_days>0 AND due_date IS NOT NULL)
 )
);
