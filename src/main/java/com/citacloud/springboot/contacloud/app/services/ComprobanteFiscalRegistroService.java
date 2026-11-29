package com.citacloud.springboot.contacloud.app.services;
import com.citacloud.springboot.contacloud.app.dto.Fiscal608Dto.*;
import com.citacloud.springboot.contacloud.app.repositories.Fiscal608Repository;
import com.citacloud.springboot.contacloud.app.security.*;
import com.citacloud.springboot.contacloud.app.errors.TraceContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.*;
import java.time.*;
import java.util.*;

/** Registro de números efectivamente asignados. No reconstruye números históricos desde contadores. */
@Service
public class ComprobanteFiscalRegistroService {
 private final JdbcTemplate jdbc;private final Fiscal608Repository repo;private final AuditoriaService audit;
 public ComprobanteFiscalRegistroService(JdbcTemplate jdbc,Fiscal608Repository repo,AuditoriaService audit){this.jdbc=jdbc;this.repo=repo;this.audit=audit;}
 @Transactional(propagation=Propagation.MANDATORY)
 public void conservarNumero(UUID secuencia,String ncf){
  if(ncf==null||!ncf.matches("B[0-9]{10}"))return;
  registrar(secuencia,ncf,null,null,null,null,null);
 }
 @Transactional(propagation=Propagation.MANDATORY)
 public void emitirFactura(UUID factura,UUID tipo){
  if(tipo==null)return;var p=TenantContext.principalActual();if(!p.permisos().contains("facturas.cobrar"))throw new org.springframework.security.access.AccessDeniedException("No tienes permiso para emitir comprobantes de venta.");
  var f=jdbc.query("SELECT branch_id,internal_number,invoice_date,status FROM sales_invoice WHERE tenant_id=? AND empresa_id=? AND id=? FOR UPDATE",(r,n)->new Object[]{r.getObject(1,UUID.class),r.getString(2),r.getObject(3,LocalDate.class),r.getString(4)},p.tenantId(),p.empresaId(),factura);
  if(f.isEmpty()||!EmpresaContext.permiteSucursal((UUID)f.getFirst()[0]))throw new RecursoNoEncontradoException("Factura no encontrada.");if(!"CONFIRMED".equals(f.getFirst()[3]))throw new ReglaNegocioException("Solo se asigna un comprobante al confirmar la factura.");
  Long electronica=jdbc.queryForObject("SELECT count(*) FROM configuracion_ecf WHERE tenant_id=? AND empresa_id=? AND habilitada",Long.class,p.tenantId(),p.empresaId());if(electronica!=null&&electronica>0)throw new ReglaNegocioException("La empresa tiene emisión electrónica activa. Utiliza su flujo e-CF sin asignar un NCF tradicional adicional.");
  var rangos=jdbc.query("SELECT s.id,s.valor_actual,s.numero_final,s.longitud,c.prefijo FROM secuencias s JOIN tipos_comprobantes_fiscales c ON c.tenant_id=s.tenant_id AND c.empresa_id=s.empresa_id AND c.id=s.tipo_comprobante_id WHERE s.tenant_id=? AND s.empresa_id=? AND c.id=? AND c.activo AND s.activo AND (s.sucursal_id IS NULL OR s.sucursal_id=?) AND (s.fecha_vencimiento IS NULL OR s.fecha_vencimiento>=?) ORDER BY s.id FOR UPDATE OF s",(r,n)->new Object[]{r.getObject(1,UUID.class),r.getLong(2),r.getObject(3,Long.class),r.getInt(4),r.getString(5)},p.tenantId(),p.empresaId(),tipo,f.getFirst()[0],f.getFirst()[2]);
  if(rangos.size()!=1)throw new ReglaNegocioException("Configura un único rango NCF vigente para el comprobante seleccionado.");var s=rangos.getFirst();String prefijo=(String)s[4];if(!Set.of("B01","B02","B14","B15","B16","B17").contains(prefijo)||(int)s[3]!=8)throw new ReglaNegocioException("El tipo seleccionado no corresponde a un NCF tradicional de factura de venta.");
  long siguiente=Math.addExact((long)s[1],1);Long fin=(Long)s[2];if(fin!=null&&siguiente>fin)throw new ReglaNegocioException("El rango NCF está agotado.");String ncf=prefijo+String.format(Locale.ROOT,"%08d",siguiente);if(!ncf.matches("B[0-9]{10}"))throw new ReglaNegocioException("El número excede la longitud fiscal admitida.");
  jdbc.update("UPDATE secuencias SET valor_actual=?,activo=CASE WHEN numero_final IS NOT NULL AND ?>=numero_final THEN false ELSE activo END,actualizado_en=current_timestamp WHERE tenant_id=? AND empresa_id=? AND id=?",siguiente,siguiente,p.tenantId(),p.empresaId(),s[0]);
  registrar((UUID)s[0],ncf,(UUID)f.getFirst()[0],"FACTURA",factura,(String)f.getFirst()[1],(LocalDate)f.getFirst()[2]);
 }
 private void registrar(UUID secuencia,String ncf,UUID sucursal,String origen,UUID documento,String numero,LocalDate emision){
  var p=TenantContext.principalActual();UUID id=UUID.randomUUID();var tipo=jdbc.query("SELECT c.id,c.nombre,c.prefijo,s.sucursal_id FROM secuencias s JOIN tipos_comprobantes_fiscales c ON c.tenant_id=s.tenant_id AND c.empresa_id=s.empresa_id AND c.id=s.tipo_comprobante_id WHERE s.tenant_id=? AND s.empresa_id=? AND s.id=?",(r,n)->new Object[]{r.getObject(1,UUID.class),r.getString(2),r.getString(3),r.getObject(4,UUID.class)},p.tenantId(),p.empresaId(),secuencia);if(tipo.size()!=1)throw new RecursoNoEncontradoException("Secuencia fiscal no encontrada.");var t=tipo.getFirst();UUID sucursalEfectiva=sucursal==null?(UUID)t[3]:sucursal;if(sucursalEfectiva==null?!p.accesoTodasSucursales():!EmpresaContext.permiteSucursal(sucursalEfectiva))throw new RecursoNoEncontradoException("Secuencia fiscal no encontrada.");
  jdbc.update("INSERT INTO comprobante_fiscal_emitido(id,tenant_id,empresa_id,sucursal_id,tipo_comprobante_id,secuencia_id,ncf,fecha_emision,tipo_nombre_snapshot,prefijo_snapshot,origen_modulo,origen_tipo,origen_id,origen_numero,emitido_por,trace_id) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",id,p.tenantId(),p.empresaId(),sucursalEfectiva,t[0],secuencia,ncf,emision==null?LocalDate.now(ZoneId.of("America/Santo_Domingo")):emision,t[1],t[2],origen==null?"NCF":"FACTURACIÓN",origen==null?"NCF":origen,documento==null?id:documento,numero==null?ncf:numero,p.usuarioId(),TraceContext.currentOrCreate());
  audit.registrar("FiscalDocumentIssued","ComprobanteFiscal",id,tools.jackson.databind.json.JsonMapper.builder().build().writeValueAsString(Map.of("ncf",ncf,"secuenciaId",secuencia,"traceId",TraceContext.currentOrCreate())));
 }
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('SECUENCIAS') and hasAnyAuthority('secuencias.ver','SECUENCIA_VER')")
 public List<Comprobante> asignados(UUID secuencia,int pagina){if(pagina<0)throw new ReglaNegocioException("Página inválida.");return repo.asignados(secuencia,pagina);}
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('VENTAS') and hasAuthority('facturas.ver')")
 public Comprobante porFactura(UUID factura){var p=TenantContext.principalActual();var ids=jdbc.queryForList("SELECT id FROM comprobante_fiscal_emitido WHERE tenant_id=? AND empresa_id=? AND origen_tipo='FACTURA' AND origen_id=?",UUID.class,p.tenantId(),p.empresaId(),factura);return ids.isEmpty()?null:repo.comprobante(ids.getFirst(),false);}
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('VENTAS') and hasAuthority('facturas.cobrar')")
 public List<TipoComprobante> tiposVenta(){var p=TenantContext.principalActual();return jdbc.query("SELECT c.id,c.codigo,c.nombre,c.prefijo FROM tipos_comprobantes_fiscales c WHERE c.tenant_id=? AND c.empresa_id=? AND c.activo AND c.prefijo IN ('B01','B02','B14','B15','B16','B17') AND EXISTS(SELECT 1 FROM secuencias s WHERE s.tenant_id=c.tenant_id AND s.empresa_id=c.empresa_id AND s.tipo_comprobante_id=c.id AND s.activo AND (s.numero_final IS NULL OR s.valor_actual<s.numero_final) AND (s.fecha_vencimiento IS NULL OR s.fecha_vencimiento>=current_date)) ORDER BY c.nombre,c.id",(r,n)->new TipoComprobante(r.getObject(1,UUID.class),r.getString(2),r.getString(3),r.getString(4)),p.tenantId(),p.empresaId());}
}
