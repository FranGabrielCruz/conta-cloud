package com.citacloud.springboot.contacloud.app.repositories;
import com.citacloud.springboot.contacloud.app.dto.Fiscal608Dto.*;
import com.citacloud.springboot.contacloud.app.security.*;
import com.citacloud.springboot.contacloud.app.services.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import java.sql.*;
import java.time.*;
import java.util.*;
import java.util.stream.Stream;

@Repository
public class Fiscal608Repository {
 private final JdbcTemplate jdbc;private final NamedParameterJdbcTemplate consultas;
 public Fiscal608Repository(JdbcTemplate j){jdbc=j;consultas=new NamedParameterJdbcTemplate(Objects.requireNonNull(j.getDataSource()));consultas.getJdbcTemplate().setFetchSize(100);}
 private static final String SELECT="""
  SELECT a.*,c.secuencia_id,c.tipo_comprobante_id,c.estado estado_comprobante,
   CASE WHEN a.origen_tipo='NCF' THEN c.estado='ANULADO' WHEN a.origen_tipo='FACTURA' THEN f.status='VOIDED' ELSE false END origen_anulado,
   count(*) OVER(PARTITION BY a.ncf_snapshot)>1 duplicado
  FROM fiscal_anulacion a LEFT JOIN comprobante_fiscal_emitido c ON c.tenant_id=a.tenant_id AND c.empresa_id=a.empresa_id AND c.id=a.comprobante_id
  LEFT JOIN sales_invoice f ON a.origen_tipo='FACTURA' AND f.tenant_id=a.tenant_id AND f.empresa_id=a.empresa_id AND f.id=a.origen_id
  WHERE a.tenant_id=:tenant AND a.empresa_id=:empresa AND a.fecha_anulacion>=:desde AND a.fecha_anulacion<:hasta
  AND (:todas OR a.sucursal_id IN (:sucursales)) ORDER BY a.fecha_anulacion,a.ncf_snapshot,a.id
  """;
 public Stream<Anulacion> periodo(YearMonth mes){var p=TenantContext.principalActual();return consultas.queryForStream(SELECT,Map.of("tenant",p.tenantId(),"empresa",p.empresaId(),"desde",mes.atDay(1),"hasta",mes.plusMonths(1).atDay(1),"todas",p.accesoTodasSucursales(),"sucursales",p.sucursalIds().isEmpty()?Set.of(new UUID(0,0)):p.sucursalIds()),Fiscal608Repository::anulacion);}
 private static Anulacion anulacion(ResultSet r,int n)throws SQLException{return new Anulacion(r.getObject("id",UUID.class),r.getObject("comprobante_id",UUID.class),r.getObject("sucursal_id",UUID.class),r.getObject("tipo_comprobante_id",UUID.class),r.getString("ncf_snapshot"),"NCF".equals(r.getString("origen_tipo"))?null:r.getObject("fecha_emision",LocalDate.class),r.getObject("fecha_anulacion",LocalDate.class),r.getString("tipo_nombre_snapshot"),r.getString("prefijo_snapshot"),r.getString("version_formato"),r.getString("motivo_codigo"),r.getString("motivo_snapshot"),r.getObject("motivo_desde",LocalDate.class),r.getObject("motivo_hasta",LocalDate.class),r.getString("observacion"),r.getString("origen_modulo"),r.getString("origen_tipo"),r.getObject("origen_id",UUID.class),r.getString("origen_numero"),r.getObject("anulado_por",UUID.class),r.getObject("anulado_en",OffsetDateTime.class),r.getString("trace_id"),r.getString("estado_comprobante"),r.getBoolean("origen_anulado"),r.getBoolean("duplicado"),r.getObject("secuencia_id",UUID.class));}
 public List<Motivo> motivos(LocalDate fecha){return jdbc.query("SELECT codigo,nombre,vigente_desde,vigente_hasta FROM fiscal_motivo_anulacion WHERE version_formato=? AND activo AND vigente_desde<=? AND (vigente_hasta IS NULL OR vigente_hasta>=?) ORDER BY codigo",(r,n)->new Motivo(r.getString(1),r.getString(2),r.getObject(3,LocalDate.class),r.getObject(4,LocalDate.class)),Fiscal608Formato.VERSION,fecha,fecha);}
 public List<Motivo> motivosPeriodo(YearMonth mes){return jdbc.query("SELECT codigo,nombre,vigente_desde,vigente_hasta FROM fiscal_motivo_anulacion WHERE version_formato=? AND vigente_desde<=? AND (vigente_hasta IS NULL OR vigente_hasta>=?) ORDER BY codigo",(r,n)->new Motivo(r.getString(1),r.getString(2),r.getObject(3,LocalDate.class),r.getObject(4,LocalDate.class)),Fiscal608Formato.VERSION,mes.atEndOfMonth(),mes.atDay(1));}
 public List<TipoComprobante> tipos(){var p=TenantContext.principalActual();return jdbc.query("SELECT id,codigo,nombre,prefijo FROM tipos_comprobantes_fiscales WHERE tenant_id=? AND empresa_id=? ORDER BY nombre,id",(r,n)->new TipoComprobante(r.getObject(1,UUID.class),r.getString(2),r.getString(3),r.getString(4)),p.tenantId(),p.empresaId());}
 public Comprobante comprobante(UUID id,boolean bloquear){var p=TenantContext.principalActual();var filas=jdbc.query("SELECT * FROM comprobante_fiscal_emitido WHERE tenant_id=? AND empresa_id=? AND id=?"+(bloquear?" FOR UPDATE":""),Fiscal608Repository::comprobante,p.tenantId(),p.empresaId(),id);if(filas.isEmpty()||!visible(filas.getFirst().sucursalId()))throw new RecursoNoEncontradoException("Comprobante fiscal no encontrado.");return filas.getFirst();}
 public static Comprobante comprobante(ResultSet r,int n)throws SQLException{return new Comprobante(r.getObject("id",UUID.class),r.getObject("sucursal_id",UUID.class),r.getObject("tipo_comprobante_id",UUID.class),r.getObject("secuencia_id",UUID.class),r.getString("ncf"),r.getObject("fecha_emision",LocalDate.class),r.getString("tipo_nombre_snapshot"),r.getString("prefijo_snapshot"),r.getString("origen_modulo"),r.getString("origen_tipo"),r.getObject("origen_id",UUID.class),r.getString("origen_numero"),r.getString("estado"),r.getLong("version"));}
 public List<Comprobante> asignados(UUID secuencia,int pagina){var p=TenantContext.principalActual();return consultas.query("SELECT * FROM comprobante_fiscal_emitido WHERE tenant_id=:tenant AND empresa_id=:empresa AND secuencia_id=:secuencia AND (:todas OR sucursal_id IN (:sucursales)) ORDER BY emitido_en DESC,id LIMIT 10 OFFSET :offset",Map.of("tenant",p.tenantId(),"empresa",p.empresaId(),"secuencia",secuencia,"todas",p.accesoTodasSucursales(),"sucursales",p.sucursalIds().isEmpty()?Set.of(new UUID(0,0)):p.sucursalIds(),"offset",(long)pagina*10),Fiscal608Repository::comprobante);}
 private static boolean visible(UUID sucursal){return sucursal==null?TenantContext.principalActual().accesoTodasSucursales():EmpresaContext.permiteSucursal(sucursal);}
}
