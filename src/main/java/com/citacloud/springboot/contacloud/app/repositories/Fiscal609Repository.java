package com.citacloud.springboot.contacloud.app.repositories;

import com.citacloud.springboot.contacloud.app.dto.Fiscal609Dto.*;
import com.citacloud.springboot.contacloud.app.security.*;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import java.util.*;
import java.time.*;

@Repository
public class Fiscal609Repository {
 private final NamedParameterJdbcTemplate jdbc;
 public Fiscal609Repository(NamedParameterJdbcTemplate j){jdbc=new NamedParameterJdbcTemplate(Objects.requireNonNull(j.getJdbcTemplate().getDataSource()));jdbc.getJdbcTemplate().setFetchSize(100);}
 public java.util.stream.Stream<Origen> periodo(YearMonth mes){var p=TenantContext.principalActual();var args=new HashMap<String,Object>();args.put("tenant",p.tenantId());args.put("empresa",p.empresaId());args.put("desde",mes.atDay(1));args.put("hasta",mes.plusMonths(1).atDay(1));args.put("todas",p.accesoTodasSucursales());args.put("sucursales",p.sucursalIds().isEmpty()?Set.of(new UUID(0,0)):p.sucursalIds());
  return jdbc.queryForStream("""
   SELECT h.snapshot||jsonb_build_object('vigente',NOT EXISTS(
    SELECT 1 FROM retencion_reversion v WHERE v.tenant_id=h.tenant_id AND v.empresa_id=h.empresa_id
    AND v.aplicada_id::text IN (SELECT jsonb_array_elements_text(h.snapshot->'retenciones')))) AS snapshot FROM fiscal_609_hecho h
   JOIN supplier_payment p ON p.tenant_id=h.tenant_id AND p.empresa_id=h.empresa_id AND p.id=h.pago_id
   JOIN purchase_invoice f ON f.tenant_id=h.tenant_id AND f.empresa_id=h.empresa_id AND f.id=h.documento_id
   LEFT JOIN supplier_payment_application a ON a.tenant_id=h.tenant_id AND a.empresa_id=h.empresa_id AND a.id=h.aplicacion_id
   WHERE h.tenant_id=:tenant AND h.empresa_id=:empresa AND h.fecha>=:desde AND h.fecha<:hasta
    AND p.status NOT IN ('DRAFT','VOIDED') AND f.status='REGISTERED' AND (a.id IS NULL OR NOT a.reversed)
    AND (:todas OR h.sucursal_id IN (:sucursales)) ORDER BY h.fecha,h.id
   """,args,(r,n)->tools.jackson.databind.json.JsonMapper.builder().build().readValue(r.getString(1),Origen.class));
 }
}
