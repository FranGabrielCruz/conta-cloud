package com.citacloud.springboot.contacloud.app.repositories;
import com.citacloud.springboot.contacloud.app.dto.RetencionReporteDto.*;
import com.citacloud.springboot.contacloud.app.models.TiposRetencion.*;
import com.citacloud.springboot.contacloud.app.security.TenantPrincipal;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.data.domain.*;
import java.time.*;
import java.util.*;

/** Adaptador común de hechos para declaraciones; no constituye un generador oficial. */
@Repository
public class RetencionReporteRepository {
 private final NamedParameterJdbcTemplate jdbc;
 public RetencionReporteRepository(NamedParameterJdbcTemplate jdbc){this.jdbc=jdbc;}
 public Page<Hecho> consultar(TenantPrincipal p,Destino destino,YearMonth mes,int pagina){
  var args=new HashMap<String,Object>();args.put("tenant",p.tenantId());args.put("empresa",p.empresaId());args.put("desde",mes.atDay(1));args.put("hasta",mes.plusMonths(1).atDay(1));args.put("todas",p.accesoTodasSucursales());args.put("sucursales",p.sucursalIds().isEmpty()?Set.of(new UUID(0,0)):p.sucursalIds());args.put("offset",Math.multiplyExact((long)pagina,10L));
  String criterio=switch(destino){case IR17->"a.direccion='PRACTICADA' AND a.tipo_snapshot='ISR'";case IT1->"a.tipo_snapshot='ITBIS'";case FORMATO_607->"a.direccion='SUFRIDA' AND coalesce(a.documento_tipo,a.origen_tipo)='VENTA'";};
  String fuente="""
   FROM retencion_aplicada a JOIN (
    SELECT tenant_id,empresa_id,id,branch_id,'COMPRA' tipo FROM purchase_invoice
    UNION ALL SELECT tenant_id,empresa_id,id,branch_id,'VENTA' tipo FROM sales_invoice
   ) d ON d.tenant_id=a.tenant_id AND d.empresa_id=a.empresa_id AND d.id=coalesce(a.documento_id,a.origen_id) AND d.tipo=coalesce(a.documento_tipo,a.origen_tipo)
   WHERE a.tenant_id=:tenant AND a.empresa_id=:empresa AND (:todas OR d.branch_id IN (:sucursales))
   AND coalesce(a.fecha_fiscal,(a.aplicada_en AT TIME ZONE 'America/Santo_Domingo')::date)>=:desde
   AND coalesce(a.fecha_fiscal,(a.aplicada_en AT TIME ZONE 'America/Santo_Domingo')::date)<:hasta
   AND NOT EXISTS(SELECT 1 FROM retencion_reversion v WHERE v.tenant_id=a.tenant_id AND v.empresa_id=a.empresa_id AND v.aplicada_id=a.id AND v.fecha<:hasta)
   AND
   """+criterio;
  Long total=jdbc.queryForObject("SELECT count(*) "+fuente,args,Long.class);
  var filas=jdbc.query("SELECT a.*,coalesce(a.fecha_fiscal,(a.aplicada_en AT TIME ZONE 'America/Santo_Domingo')::date) fecha_reporte "+fuente+" ORDER BY fecha_reporte,a.id LIMIT 10 OFFSET :offset",args,(r,n)->new Hecho(r.getObject("id",UUID.class),r.getObject("documento_id",UUID.class),r.getString("documento_tipo"),r.getObject("origen_id",UUID.class),r.getString("origen_tipo"),r.getObject("asiento_id",UUID.class),r.getObject("fecha_reporte",LocalDate.class),r.getString("moneda"),Tipo.valueOf(r.getString("tipo_snapshot")),Direccion.valueOf(r.getString("direccion")),r.getString("nombre_snapshot"),r.getBigDecimal("base_importe"),r.getBigDecimal("tasa_snapshot"),r.getBigDecimal("importe"),r.getString("concepto_isr_snapshot"),r.getString("trace_id")));
  return new PageImpl<>(filas,PageRequest.of(pagina,10),total==null?0:total);
 }
}
