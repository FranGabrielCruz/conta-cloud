package com.citacloud.springboot.contacloud.app.services;
import com.citacloud.springboot.contacloud.app.dto.Fiscal607Dto.DocumentKind;
import com.citacloud.springboot.contacloud.app.security.*;
import com.citacloud.springboot.contacloud.app.errors.TraceContext;
import org.springframework.stereotype.Service;import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.annotation.Transactional;import java.util.*;
@Service
public class Fiscal607OrigenService {
 public record Classification(DocumentKind kind,UUID id,String sourceNumber,String incomeType,long revision){}
 public record Change(String incomeType,long expectedRevision,String reason){}
 private final JdbcTemplate jdbc;private final AuditoriaService audit;
 public Fiscal607OrigenService(JdbcTemplate j,AuditoriaService a){jdbc=j;audit=a;}
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_607.configurar')")
 public Classification obtener(DocumentKind kind,UUID id){return read(kind,id,false);}
 @Transactional @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_607.configurar')")
 public Classification actualizar(DocumentKind kind,UUID id,Change change){
  if(change==null||change.incomeType()==null||!change.incomeType().matches("[1-6]")||change.reason()==null||change.reason().isBlank()||change.reason().length()>500)throw new ReglaNegocioException("Selecciona el tipo de ingreso y documenta el motivo de la clasificación.");
  var old=read(kind,id,true);if(old.revision()!=change.expectedRevision())throw new org.springframework.dao.OptimisticLockingFailureException("La clasificación del documento cambió.");var p=TenantContext.principalActual();String table=table(kind);long next=old.revision()+1;
  jdbc.update("UPDATE "+table+" SET fiscal_607_income_type=?,fiscal_607_income_revision=? WHERE tenant_id=? AND empresa_id=? AND id=? AND fiscal_607_income_revision=?",change.incomeType(),next,p.tenantId(),p.empresaId(),id,old.revision());
  UUID event=UUID.randomUUID();jdbc.update("INSERT INTO fiscal_607_clasificacion_origen(id,tenant_id,empresa_id,document_kind,document_id,anterior,nuevo,revision,motivo,usuario_id,trace_id) VALUES(?,?,?,?,?,?,?,?,?,?,?)",event,p.tenantId(),p.empresaId(),kind.name(),id,old.incomeType(),change.incomeType(),next,change.reason(),p.usuarioId(),TraceContext.currentOrCreate());
  audit.registrar("Fiscal607SourceIncomeClassified",kind.name(),id,"{\"traceId\":\""+TraceContext.currentOrCreate()+"\",\"revision\":"+next+"}");return new Classification(kind,id,old.sourceNumber(),change.incomeType(),next);
 }
 private Classification read(DocumentKind kind,UUID id,boolean lock){if(kind==null||id==null)throw new ReglaNegocioException("Identifica el documento de origen.");var p=TenantContext.principalActual();String permission=switch(kind){case INVOICE->"facturas.ver";case CREDIT_NOTE->"devoluciones_venta.ver";case DEBIT_NOTE->"notas_debito.ver";};if(!p.permisos().contains(permission))throw new AccessDeniedException("Sin acceso al documento de origen.");String join=kind==DocumentKind.INVOICE?"":" JOIN sales_invoice f ON f.tenant_id=d.tenant_id AND f.empresa_id=d.empresa_id AND f.id=d.sales_invoice_id";String branch=kind==DocumentKind.INVOICE?"d.branch_id":"f.branch_id";String number=switch(kind){case INVOICE->"internal_number";case CREDIT_NOTE->"return_number";case DEBIT_NOTE->"debit_note_number";};
  var rows=jdbc.query("SELECT d."+number+",d.fiscal_607_income_type,d.fiscal_607_income_revision,"+branch+" branch FROM "+table(kind)+" d"+join+" WHERE d.tenant_id=? AND d.empresa_id=? AND d.id=? AND d.status='CONFIRMED'"+(lock?" FOR UPDATE OF d":""),(rs,n)->new Object[]{rs.getString(1),rs.getString(2),rs.getLong(3),rs.getObject(4,UUID.class)},p.tenantId(),p.empresaId(),id);
  if(rows.isEmpty()||!EmpresaContext.permiteSucursal((UUID)rows.getFirst()[3]))throw new RecursoNoEncontradoException("Documento de origen no encontrado.");var row=rows.getFirst();return new Classification(kind,id,(String)row[0],(String)row[1],(long)row[2]);
 }
 private static String table(DocumentKind kind){return switch(kind){case INVOICE->"sales_invoice";case CREDIT_NOTE->"sales_return";case DEBIT_NOTE->"sales_debit_note";};}
}
