package com.citacloud.springboot.contacloud.app.services;

import com.citacloud.springboot.contacloud.app.dto.RetencionDto.*;
import com.citacloud.springboot.contacloud.app.dto.RetencionOperacionDto.*;
import com.citacloud.springboot.contacloud.app.dto.EventoContable;
import com.citacloud.springboot.contacloud.app.dto.AsientoContableDto.*;
import com.citacloud.springboot.contacloud.app.models.*;
import com.citacloud.springboot.contacloud.app.models.TiposRetencion.*;
import com.citacloud.springboot.contacloud.app.mappers.RetencionMapper;
import com.citacloud.springboot.contacloud.app.repositories.*;
import com.citacloud.springboot.contacloud.app.security.*;
import com.citacloud.springboot.contacloud.app.errors.TraceContext;
import jakarta.persistence.*;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.*;
import org.springframework.data.domain.PageRequest;
import java.math.*;import java.time.*;import java.util.*;

/** Propuestas en borrador y hechos efectivos dentro de la transacción de la operación. */
@Service
public class RetencionOperacionService {
 private final JdbcTemplate jdbc;private final ReglaRetencionRepository reglas;private final RetencionMapper mapper;
 private final AccountsPayableRepository cuentasPagar;private final PurchaseInvoiceRepository compras;
 private final EntityManager em;private final AccountingPostingService contabilidad;private final AuditoriaService auditoria;
 private final EmpresaModuloService modulos;
 public RetencionOperacionService(JdbcTemplate j,ReglaRetencionRepository r,RetencionMapper m,AccountsPayableRepository cp,
  PurchaseInvoiceRepository compras,EntityManager em,AccountingPostingService c,AuditoriaService a,EmpresaModuloService modulos){jdbc=j;reglas=r;mapper=m;cuentasPagar=cp;this.compras=compras;this.em=em;contabilidad=c;auditoria=a;this.modulos=modulos;}
 private record Documento(Operacion tipo,UUID id,UUID persona,UUID sucursal,UUID moneda,String codigoMoneda,int decimales,
  LocalDate fecha,String numero,BigDecimal total,String estado,boolean contado,Bases bases){}
 private record Seleccion(UUID id,UUID documento,UUID regla,long version){}

 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_retenciones.aplicar')")
 public List<Regla> aplicablesVenta(int pagina,String buscar){autorizar(Operacion.VENTA);if(pagina<0||buscar!=null&&buscar.length()>150)throw new ReglaNegocioException("Búsqueda inválida.");var p=TenantContext.principalActual();return reglas.operativas(p.tenantId(),p.empresaId(),Direccion.SUFRIDA,Set.of(Momento.DOCUMENTO),Set.of(Aplicacion.VENTAS,Aplicacion.VENTAS_COBROS),buscar==null?"":buscar,PageRequest.of(pagina,25)).stream().map(mapper::toDto).toList();}
 List<Propuesta> calcularVenta(List<ReglaSeleccionada> seleccionadas,Bases bases,BigDecimal total,boolean bloquear){
  if(seleccionadas==null||seleccionadas.isEmpty())return List.of();autorizarAplicacion(Operacion.VENTA);if(seleccionadas.size()>100)throw new ReglaNegocioException("La venta admite hasta 100 retenciones.");
  var propuestas=new ArrayList<Propuesta>();var unicas=new HashSet<UUID>();BigDecimal retenido=BigDecimal.ZERO;
  if(seleccionadas.stream().anyMatch(s->s==null||s.reglaId()==null))throw new ReglaNegocioException("Selecciona reglas válidas.");
  for(var s:seleccionadas.stream().sorted(Comparator.comparing(ReglaSeleccionada::reglaId)).toList()){
   if(!unicas.add(s.reglaId()))throw new ReglaNegocioException("Una retención está repetida.");var r=regla(s.reglaId(),bloquear);
   if(s.version()!=r.version()||!compatible(r,Operacion.VENTA))throw new ReglaNegocioException("Una retención cambió o no es compatible. Revisa la selección.");
   var calculo=RetencionDistribucion.calcular(r,Operacion.VENTA,bases,total,total,BigDecimal.ZERO,BigDecimal.ZERO);retenido=retenido.add(calculo.importe());propuestas.add(new Propuesta(null,null,r,calculo.baseImporte(),calculo.importe(),total));
  }if(retenido.compareTo(total)>=0)throw new ReglaNegocioException("La venta debe conservar un importe neto positivo.");return List.copyOf(propuestas);
 }
 @Transactional(propagation=Propagation.MANDATORY)
 public void confirmarVenta(UUID factura,LocalDate fecha,List<ReglaSeleccionada> seleccionadas){
  if(seleccionadas==null||seleccionadas.isEmpty())return;autorizarAplicacion(Operacion.VENTA);periodo(fecha);var d=documento(Operacion.VENTA,factura,true);
  for(var s:seleccionadas.stream().sorted(Comparator.comparing(ReglaSeleccionada::reglaId)).toList()){var r=regla(s.reglaId(),true);if(r.version()!=s.version())throw new ReglaNegocioException("La retención cambió antes de confirmar.");aplicar(d,Operacion.VENTA,factura,fecha,r,d.total(),null,null);}
 }

 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_retenciones.aplicar')")
 public List<Regla> aplicables(Operacion operacion,UUID documentoId,int pagina,String buscar){
  autorizar(operacion);if(pagina<0||buscar!=null&&buscar.length()>150)throw new ReglaNegocioException("Búsqueda inválida.");
  var d=documento(operacion,documentoId,false);var p=TenantContext.principalActual();var utilizadas=utilizadas(d);
  var aplicaciones=EnumSet.noneOf(Aplicacion.class);for(var a:Aplicacion.values())if(a.permite(operacion)||operacion==Operacion.COMPRA&&d.contado()&&a.permite(Operacion.PAGO))aplicaciones.add(a);
  var momentos=operacion==Operacion.COMPRA&&d.contado()?Set.of(Momento.DOCUMENTO,Momento.PAGO):Set.of(momento(operacion));
  return reglas.operativas(p.tenantId(),p.empresaId(),operacion==Operacion.COMPRA||operacion==Operacion.PAGO?Direccion.PRACTICADA:Direccion.SUFRIDA,momentos,aplicaciones,buscar==null?"":buscar,PageRequest.of(pagina,25)).stream().map(mapper::toDto).filter(r->r.momento()!=Momento.DOCUMENTO||!utilizadas.contains(r.id())).toList();
 }
 @Transactional @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_retenciones.aplicar')")
 public Propuesta seleccionar(Elegir entrada){
  if(entrada==null||entrada.operacion()==null||entrada.origenId()==null||entrada.documentoId()==null||entrada.reglaId()==null)throw new ReglaNegocioException("Identifica la operación y la regla de retención.");
  autorizar(entrada.operacion());bloquearBorrador(entrada.operacion(),entrada.origenId());var d=documento(entrada.operacion(),entrada.documentoId(),false);
  BigDecimal cobertura=coberturaBorrador(entrada.operacion(),entrada.origenId(),d);var r=regla(entrada.reglaId(),false);
  if(r.version()!=entrada.reglaVersion())throw new ReglaNegocioException("La regla cambió. Actualiza las retenciones antes de continuar.");
  if(entrada.operacion()==Operacion.COMPRA&&!d.contado()&&r.momento()==Momento.PAGO)throw new ReglaNegocioException("Selecciona esta retención al preparar el pago de la factura a crédito.");var propuesta=calcular(d,operacionCalculo(entrada.operacion(),r),r,cobertura,null);var p=TenantContext.principalActual();
  if(selecciones(entrada.operacion(),entrada.origenId()).size()>=100)throw new ReglaNegocioException("La operación admite hasta 100 retenciones seleccionadas.");
  jdbc.update("""
   INSERT INTO retencion_seleccion(tenant_id,empresa_id,origen_tipo,origen_id,documento_tipo,documento_id,regla_id,regla_version,seleccionada_por)
   VALUES(?,?,?,?,?,?,?,?,?) ON CONFLICT(tenant_id,empresa_id,origen_tipo,origen_id,documento_id,regla_id)
   DO UPDATE SET regla_version=excluded.regla_version,seleccionada_por=excluded.seleccionada_por,seleccionada_en=current_timestamp
   """,p.tenantId(),p.empresaId(),entrada.operacion().name(),entrada.origenId(),d.tipo().name(),d.id(),r.id(),r.version(),p.usuarioId());
  UUID seleccion=jdbc.queryForObject("SELECT id FROM retencion_seleccion WHERE tenant_id=? AND empresa_id=? AND origen_tipo=? AND origen_id=? AND documento_id=? AND regla_id=?",UUID.class,p.tenantId(),p.empresaId(),entrada.operacion().name(),entrada.origenId(),d.id(),r.id());auditar("RetentionSelected",seleccion,Map.of("documentoId",d.id(),"origenId",entrada.origenId(),"reglaId",r.id()));return new Propuesta(seleccion,propuesta.documentoId(),propuesta.regla(),propuesta.base(),propuesta.importe(),propuesta.cobertura());
 }
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_retenciones.aplicar')")
 public Propuesta calcularSeleccion(Elegir entrada){if(entrada==null||entrada.reglaId()==null||entrada.origenId()==null)throw new ReglaNegocioException("Identifica la operación y la regla.");autorizar(entrada.operacion());var d=documento(entrada.operacion(),entrada.documentoId(),false);var r=regla(entrada.reglaId(),false);if(r.version()!=entrada.reglaVersion())throw new ReglaNegocioException("La regla cambió. Actualiza la selección.");return calcular(d,operacionCalculo(entrada.operacion(),r),r,coberturaBorrador(entrada.operacion(),entrada.origenId(),d),null);}
 @Transactional @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_retenciones.aplicar')")
 public void quitar(UUID seleccionId){var p=TenantContext.principalActual();var filas=jdbc.query("SELECT origen_tipo,origen_id,documento_id FROM retencion_seleccion WHERE tenant_id=? AND empresa_id=? AND id=?",(rs,n)->new Object[]{Operacion.valueOf(rs.getString(1)),rs.getObject(2,UUID.class),rs.getObject(3,UUID.class)},p.tenantId(),p.empresaId(),seleccionId);if(filas.isEmpty())throw new RecursoNoEncontradoException("Retención seleccionada no encontrada.");var f=filas.getFirst();var op=(Operacion)f[0];autorizar(op);bloquearBorrador(op,(UUID)f[1]);var d=documento(op,(UUID)f[2],false);if(op==Operacion.PAGO){Integer borrador=jdbc.queryForObject("SELECT count(*) FROM supplier_payment WHERE tenant_id=? AND empresa_id=? AND id=? AND status='DRAFT'",Integer.class,p.tenantId(),p.empresaId(),f[1]);if(borrador==null||borrador!=1)throw new ReglaNegocioException("Solo se pueden quitar retenciones de pagos en borrador.");}else coberturaBorrador(op,(UUID)f[1],d);jdbc.update("DELETE FROM retencion_seleccion WHERE tenant_id=? AND empresa_id=? AND id=?",p.tenantId(),p.empresaId(),seleccionId);auditar("RetentionRemoved",seleccionId,Map.of("origenId",f[1],"documentoId",f[2]));}
 @Transactional(readOnly=true)
 public List<Propuesta> propuestas(Operacion op,UUID origen){autorizarLectura(op);var resultado=new ArrayList<Propuesta>();for(var s:selecciones(op,origen)){var d=documento(op,s.documento(),false);var r=regla(s.regla(),false);try{var calculada=calcular(d,operacionCalculo(op,r),r,coberturaBorrador(op,origen,d),s.id());resultado.add(s.version()==r.version()?calculada:new Propuesta(s.id(),d.id(),r,calculada.base(),calculada.importe(),calculada.cobertura(),"La regla cambió. Quita y selecciona de nuevo para confirmar sus valores."));}catch(ReglaNegocioException ex){resultado.add(new Propuesta(s.id(),d.id(),r,null,null,null,ex.getMessage()));}}return List.copyOf(resultado);}
 @Transactional(propagation=Propagation.MANDATORY)
 public BigDecimal confirmarDocumento(Operacion op,UUID id,LocalDate fecha,TipoCuentaDinero tipoRecurso,UUID recurso){
  if(op!=Operacion.COMPRA&&op!=Operacion.VENTA)throw new ReglaNegocioException("Operación documental inválida.");
  var d=documento(op,id,true);var seleccion=selecciones(op,id);if(seleccion.isEmpty())return BigDecimal.ZERO;autorizarAplicacion(op);periodo(fecha);
  BigDecimal total=BigDecimal.ZERO;for(var s:seleccion){var r=regla(s.regla(),true);version(s,r);if(r.momento()!=Momento.DOCUMENTO)continue;total=total.add(aplicar(d,op,id,fecha,r,d.total(),null,null));}return total;
 }
 @Transactional(propagation=Propagation.MANDATORY)
 public Map<UUID,BigDecimal> confirmarPago(UUID pago,LocalDate fecha){
  var seleccion=selecciones(Operacion.PAGO,pago);if(seleccion.isEmpty())return Map.of();autorizarAplicacion(Operacion.PAGO);periodo(fecha);var totales=new LinkedHashMap<UUID,BigDecimal>();
  for(var id:seleccion.stream().map(Seleccion::documento).distinct().sorted().toList())documento(Operacion.PAGO,id,true);
  for(var s:seleccion){var d=documento(Operacion.PAGO,s.documento(),true);var cobertura=coberturaBorrador(Operacion.PAGO,pago,d);var r=regla(s.regla(),true);version(s,r);var importe=aplicar(d,Operacion.PAGO,pago,fecha,r,cobertura,null,null);totales.merge(d.id(),importe,BigDecimal::add);if(totales.get(d.id()).compareTo(cobertura)>0)throw new ReglaNegocioException("Las retenciones superan el importe aplicado a la factura.");}return Map.copyOf(totales);
 }
 @Transactional(propagation=Propagation.MANDATORY)
 public Map<UUID,BigDecimal> confirmarCobro(UUID cobro,LocalDate fecha,List<com.citacloud.springboot.contacloud.app.dto.CobroClienteInput.AplicacionFactura> aplicaciones,List<ParaCobro> seleccionadas,UUID cliente,UUID moneda){
  if(seleccionadas==null||seleccionadas.isEmpty())return Map.of();autorizarAplicacion(Operacion.COBRO);periodo(fecha);if(seleccionadas.size()>100)throw new ReglaNegocioException("Demasiadas retenciones seleccionadas.");
  for(var id:seleccionadas.stream().map(ParaCobro::documentoId).filter(Objects::nonNull).distinct().sorted().toList())documento(Operacion.COBRO,id,true);
  var resultado=new LinkedHashMap<UUID,BigDecimal>();var unicas=new HashSet<String>();
  for(var s:seleccionadas.stream().sorted(Comparator.comparing(x->x.documentoId().toString()+x.reglaId())).toList()){
   if(!unicas.add(s.documentoId()+":"+s.reglaId()))throw new ReglaNegocioException("Una retención está repetida.");var d=documento(Operacion.COBRO,s.documentoId(),true);if(!Objects.equals(d.persona(),cliente)||!d.moneda().equals(moneda))throw new ReglaNegocioException("La factura no corresponde al cliente y moneda del cobro.");
   var a=aplicaciones.stream().filter(x->x.facturaId().equals(d.id())).findFirst().orElseThrow(()->new ReglaNegocioException("La retención requiere una factura aplicada en el cobro."));
   var p=TenantContext.principalActual();Integer cuenta=jdbc.queryForObject("SELECT count(*) FROM customer_accounts_receivable WHERE tenant_id=? AND empresa_id=? AND id=? AND sales_invoice_id=? AND sales_debit_note_id IS NULL",Integer.class,p.tenantId(),p.empresaId(),a.cuentaCobrarId(),d.id());if(cuenta==null||cuenta!=1)throw new ReglaNegocioException("La retención requiere la cuenta por cobrar original de la factura.");
   var r=regla(s.reglaId(),true);if(r.version()!=s.reglaVersion())throw new ReglaNegocioException("La regla cambió. Revisa la retención antes de confirmar.");BigDecimal importe=aplicar(d,Operacion.COBRO,cobro,fecha,r,a.monto(),null,null);resultado.merge(d.id(),importe,BigDecimal::add);if(resultado.get(d.id()).compareTo(a.monto())>0)throw new ReglaNegocioException("Las retenciones superan el importe aplicado a la factura.");
  }return Map.copyOf(resultado);
 }
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_retenciones.aplicar')")
 public Propuesta previsualizarCobro(UUID documento,UUID regla,BigDecimal cobertura){autorizar(Operacion.COBRO);return calcular(documento(Operacion.COBRO,documento,false),Operacion.COBRO,regla(regla,false),cobertura,null);}

