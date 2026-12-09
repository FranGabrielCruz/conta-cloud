package com.citacloud.springboot.contacloud.app.services;
import com.citacloud.springboot.contacloud.app.dto.Fiscal608Dto.*;
import com.citacloud.springboot.contacloud.app.dto.Fiscal608ContextoDto.*;
import com.citacloud.springboot.contacloud.app.dto.AsientoContableDto.*;
import com.citacloud.springboot.contacloud.app.models.TiposRetencion;
import com.citacloud.springboot.contacloud.app.repositories.Fiscal608Repository;
import com.citacloud.springboot.contacloud.app.security.*;
import com.citacloud.springboot.contacloud.app.errors.TraceContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.*;

/** Anulación del origen. No es una operación de alta del reporte 608. */
@Service
public class AnulacionFiscalService {
 private final JdbcTemplate jdbc;private final Fiscal608Repository repo;private final AuditoriaService auditoria;private final IdempotentOperationService idempotencia;private final EmpresaModuloService modulos;private final AccountingPostingService contabilidad;private final RetencionOperacionService retenciones;
 public AnulacionFiscalService(JdbcTemplate j,Fiscal608Repository r,AuditoriaService a,IdempotentOperationService i,EmpresaModuloService m,AccountingPostingService c,RetencionOperacionService ret){jdbc=j;repo=r;auditoria=a;idempotencia=i;modulos=m;contabilidad=c;retenciones=ret;}
 @Transactional(readOnly=true)
 public Plan evaluar(UUID id){return evaluar(id,LocalDate.now(ZoneId.of("America/Santo_Domingo")),null);}
 @Transactional(readOnly=true)
 public Plan evaluar(UUID id,LocalDate date,String reason){var c=repo.comprobante(id,false);autorizar(c,false);return plan(c,date,reason);}
 private Plan plan(Comprobante c,LocalDate date,String reason){
  var p=TenantContext.principalActual();if(date==null)throw new ReglaNegocioException("Indica la fecha de la solicitud.");
  long revision=jdbc.queryForObject("SELECT revision FROM fiscal_608_revision WHERE tenant_id=? AND empresa_id=?",Long.class,p.tenantId(),p.empresaId());
  boolean open=jdbc.queryForObject("SELECT count(*) FROM periodos_fiscales WHERE tenant_id=? AND empresa_id=? AND estado='ABIERTO' AND fecha_inicial<=? AND fecha_final>=?",Long.class,p.tenantId(),p.empresaId(),date,date)==1;
  boolean effects=false;String operational="UNUSED_SEQUENCE";
  if("FACTURA".equals(c.origenTipo())){
   operational=jdbc.queryForObject("SELECT status FROM sales_invoice WHERE tenant_id=? AND empresa_id=? AND id=?",String.class,p.tenantId(),p.empresaId(),c.origenId());
   effects=jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM sales_payment WHERE tenant_id=? AND empresa_id=? AND sales_invoice_id=?) OR EXISTS(SELECT 1 FROM sales_invoice_line WHERE tenant_id=? AND empresa_id=? AND sales_invoice_id=? AND track_inventory) OR EXISTS(SELECT 1 FROM customer_receipt_application WHERE tenant_id=? AND empresa_id=? AND sales_invoice_id=? AND NOT reversed)",Boolean.class,p.tenantId(),p.empresaId(),c.origenId(),p.tenantId(),p.empresaId(),c.origenId(),p.tenantId(),p.empresaId(),c.origenId());
  }
  if("NCF".equals(c.origenTipo())){var states=jdbc.queryForList("SELECT activo,fecha_vencimiento FROM secuencias WHERE tenant_id=? AND empresa_id=? AND id=?",p.tenantId(),p.empresaId(),c.secuenciaId());if(states.isEmpty())operational="DISABLED_SEQUENCE";else {var state=states.getFirst();if(!Boolean.TRUE.equals(state.get("activo")))operational="DISABLED_SEQUENCE";else if(state.get("fecha_vencimiento")!=null&&((java.sql.Date)state.get("fecha_vencimiento")).toLocalDate().isBefore(date))operational="EXPIRED_SEQUENCE";}}
  // No verified delivery evidence or approved operational cancellation matrix exists yet.
  return new FiscalCancellationEligibility().evaluate(new HechosElegibilidad(c.ncf(),c.origenTipo(),c.estado(),operational,EvidenciaEstado.UNKNOWN,EvidenciaEstado.UNKNOWN,EvidenciaEstado.UNKNOWN,null,effects,open,false,revision,reason));
 }
 @Transactional(readOnly=true) @org.springframework.security.access.prepost.PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_ecf.ver')")
 public Plan evaluarEcf(UUID id){var p=TenantContext.principalActual();var rows=jdbc.queryForList("SELECT encf,processing_status,dgii_status,sent_at FROM comprobante_electronico WHERE tenant_id=? AND empresa_id=? AND id=? AND ambiente='PRODUCCION'",p.tenantId(),p.empresaId(),id);if(rows.isEmpty())throw new RecursoNoEncontradoException("Comprobante electrónico no encontrado.");var r=rows.getFirst();String process=(String)r.get("processing_status");EvidenciaEstado sent=Set.of("ACCEPTED","CONDITIONALLY_ACCEPTED","REJECTED").contains(Objects.toString(r.get("dgii_status"),""))?EvidenciaEstado.YES:EvidenciaEstado.UNKNOWN;long revision=jdbc.queryForObject("SELECT revision FROM fiscal_608_revision WHERE tenant_id=? AND empresa_id=?",Long.class,p.tenantId(),p.empresaId());return new FiscalCancellationEligibility().evaluate(new HechosElegibilidad((String)r.get("encf"),"ECF","EMITIDO","CONFIRMED",EvidenciaEstado.UNKNOWN,sent,EvidenciaEstado.UNKNOWN,process,false,true,false,revision,null));}
 @Transactional
 public UUID confirmar(UUID id,Anular request,long expectedRevision){var c=repo.comprobante(id,false);autorizar(c,true);var p=TenantContext.principalActual();long revision=jdbc.queryForObject("SELECT revision FROM fiscal_608_revision WHERE tenant_id=? AND empresa_id=? FOR UPDATE",Long.class,p.tenantId(),p.empresaId());if(revision!=expectedRevision)throw new ReglaNegocioException(com.citacloud.springboot.contacloud.app.errors.ErrorCode.FISCAL_CANCELLATION_PLAN_STALE,"El plan cambió. Revisa nuevamente el comprobante antes de confirmar.");return anular(id,request);}
 @Transactional(readOnly=true)
 public List<Motivo> motivos(UUID id,LocalDate fecha){var c=repo.comprobante(id,false);autorizar(c,false);if(fecha==null)throw new ReglaNegocioException("Indica la fecha de anulación.");return repo.motivos(fecha);}
 @Transactional
 public UUID anular(UUID id,Anular entrada){
  var lectura=repo.comprobante(id,false);autorizar(lectura,true);
  if(entrada==null||entrada.fecha()==null||entrada.motivo()==null||entrada.idempotencia()==null)throw new ReglaNegocioException("Completa la fecha y el tipo de anulación.");
  if(entrada.observacion()!=null&&(entrada.observacion().length()>1000||entrada.observacion().codePoints().anyMatch(c->Character.isISOControl(c)&&c!='\n')))throw new ReglaNegocioException("La observación debe tener hasta 1000 caracteres válidos.");
  var evaluation=plan(lectura,entrada.fecha(),entrada.motivo());if(!evaluation.allowed())throw new ReglaNegocioException(com.citacloud.springboot.contacloud.app.errors.ErrorCode.FISCAL_608_CANCELLATION_NOT_ALLOWED,evaluation.mensaje());
  var p=TenantContext.principalActual();var inicio=idempotencia.begin(p.tenantId(),p.empresaId(),"FISCAL_DOCUMENT_CANCEL",entrada.idempotencia(),CommandFingerprint.sha256(new Object[]{id,entrada}));if(inicio.replay())return inicio.resultId();evento("FiscalDocumentCancellationStarted",id);
  try{var c=repo.comprobante(id,true);autorizar(c,true);if(!"EMITIDO".equals(c.estado()))throw new ReglaNegocioException("El comprobante ya está anulado. Actualiza el detalle.");if(c.version()!=entrada.version())throw new ReglaNegocioException("El comprobante cambió. Actualiza el detalle antes de anular.");
   var decision=plan(c,entrada.fecha(),entrada.motivo());if(!decision.allowed())throw new ReglaNegocioException(com.citacloud.springboot.contacloud.app.errors.ErrorCode.FISCAL_608_CANCELLATION_NOT_ALLOWED,decision.mensaje());
   if(!c.ncf().matches("B[0-9]{10}"))throw new ReglaNegocioException("Este comprobante requiere su flujo electrónico; no puede anularse mediante el 608.");
   if(entrada.fecha().isBefore(c.emision())||entrada.fecha().isAfter(LocalDate.now(ZoneId.of("America/Santo_Domingo"))))throw new ReglaNegocioException("La fecha de anulación debe estar entre la emisión y la fecha actual.");
   var motivo=repo.motivos(entrada.fecha()).stream().filter(m->m.codigo().equals(entrada.motivo())).findFirst().orElseThrow(()->new ReglaNegocioException("Selecciona un tipo de anulación vigente."));
   Long abiertos=jdbc.queryForObject("SELECT count(*) FROM periodos_fiscales WHERE tenant_id=? AND empresa_id=? AND fecha_inicial<=? AND fecha_final>=? AND estado='ABIERTO'",Long.class,p.tenantId(),p.empresaId(),entrada.fecha(),entrada.fecha());if(abiertos==null||abiertos!=1)throw new ReglaNegocioException("La anulación requiere un período fiscal abierto para la fecha seleccionada.");
   if("FACTURA".equals(c.origenTipo()))anularFactura(c,entrada);else if(!"NCF".equals(c.origenTipo()))throw new ReglaNegocioException("El documento requiere su flujo operativo de anulación.");
   UUID anulacion=UUID.randomUUID();jdbc.update("UPDATE comprobante_fiscal_emitido SET estado='ANULADO',version=version+1 WHERE tenant_id=? AND empresa_id=? AND id=? AND estado='EMITIDO' AND version=?",p.tenantId(),p.empresaId(),id,c.version());
   jdbc.update("""
    INSERT INTO fiscal_anulacion(id,tenant_id,empresa_id,comprobante_id,sucursal_id,ncf_snapshot,fecha_emision,tipo_nombre_snapshot,prefijo_snapshot,fecha_anulacion,version_formato,motivo_codigo,motivo_snapshot,motivo_desde,motivo_hasta,observacion,origen_modulo,origen_tipo,origen_id,origen_numero,anulado_por,trace_id)
    VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
    """,anulacion,p.tenantId(),p.empresaId(),id,c.sucursalId(),c.ncf(),c.emision(),c.tipoNombre(),c.prefijo(),entrada.fecha(),Fiscal608Formato.VERSION,motivo.codigo(),motivo.nombre(),motivo.desde(),motivo.hasta(),entrada.observacion(),c.modulo(),c.origenTipo(),c.origenId(),c.numero(),p.usuarioId(),TraceContext.currentOrCreate());
   var datos=new LinkedHashMap<String,Object>();datos.put("ncf",c.ncf());datos.put("comprobanteId",id);datos.put("origenId",c.origenId());datos.put("fecha",entrada.fecha());datos.put("motivo",motivo);datos.put("observacion",entrada.observacion());datos.put("traceId",TraceContext.currentOrCreate());auditoria.registrar("FiscalDocumentCancelled","FiscalAnulacion",anulacion,tools.jackson.databind.json.JsonMapper.builder().build().writeValueAsString(datos));
   idempotencia.complete(p.tenantId(),p.empresaId(),"FISCAL_DOCUMENT_CANCEL",entrada.idempotencia(),"FiscalAnulacion",anulacion);evento("FiscalDocumentCancelled",id);return anulacion;
  }catch(RuntimeException ex){evento("FiscalDocumentCancellationFailed",id);throw ex;}
 }
 private void anularFactura(Comprobante c,Anular entrada){
  var p=TenantContext.principalActual();var cliente=jdbc.queryForObject("SELECT customer_id FROM sales_invoice WHERE tenant_id=? AND empresa_id=? AND id=?",UUID.class,p.tenantId(),p.empresaId(),c.origenId());
  if(cliente!=null)jdbc.queryForList("SELECT id FROM customer WHERE tenant_id=? AND empresa_id=? AND id=? FOR UPDATE",p.tenantId(),p.empresaId(),cliente);
  jdbc.queryForList("SELECT id FROM customer_accounts_receivable WHERE tenant_id=? AND empresa_id=? AND sales_invoice_id=? ORDER BY id FOR UPDATE",p.tenantId(),p.empresaId(),c.origenId());
  String estado=jdbc.queryForObject("SELECT status FROM sales_invoice WHERE tenant_id=? AND empresa_id=? AND id=? FOR UPDATE",String.class,p.tenantId(),p.empresaId(),c.origenId());if(!"CONFIRMED".equals(estado))throw new ReglaNegocioException("La factura no está confirmada o ya fue anulada.");
  Long impedimentos=jdbc.queryForObject("""
   SELECT (SELECT count(*) FROM sales_payment WHERE tenant_id=? AND empresa_id=? AND sales_invoice_id=?)
    +(SELECT count(*) FROM sales_invoice_line WHERE tenant_id=? AND empresa_id=? AND sales_invoice_id=? AND track_inventory)
    +(SELECT count(*) FROM sales_credit_note WHERE tenant_id=? AND empresa_id=? AND sales_invoice_id=? AND status<>'VOIDED')
    +(SELECT count(*) FROM sales_debit_note WHERE tenant_id=? AND empresa_id=? AND sales_invoice_id=? AND status<>'VOIDED')
    +(SELECT count(*) FROM customer_receipt_application WHERE tenant_id=? AND empresa_id=? AND sales_invoice_id=? AND NOT reversed)
   """,Long.class,p.tenantId(),p.empresaId(),c.origenId(),p.tenantId(),p.empresaId(),c.origenId(),p.tenantId(),p.empresaId(),c.origenId(),p.tenantId(),p.empresaId(),c.origenId(),p.tenantId(),p.empresaId(),c.origenId());
  if(impedimentos!=null&&impedimentos>0)throw new ReglaNegocioException("La factura tiene cobros, movimientos de inventario o documentos relacionados. Utiliza el flujo formal de devolución o documento modificador correspondiente.");
  retenciones.revertir(TiposRetencion.Operacion.VENTA,c.origenId(),entrada.fecha(),"Anulación de comprobante "+c.ncf());
  Long aplicadas=jdbc.queryForObject("SELECT count(*) FROM customer_accounts_receivable WHERE tenant_id=? AND empresa_id=? AND sales_invoice_id=? AND applied_amount<>0",Long.class,p.tenantId(),p.empresaId(),c.origenId());if(aplicadas!=null&&aplicadas>0)throw new ReglaNegocioException("La factura conserva aplicaciones de saldo que deben resolverse mediante su flujo formal.");
  contabilidad.reversar(new Fuente(Origen.VENTAS,"FACTURA",c.origenId(),c.numero(),"EMISION"),entrada.fecha(),"Anulación fiscal: "+c.ncf());
  jdbc.update("UPDATE customer_accounts_receivable SET status='VOIDED',version=version+1,updated_at=current_timestamp WHERE tenant_id=? AND empresa_id=? AND sales_invoice_id=?",p.tenantId(),p.empresaId(),c.origenId());
  jdbc.update("UPDATE sales_invoice SET status='VOIDED' WHERE tenant_id=? AND empresa_id=? AND id=?",p.tenantId(),p.empresaId(),c.origenId());
 }
 private void autorizar(Comprobante c,boolean modificar){var p=TenantContext.principalActual();String modulo="FACTURA".equals(c.origenTipo())?"VENTAS":"SECUENCIAS";String permiso="FACTURA".equals(c.origenTipo())?(modificar?"facturas.anular":"facturas.ver"):(modificar?"secuencias.anular_comprobante":"secuencias.ver");if(!modulos.habilitado(modulo)||!p.permisos().contains(permiso))throw new org.springframework.security.access.AccessDeniedException("No tienes permiso para esta operación sobre el comprobante.");}
 private static void evento(String evento,UUID id){var p=TenantContext.principalActual();org.slf4j.LoggerFactory.getLogger(AnulacionFiscalService.class).info("event={} tenantId={} companyId={} fiscalDocumentId={} traceId={}",evento,p.tenantId(),p.empresaId(),id,TraceContext.currentOrCreate());}
}
