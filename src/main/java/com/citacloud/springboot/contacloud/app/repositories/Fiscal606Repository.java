package com.citacloud.springboot.contacloud.app.repositories;

import com.citacloud.springboot.contacloud.app.dto.Fiscal606Dto.*;
import com.citacloud.springboot.contacloud.app.security.TenantPrincipal;
import java.util.*;
import java.time.*;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** Proyección fiscal de documentos operativos; no existe un CRUD de filas 606. */
@Repository
public class Fiscal606Repository {
 private final NamedParameterJdbcTemplate jdbc;
 public Fiscal606Repository(NamedParameterJdbcTemplate jdbc){this.jdbc=new NamedParameterJdbcTemplate(Objects.requireNonNull(jdbc.getJdbcTemplate().getDataSource()));this.jdbc.getJdbcTemplate().setFetchSize(100);}
 private static final String FUENTES="""
 WITH documentos AS (
 SELECT f.id,f.tenant_id,f.empresa_id,f.supplier_id,f.branch_id,'COMPRA' AS documento,f.internal_number AS numero,
 f.fiscal_number AS ncf,null::varchar AS modificado,f.invoice_date AS fecha,f.tax_total AS impuesto,f.total,
 f.fiscal_606_snapshot AS snapshot,f.currency_id,f.payment_term_type_snapshot AS condicion
 FROM purchase_invoice f WHERE f.tenant_id=:tenant AND f.empresa_id=:empresa AND f.status='REGISTERED' AND NOT fiscal_es_servicio_exterior(f.fiscal_609_snapshot,f.fiscal_number)
 UNION ALL
 SELECT n.id,n.tenant_id,n.empresa_id,n.supplier_id,f.branch_id,'NOTA_CREDITO',n.internal_number,n.fiscal_number,
 f.fiscal_number,n.credit_date,n.tax_total,n.total,n.fiscal_606_snapshot,n.currency_id,'CREDIT'
 FROM supplier_credit_note n LEFT JOIN purchase_invoice f ON f.tenant_id=n.tenant_id AND f.empresa_id=n.empresa_id AND f.id=n.related_invoice_id
 WHERE n.tenant_id=:tenant AND n.empresa_id=:empresa AND n.status IN ('AVAILABLE','PARTIALLY_APPLIED','APPLIED') AND NOT fiscal_es_servicio_exterior(f.fiscal_609_snapshot,f.fiscal_number)
 ), pagos_documento AS (
 SELECT a.tenant_id,a.empresa_id,a.purchase_invoice_id documento_id,p.fecha,p.payment_method,a.amount
 FROM supplier_payment_application a JOIN supplier_payment p
 ON p.tenant_id=a.tenant_id AND p.empresa_id=a.empresa_id AND p.id=a.supplier_payment_id
 WHERE a.tenant_id=:tenant AND a.empresa_id=:empresa AND NOT a.reversed AND a.applied_at<:corte AND p.status NOT IN ('DRAFT','VOIDED') AND p.fecha<:hasta
 UNION ALL
 SELECT p.tenant_id,p.empresa_id,p.purchase_invoice_id,p.fecha,p.payment_method,p.monto
 FROM supplier_payment p WHERE p.tenant_id=:tenant AND p.empresa_id=:empresa AND p.purchase_invoice_id IS NOT NULL AND p.status NOT IN ('DRAFT','VOIDED') AND p.fecha<:hasta
 AND NOT EXISTS(SELECT 1 FROM supplier_payment_application a WHERE a.tenant_id=p.tenant_id AND a.empresa_id=p.empresa_id AND a.supplier_payment_id=p.id)
 ), pagos AS (
 SELECT tenant_id,empresa_id,documento_id,max(fecha) pago,min(fecha) primer_pago,sum(amount) pagado,string_agg(DISTINCT payment_method,',') medio
 FROM pagos_documento GROUP BY tenant_id,empresa_id,documento_id
 ), hechos AS (
 SELECT r.*,coalesce(r.documento_id,r.origen_id) compra_id FROM retencion_aplicada r
 WHERE r.tenant_id=:tenant AND r.empresa_id=:empresa AND r.direccion='PRACTICADA'
 AND (r.documento_tipo='COMPRA' OR r.documento_id IS NULL AND r.origen_tipo='COMPRA') AND r.aplicada_en<:corte
 AND NOT EXISTS(SELECT 1 FROM retencion_reversion v WHERE v.tenant_id=r.tenant_id AND v.empresa_id=r.empresa_id AND v.aplicada_id=r.id AND v.fecha<:hasta)
 ), retenciones_periodo AS (
 SELECT r.*,CASE WHEN r.momento_snapshot='PAGO' THEN r.fecha_fiscal ELSE p.primer_pago END fecha_reporte FROM hechos r LEFT JOIN pagos p ON p.tenant_id=r.tenant_id AND p.empresa_id=r.empresa_id AND p.documento_id=r.compra_id
 WHERE (r.momento_snapshot='PAGO' AND r.fecha_fiscal>=:desde AND r.fecha_fiscal<:hasta)
 OR (coalesce(r.momento_snapshot,'DOCUMENTO')='DOCUMENTO' AND p.primer_pago>=:desde AND p.primer_pago<:hasta)
 ), retenciones AS (
 SELECT tenant_id,empresa_id,compra_id,sum(importe) FILTER(WHERE tipo_snapshot='ISR') ret_isr,
 sum(importe) FILTER(WHERE tipo_snapshot='ITBIS') ret_itbis,string_agg(DISTINCT concepto_isr_snapshot,',') FILTER(WHERE tipo_snapshot='ISR') concepto_isr,
 max(fecha_reporte) fecha_retencion,bool_and(documento_id IS NOT NULL AND momento_snapshot='PAGO' AND politica_snapshot='PROPORCIONAL') parcial_soportado
 FROM retenciones_periodo GROUP BY tenant_id,empresa_id,compra_id
 ), cobertura AS (
 SELECT tenant_id,empresa_id,compra_id,sum(importe) retenido FROM hechos WHERE documento_id IS NOT NULL AND fecha_fiscal<:hasta GROUP BY tenant_id,empresa_id,compra_id
 ), fuentes AS (
 SELECT d.*,m.codigo_iso AS moneda,count(*) OVER(PARTITION BY d.tenant_id,d.empresa_id,d.snapshot->>'identificacion',d.ncf) AS duplicados,
 coalesce(r.fecha_retencion,p.pago) pago,p.medio,coalesce(p.pagado,0)+coalesce(c.retenido,0) pagado,
 coalesce(r.ret_itbis,0) ret_itbis,coalesce(r.ret_isr,0) ret_isr,r.concepto_isr,coalesce(r.parcial_soportado,false) parcial_soportado
 FROM documentos d JOIN monedas m ON m.tenant_id=d.tenant_id AND m.empresa_id=d.empresa_id AND m.id=d.currency_id
 LEFT JOIN pagos p ON p.tenant_id=d.tenant_id AND p.empresa_id=d.empresa_id AND p.documento_id=d.id
 LEFT JOIN retenciones r ON r.tenant_id=d.tenant_id AND r.empresa_id=d.empresa_id AND r.compra_id=d.id
 LEFT JOIN cobertura c ON c.tenant_id=d.tenant_id AND c.empresa_id=d.empresa_id AND c.compra_id=d.id
 WHERE d.tenant_id=:tenant AND d.empresa_id=:empresa
 )
 """;
 public java.util.stream.Stream<Origen> periodo(TenantPrincipal p,YearMonth periodo){
  var args=new HashMap<String,Object>();args.put("tenant",p.tenantId());args.put("empresa",p.empresaId());
  args.put("corte",periodo.plusMonths(1).atDay(1).atStartOfDay(ZoneId.of("America/Santo_Domingo")).toOffsetDateTime());args.put("desde",periodo.atDay(1));args.put("hasta",periodo.plusMonths(1).atDay(1));args.put("todas",p.accesoTodasSucursales());
  args.put("sucursales",p.sucursalIds().isEmpty()?Set.of(new UUID(0,0)):p.sucursalIds());
  return jdbc.queryForStream(FUENTES+"""
   SELECT * FROM fuentes WHERE ((fecha>=:desde AND fecha<:hasta) OR (pago>=:desde AND pago<:hasta AND (ret_itbis>0 OR ret_isr>0)))
   AND (:todas OR branch_id IN (:sucursales)) ORDER BY fecha,ncf,id
   """,args,(rs,n)->{
    var json=rs.getString("snapshot");var j=json==null?null:tools.jackson.databind.json.JsonMapper.builder().build().readTree(json);
    String medio=rs.getString("medio"),condicion=rs.getString("condicion"),doc=rs.getString("documento");
    String forma="NOTA_CREDITO".equals(doc)?"06":"CREDIT".equals(condicion)?"04":medio==null?null:medio.contains(",")?"07":switch(medio){case "CASH"->"01";case "CHECK","BANK_TRANSFER"->"02";case "CARD"->"03";default->null;};
    var pagado=rs.getBigDecimal("pagado");var total=rs.getBigDecimal("total");var pago=rs.getObject("pago",LocalDate.class);boolean pagoEnPeriodo=pago!=null&&!pago.isBefore(periodo.atDay(1))&&pago.isBefore(periodo.plusMonths(1).atDay(1));
    return new Origen(rs.getObject("id",UUID.class),rs.getObject("supplier_id",UUID.class),rs.getObject("branch_id",UUID.class),"COMPRAS",doc,rs.getString("numero"),
     texto(j,"identificacion"),texto(j,"nombre"),rs.getString("ncf"),rs.getString("modificado"),rs.getObject("fecha",LocalDate.class),rs.getObject("pago",LocalDate.class),
     decimal(j,"bienes"),decimal(j,"servicios"),rs.getBigDecimal("impuesto"),total,pagoEnPeriodo?rs.getBigDecimal("ret_itbis"):java.math.BigDecimal.ZERO,pagoEnPeriodo?rs.getBigDecimal("ret_isr"):java.math.BigDecimal.ZERO,
     texto(j==null?null:j.get("configuracion"),"tipoCompra"),texto(j==null?null:j.get("configuracion"),"impuesto"),texto(j==null?null:j.get("configuracion"),"tratamientoItbis"),forma,j!=null,"DOP".equals(rs.getString("moneda")),pago!=null&&pagado!=null&&pagado.signum()>0&&pagado.compareTo(total)<0,rs.getString("concepto_isr"),rs.getString("ncf")!=null&&texto(j,"identificacion")!=null&&rs.getLong("duplicados")>1,rs.getBoolean("parcial_soportado"));
   });
 }
 private static String texto(tools.jackson.databind.JsonNode j,String campo){return j==null||j.path(campo).isNull()||j.path(campo).isMissingNode()?null:j.path(campo).asString();}
 private static java.math.BigDecimal decimal(tools.jackson.databind.JsonNode j,String campo){var t=texto(j,campo);return t==null?null:new java.math.BigDecimal(t);}
}
