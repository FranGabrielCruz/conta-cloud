package com.citacloud.springboot.contacloud.app.services;

import com.citacloud.springboot.contacloud.app.dto.Fiscal606Dto.*;
import com.citacloud.springboot.contacloud.app.security.*;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

/** Clasificación de la operación en Compras, antes de su registro; nunca desde el 606. */
@Service
public class FiscalCompraService {
 private final JdbcTemplate jdbc;private final AuditoriaService auditoria;
 public FiscalCompraService(JdbcTemplate jdbc,AuditoriaService auditoria){this.jdbc=jdbc;this.auditoria=auditoria;}
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('COMPRAS') and hasAuthority('facturas_proveedores.ver')")
 public Configurar obtener(UUID id){var p=TenantContext.principalActual();var filas=jdbc.query("SELECT branch_id,version,fiscal_606_config FROM purchase_invoice WHERE tenant_id=? AND empresa_id=? AND id=?",(rs,n)->{sucursal(rs.getObject(1,UUID.class));var json=rs.getString(3);var c=json==null?new Configuracion(null,null,null):tools.jackson.databind.json.JsonMapper.builder().build().readValue(json,Configuracion.class);return new Configurar(c,rs.getLong(2));},p.tenantId(),p.empresaId(),id);if(filas.isEmpty())throw new RecursoNoEncontradoException("Compra no encontrada.");return filas.getFirst();}
 @Transactional @PreAuthorize("@empresaModuloService.habilitado('COMPRAS') and hasAuthority('facturas_proveedores.editar')")
 public void configurar(UUID id,Configurar entrada){
  if(entrada==null||entrada.configuracion()==null)throw new ReglaNegocioException("Completa la clasificación fiscal.");var c=entrada.configuracion();
  if(c.tipoCompra()==null||!c.tipoCompra().matches("0[1-9]|1[01]")||c.impuesto()==null||!Set.of("ITBIS","ISC","OTROS","SIN_IMPUESTO").contains(c.impuesto())||c.tratamientoItbis()==null||!Set.of("ADELANTAR","COSTO","PROPORCIONALIDAD","NO_APLICA").contains(c.tratamientoItbis()))throw new ReglaNegocioException("Selecciona la clasificación, el impuesto y su tratamiento fiscal.");
  var p=TenantContext.principalActual();var filas=jdbc.query("SELECT branch_id,status FROM purchase_invoice WHERE tenant_id=? AND empresa_id=? AND id=? FOR UPDATE",(rs,n)->{sucursal(rs.getObject(1,UUID.class));return rs.getString(2);},p.tenantId(),p.empresaId(),id);
  if(filas.isEmpty())throw new RecursoNoEncontradoException("Compra no encontrada.");if(!"DRAFT".equals(filas.getFirst()))throw new ReglaNegocioException("La clasificación fiscal solo puede editarse mientras la compra está en borrador.");
  String json=tools.jackson.databind.json.JsonMapper.builder().build().writeValueAsString(c);
  int actualizadas=jdbc.update("UPDATE purchase_invoice SET fiscal_606_config=?::jsonb,version=version+1,updated_at=current_timestamp,updated_by=? WHERE tenant_id=? AND empresa_id=? AND id=? AND version=? AND status='DRAFT'",json,p.usuarioId(),p.tenantId(),p.empresaId(),id,entrada.version());
  if(actualizadas!=1)throw new ReglaNegocioException("La compra cambió. Actualiza la pantalla antes de guardar.");auditoria.registrar("PURCHASE_FISCAL_CLASSIFIED","FacturaProveedor",id,json);
 }
 private static void sucursal(UUID id){if(!EmpresaContext.permiteSucursal(id))throw new RecursoNoEncontradoException("Compra no encontrada.");}
}
