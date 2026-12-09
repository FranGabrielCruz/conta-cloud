WITH documents AS (
 SELECT i.id,i.id sale_id,i.branch_id,i.currency_id,i.invoice_date fecha,i.invoice_date original_fecha,'INVOICE' kind,
  to_jsonb(i) src,to_jsonb(i) original FROM sales_invoice i
 WHERE i.tenant_id=:tenant AND i.empresa_id=:empresa AND i.status='CONFIRMED'
 UNION ALL
 SELECT n.id,i.id,i.branch_id,n.currency_id,(n.confirmed_at AT TIME ZONE 'America/Santo_Domingo')::date,i.invoice_date,'CREDIT_NOTE',to_jsonb(n),to_jsonb(i)
 FROM sales_return n JOIN sales_invoice i ON i.tenant_id=n.tenant_id AND i.empresa_id=n.empresa_id AND i.id=n.sales_invoice_id
 WHERE n.tenant_id=:tenant AND n.empresa_id=:empresa AND n.status='CONFIRMED'
 UNION ALL
 SELECT n.id,i.id,i.branch_id,n.currency_id,n.issue_date,i.invoice_date,'DEBIT_NOTE',to_jsonb(n),to_jsonb(i)
 FROM sales_debit_note n JOIN sales_invoice i ON i.tenant_id=n.tenant_id AND i.empresa_id=n.empresa_id AND i.id=n.sales_invoice_id
 WHERE n.tenant_id=:tenant AND n.empresa_id=:empresa AND n.status='CONFIRMED'
),selected AS (
 SELECT d.* FROM documents d WHERE (:allBranches OR d.branch_id IN (:branches)) AND
 ((d.fecha>=:fromDate AND d.fecha<:toDate) OR d.kind='INVOICE' AND EXISTS(
  SELECT 1 FROM retencion_aplicada r WHERE r.tenant_id=:tenant AND r.empresa_id=:empresa AND r.documento_tipo='VENTA'
  AND r.documento_id=d.id AND r.direccion='SUFRIDA' AND r.fecha_fiscal>=:fromDate AND r.fecha_fiscal<:toDate
  AND NOT EXISTS(SELECT 1 FROM retencion_reversion v WHERE v.tenant_id=r.tenant_id AND v.empresa_id=r.empresa_id AND v.aplicada_id=r.id)))
)
SELECT jsonb_build_object('src',d.src,'original',d.original,'id',d.id,'saleId',d.sale_id,'branchId',d.branch_id,
 'kind',d.kind,'date',d.fecha,'originalDate',d.original_fecha,'currency',m.codigo_iso,
 'ncf',coalesce(c.ncf,e.encf),'modifiedNcf',coalesce(oc.ncf,oe.encf),
 'fiscalRate',coalesce((d.src->'fiscal_607_currency_snapshot'->>'fiscalRate')::numeric,
  CASE WHEN m.codigo_iso='DOP' THEN 1 ELSE fx.tasa END),
 'taxes',coalesce(tax.items,'[]'::jsonb),'payments',coalesce(pay.items,'[]'::jsonb),
 'receipts',coalesce(rc.items,'[]'::jsonb),'retentions',coalesce(rt.items,'[]'::jsonb)) payload
