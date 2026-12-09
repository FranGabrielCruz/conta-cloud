package com.citacloud.springboot.contacloud.app.repositories;

import com.citacloud.springboot.contacloud.app.dto.Fiscal608Dto.*;
import com.citacloud.springboot.contacloud.app.dto.Fiscal608ContextoDto.*;
import com.citacloud.springboot.contacloud.app.dto.Fiscal607ContextDto.*;
import com.citacloud.springboot.contacloud.app.security.TenantContext;
import com.citacloud.springboot.contacloud.app.services.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import java.time.*;
import java.util.*;

/** Tenant-scoped source reconciliation, immutable snapshots and database pagination. */
public class Fiscal608SnapshotRepository {
 private final JdbcTemplate jdbc;
 public Fiscal608SnapshotRepository(JdbcTemplate jdbc){this.jdbc=jdbc;}
 public long revision(boolean lock){var p=TenantContext.principalActual();return jdbc.queryForObject("SELECT revision FROM fiscal_608_revision WHERE tenant_id=? AND empresa_id=?"+(lock?" FOR UPDATE":""),Long.class,p.tenantId(),p.empresaId());}
 public CompanyFacts facts(YearMonth period){return new EmpresaFiscalRepository(jdbc).facts(period);}
 public List<Contrato> contratos(YearMonth period){return jdbc.query("SELECT * FROM fiscal_608_contrato WHERE desde<=? AND (hasta IS NULL OR hasta>=?)",(r,n)->new Contrato(r.getString("version"),r.getString("regla_version"),r.getString("catalogo_version"),r.getObject("desde",LocalDate.class),r.getObject("hasta",LocalDate.class),Certificacion.valueOf(r.getString("certificacion")),r.getString("fecha_detalle")==null?FechaDetalle.UNRESOLVED:FechaDetalle.valueOf(r.getString("fecha_detalle")),r.getString("codificacion"),r.getString("salto"),(Boolean)r.getObject("salto_final"),r.getString("nombre_archivo"),r.getInt("limite"),r.getString("generador_version"),r.getString("evidencia_sha256"),r.getObject("evidencia_desde",LocalDate.class),r.getObject("evidencia_hasta",LocalDate.class),r.getArray("escenarios")==null?List.of():List.of((String[])r.getArray("escenarios").getArray())),period.atEndOfMonth(),period.atDay(1));}
 public Cobertura cobertura(YearMonth period,long revision){var p=TenantContext.principalActual();
  long unmatched=jdbc.queryForObject("""
   SELECT count(*) FROM comprobante_fiscal_emitido c
   WHERE c.tenant_id=? AND c.empresa_id=? AND c.estado='ANULADO' AND c.fecha_emision<?
   AND NOT EXISTS(SELECT 1 FROM fiscal_anulacion a WHERE a.tenant_id=c.tenant_id AND a.empresa_id=c.empresa_id AND a.comprobante_id=c.id)
   """,Long.class,p.tenantId(),p.empresaId(),period.plusMonths(1).atDay(1));
  unmatched+=jdbc.queryForObject("SELECT count(*) FROM comprobante_fiscal_emitido c JOIN sales_invoice f ON f.tenant_id=c.tenant_id AND f.empresa_id=c.empresa_id AND f.id=c.origen_id WHERE c.tenant_id=? AND c.empresa_id=? AND c.origen_tipo='FACTURA' AND c.estado<>'ANULADO' AND f.status='VOIDED' AND c.fecha_emision<?",Long.class,p.tenantId(),p.empresaId(),period.plusMonths(1).atDay(1));
  long uncertain=jdbc.queryForObject("""
   SELECT count(*) FROM (
    SELECT coalesce(encf,'ECF:'||id::text) identity FROM comprobante_electronico
    WHERE tenant_id=? AND empresa_id=? AND ambiente='PRODUCCION' AND fecha<=?
    AND (processing_status IN ('SENDING','SENT','PROCESSING')
      OR processing_status='TECHNICAL_ERROR' AND (sent_at IS NOT NULL OR attempt_count>0)
      OR processing_status='COMPLETED' AND coalesce(dgii_status,'') NOT IN ('ACCEPTED','CONDITIONALLY_ACCEPTED','REJECTED'))
    UNION
    SELECT a.ncf_snapshot FROM fiscal_anulacion a WHERE a.tenant_id=? AND a.empresa_id=?
    AND a.fecha_anulacion>=? AND a.fecha_anulacion<? AND a.ncf_snapshot LIKE 'E%'
    AND NOT EXISTS(SELECT 1 FROM comprobante_electronico e WHERE e.tenant_id=a.tenant_id AND e.empresa_id=a.empresa_id
      AND e.encf=a.ncf_snapshot AND e.ambiente='PRODUCCION' AND e.processing_status='COMPLETED'
      AND e.dgii_status IN ('ACCEPTED','CONDITIONALLY_ACCEPTED','REJECTED'))
   ) pending
   """,Long.class,p.tenantId(),p.empresaId(),period.atEndOfMonth(),p.tenantId(),p.empresaId(),period.atDay(1),period.plusMonths(1).atDay(1));
  return new Cobertura(revision,List.of("fiscal_anulacion","comprobante_fiscal_emitido","secuencias","comprobante_electronico"),OffsetDateTime.now(ZoneId.of("America/Santo_Domingo")),unmatched,uncertain,p.accesoTodasSucursales());
 }
 public long emitidosTradicionales(YearMonth period){var p=TenantContext.principalActual();return jdbc.queryForObject("SELECT count(*) FROM comprobante_fiscal_emitido WHERE tenant_id=? AND empresa_id=? AND origen_tipo='FACTURA' AND ncf LIKE 'B%' AND fecha_emision>=? AND fecha_emision<?",Long.class,p.tenantId(),p.empresaId(),period.atDay(1),period.plusMonths(1).atDay(1));}
 public Dataset latest(YearMonth period){var p=TenantContext.principalActual();var rows=jdbc.query("SELECT id,periodo,version,source_revision,estado,hash,calculado_en,jsonb_set(snapshot,'{registros}','[]'::jsonb) snapshot FROM fiscal_608_dataset WHERE tenant_id=? AND empresa_id=? AND periodo=? ORDER BY version DESC LIMIT 1",Fiscal608SnapshotRepository::map,p.tenantId(),p.empresaId(),period.toString());return rows.isEmpty()?null:rows.getFirst();}
 public Dataset dataset(YearMonth period,long version){var p=TenantContext.principalActual();var rows=jdbc.query("SELECT * FROM fiscal_608_dataset WHERE tenant_id=? AND empresa_id=? AND periodo=? AND version=?",Fiscal608SnapshotRepository::map,p.tenantId(),p.empresaId(),period.toString(),version);if(rows.isEmpty())throw new RecursoNoEncontradoException("Versión 608 no encontrada.");return rows.getFirst();}
 public Pagina pagina(UUID dataset,Clasificacion category,Filtro filter){var p=TenantContext.principalActual();var args=new HashMap<String,Object>();args.put("tenant",p.tenantId());args.put("company",p.empresaId());args.put("id",dataset);args.put("category",category==null?null:category.name());args.put("reason",filter.motivo());args.put("type",filter.tipo()==null?null:filter.tipo().toString());args.put("search",Objects.toString(filter.buscar(),"").trim().toLowerCase(Locale.ROOT));args.put("size",filter.tamano());args.put("offset",(long)filter.pagina()*filter.tamano());
  return new NamedParameterJdbcTemplate(jdbc).queryForObject("""
   WITH filtered AS MATERIALIZED (
    SELECT item,position FROM fiscal_608_dataset d CROSS JOIN LATERAL jsonb_array_elements(d.snapshot->'registros') WITH ORDINALITY r(item,position)
    WHERE d.tenant_id=:tenant AND d.empresa_id=:company AND d.id=:id
    AND (CAST(:category AS text) IS NULL OR item->>'clasificacion'=:category)
    AND (CAST(:reason AS text) IS NULL OR item#>>'{registro,origen,motivoCodigo}'=:reason)
    AND (CAST(:type AS text) IS NULL OR item#>>'{registro,origen,tipoId}'=:type)
    AND (:search='' OR position(CAST(:search AS text) IN lower(concat_ws(' ',item#>>'{registro,origen,ncf}',item#>>'{registro,origen,numero}',item->>'tipoOrigen')))>0)
   ) SELECT (SELECT count(*) FROM filtered),coalesce((SELECT jsonb_agg(item ORDER BY position) FROM (SELECT * FROM filtered ORDER BY position LIMIT :size OFFSET :offset) page),'[]'::jsonb)
   """,args,(r,n)->new Pagina(List.of(tools.jackson.databind.json.JsonMapper.builder().build().readValue(r.getString(2),Evaluacion[].class)),r.getLong(1)));
 }
 public Dataset save(Snapshot snapshot,long revision,EstadoDataset status){var p=TenantContext.principalActual();String period=snapshot.periodo().toString();
  jdbc.update("INSERT INTO fiscal_608_periodo(tenant_id,empresa_id,periodo) VALUES(?,?,?) ON CONFLICT DO NOTHING",p.tenantId(),p.empresaId(),period);
  long version=jdbc.queryForObject("UPDATE fiscal_608_periodo SET ultima_version=ultima_version+1 WHERE tenant_id=? AND empresa_id=? AND periodo=? RETURNING ultima_version",Long.class,p.tenantId(),p.empresaId(),period);
  String json=tools.jackson.databind.json.JsonMapper.builder().build().writeValueAsString(snapshot);String hash=CommandFingerprint.sha256(json);UUID id=UUID.randomUUID();
  jdbc.update("INSERT INTO fiscal_608_dataset(id,tenant_id,empresa_id,periodo,version,source_revision,estado,snapshot,hash,usuario_id,trace_id) VALUES(?,?,?,?,?,?,?,CAST(? AS jsonb),?,?,?)",id,p.tenantId(),p.empresaId(),period,version,revision,status.name(),json,hash,p.usuarioId(),com.citacloud.springboot.contacloud.app.errors.TraceContext.currentOrCreate());return dataset(snapshot.periodo(),version);
 }
 private static Dataset map(java.sql.ResultSet r,int n)throws java.sql.SQLException{return new Dataset(r.getObject("id",UUID.class),YearMonth.parse(r.getString("periodo")),r.getLong("version"),r.getLong("source_revision"),EstadoDataset.valueOf(r.getString("estado")),r.getString("hash"),r.getObject("calculado_en",OffsetDateTime.class),tools.jackson.databind.json.JsonMapper.builder().build().readValue(r.getString("snapshot"),Snapshot.class));}
}
