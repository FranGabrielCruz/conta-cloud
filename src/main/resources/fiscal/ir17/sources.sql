-- Observations, NOT eligibility or recognition rules. Historical retention is never recalculated.
WITH retenciones AS (
 SELECT r.*,
  (SELECT coalesce(jsonb_agg(jsonb_build_object('id',v.id,'fecha',v.fecha) ORDER BY v.fecha,v.id),'[]'::jsonb)
   FROM retencion_reversion v WHERE v.tenant_id=r.tenant_id AND v.empresa_id=r.empresa_id AND v.aplicada_id=r.id) reversos
 FROM retencion_aplicada r WHERE r.tenant_id=:tenant AND r.empresa_id=:company
), asignaciones AS (
 SELECT a.id,p.id pago_id,a.purchase_invoice_id documento_id,a.amount importe,p.fecha,p.currency_id,p.status,
  a.reversed,a.reversed_at,p.voided_at,p.internal_number numero,a.applied_at
 FROM supplier_payment_application a JOIN supplier_payment p ON p.tenant_id=a.tenant_id AND p.empresa_id=a.empresa_id AND p.id=a.supplier_payment_id
 WHERE a.tenant_id=:tenant AND a.empresa_id=:company AND p.status<>'DRAFT'
 UNION ALL
 SELECT p.id,p.id,p.purchase_invoice_id,p.monto,p.fecha,p.currency_id,p.status,false,NULL::timestamptz,p.voided_at,p.internal_number,p.created_at
 FROM supplier_payment p WHERE p.tenant_id=:tenant AND p.empresa_id=:company AND p.status<>'DRAFT'
 AND NOT EXISTS(SELECT 1 FROM supplier_payment_application a WHERE a.tenant_id=p.tenant_id AND a.empresa_id=p.empresa_id AND a.supplier_payment_id=p.id)
), hechos AS (
 SELECT 'RETENCION_'||r.direccion||'_'||r.tipo_snapshot origen,r.id origen_id,r.origen_numero numero,'RETENCION'::text evento,
  r.fecha_fiscal fecha,r.moneda,r.base_importe base,r.importe impuestos,r.importe importe,'APLICADA'::text estado,r.documento_id relacionado,
  jsonb_build_object('tipoImpuesto',r.tipo_snapshot,'direccion',r.direccion,'concepto',r.concepto_isr_snapshot,'nombreHistorico',r.nombre_snapshot,
   'regla',r.regla_id,'versionRegla',r.regla_version_snapshot,'tasa',r.tasa_snapshot,'baseTipo',r.base_snapshot,'cobertura',r.cobertura_snapshot,
   'politica',r.politica_snapshot,'momento',r.momento_snapshot,'eventoOrigen',r.origen_id,'tipoOrigen',r.origen_tipo,
   'tipoDocumento',r.documento_tipo,'documento',r.documento_id,'asiento',r.asiento_id,'fechaFiscal',r.fecha_fiscal,'fechaRegistro',r.aplicada_en,
   'fechaFactura',coalesce(c.invoice_date,s.invoice_date),'fechaPago',p.fecha,'traceOrigen',r.trace_id,
   'reversos',r.reversos,'reconocimientoFiscal','PENDIENTE_DE_VERIFICAR') evidencia
 FROM retenciones r
 LEFT JOIN purchase_invoice c ON c.tenant_id=r.tenant_id AND c.empresa_id=r.empresa_id AND c.id=coalesce(r.documento_id,r.origen_id) AND coalesce(r.documento_tipo,r.origen_tipo)='COMPRA'
 LEFT JOIN sales_invoice s ON s.tenant_id=r.tenant_id AND s.empresa_id=r.empresa_id AND s.id=coalesce(r.documento_id,r.origen_id) AND coalesce(r.documento_tipo,r.origen_tipo)='VENTA'
 LEFT JOIN supplier_payment p ON p.tenant_id=r.tenant_id AND p.empresa_id=r.empresa_id AND p.id=r.origen_id AND r.origen_tipo='PAGO'
 WHERE (r.fecha_fiscal>=:desde AND r.fecha_fiscal<:hasta)
 OR (r.fecha_fiscal IS NULL AND (r.aplicada_en AT TIME ZONE 'America/Santo_Domingo')::date>=:desde AND (r.aplicada_en AT TIME ZONE 'America/Santo_Domingo')::date<:hasta)
 UNION ALL
 SELECT 'REVERSO_'||r.direccion||'_'||r.tipo_snapshot,v.id,r.origen_numero,'REVERSO',v.fecha,r.moneda,-r.base_importe,-r.importe,-r.importe,'REVERTIDA',r.id,
  jsonb_build_object('retencionRelacionada',r.id,'tipoImpuesto',r.tipo_snapshot,'direccion',r.direccion,'concepto',r.concepto_isr_snapshot,'fechaFiscalOriginal',r.fecha_fiscal,'fechaReversion',v.fecha,'fechaRegistroReversion',v.revertida_en,'tasa',r.tasa_snapshot,'versionRegla',r.regla_version_snapshot)
 FROM retencion_reversion v JOIN retenciones r ON r.id=v.aplicada_id
 WHERE v.tenant_id=:tenant AND v.empresa_id=:company AND v.fecha>=:desde AND v.fecha<:hasta
 UNION ALL
 SELECT 'COMPRA_CANDIDATA',f.id,f.internal_number,'DOCUMENTO',f.invoice_date,m.codigo_iso,NULL::numeric,NULL::numeric,f.total,f.status,f.supplier_id,
  jsonb_build_object('documento',f.id,'proveedor',f.supplier_id,'fechaFactura',f.invoice_date,'fechaRegistro',f.registered_at,'fechaAnulacion',f.voided_at,
   'ncf',f.fiscal_number,'exteriorHistorico',f.fiscal_609_snapshot->'extranjero',
   'sinIsrVinculado',NOT EXISTS(SELECT 1 FROM retenciones r WHERE r.direccion='PRACTICADA' AND r.tipo_snapshot='ISR' AND coalesce(r.documento_id,r.origen_id)=f.id),
   'elegibilidad','PENDIENTE','reconocimientoFiscal','PENDIENTE_DE_VERIFICAR')
 FROM purchase_invoice f LEFT JOIN monedas m ON m.tenant_id=f.tenant_id AND m.empresa_id=f.empresa_id AND m.id=f.currency_id
 WHERE f.tenant_id=:tenant AND f.empresa_id=:company AND f.status IN ('REGISTERED','VOIDED')
 AND ((f.invoice_date>=:desde AND f.invoice_date<:hasta) OR ((f.registered_at AT TIME ZONE 'America/Santo_Domingo')::date>=:desde AND (f.registered_at AT TIME ZONE 'America/Santo_Domingo')::date<:hasta))
 UNION ALL
 SELECT 'PAGO_CANDIDATO',a.id,a.numero,'ASIGNACION_PAGO',a.fecha,m.codigo_iso,NULL::numeric,NULL::numeric,a.importe,
  CASE WHEN a.reversed THEN 'REVERTIDA' ELSE a.status END,a.documento_id,
  jsonb_build_object('pago',a.pago_id,'asignacion',a.id,'documento',a.documento_id,'proveedor',f.supplier_id,'numeroDocumento',f.internal_number,
   'fechaFactura',f.invoice_date,'fechaPago',a.fecha,'fechaAsignacion',a.applied_at,'fechaReversion',a.reversed_at,'fechaAnulacion',a.voided_at,
   'exteriorHistorico',f.fiscal_609_snapshot->'extranjero','asignacionRevertida',a.reversed,
   'sinIsrVinculado',NOT EXISTS(SELECT 1 FROM retenciones r WHERE r.direccion='PRACTICADA' AND r.tipo_snapshot='ISR'
      AND ((r.origen_tipo='PAGO' AND r.origen_id=a.pago_id AND r.documento_id=a.documento_id) OR (r.origen_tipo='COMPRA' AND r.origen_id=a.documento_id))),
   'elegibilidad','PENDIENTE','reconocimientoFiscal','PENDIENTE_DE_VERIFICAR')
 FROM asignaciones a LEFT JOIN purchase_invoice f ON f.tenant_id=:tenant AND f.empresa_id=:company AND f.id=a.documento_id
 LEFT JOIN monedas m ON m.tenant_id=:tenant AND m.empresa_id=:company AND m.id=a.currency_id
 WHERE (a.fecha>=:desde AND a.fecha<:hasta)
 OR ((a.applied_at AT TIME ZONE 'America/Santo_Domingo')::date>=:desde AND (a.applied_at AT TIME ZONE 'America/Santo_Domingo')::date<:hasta)
 OR ((a.reversed_at AT TIME ZONE 'America/Santo_Domingo')::date>=:desde AND (a.reversed_at AT TIME ZONE 'America/Santo_Domingo')::date<:hasta)
 UNION ALL
 SELECT 'PAGO_SIN_ASIGNAR',p.id,p.internal_number,'PAGO',p.fecha,m.codigo_iso,NULL::numeric,NULL::numeric,p.monto-p.applied_amount,p.status,NULL::uuid,
  jsonb_build_object('pago',p.id,'proveedor',p.supplier_id,'fechaPago',p.fecha,'fechaAnulacion',p.voided_at,'sinIsrVinculado',true,'elegibilidad','PENDIENTE','reconocimientoFiscal','PENDIENTE_DE_VERIFICAR')
 FROM supplier_payment p LEFT JOIN monedas m ON m.tenant_id=p.tenant_id AND m.empresa_id=p.empresa_id AND m.id=p.currency_id
 WHERE p.tenant_id=:tenant AND p.empresa_id=:company AND p.status<>'DRAFT' AND p.monto>p.applied_amount
 AND p.fecha>=:desde AND p.fecha<:hasta
 AND EXISTS(SELECT 1 FROM supplier_payment_application a WHERE a.tenant_id=p.tenant_id AND a.empresa_id=p.empresa_id AND a.supplier_payment_id=p.id)
 UNION ALL
 SELECT 'EXTERIOR_REFERENCIA',h.id,h.snapshot->>'numero','PAGO_EXTERIOR',h.fecha,h.snapshot->>'moneda',NULL::numeric,NULL::numeric,
  (h.snapshot->>'original')::numeric,p.status,h.documento_id,
  jsonb_build_object('hechoExterior',h.id,'pago',h.pago_id,'asignacion',h.aplicacion_id,'documento',h.documento_id,'proveedor',h.proveedor_id,
   'fechaPago',h.fecha,'fechaFactura',h.snapshot->'documentoFecha','retenciones',h.snapshot->'retenciones','tasaContableHistorica',h.snapshot->'tasa',
   'tasaFiscalHistorica',h.snapshot->'tasaFiscal','fechaTasa',h.snapshot->'tasaFecha','clasificacionServicio',h.snapshot->'servicio',
   'aplicacionRevertida',a.reversed,'fechaReversion',a.reversed_at,'fechaAnulacion',p.voided_at,'tratamientoR9C','PENDIENTE_VERIFICACION')
 FROM fiscal_609_hecho h JOIN supplier_payment p ON p.tenant_id=h.tenant_id AND p.empresa_id=h.empresa_id AND p.id=h.pago_id
 LEFT JOIN supplier_payment_application a ON a.tenant_id=h.tenant_id AND a.empresa_id=h.empresa_id AND a.id=h.aplicacion_id
 WHERE h.tenant_id=:tenant AND h.empresa_id=:company AND h.fecha>=:desde AND h.fecha<:hasta
)
SELECT * FROM hechos
