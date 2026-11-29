package com.citacloud.springboot.contacloud.app.services;

import com.citacloud.springboot.contacloud.app.dto.Fiscal609Dto.*;
import com.citacloud.springboot.contacloud.app.security.*;
import com.citacloud.springboot.contacloud.app.errors.TraceContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.math.*;
import java.time.*;
import java.util.*;

/** Captura histórica en la misma transacción del pago; no genera contabilidad ni retenciones. */
@Service
public class Fiscal609HechoService {
 private final JdbcTemplate jdbc;private final AuditoriaService audit;
 public Fiscal609HechoService(JdbcTemplate j,AuditoriaService a){jdbc=j;audit=a;}
 @Transactional(propagation=Propagation.MANDATORY)
 public void validarDocumento(UUID id){
  var p=TenantContext.principalActual();var filas=jdbc.queryForList("SELECT f.branch_id,f.supplier_invoice_number,f.fiscal_609_config,s.fiscal_country,s.foreign_tax_type,s.tax_identification,coalesce(s.legal_name,s.trade_name) nombre FROM purchase_invoice f JOIN supplier s ON s.id=f.supplier_id AND s.tenant_id=f.tenant_id AND s.empresa_id=f.empresa_id WHERE f.tenant_id=? AND f.empresa_id=? AND f.id=? AND s.supplier_type='FOREIGN' AND (f.fiscal_number IS NULL OR trim(f.fiscal_number)='') FOR SHARE OF s",p.tenantId(),p.empresaId(),id);
  for(var f:filas){if(!EmpresaContext.permiteSucursal((UUID)f.get("branch_id")))throw new RecursoNoEncontradoException("Compra no encontrada.");if(f.get("fiscal_609_config")==null||f.get("fiscal_country")==null||f.get("foreign_tax_type")==null||!Fiscal609Formato.campo((String)f.get("tax_identification"),50)||!Fiscal609Formato.campo((String)f.get("nombre"),50)||!Fiscal609Formato.campo((String)f.get("supplier_invoice_number"),30))throw new ReglaNegocioException("Completa la clasificación del servicio y los datos fiscales del proveedor extranjero antes de registrar. El 609 admite razón social e identificación de hasta 50 caracteres y documento de hasta 30.");}
  if(!filas.isEmpty()&&Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM retencion_seleccion s JOIN regla_retencion r ON r.tenant_id=s.tenant_id AND r.empresa_id=s.empresa_id AND r.id=s.regla_id JOIN purchase_invoice f ON f.tenant_id=s.tenant_id AND f.empresa_id=s.empresa_id AND f.id=s.documento_id JOIN condiciones_pago c ON c.tenant_id=f.tenant_id AND c.empresa_id=f.empresa_id AND c.id=f.payment_term_id WHERE s.tenant_id=? AND s.empresa_id=? AND s.origen_tipo='COMPRA' AND s.origen_id=? AND c.tipo='CREDIT' AND r.momento='DOCUMENTO')",Boolean.class,p.tenantId(),p.empresaId(),id)))throw new ReglaNegocioException("Para un servicio exterior a crédito, selecciona las retenciones al confirmar el pago. Retira del borrador las retenciones documentales antes de registrar.");
 }
 @Transactional(propagation=Propagation.MANDATORY)
 public void conservar(UUID pago){
  var p=TenantContext.principalActual();
  // El pago ya está bloqueado por su servicio operativo. No se reconstruyen pagos antiguos al consultar.
  var fuentes=jdbc.queryForList("""
   WITH aplicaciones AS (
    SELECT a.id,a.purchase_invoice_id documento,a.amount FROM supplier_payment_application a
    WHERE a.tenant_id=? AND a.empresa_id=? AND a.supplier_payment_id=? AND NOT a.reversed
    UNION ALL SELECT p.id,p.purchase_invoice_id,p.monto FROM supplier_payment p
    WHERE p.tenant_id=? AND p.empresa_id=? AND p.id=? AND p.purchase_invoice_id IS NOT NULL
    AND NOT EXISTS(SELECT 1 FROM supplier_payment_application a WHERE a.tenant_id=p.tenant_id AND a.empresa_id=p.empresa_id AND a.supplier_payment_id=p.id)
   )
   SELECT a.id aplicacion,a.amount,f.id documento,f.supplier_id,f.branch_id,f.supplier_invoice_number numero,
    f.invoice_date,f.total,f.fiscal_609_snapshot,s.supplier_type,m.codigo_iso moneda,m.id moneda_id,m.moneda_base,p.fecha,
    p.id pago,p.purchase_invoice_id directo
   FROM aplicaciones a JOIN purchase_invoice f ON f.id=a.documento AND f.tenant_id=? AND f.empresa_id=?
   JOIN supplier_payment p ON p.id=? AND p.tenant_id=f.tenant_id AND p.empresa_id=f.empresa_id AND p.supplier_id=f.supplier_id AND p.currency_id=f.currency_id
   JOIN supplier s ON s.id=f.supplier_id AND s.tenant_id=f.tenant_id AND s.empresa_id=f.empresa_id
   JOIN monedas m ON m.id=p.currency_id AND m.tenant_id=f.tenant_id AND m.empresa_id=f.empresa_id
   WHERE p.status NOT IN ('DRAFT','VOIDED') AND f.status='REGISTERED' AND (f.fiscal_number IS NULL OR trim(f.fiscal_number)='')
   AND (fiscal_es_servicio_exterior(f.fiscal_609_snapshot,f.fiscal_number) OR f.fiscal_609_snapshot IS NULL AND s.supplier_type='FOREIGN')
   AND NOT EXISTS(SELECT 1 FROM fiscal_609_hecho h WHERE h.tenant_id=f.tenant_id AND h.empresa_id=f.empresa_id AND h.aplicacion_id=a.id)
   ORDER BY a.id
   """,p.tenantId(),p.empresaId(),pago,p.tenantId(),p.empresaId(),pago,p.tenantId(),p.empresaId(),pago);
  for(var f:fuentes){UUID documento=(UUID)f.get("documento"),sucursal=(UUID)f.get("branch_id");if(!EmpresaContext.permiteSucursal(sucursal))throw new RecursoNoEncontradoException("Documento de pago no encontrado.");
   var j=f.get("fiscal_609_snapshot")==null?tools.jackson.databind.json.JsonMapper.builder().build().createObjectNode():tools.jackson.databind.json.JsonMapper.builder().build().readTree(f.get("fiscal_609_snapshot").toString());var c=j.path("clasificacion");
   LocalDate fecha=((java.sql.Date)f.get("fecha")).toLocalDate();String moneda=(String)f.get("moneda");boolean base=Boolean.TRUE.equals(f.get("moneda_base"));
   UUID baseId=jdbc.queryForObject("SELECT id FROM monedas WHERE tenant_id=? AND empresa_id=? AND moneda_base",UUID.class,p.tenantId(),p.empresaId());
   BigDecimal tasa=base?BigDecimal.ONE:new com.citacloud.springboot.contacloud.app.repositories.AsientoContableRepository(new org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate(jdbc)).tasaExacta(p,(UUID)f.get("moneda_id"),baseId,fecha).orElse(null);LocalDate tasaFecha=fecha;
   if(tasa==null)throw new ReglaNegocioException("Registra una tasa de cambio vigente para confirmar el pago al exterior.");
   String monedaBase=jdbc.queryForObject("SELECT codigo_iso FROM monedas WHERE tenant_id=? AND empresa_id=? AND moneda_base",String.class,p.tenantId(),p.empresaId());
   var monedasFiscales=jdbc.queryForList("SELECT id FROM monedas WHERE tenant_id=? AND empresa_id=? AND codigo_iso='DOP' AND activo",UUID.class,p.tenantId(),p.empresaId());
   BigDecimal tasaFiscal="DOP".equals(monedaBase)?BigDecimal.ONE:monedasFiscales.isEmpty()?null:new com.citacloud.springboot.contacloud.app.repositories.AsientoContableRepository(new org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate(jdbc)).tasaExacta(p,baseId,monedasFiscales.getFirst(),fecha).orElse(null);
   if(tasaFiscal==null)throw new ReglaNegocioException("Configura la moneda y la tasa fiscal a pesos dominicanos para confirmar el pago al exterior.");
   if(f.get("directo")==null&&Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM retencion_aplicada r WHERE r.tenant_id=? AND r.empresa_id=? AND r.origen_tipo='COMPRA' AND r.origen_id=? AND r.importe>0 AND NOT EXISTS(SELECT 1 FROM retencion_reversion v WHERE v.tenant_id=r.tenant_id AND v.empresa_id=r.empresa_id AND v.aplicada_id=r.id))",Boolean.class,p.tenantId(),p.empresaId(),documento)))throw new ReglaNegocioException("El documento exterior conserva retenciones anteriores al pago. Resuelve su tratamiento mediante el flujo formal de origen antes de confirmar; el 609 no las omitirá ni las recalculará.");
   boolean retenidaAntes=Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM fiscal_609_hecho WHERE tenant_id=? AND empresa_id=? AND pago_id=? AND documento_id=?)",Boolean.class,p.tenantId(),p.empresaId(),pago,documento));
   var retenciones=retenidaAntes?List.<Map<String,Object>>of():jdbc.queryForList("""
    SELECT r.id,r.tipo_snapshot,r.importe,r.base_importe FROM retencion_aplicada r
    WHERE r.tenant_id=? AND r.empresa_id=? AND r.direccion='PRACTICADA'
    AND ((r.origen_tipo='PAGO' AND r.origen_id=? AND r.documento_id=?)
     OR ? AND r.origen_tipo='COMPRA' AND r.origen_id=?)
    AND NOT EXISTS(SELECT 1 FROM retencion_reversion v WHERE v.tenant_id=r.tenant_id AND v.empresa_id=r.empresa_id AND v.aplicada_id=r.id)
    ORDER BY r.id
    """,p.tenantId(),p.empresaId(),pago,documento,f.get("directo")!=null,documento);
   BigDecimal isr=BigDecimal.ZERO,renta=BigDecimal.ZERO,retenidoTotal=BigDecimal.ZERO;var ids=new ArrayList<UUID>();for(var r:retenciones){retenidoTotal=retenidoTotal.add((BigDecimal)r.get("importe"));if("ISR".equals(r.get("tipo_snapshot"))){ids.add((UUID)r.get("id"));isr=isr.add((BigDecimal)r.get("importe"));renta=renta.add((BigDecimal)r.get("base_importe"));}}
   // La aplicación conserva el efectivo neto; sumar UNA vez la retención del mismo pago/documento.
   BigDecimal original=((BigDecimal)f.get("amount")).add(retenidoTotal);UUID id=UUID.randomUUID();String servicio=texto(c,"servicio"),detalle=texto(c,"detalle");
   var o=new Origen(id,(UUID)f.get("supplier_id"),documento,pago,sucursal,texto(j,"proveedor"),texto(j,"tipoIdentificacion"),texto(j,"identificacion"),texto(j,"pais"),texto(j,"paisNombre"),servicio,nombre("fiscal_609_servicio",servicio),detalle,nombre("fiscal_609_detalle",detalle),c.path("relacionada").isBoolean()?c.path("relacionada").asBoolean():null,(String)f.get("numero"),((java.sql.Date)f.get("invoice_date")).toLocalDate(),fecha,importe(original,tasa),importe(renta,tasa),importe(isr,tasa),moneda,original,tasa,tasaFecha,monedaBase,List.copyOf(ids),Fiscal609Formato.VERSION,TraceContext.currentOrCreate(),true,tasaFiscal);
   int insertados=jdbc.update("INSERT INTO fiscal_609_hecho(id,tenant_id,empresa_id,aplicacion_id,pago_id,documento_id,proveedor_id,sucursal_id,fecha,snapshot,usuario_id,trace_id) VALUES(?,?,?,?,?,?,?,?,?,?::jsonb,?,?) ON CONFLICT(tenant_id,empresa_id,aplicacion_id) DO NOTHING",id,p.tenantId(),p.empresaId(),f.get("aplicacion"),pago,documento,o.proveedorId(),sucursal,fecha,FiscalExteriorService.json(o),p.usuarioId(),o.traceId());
   if(insertados==1){audit.registrar("ForeignPaymentCompleted","Fiscal609Hecho",id,FiscalExteriorService.json(o));org.slf4j.LoggerFactory.getLogger(getClass()).info("event=ForeignPaymentCompleted tenantId={} companyId={} paymentId={} documentId={} traceId={}",p.tenantId(),p.empresaId(),pago,documento,o.traceId());}
  }
 }
 private String nombre(String tabla,String codigo){var n=jdbc.queryForList("SELECT nombre FROM "+tabla+" WHERE codigo=?",String.class,codigo);return n.isEmpty()?null:n.getFirst();}
 // Conservar precisión intermedia: el TXT redondea una sola vez después de convertir a moneda fiscal.
 private static BigDecimal importe(BigDecimal v,BigDecimal t){return v.multiply(t);}
 private static String texto(tools.jackson.databind.JsonNode j,String campo){return j.path(campo).isMissingNode()||j.path(campo).isNull()?null:j.path(campo).asString();}
}
