-- Observed operational events only. These dates are labelled by event and are NOT tax recognition rules.
WITH documentos AS (
 SELECT 'VENTA'::text origen,i.id,i.internal_number numero,'EMISION'::text evento,i.invoice_date fecha,i.currency_id,
 i.total-i.tax_total base,i.tax_total impuestos,i.total importe,i.status estado,NULL::uuid relacionado,
 jsonb_build_object('fechaEmision',i.invoice_date,'estado',i.status,'conversionHistorica',to_jsonb(i)->'fiscal_607_currency_snapshot') evidencia
 FROM sales_invoice i WHERE i.tenant_id=:tenant AND i.empresa_id=:company AND i.invoice_date>=:desde AND i.invoice_date<:hasta AND i.status IN ('CONFIRMED','VOIDED')
 UNION ALL
 SELECT 'COMPRA',i.id,i.internal_number,'EMISION',i.invoice_date,i.currency_id,i.total-i.tax_total,i.tax_total,i.total,i.status,NULL::uuid,
 jsonb_build_object('fechaEmision',i.invoice_date,'estado',i.status,'clasificacionHistorica',i.fiscal_606_snapshot)
 FROM purchase_invoice i WHERE i.tenant_id=:tenant AND i.empresa_id=:company AND i.invoice_date>=:desde AND i.invoice_date<:hasta AND i.status IN ('REGISTERED','VOIDED')
 UNION ALL
 SELECT 'NOTA_CREDITO_VENTA',n.id,n.credit_note_number,CASE WHEN n.issue_date IS NULL THEN 'CONFIRMACION_NOTA' ELSE 'EMISION_NOTA' END,coalesce(n.issue_date,(n.confirmed_at AT TIME ZONE 'America/Santo_Domingo')::date),n.currency_id,
 -(n.amount-coalesce(r.tax_total,l.impuesto)), -coalesce(r.tax_total,l.impuesto),-n.amount,n.status,n.sales_invoice_id,
 jsonb_build_object('facturaRelacionada',n.sales_invoice_id,'devolucionRelacionada',n.sales_return_id,'origenNota',n.origin_kind,'fechaEmision',n.issue_date,'fechaConfirmacion',n.confirmed_at)
 FROM sales_credit_note n LEFT JOIN sales_return r ON r.tenant_id=n.tenant_id AND r.empresa_id=n.empresa_id AND r.id=n.sales_return_id
 LEFT JOIN LATERAL(SELECT sum(tax_amount) impuesto FROM sales_credit_note_line x WHERE x.tenant_id=n.tenant_id AND x.empresa_id=n.empresa_id AND x.sales_credit_note_id=n.id)l ON true
 WHERE n.tenant_id=:tenant AND n.empresa_id=:company AND coalesce(n.issue_date,(n.confirmed_at AT TIME ZONE 'America/Santo_Domingo')::date)>=:desde AND coalesce(n.issue_date,(n.confirmed_at AT TIME ZONE 'America/Santo_Domingo')::date)<:hasta
 UNION ALL
 SELECT 'NOTA_DEBITO_VENTA',n.id,n.debit_note_number,'NOTA',n.issue_date,n.currency_id,n.amount-l.impuesto,l.impuesto,n.amount,n.status,n.sales_invoice_id,
 jsonb_build_object('facturaRelacionada',n.sales_invoice_id,'fechaEmision',n.issue_date,'fechaConfirmacion',n.confirmed_at,'fechaAnulacion',n.annulled_at)
 FROM sales_debit_note n LEFT JOIN LATERAL(SELECT sum(tax_amount) impuesto FROM sales_debit_note_line x WHERE x.tenant_id=n.tenant_id AND x.empresa_id=n.empresa_id AND x.sales_debit_note_id=n.id)l ON true
 WHERE n.tenant_id=:tenant AND n.empresa_id=:company AND n.issue_date>=:desde AND n.issue_date<:hasta
 UNION ALL
 SELECT 'NOTA_CREDITO_COMPRA',n.id,n.internal_number,'NOTA',n.credit_date,n.currency_id,-(n.total-n.tax_total),-n.tax_total,-n.total,n.status,n.related_invoice_id,
 jsonb_build_object('facturaRelacionada',n.related_invoice_id,'fechaEmision',n.credit_date,'estado',n.status)
 FROM supplier_credit_note n WHERE n.tenant_id=:tenant AND n.empresa_id=:company AND n.credit_date>=:desde AND n.credit_date<:hasta AND n.status<>'DRAFT'
 UNION ALL
 SELECT 'COBRO',n.id,n.internal_number,'COBRO',n.receipt_date,n.currency_id,NULL::numeric,NULL::numeric,n.received_amount,n.status,NULL::uuid,
 jsonb_build_object('fechaCobro',n.receipt_date,'estado',n.status,'fechaAnulacion',n.voided_at,'aplicaciones',(SELECT coalesce(jsonb_agg(jsonb_build_object('id',a.id,'factura',a.sales_invoice_id,'cuenta',a.accounts_receivable_id,'importe',a.amount,'revertida',a.reversed) ORDER BY a.id),'[]'::jsonb) FROM customer_receipt_application a WHERE a.tenant_id=n.tenant_id AND a.empresa_id=n.empresa_id AND a.customer_receipt_id=n.id))
 FROM customer_receipt n WHERE n.tenant_id=:tenant AND n.empresa_id=:company AND n.receipt_date>=:desde AND n.receipt_date<:hasta
 UNION ALL
 SELECT 'PAGO',n.id,to_jsonb(n)->>'internal_number','PAGO',n.fecha,n.currency_id,NULL::numeric,NULL::numeric,n.monto,n.status,n.purchase_invoice_id,
 jsonb_build_object('fechaPago',n.fecha,'estado',n.status,'fechaAnulacion',n.voided_at,'aplicaciones',(SELECT coalesce(jsonb_agg(jsonb_build_object('id',a.id,'factura',a.purchase_invoice_id,'importe',a.amount,'revertida',a.reversed) ORDER BY a.id),'[]'::jsonb) FROM supplier_payment_application a WHERE a.tenant_id=n.tenant_id AND a.empresa_id=n.empresa_id AND a.supplier_payment_id=n.id))
 FROM supplier_payment n WHERE n.tenant_id=:tenant AND n.empresa_id=:company AND n.fecha>=:desde AND n.fecha<:hasta AND n.status<>'DRAFT'
), lineas AS (
 SELECT 'VENTA'::text origen,l.sales_invoice_id doc,l.id,to_jsonb(l)||jsonb_build_object('tax_name_snapshot',l.tax_name,'tax_rate_snapshot',l.tax_rate,'line_subtotal',l.subtotal) payload FROM sales_invoice_line l JOIN documentos d ON d.origen='VENTA' AND d.id=l.sales_invoice_id WHERE l.tenant_id=:tenant AND l.empresa_id=:company
 UNION ALL SELECT 'COMPRA',l.purchase_invoice_id,l.id,to_jsonb(l) FROM purchase_invoice_line l JOIN documentos d ON d.origen='COMPRA' AND d.id=l.purchase_invoice_id WHERE l.tenant_id=:tenant AND l.empresa_id=:company
 UNION ALL SELECT 'NOTA_DEBITO_VENTA',l.sales_debit_note_id,l.id,to_jsonb(l)||jsonb_build_object('tax_name_snapshot',l.tax_name,'tax_rate_snapshot',l.tax_rate,'line_subtotal',l.gross_amount-l.discount_amount) FROM sales_debit_note_line l JOIN documentos d ON d.origen='NOTA_DEBITO_VENTA' AND d.id=l.sales_debit_note_id WHERE l.tenant_id=:tenant AND l.empresa_id=:company
 UNION ALL SELECT 'NOTA_CREDITO_VENTA',l.sales_credit_note_id,l.id,to_jsonb(l)||jsonb_build_object('tax_id',il.tax_id,'tax_name_snapshot',il.tax_name,'tax_rate_snapshot',il.tax_rate,'line_subtotal',l.credited_amount-l.tax_amount)
 FROM sales_credit_note_line l JOIN documentos d ON d.origen='NOTA_CREDITO_VENTA' AND d.id=l.sales_credit_note_id AND d.evidencia->>'origenNota'='FINANCIAL'
 JOIN sales_invoice_line il ON il.tenant_id=l.tenant_id AND il.empresa_id=l.empresa_id AND il.id=l.sales_invoice_line_id WHERE l.tenant_id=:tenant AND l.empresa_id=:company
 UNION ALL SELECT 'NOTA_CREDITO_VENTA',d.id,l.id,to_jsonb(l)||jsonb_build_object('tax_id',il.tax_id,'tax_name_snapshot',il.tax_name,'tax_rate_snapshot',l.tax_rate,'line_subtotal',l.taxable_base_amount)
 FROM sales_return_line l JOIN documentos d ON d.origen='NOTA_CREDITO_VENTA' AND (d.evidencia->>'devolucionRelacionada')::uuid=l.sales_return_id AND d.evidencia->>'origenNota'='SALES_RETURN'
 JOIN sales_invoice_line il ON il.tenant_id=l.tenant_id AND il.empresa_id=l.empresa_id AND il.id=l.sales_invoice_line_id WHERE l.tenant_id=:tenant AND l.empresa_id=:company
 UNION ALL SELECT 'NOTA_CREDITO_COMPRA',l.supplier_credit_note_id,l.id,to_jsonb(l) FROM supplier_credit_note_line l JOIN documentos d ON d.origen='NOTA_CREDITO_COMPRA' AND d.id=l.supplier_credit_note_id WHERE l.tenant_id=:tenant AND l.empresa_id=:company
), impuestos AS (
 SELECT origen,doc,jsonb_agg(jsonb_build_object('linea',id,'impuestoId',payload->'tax_id','nombreHistorico',payload->'tax_name_snapshot','tasaHistorica',payload->'tax_rate_snapshot','importe',payload->'tax_amount','baseHistorica',payload->'line_subtotal') ORDER BY id) lineas FROM lineas GROUP BY origen,doc
), hechos AS (
 SELECT d.origen,d.id origen_id,d.numero,d.evento,d.fecha,m.codigo_iso moneda,d.base,d.impuestos,d.importe,d.estado,d.relacionado,
 d.evidencia||jsonb_build_object('impuestosHistoricos',coalesce(t.lineas,'[]'::jsonb),'reconocimientoFiscal','PENDIENTE_DE_VERIFICAR','ncf',cf.ncf,'estadoNcf',cf.estado,'encf',ec.encf,'estadoEcf',ec.estado) evidencia
 FROM documentos d LEFT JOIN monedas m ON m.tenant_id=:tenant AND m.empresa_id=:company AND m.id=d.currency_id
 LEFT JOIN impuestos t ON t.origen=d.origen AND t.doc=d.id
 LEFT JOIN LATERAL(SELECT c.ncf,c.estado FROM comprobante_fiscal_emitido c WHERE c.tenant_id=:tenant AND c.empresa_id=:company AND (c.origen_id=d.id OR c.origen_id=(d.evidencia->>'devolucionRelacionada')::uuid) ORDER BY (c.origen_id=d.id) DESC,c.emitido_en DESC,c.id LIMIT 1)cf ON true
 LEFT JOIN LATERAL(SELECT c.encf,c.dgii_status AS estado FROM comprobante_electronico c WHERE c.tenant_id=:tenant AND c.empresa_id=:company AND c.ambiente='PRODUCCION' AND (c.source_id=d.id OR c.source_id=(d.evidencia->>'devolucionRelacionada')::uuid) ORDER BY (c.source_id=d.id) DESC,c.creado_en DESC,c.id LIMIT 1)ec ON true
 UNION ALL
 SELECT 'RETENCION_'||r.direccion||'_'||r.tipo_snapshot,r.id,r.origen_numero,'RETENCION',r.fecha_fiscal,r.moneda,r.base_importe,r.importe,r.importe,'APLICADA',r.documento_id,
 jsonb_build_object('tipoImpuesto',r.tipo_snapshot,'direccion',r.direccion,'regla',r.regla_id,'versionRegla',r.regla_version_snapshot,'tasa',r.tasa_snapshot,'momento',r.momento_snapshot,'eventoOrigen',r.origen_id,'constancia','PENDIENTE_DE_VERIFICAR')
 FROM retencion_aplicada r WHERE r.tenant_id=:tenant AND r.empresa_id=:company AND ((r.fecha_fiscal>=:desde AND r.fecha_fiscal<:hasta) OR (r.fecha_fiscal IS NULL AND (r.aplicada_en AT TIME ZONE 'America/Santo_Domingo')::date>=:desde AND (r.aplicada_en AT TIME ZONE 'America/Santo_Domingo')::date<:hasta))
 UNION ALL
 SELECT 'REVERSO_RETENCION_'||r.direccion||'_'||r.tipo_snapshot,v.id,r.origen_numero,'REVERSO',v.fecha,r.moneda,-r.base_importe,-r.importe,-r.importe,'REVERTIDA',r.id,
 jsonb_build_object('retencionRelacionada',r.id,'tipoImpuesto',r.tipo_snapshot,'direccion',r.direccion,'fechaReversion',v.fecha)
 FROM retencion_reversion v JOIN retencion_aplicada r ON r.tenant_id=v.tenant_id AND r.empresa_id=v.empresa_id AND r.id=v.aplicada_id
 WHERE v.tenant_id=:tenant AND v.empresa_id=:company AND v.fecha>=:desde AND v.fecha<:hasta
)
SELECT * FROM hechos