FROM selected d JOIN monedas m ON m.tenant_id=:tenant AND m.empresa_id=:empresa AND m.id=d.currency_id
LEFT JOIN LATERAL(SELECT ncf FROM comprobante_fiscal_emitido WHERE tenant_id=:tenant AND empresa_id=:empresa AND origen_id=d.id AND estado='EMITIDO' ORDER BY emitido_en,id LIMIT 1)c ON true
LEFT JOIN LATERAL(SELECT encf FROM comprobante_electronico WHERE tenant_id=:tenant AND empresa_id=:empresa AND source_id=d.id AND ambiente='PRODUCCION' ORDER BY creado_en,id LIMIT 1)e ON true
LEFT JOIN LATERAL(SELECT ncf FROM comprobante_fiscal_emitido WHERE tenant_id=:tenant AND empresa_id=:empresa AND origen_id=d.sale_id AND estado='EMITIDO' ORDER BY emitido_en,id LIMIT 1)oc ON true
LEFT JOIN LATERAL(SELECT encf FROM comprobante_electronico WHERE tenant_id=:tenant AND empresa_id=:empresa AND source_id=d.sale_id AND ambiente='PRODUCCION' ORDER BY creado_en,id LIMIT 1)oe ON true
LEFT JOIN LATERAL(
 SELECT CASE WHEN t.moneda_origen_id=d.currency_id THEN t.tasa ELSE 1/t.tasa END tasa
 FROM tasas_cambio t JOIN monedas dest ON dest.tenant_id=t.tenant_id AND dest.empresa_id=t.empresa_id AND dest.codigo_iso='DOP'
 WHERE t.tenant_id=:tenant AND t.empresa_id=:empresa AND t.fecha=d.fecha AND t.activo AND t.tasa>0
 AND ((t.moneda_origen_id=d.currency_id AND t.moneda_destino_id=dest.id) OR (t.moneda_destino_id=d.currency_id AND t.moneda_origen_id=dest.id))
 ORDER BY (t.moneda_origen_id=d.currency_id) DESC,t.id LIMIT 1
)fx ON true
LEFT JOIN LATERAL(
 SELECT jsonb_agg(jsonb_build_object('amount',l.amount,'classification',k.clasificacion,'mappingId',k.id,'taxId',l.tax_id) ORDER BY l.id) items FROM (
 SELECT id,tax_id,tax_amount amount FROM sales_invoice_line WHERE tenant_id=:tenant AND empresa_id=:empresa AND sales_invoice_id=d.id AND d.kind='INVOICE'
 UNION ALL SELECT x.id,il.tax_id,x.tax_amount FROM sales_return_line x JOIN sales_invoice_line il ON il.tenant_id=x.tenant_id AND il.empresa_id=x.empresa_id AND il.id=x.sales_invoice_line_id WHERE x.tenant_id=:tenant AND x.empresa_id=:empresa AND x.sales_return_id=d.id AND d.kind='CREDIT_NOTE'
 UNION ALL SELECT id,tax_id,tax_amount FROM sales_debit_note_line WHERE tenant_id=:tenant AND empresa_id=:empresa AND sales_debit_note_id=d.id AND d.kind='DEBIT_NOTE'
 )l LEFT JOIN fiscal_607_impuesto k ON k.tenant_id=:tenant AND k.empresa_id=:empresa AND k.impuesto_id=l.tax_id AND k.desde<=d.fecha AND (k.hasta IS NULL OR k.hasta>=d.fecha) AND NOT EXISTS(SELECT 1 FROM fiscal_607_impuesto nueva WHERE nueva.tenant_id=k.tenant_id AND nueva.empresa_id=k.empresa_id AND nueva.impuesto_id=k.impuesto_id AND nueva.desde>k.desde AND nueva.desde<=d.fecha)
)tax ON true
LEFT JOIN LATERAL(
 SELECT jsonb_agg(jsonb_build_object('type',x.method_type,'amount',x.amount) ORDER BY x.id) items FROM (
 SELECT a.id,a.method_type,a.amount FROM sales_payment_application a JOIN sales_payment p ON p.tenant_id=a.tenant_id AND p.empresa_id=a.empresa_id AND p.id=a.sales_payment_id
 WHERE a.tenant_id=:tenant AND a.empresa_id=:empresa AND p.sales_invoice_id=d.id AND p.status='CONFIRMED' AND d.kind='INVOICE'
 UNION ALL SELECT a.id,a.method_type,a.amount FROM sales_debit_note_payment a WHERE a.tenant_id=:tenant AND a.empresa_id=:empresa AND a.sales_debit_note_id=d.id AND d.kind='DEBIT_NOTE'
 )x
)pay ON true
LEFT JOIN LATERAL(
 SELECT jsonb_agg(jsonb_build_object('id',a.id,'receiptId',p.id,'date',p.receipt_date,'amount',a.amount,'received',p.received_amount,
 'payments',(SELECT jsonb_agg(jsonb_build_object('type',z.method_type,'amount',z.amount*a.amount/nullif(p.received_amount,0)) ORDER BY z.id)
 FROM customer_receipt_payment z WHERE z.tenant_id=p.tenant_id AND z.empresa_id=p.empresa_id AND z.customer_receipt_id=p.id)) ORDER BY p.receipt_date,a.id) items
 FROM customer_receipt_application a JOIN customer_receipt p ON p.tenant_id=a.tenant_id AND p.empresa_id=a.empresa_id AND p.id=a.customer_receipt_id
 JOIN customer_accounts_receivable ar ON ar.tenant_id=a.tenant_id AND ar.empresa_id=a.empresa_id AND ar.id=a.accounts_receivable_id
 WHERE a.tenant_id=:tenant AND a.empresa_id=:empresa AND a.sales_invoice_id=d.id AND NOT a.reversed AND p.status<>'VOIDED'
 AND ar.sales_debit_note_id IS NULL AND p.receipt_date<:toDate AND d.kind='INVOICE'
)rc ON true
LEFT JOIN LATERAL(
 SELECT jsonb_agg(to_jsonb(r)||jsonb_build_object('fiscalRate',CASE WHEN r.moneda='DOP' THEN 1 ELSE rfx.tasa END) ORDER BY r.fecha_fiscal,r.id) items
 FROM retencion_aplicada r
 LEFT JOIN LATERAL(
 SELECT CASE WHEN t.moneda_origen_id=mo.id THEN t.tasa ELSE 1/t.tasa END tasa FROM tasas_cambio t
 JOIN monedas mo ON mo.tenant_id=t.tenant_id AND mo.empresa_id=t.empresa_id AND mo.codigo_iso=r.moneda
 JOIN monedas dop ON dop.tenant_id=t.tenant_id AND dop.empresa_id=t.empresa_id AND dop.codigo_iso='DOP'
 WHERE t.tenant_id=r.tenant_id AND t.empresa_id=r.empresa_id AND t.fecha=r.fecha_fiscal AND t.activo AND t.tasa>0
 AND ((t.moneda_origen_id=mo.id AND t.moneda_destino_id=dop.id) OR (t.moneda_destino_id=mo.id AND t.moneda_origen_id=dop.id))
 ORDER BY (t.moneda_origen_id=mo.id) DESC,t.id LIMIT 1
 )rfx ON true
 WHERE r.tenant_id=:tenant AND r.empresa_id=:empresa AND r.documento_tipo='VENTA' AND r.documento_id=d.id AND r.direccion='SUFRIDA'
 AND r.fecha_fiscal<:toDate AND d.kind='INVOICE'
 AND NOT EXISTS(SELECT 1 FROM retencion_reversion v WHERE v.tenant_id=r.tenant_id AND v.empresa_id=r.empresa_id AND v.aplicada_id=r.id)
 AND (r.origen_tipo='VENTA' OR r.origen_tipo='COBRO' AND EXISTS(SELECT 1 FROM customer_receipt x WHERE x.tenant_id=r.tenant_id AND x.empresa_id=r.empresa_id AND x.id=r.origen_id AND x.status<>'VOIDED'))
)rt ON true
ORDER BY d.fecha,d.id
