package com.citacloud.springboot.contacloud.app.services;

import com.citacloud.springboot.contacloud.app.dto.Fiscal609Dto.*;
import com.citacloud.springboot.contacloud.app.security.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

/** Datos capturados en el proveedor y el documento operativo, nunca en el reporte. */
@Service
public class FiscalExteriorService {
 private final JdbcTemplate jdbc;private final AuditoriaService audit;
 public FiscalExteriorService(JdbcTemplate j,AuditoriaService a){jdbc=j;audit=a;}
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('COMPRAS') and hasAnyAuthority('proveedores.ver','facturas_proveedores.ver') or @empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_609.ver')")
 public List<Opcion> paises(){return jdbc.query("SELECT codigo,nombre FROM fiscal_pais ORDER BY nombre",(r,n)->new Opcion(r.getString(1),r.getString(2)));}
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('COMPRAS') and hasAuthority('facturas_proveedores.ver') or @empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_609.ver')")
 public List<Opcion> servicios(){return jdbc.query("SELECT codigo,nombre FROM fiscal_609_servicio ORDER BY codigo",(r,n)->new Opcion(r.getString(1),r.getString(2)));}
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('COMPRAS') and hasAuthority('facturas_proveedores.ver')")
 public List<Opcion> detalles(String servicio){return jdbc.query("SELECT codigo,nombre FROM fiscal_609_detalle WHERE servicio=? ORDER BY codigo",(r,n)->new Opcion(r.getString(1),r.getString(2)),servicio);}
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('COMPRAS') and hasAuthority('proveedores.ver')")
 public ProveedorExterior proveedor(UUID id){var p=TenantContext.principalActual();var filas=jdbc.query("SELECT fiscal_country,foreign_tax_type FROM supplier WHERE tenant_id=? AND empresa_id=? AND id=?",(r,n)->new ProveedorExterior(r.getString(1),r.getString(2)),p.tenantId(),p.empresaId(),id);if(filas.isEmpty())throw new RecursoNoEncontradoException("Proveedor no encontrado.");return filas.getFirst();}
 @Transactional @PreAuthorize("@empresaModuloService.habilitado('COMPRAS') and hasAuthority('proveedores.editar')")
 public void configurarProveedor(UUID id,ProveedorExterior entrada){
  if(entrada==null||!Set.of("1","2").contains(Objects.toString(entrada.tipoIdentificacion(),""))||entrada.pais()==null||"214".equals(entrada.pais())||!Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM fiscal_pais WHERE codigo=?)",Boolean.class,entrada.pais())))throw new ReglaNegocioException("Selecciona el país extranjero y el tipo de identificación tributaria.");
  var p=TenantContext.principalActual();if(jdbc.update("UPDATE supplier SET fiscal_country=?,foreign_tax_type=?,version=version+1,updated_at=current_timestamp,updated_by=? WHERE tenant_id=? AND empresa_id=? AND id=? AND supplier_type='FOREIGN'",entrada.pais(),entrada.tipoIdentificacion(),p.usuarioId(),p.tenantId(),p.empresaId(),id)!=1)throw new RecursoNoEncontradoException("Proveedor extranjero no encontrado.");audit.registrar("FOREIGN_SUPPLIER_CLASSIFIED","Proveedor",id,json(entrada));
 }
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('COMPRAS') and hasAuthority('facturas_proveedores.ver')")
 public boolean esExterior(UUID id){var p=TenantContext.principalActual();var filas=jdbc.query("SELECT f.branch_id,s.supplier_type='FOREIGN' AND coalesce(trim(f.fiscal_number),'')='' FROM purchase_invoice f JOIN supplier s ON s.tenant_id=f.tenant_id AND s.empresa_id=f.empresa_id AND s.id=f.supplier_id WHERE f.tenant_id=? AND f.empresa_id=? AND f.id=?",(r,n)->{sucursal(r.getObject(1,UUID.class));return r.getBoolean(2);},p.tenantId(),p.empresaId(),id);if(filas.isEmpty())throw new RecursoNoEncontradoException("Compra no encontrada.");return filas.getFirst();}
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('COMPRAS') and hasAuthority('facturas_proveedores.ver')")
 public Clasificacion documento(UUID id){var p=TenantContext.principalActual();var filas=jdbc.query("SELECT branch_id,fiscal_609_config FROM purchase_invoice WHERE tenant_id=? AND empresa_id=? AND id=?",(r,n)->{sucursal(r.getObject(1,UUID.class));return r.getString(2)==null?new Clasificacion(null,null,null):tools.jackson.databind.json.JsonMapper.builder().build().readValue(r.getString(2),Clasificacion.class);},p.tenantId(),p.empresaId(),id);if(filas.isEmpty())throw new RecursoNoEncontradoException("Compra no encontrada.");return filas.getFirst();}
 @Transactional @PreAuthorize("@empresaModuloService.habilitado('COMPRAS') and hasAuthority('facturas_proveedores.editar')")
 public void configurarDocumento(UUID id,Clasificacion entrada,long version){
  if(entrada==null||entrada.relacionada()==null||!Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM fiscal_609_detalle WHERE codigo=? AND servicio=?)",Boolean.class,entrada.detalle(),entrada.servicio())))throw new ReglaNegocioException("Selecciona tipo y detalle del servicio e indica si existe vinculación.");
  var p=TenantContext.principalActual();var filas=jdbc.query("SELECT f.branch_id,f.status,s.supplier_type,f.fiscal_number FROM purchase_invoice f JOIN supplier s ON s.tenant_id=f.tenant_id AND s.empresa_id=f.empresa_id AND s.id=f.supplier_id WHERE f.tenant_id=? AND f.empresa_id=? AND f.id=? FOR UPDATE OF f",(r,n)->{sucursal(r.getObject(1,UUID.class));return new String[]{r.getString(2),r.getString(3),r.getString(4)};},p.tenantId(),p.empresaId(),id);
  if(filas.isEmpty())throw new RecursoNoEncontradoException("Compra no encontrada.");var f=filas.getFirst();if(!"DRAFT".equals(f[0])||!"FOREIGN".equals(f[1])||f[2]!=null&&!f[2].isBlank())throw new ReglaNegocioException("Clasifica un servicio extranjero sin NCF mientras la factura está en borrador.");
  if(jdbc.update("UPDATE purchase_invoice SET fiscal_609_config=?::jsonb,version=version+1,updated_at=current_timestamp,updated_by=? WHERE tenant_id=? AND empresa_id=? AND id=? AND version=?",json(entrada),p.usuarioId(),p.tenantId(),p.empresaId(),id,version)!=1)throw new ReglaNegocioException("La compra cambió. Actualiza la pantalla.");audit.registrar("FOREIGN_SERVICE_CLASSIFIED","FacturaProveedor",id,json(entrada));
 }
 private static void sucursal(UUID id){if(!EmpresaContext.permiteSucursal(id))throw new RecursoNoEncontradoException("Compra no encontrada.");}
 static String json(Object o){return tools.jackson.databind.json.JsonMapper.builder().build().writeValueAsString(o);}
}