 private BigDecimal aplicar(Documento d,Operacion operacion,UUID evento,LocalDate fecha,Regla r,BigDecimal cobertura,TipoCuentaDinero tipoRecurso,UUID recurso){
  var p=TenantContext.principalActual();var existente=jdbc.queryForList("SELECT importe FROM retencion_aplicada WHERE tenant_id=? AND empresa_id=? AND origen_tipo=? AND origen_id=? AND documento_id=? AND regla_id=?",BigDecimal.class,p.tenantId(),p.empresaId(),operacion.name(),evento,d.id(),r.id());if(!existente.isEmpty())return existente.getFirst();
  if(!Set.of("REGISTERED","CONFIRMED").contains(d.estado()))throw new ReglaNegocioException("El documento no está confirmado.");var propuesta=calcular(d,operacion,r,cobertura,null);var importe=propuesta.importe();UUID id=UUID.randomUUID();UUID asiento=null;
  liquidar(d,importe,false,tipoRecurso!=null);
  if(importe.signum()>0)asiento=contabilidad.contabilizar(new EventoContable(fuente(operacion,id,d.numero()),r.version(),fecha,d.moneda(),"Retención "+r.nombre(),TraceContext.currentOrCreate(),new EventoContable.Retencion(importe,r.tipo(),r.direccion(),tipoRecurso==null?null:new EventoContable.RecursoImporte(tipoRecurso,recurso,importe))));
  jdbc.update("""
   INSERT INTO retencion_aplicada(id,tenant_id,empresa_id,regla_id,origen_tipo,origen_id,origen_numero,moneda,direccion,tipo_snapshot,nombre_snapshot,tasa_snapshot,base_snapshot,base_importe,importe,modo,aplicada_por,trace_id,concepto_isr_snapshot,documento_tipo,documento_id,momento_snapshot,codigo_snapshot,cobertura_snapshot,fecha_fiscal,asiento_id,regla_version_snapshot,politica_snapshot)
   VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
   """,id,p.tenantId(),p.empresaId(),r.id(),operacion.name(),evento,d.numero(),d.codigoMoneda(),r.direccion().name(),r.tipo().name(),r.nombre(),r.tasa(),r.base().name(),propuesta.base(),importe,"MANUAL",p.usuarioId(),TraceContext.currentOrCreate(),r.conceptoIsr(),d.tipo().name(),d.id(),r.momento().name(),r.codigo(),cobertura,fecha,asiento,r.version(),r.politicaParcial().name());
  auditar("RetentionApplied",id,Map.of("documentoId",d.id(),"origenId",evento,"reglaId",r.id(),"importe",importe,"momento",r.momento().name()));return importe;
 }
 private Propuesta calcular(Documento d,Operacion op,Regla r,BigDecimal cobertura,UUID seleccion){
  if(!compatible(r,op))throw new ReglaNegocioException("La regla no es compatible con la aplicación, dirección o momento de esta operación.");
  if(op==Operacion.COMPRA||op==Operacion.VENTA){if(utilizadas(d).contains(r.id()))throw new ReglaNegocioException("Esta retención ya fue materializada en el documento.");}
  var p=TenantContext.principalActual();
  var previas=jdbc.query("""
   SELECT coalesce(sum(a.cobertura_snapshot),0),coalesce(sum(a.importe),0)
   FROM retencion_aplicada a WHERE a.tenant_id=? AND a.empresa_id=? AND a.documento_tipo=? AND a.documento_id=? AND a.regla_id=? AND a.regla_version_snapshot=?
   AND NOT EXISTS(SELECT 1 FROM retencion_reversion v WHERE v.tenant_id=a.tenant_id AND v.empresa_id=a.empresa_id AND v.aplicada_id=a.id)
   """,(rs,n)->new BigDecimal[]{rs.getBigDecimal(1),rs.getBigDecimal(2)},p.tenantId(),p.empresaId(),d.tipo().name(),d.id(),r.id(),r.version()).getFirst();
  BigDecimal denominador=d.total();if(op==Operacion.PAGO||op==Operacion.COBRO){
   Long definitiva=jdbc.queryForObject("""
    SELECT count(*) FROM retencion_aplicada a WHERE a.tenant_id=? AND a.empresa_id=? AND a.regla_id=? AND ((a.documento_id=? AND a.documento_tipo=?) OR (a.documento_id IS NULL AND a.origen_id=? AND a.origen_tipo=?))
    AND (a.momento_snapshot='DOCUMENTO' OR a.momento_snapshot IS NULL) AND NOT EXISTS(SELECT 1 FROM retencion_reversion v WHERE v.tenant_id=a.tenant_id AND v.empresa_id=a.empresa_id AND v.aplicada_id=a.id)
    """,Long.class,p.tenantId(),p.empresaId(),r.id(),d.id(),d.tipo().name(),d.id(),d.tipo().name());if(definitiva!=null&&definitiva>0)throw new ReglaNegocioException("La regla ya tiene una retención definitiva en este documento.");
   BigDecimal documental=jdbc.queryForObject("SELECT coalesce(sum(a.importe),0) FROM retencion_aplicada a WHERE a.tenant_id=? AND a.empresa_id=? AND a.documento_tipo=? AND a.documento_id=? AND a.momento_snapshot='DOCUMENTO' AND NOT EXISTS(SELECT 1 FROM retencion_reversion v WHERE v.tenant_id=a.tenant_id AND v.empresa_id=a.empresa_id AND v.aplicada_id=a.id)",BigDecimal.class,p.tenantId(),p.empresaId(),d.tipo().name(),d.id());denominador=denominador.subtract(documental);
   BigDecimal cubierta=jdbc.queryForObject("SELECT coalesce(sum(a.cobertura_snapshot),0) FROM retencion_aplicada a WHERE a.tenant_id=? AND a.empresa_id=? AND a.documento_tipo=? AND a.documento_id=? AND a.regla_id=? AND NOT EXISTS(SELECT 1 FROM retencion_reversion v WHERE v.tenant_id=a.tenant_id AND v.empresa_id=a.empresa_id AND v.aplicada_id=a.id)",BigDecimal.class,p.tenantId(),p.empresaId(),d.tipo().name(),d.id(),r.id());if(cubierta.add(cobertura).compareTo(denominador)>0)throw new ReglaNegocioException("La cobertura de esta regla supera el total liquidable del documento.");
  }
  var resultado=RetencionDistribucion.calcular(r,op,d.bases(),cobertura,denominador,previas[0],previas[1]);return new Propuesta(seleccion,d.id(),r,resultado.baseImporte(),resultado.importe(),cobertura);
 }
 private void liquidar(Documento d,BigDecimal importe,boolean revertir,boolean recursoDirecto){
  if(importe.signum()==0||recursoDirecto||d.contado())return;var p=TenantContext.principalActual();
  if(d.tipo()==Operacion.COMPRA){var c=cuentasPagar.bloquearPorFactura(d.id(),p.tenantId(),p.empresaId()).orElseThrow(()->new ReglaNegocioException("La compra no tiene una cuenta por pagar disponible."));em.flush();em.refresh(c,LockModeType.PESSIMISTIC_WRITE);if(c.isAnulada()&&!revertir)throw new ReglaNegocioException("La cuenta por pagar está anulada.");if(revertir)c.revertirCredito(importe);else{if(importe.compareTo(c.saldo())>0)throw new ReglaNegocioException("La retención supera el saldo de la factura.");c.aplicarCredito(importe);}cuentasPagar.saveAndFlush(c);var f=compras.bloquear(d.id(),p.tenantId(),p.empresaId()).orElseThrow();f.actualizarEstadoFinanciero(c.getEstado(),p.usuarioId());compras.saveAndFlush(f);
  }else{var cuentas=jdbc.query("SELECT id,original_amount,applied_amount FROM customer_accounts_receivable WHERE tenant_id=? AND empresa_id=? AND sales_invoice_id=? AND sales_debit_note_id IS NULL FOR UPDATE",(rs,n)->new Object[]{rs.getObject(1,UUID.class),rs.getBigDecimal(2),rs.getBigDecimal(3)},p.tenantId(),p.empresaId(),d.id());if(cuentas.size()!=1)throw new ReglaNegocioException("La factura no tiene una cuenta por cobrar disponible.");var c=cuentas.getFirst();var original=(BigDecimal)c[1];var aplicada=((BigDecimal)c[2]).add(revertir?importe.negate():importe);if(aplicada.signum()<0||aplicada.compareTo(original)>0)throw new ReglaNegocioException("La retención no es coherente con el saldo de la cuenta por cobrar.");jdbc.update("UPDATE customer_accounts_receivable SET applied_amount=?,status=? WHERE tenant_id=? AND empresa_id=? AND id=?",aplicada,aplicada.signum()==0?"PENDING":aplicada.compareTo(original)==0?"PAID":"PARTIALLY_PAID",p.tenantId(),p.empresaId(),c[0]);}
 }
 private Documento documento(Operacion op,UUID id,boolean bloquear){
  if(op==null||id==null)throw new ReglaNegocioException("Identifica el documento de origen.");var p=TenantContext.principalActual();boolean compra=op==Operacion.COMPRA||op==Operacion.PAGO;String tabla=compra?"purchase_invoice":"sales_invoice";String persona=compra?"supplier_id":"customer_id";String condicion=compra?"coalesce(d.payment_term_type_snapshot,(SELECT c.tipo FROM condiciones_pago c WHERE c.tenant_id=d.tenant_id AND c.empresa_id=d.empresa_id AND c.id=d.payment_term_id))":"d.payment_condition";
  if(bloquear&&(op==Operacion.PAGO||op==Operacion.COBRO)){String ledger=compra?"accounts_payable":"customer_accounts_receivable";String fk=compra?"purchase_invoice_id":"sales_invoice_id";jdbc.queryForList("SELECT id FROM "+ledger+" WHERE tenant_id=? AND empresa_id=? AND "+fk+"=? ORDER BY id FOR UPDATE",p.tenantId(),p.empresaId(),id); }
  var datos=jdbc.query("SELECT d.branch_id,d."+persona+",d.currency_id,m.codigo_iso,m.decimales,d.invoice_date,d.internal_number,d.total,d.tax_total,d.status,"+condicion+" FROM "+tabla+" d JOIN monedas m ON m.tenant_id=d.tenant_id AND m.empresa_id=d.empresa_id AND m.id=d.currency_id WHERE d.tenant_id=? AND d.empresa_id=? AND d.id=?"+(bloquear?" FOR UPDATE OF d":""),(rs,n)->new Object[]{rs.getObject(1,UUID.class),rs.getObject(2,UUID.class),rs.getObject(3,UUID.class),rs.getString(4),rs.getInt(5),rs.getObject(6,LocalDate.class),rs.getString(7),rs.getBigDecimal(8),rs.getBigDecimal(9),rs.getString(10),rs.getString(11)},p.tenantId(),p.empresaId(),id);
  if(datos.isEmpty()||!EmpresaContext.permiteSucursal((UUID)datos.getFirst()[0]))throw new RecursoNoEncontradoException("Documento no encontrado.");var d=datos.getFirst();String linea=compra?"purchase_invoice_line":"sales_invoice_line",fk=compra?"purchase_invoice_id":"sales_invoice_id",base=compra?"line_subtotal-discount_amount":"taxable_base_amount",tasa=compra?"tax_rate_snapshot":"tax_rate";
  BigDecimal gravado=jdbc.queryForObject("SELECT coalesce(sum("+base+"),0) FROM "+linea+" WHERE tenant_id=? AND empresa_id=? AND "+fk+"=? AND "+tasa+">0",BigDecimal.class,p.tenantId(),p.empresaId(),id);
  BigDecimal servicio;if(compra){if("DRAFT".equals(d[9]))servicio=jdbc.queryForObject("SELECT coalesce(sum(l.line_subtotal-l.discount_amount),0) FROM purchase_invoice_line l JOIN product p ON p.tenant_id=l.tenant_id AND p.empresa_id=l.empresa_id AND p.id=l.product_id WHERE l.tenant_id=? AND l.empresa_id=? AND l.purchase_invoice_id=? AND p.product_type='SERVICE'",BigDecimal.class,p.tenantId(),p.empresaId(),id);else servicio=jdbc.queryForObject("SELECT (fiscal_606_snapshot->>'servicios')::numeric FROM purchase_invoice WHERE tenant_id=? AND empresa_id=? AND id=?",BigDecimal.class,p.tenantId(),p.empresaId(),id);}else servicio=jdbc.queryForObject("SELECT retencion_servicios_snapshot FROM sales_invoice WHERE tenant_id=? AND empresa_id=? AND id=?",BigDecimal.class,p.tenantId(),p.empresaId(),id);
  return new Documento(compra?Operacion.COMPRA:Operacion.VENTA,id,(UUID)d[1],(UUID)d[0],(UUID)d[2],(String)d[3],(int)d[4],(LocalDate)d[5],(String)d[6],(BigDecimal)d[7],(String)d[9],(compra?"CASH":"Contado").equals(d[10]),new Bases(gravado,servicio,(BigDecimal)d[8],(int)d[4]));
 }
 private BigDecimal coberturaBorrador(Operacion op,UUID origen,Documento d){var p=TenantContext.principalActual();if(op==Operacion.COMPRA||op==Operacion.VENTA){if(!origen.equals(d.id())||!"DRAFT".equals(d.estado()))throw new ReglaNegocioException("Las retenciones propuestas solo pueden cambiarse en borrador.");return d.total();}if(op!=Operacion.PAGO)throw new ReglaNegocioException("El cobro requiere su contexto de confirmación.");var filas=jdbc.query("SELECT a.amount FROM supplier_payment_draft_allocation a JOIN supplier_payment p ON p.tenant_id=a.tenant_id AND p.empresa_id=a.empresa_id AND p.id=a.supplier_payment_id WHERE a.tenant_id=? AND a.empresa_id=? AND a.supplier_payment_id=? AND a.purchase_invoice_id=? AND p.status='DRAFT' AND p.supplier_id=? AND p.currency_id=?",(rs,n)->rs.getBigDecimal(1),p.tenantId(),p.empresaId(),origen,d.id(),d.persona(),d.moneda());if(filas.size()!=1)throw new ReglaNegocioException("Selecciona la factura en la distribución del pago en borrador.");return filas.getFirst();}
 private List<Seleccion> selecciones(Operacion op,UUID origen){var p=TenantContext.principalActual();return jdbc.query("SELECT id,documento_id,regla_id,regla_version FROM retencion_seleccion WHERE tenant_id=? AND empresa_id=? AND origen_tipo=? AND origen_id=? ORDER BY documento_id,regla_id",(rs,n)->new Seleccion(rs.getObject(1,UUID.class),rs.getObject(2,UUID.class),rs.getObject(3,UUID.class),rs.getLong(4)),p.tenantId(),p.empresaId(),op.name(),origen);}
 private Regla regla(UUID id,boolean bloquear){var p=TenantContext.principalActual();var r=(bloquear?reglas.bloquear(id,p.tenantId(),p.empresaId()):reglas.findByIdAndTenantIdAndEmpresaId(id,p.tenantId(),p.empresaId())).orElseThrow(()->new RecursoNoEncontradoException("Retención no encontrada."));if(bloquear)em.refresh(r,LockModeType.PESSIMISTIC_WRITE);return mapper.toDto(r);}
 private Set<UUID> utilizadas(Documento d){var p=TenantContext.principalActual();return new HashSet<>(jdbc.queryForList("SELECT a.regla_id FROM retencion_aplicada a WHERE a.tenant_id=? AND a.empresa_id=? AND ((a.documento_tipo=? AND a.documento_id=?) OR (a.documento_id IS NULL AND a.origen_tipo=? AND a.origen_id=?)) AND NOT EXISTS(SELECT 1 FROM retencion_reversion v WHERE v.tenant_id=a.tenant_id AND v.empresa_id=a.empresa_id AND v.aplicada_id=a.id)",UUID.class,p.tenantId(),p.empresaId(),d.tipo().name(),d.id(),d.tipo().name(),d.id()));}
 private static boolean compatible(Regla r,Operacion op){return r.activa()&&r.aplicacion().permite(op)&&r.momento()==momento(op)&&r.politicaParcial()!=null&&r.direccion()==(op==Operacion.COMPRA||op==Operacion.PAGO?Direccion.PRACTICADA:Direccion.SUFRIDA);}
 @Transactional(propagation=Propagation.MANDATORY)
 public BigDecimal confirmarContado(UUID pago,UUID compra,LocalDate fecha){
  var propuestas=selecciones(Operacion.COMPRA,compra);if(propuestas.isEmpty())return BigDecimal.ZERO;
  var d=documento(Operacion.COMPRA,compra,true);if(!d.contado())throw new ReglaNegocioException("La factura no es de contado.");
  BigDecimal cobertura=d.total().subtract(totalDocumento(Operacion.COMPRA,compra)),total=BigDecimal.ZERO;
  for(var s:propuestas){var r=regla(s.regla(),true);version(s,r);if(r.momento()!=Momento.PAGO)continue;
   autorizarAplicacion(Operacion.COMPRA);periodo(fecha);total=total.add(aplicar(d,Operacion.PAGO,pago,fecha,r,cobertura,null,null));}
  if(total.compareTo(cobertura)>=0)throw new ReglaNegocioException("El pago debe conservar un importe efectivo positivo.");return total;
 }
 BigDecimal totalDocumento(Operacion op,UUID documento){var p=TenantContext.principalActual();return jdbc.queryForObject("SELECT coalesce(sum(a.importe),0) FROM retencion_aplicada a WHERE a.tenant_id=? AND a.empresa_id=? AND a.documento_tipo=? AND a.documento_id=? AND a.momento_snapshot='DOCUMENTO' AND NOT EXISTS(SELECT 1 FROM retencion_reversion v WHERE v.tenant_id=a.tenant_id AND v.empresa_id=a.empresa_id AND v.aplicada_id=a.id)",BigDecimal.class,p.tenantId(),p.empresaId(),op.name(),documento);}
 @Transactional(readOnly=true)
 public List<Historica> historicas(Operacion op,UUID origen){
  autorizarLectura(op);var p=TenantContext.principalActual();
  if(op==Operacion.COMPRA||op==Operacion.VENTA)documento(op,origen,false);
  return jdbc.query("""
   SELECT a.*,d.branch_id,EXISTS(SELECT 1 FROM retencion_reversion v WHERE v.tenant_id=a.tenant_id AND v.empresa_id=a.empresa_id AND v.aplicada_id=a.id) revertida
   FROM retencion_aplicada a
   JOIN (SELECT tenant_id,empresa_id,id,branch_id,'COMPRA' tipo FROM purchase_invoice
         UNION ALL SELECT tenant_id,empresa_id,id,branch_id,'VENTA' tipo FROM sales_invoice) d
    ON d.tenant_id=a.tenant_id AND d.empresa_id=a.empresa_id AND d.id=coalesce(a.documento_id,a.origen_id) AND d.tipo=coalesce(a.documento_tipo,a.origen_tipo)
   WHERE a.tenant_id=? AND a.empresa_id=? AND ((a.origen_tipo=? AND a.origen_id=?) OR (a.documento_tipo=? AND a.documento_id=?))
   ORDER BY a.aplicada_en,a.id
   """,(rs,n)->EmpresaContext.permiteSucursal(rs.getObject("branch_id",UUID.class))?new Historica(rs.getObject("id",UUID.class),rs.getObject("documento_id",UUID.class),rs.getString("codigo_snapshot"),rs.getString("nombre_snapshot"),TiposRetencion.Tipo.valueOf(rs.getString("tipo_snapshot")),Direccion.valueOf(rs.getString("direccion")),rs.getBigDecimal("tasa_snapshot"),Base.valueOf(rs.getString("base_snapshot")),rs.getBigDecimal("base_importe"),rs.getBigDecimal("importe"),rs.getString("momento_snapshot")==null?null:Momento.valueOf(rs.getString("momento_snapshot")),rs.getObject("fecha_fiscal",LocalDate.class),rs.getObject("origen_id",UUID.class),rs.getString("origen_tipo"),rs.getObject("asiento_id",UUID.class),rs.getBoolean("revertida")):null,p.tenantId(),p.empresaId(),op.name(),origen,(op==Operacion.COMPRA||op==Operacion.VENTA)?op.name():"",origen).stream().filter(Objects::nonNull).toList();
 }
 @Transactional(propagation=Propagation.MANDATORY)
 public void revertir(Operacion op,UUID origen,LocalDate fecha,String motivo){
  var p=TenantContext.principalActual();var filas=jdbc.query("""
   SELECT a.id,a.documento_tipo,a.documento_id,a.importe,a.asiento_id,a.origen_numero FROM retencion_aplicada a
   WHERE a.tenant_id=? AND a.empresa_id=? AND a.origen_tipo=? AND a.origen_id=? AND a.documento_id IS NOT NULL
   AND NOT EXISTS(SELECT 1 FROM retencion_reversion v WHERE v.tenant_id=a.tenant_id AND v.empresa_id=a.empresa_id AND v.aplicada_id=a.id)
   ORDER BY a.documento_id,a.id FOR UPDATE OF a
   """,(rs,n)->new Object[]{rs.getObject(1,UUID.class),Operacion.valueOf(rs.getString(2)),rs.getObject(3,UUID.class),rs.getBigDecimal(4),rs.getObject(5,UUID.class),rs.getString(6)},p.tenantId(),p.empresaId(),op.name(),origen);
  if(filas.isEmpty())return;periodo(fecha);if(motivo==null||motivo.isBlank()||motivo.length()>500)throw new ReglaNegocioException("Indica un motivo de anulación de hasta 500 caracteres.");
  for(var f:filas){var d=documento((Operacion)f[1],(UUID)f[2],true);liquidar(d,(BigDecimal)f[3],true,false);
   if(f[4]!=null)contabilidad.reversar(fuente(op,(UUID)f[0],(String)f[5]),fecha,motivo);
   jdbc.update("INSERT INTO retencion_reversion(tenant_id,empresa_id,aplicada_id,fecha,motivo,usuario_id,trace_id) VALUES(?,?,?,?,?,?,?)",p.tenantId(),p.empresaId(),f[0],fecha,motivo,p.usuarioId(),TraceContext.currentOrCreate());
   auditar("RetentionReversed",(UUID)f[0],Map.of("origenId",origen,"documentoId",d.id(),"motivo",motivo));}
 }
 private static Operacion operacionCalculo(Operacion op,Regla r){return op==Operacion.COMPRA&&r.momento()==Momento.PAGO?Operacion.PAGO:op;}
 private void bloquearBorrador(Operacion op,UUID id){
  var p=TenantContext.principalActual();String tabla=switch(op){case COMPRA->"purchase_invoice";case VENTA->"sales_invoice";case PAGO->"supplier_payment";case COBRO->throw new ReglaNegocioException("El cobro requiere su contexto de confirmación.");};
  var estados=jdbc.queryForList("SELECT status FROM "+tabla+" WHERE tenant_id=? AND empresa_id=? AND id=? FOR UPDATE",String.class,p.tenantId(),p.empresaId(),id);
  if(estados.isEmpty())throw new RecursoNoEncontradoException("Operación no encontrada.");if(!"DRAFT".equals(estados.getFirst()))throw new ReglaNegocioException("Las retenciones solo pueden seleccionarse en borrador.");
 }
 private static Momento momento(Operacion op){return switch(op){case COMPRA,VENTA->Momento.DOCUMENTO;case PAGO->Momento.PAGO;case COBRO->Momento.COBRO;};}
 private static Fuente fuente(Operacion op,UUID id,String numero){return new Fuente(switch(op){case COMPRA->Origen.COMPRAS;case VENTA->Origen.VENTAS;case PAGO->Origen.CXP;case COBRO->Origen.CXC;},"RETENCION",id,numero,"APLICACION");}
 private static void version(Seleccion s,Regla r){if(s.version()!=r.version())throw new ReglaNegocioException("Una regla cambió desde su selección. Revisa las retenciones antes de confirmar.");}
 private void periodo(LocalDate fecha){var p=TenantContext.principalActual();Long abiertos=jdbc.queryForObject("SELECT count(*) FROM periodos_fiscales WHERE tenant_id=? AND empresa_id=? AND fecha_inicial<=? AND fecha_final>=? AND estado='ABIERTO'",Long.class,p.tenantId(),p.empresaId(),fecha,fecha);if(abiertos==null||abiertos==0)throw new ReglaNegocioException("La retención requiere un período fiscal abierto para la fecha de la operación.");}
 private void autorizarAplicacion(Operacion op){if(!modulos.habilitado("FISCAL")||!TenantContext.principalActual().permisos().contains("fiscal_retenciones.aplicar"))throw new org.springframework.security.access.AccessDeniedException("No tienes permiso para aplicar retenciones.");autorizar(op);}
 private void autorizar(Operacion op){if(op==null)throw new ReglaNegocioException("Indica la operación.");String modulo=op==Operacion.COMPRA||op==Operacion.PAGO?"COMPRAS":"VENTAS";var permisos=TenantContext.principalActual().permisos();boolean permitido=switch(op){case COMPRA->permisos.contains("facturas_proveedores.editar")||permisos.contains("facturas_proveedores.registrar");case VENTA->permisos.contains("facturas.crear")||permisos.contains("facturas.cobrar");case PAGO->permisos.contains("pagos_proveedores.editar")||permisos.contains("pagos_proveedores.confirmar");case COBRO->permisos.contains("recibos.crear");};if(!modulos.habilitado(modulo)||!permitido)throw new org.springframework.security.access.AccessDeniedException("No tienes permiso para esta operación.");}
 private void autorizarLectura(Operacion op){if(op==null)throw new ReglaNegocioException("Indica la operación.");var permisos=TenantContext.principalActual().permisos();String permiso=switch(op){case COMPRA->"facturas_proveedores.ver";case VENTA->"facturas.ver";case PAGO->"pagos_proveedores.ver";case COBRO->"recibos.ver";};if(!permisos.contains(permiso)||!modulos.habilitado(op==Operacion.COMPRA||op==Operacion.PAGO?"COMPRAS":"VENTAS"))throw new org.springframework.security.access.AccessDeniedException("No tienes permiso para consultar esta operación.");}
 private void auditar(String evento,UUID id,Map<String,?> datos){var detalle=new LinkedHashMap<String,Object>(datos);detalle.put("traceId",TraceContext.currentOrCreate());detalle.put("tenantId",TenantContext.principalActual().tenantId());auditoria.registrar(evento,evento.equals("RetentionSelected")||evento.equals("RetentionRemoved")?"RetencionSeleccion":"RetencionAplicada",id,tools.jackson.databind.json.JsonMapper.builder().build().writeValueAsString(detalle));org.slf4j.LoggerFactory.getLogger(getClass()).info("event={} tenantId={} companyId={} entityId={} traceId={}",evento,TenantContext.principalActual().tenantId(),TenantContext.principalActual().empresaId(),id,TraceContext.currentOrCreate());}
}
