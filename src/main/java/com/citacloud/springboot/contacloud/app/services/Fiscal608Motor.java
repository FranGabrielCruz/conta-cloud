package com.citacloud.springboot.contacloud.app.services;

import com.citacloud.springboot.contacloud.app.dto.Fiscal608Dto.*;
import com.citacloud.springboot.contacloud.app.dto.Fiscal608ContextoDto.*;
import com.citacloud.springboot.contacloud.app.dto.Fiscal607ContextDto.CompanyFacts;
import org.springframework.stereotype.Component;
import java.time.*;
import java.util.*;

/** Read-only fiscal decisions; neither cancels source documents nor posts accounting entries. */
@Component
public class Fiscal608Motor {
 public static final String GENERATOR="608-SERIALIZER-v3";
 private final Fiscal608Formato validator=new Fiscal608Formato();
 public Snapshot evaluar(YearMonth period,CompanyFacts facts,Cobertura coverage,List<Contrato> contracts,List<Anulacion> source,long traditionalIssued){
  var issues=new ArrayList<Incidencia>();var rows=new ArrayList<Evaluacion>();
  Contrato contract=contracts.size()==1?contracts.getFirst():null;
  if(contract!=null&&(contract.desde().isAfter(period.atDay(1))||contract.hasta()!=null&&contract.hasta().isBefore(period.atEndOfMonth())))contract=null;
  String rule=contract==null?"UNRESOLVED":contract.regla();
  String format=contract==null?"UNRESOLVED":contract.version();
  String catalog=contract==null?"UNRESOLVED":contract.catalogo();
  FechaDetalle dateSource=contract==null?FechaDetalle.UNRESOLVED:contract.fechaDetalle();
  Certificacion certification=contract==null?Certificacion.PENDING_VALIDATION:contract.certificacion();
  boolean complete=coverage.empresaCompleta()&&coverage.origenesSinConciliar()==0&&coverage.electronicosInciertos()==0;
  if(!coverage.empresaCompleta())issue(issues,"BRANCH_ACCESS_INCOMPLETE","La salida oficial requiere acceso a todas las sucursales.");
  if(coverage.origenesSinConciliar()>0)issue(issues,"SOURCE_RECONCILIATION_REQUIRED","Existen estados fiscales y operativos pendientes de conciliación.");
  if(coverage.electronicosInciertos()>0)issue(issues,"ECF_STATUS_UNCONFIRMED","Existen envíos electrónicos pendientes de reconciliar en Fiscal > e-CF.");
  if(contract==null)issue(issues,contracts.size()>1?"MULTIPLE_RULE_VERSIONS_FOUND":"FISCAL_RULE_NOT_FOUND","No fue posible determinar una única regla y versión de formato para el período.");
  var history=facts.history().stream().filter(f->!f.effectiveFrom().isAfter(period.atEndOfMonth())).toList();
  var fact=history.isEmpty()?null:history.getFirst();
  if(facts.fiscalId()==null||!facts.fiscalId().replaceAll("[-\\s]","").matches("[0-9]{9}|[0-9]{11}"))issue(issues,"COMPANY_FISCAL_ID_MISSING","La empresa no tiene una identificación fiscal válida.");
  if(fact==null)issue(issues,"COMPANY_FISCAL_STATUS_MISSING","Falta la situación fiscal de la empresa vigente para este período.");
  else {
   if(!"GENERAL".equals(fact.regime()))issue(issues,"FISCAL_REGIME_REQUIRES_REVIEW","El régimen fiscal de la empresa requiere revisión para determinar la obligación del 608.");
   if(fact.effectiveFrom().isAfter(period.atDay(1)))issue(issues,"FISCAL_TRANSITION_REQUIRES_REVIEW","La situación fiscal cambia dentro del período; revisa su tratamiento fiscal.");
   if(fact.electronicIssuer()&&fact.electronicIssuerSince()==null)issue(issues,"ELECTRONIC_ISSUER_EFFECTIVE_DATE_MISSING","Falta la fecha de inicio como emisor electrónico.");
   if(fact.electronicIssuerSince()!=null&&fact.electronicIssuerSince().isAfter(period.atDay(1))&&!fact.electronicIssuerSince().isAfter(period.atEndOfMonth()))issue(issues,"FISCAL_TRANSITION_REQUIRES_REVIEW","El inicio de emisión electrónica dentro del mes requiere revisión del período de transición.");
   if(!fact.electronicIssuer()&&facts.productionElectronicEvidence())issue(issues,"HISTORICAL_FISCAL_DATA_INCONSISTENT","La evidencia electrónica de producción no coincide con la situación fiscal histórica.");
  }
  boolean contextKnown=issues.isEmpty();var unique=new HashSet<String>();
  for(var a:source){
   Clasificacion classification;String code,reason;Registro record;
   if(a.ncf()!=null&&a.ncf().matches("E[0-9]{12}")){
    classification=Clasificacion.EXCLUDED;code="ELECTRONIC_CHANNEL";reason="Este comprobante utiliza el circuito electrónico y no corresponde al TXT 608.";record=new Registro(a,Estado.VALIDO,List.of());
   }else {
    record=validator.validar(a,period);
    if(!unique.add(Objects.toString(a.ncf(),""))){var duplicated=new ArrayList<>(record.incidencias());duplicated.add(new Incidencia("DUPLICATE_FISCAL_IDENTITY","Existe más de un hecho para la misma identidad fiscal.",true));record=new Registro(a,Estado.ERROR,duplicated);}
    boolean invalid=record.incidencias().stream().anyMatch(Incidencia::bloqueante);
    classification=contextKnown&&!invalid?Clasificacion.REPORTABLE:Clasificacion.REQUIRES_REVIEW;
    code=invalid?"CANCELLATION_DATA_INCONSISTENT":!contextKnown?"PERIOD_CONTEXT_UNRESOLVED":"TRADITIONAL_CANCELLATION_RECORDED";
    reason=invalid?"Revisa la integridad y trazabilidad del hecho fiscal.":!contextKnown?"La reportabilidad está pendiente de resolver el contexto fiscal del período.":"Anulación tradicional registrada y coherente con su origen fiscal.";
   }
   boolean sequence="NCF".equals(a.origenTipo());
   rows.add(new Evaluacion(record,classification,code,reason,rule,sequence?"FISCAL_SEQUENCE":"DOCUMENT",sequence?null:a.origenId(),a.secuenciaId(),sequence?null:a.emision(),period,dateSource));
  }
  long reportable=rows.stream().filter(r->r.clasificacion()==Clasificacion.REPORTABLE).count();
  long excluded=rows.stream().filter(r->r.clasificacion()==Clasificacion.EXCLUDED).count();
  long pending=rows.size()-reportable-excluded+coverage.origenesSinConciliar()+coverage.electronicosInciertos();
  long errors=issues.stream().filter(Incidencia::bloqueante).count()+rows.stream().flatMap(r->r.registro().incidencias().stream()).filter(Incidencia::bloqueante).count();
  long warnings=rows.stream().flatMap(r->r.registro().incidencias().stream()).filter(i->!i.bloqueante()).count();
  boolean electronic=contextKnown&&fact.electronicIssuer()&&fact.electronicIssuerSince()!=null&&!fact.electronicIssuerSince().isAfter(period.atDay(1));
  Obligacion obligation=!contextKnown||pending>0?Obligacion.REQUIRES_REVIEW:electronic&&traditionalIssued==0&&reportable==0?Obligacion.NOT_REQUIRED:Obligacion.REQUIRED;
  Salida output=obligation==Obligacion.REQUIRES_REVIEW?Salida.REQUIRES_REVIEW:obligation==Obligacion.NOT_REQUIRED?Salida.NONE:reportable>0?Salida.TXT_ONLY:Salida.ZERO_DECLARATION;
  String code=!issues.isEmpty()?issues.getFirst().codigo():pending>0?"PENDING_FISCAL_REVIEW":obligation==Obligacion.NOT_REQUIRED?"ELECTRONIC_WITHOUT_TRADITIONAL_ACTIVITY":output==Salida.ZERO_DECLARATION?"ZERO_DECLARATION_REQUIRED":"REPORT_REQUIRED";
  String message=!issues.isEmpty()?issues.getFirst().mensaje():pending>0?"Hay hechos fiscales pendientes de revisión; no se puede determinar la salida definitiva.":obligation==Obligacion.NOT_REQUIRED?"El Formato 608 no corresponde para esta empresa y período.":output==Salida.ZERO_DECLARATION?"Corresponde el procedimiento de Declaraciones en Cero. No se genera un TXT vacío.":"Consulta y valida las anulaciones reportables del período completo.";
  Disponibilidad availability=!complete?Disponibilidad.INCOMPLETE:!contextKnown||pending>0?Disponibilidad.REQUIRES_REVIEW:Disponibilidad.COMPLETE;
  var scenarios=new java.util.TreeSet<String>();for(var row:rows)if(row.clasificacion()==Clasificacion.REPORTABLE){scenarios.add(row.tipoOrigen().equals("FISCAL_SEQUENCE")?"FISCAL_SEQUENCE":"TRADITIONAL_DOCUMENT");if(row.fechaEmision()!=null&&!YearMonth.from(row.fechaEmision()).equals(period))scenarios.add("CROSS_MONTH");}if(reportable==4999)scenarios.add("VOLUME_4999");
  var context=new Contexto(obligation,output,availability,code,message,rule,format,catalog,fact==null?null:fact.id(),dateSource,certification,coverage,List.copyOf(issues),List.copyOf(scenarios));
  return new Snapshot(period,context,rows,new Totales(reportable,excluded,pending,errors,warnings),facts.fiscalId()==null?null:facts.fiscalId().replaceAll("[-\\s]",""),contract);
 }
 private static void issue(List<Incidencia> list,String code,String message){list.add(new Incidencia(code,message,true));}
}
