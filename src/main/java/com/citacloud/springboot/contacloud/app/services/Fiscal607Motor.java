package com.citacloud.springboot.contacloud.app.services;

import com.citacloud.springboot.contacloud.app.dto.Fiscal607Dto.*;
import org.springframework.stereotype.Component;
import java.math.*;
import java.time.*;
import java.util.*;

/** Pure, period-aware rules. Never creates an economic transaction or another retention. */
@Component
public class Fiscal607Motor {
 public static final String FORMAT="DGII-607-2018-NG05-2019";
 public static final String REVIEW="REQUIRES_REVIEW";
 public Prepared prepare(YearMonth period,Policy policy,List<SourceDocument> documents){
  Objects.requireNonNull(period);var rows=new ArrayList<Occurrence>();var incidents=new ArrayList<Incident>();var seen=new HashSet<UUID>();
  boolean conventional=documents.stream().anyMatch(d->d.ncf()==null||d.ncf().startsWith("B"));
  boolean electronic=documents.stream().anyMatch(d->d.ncf()!=null&&d.ncf().startsWith("E"));
  for(var d:documents){
   if(policy!=null&&!"TRADICIONAL".equals(policy.electronicMode())&&d.ncf()!=null&&d.ncf().startsWith("E"))continue;
   if(!seen.add(d.id())){incidents.add(new Incident(d.id(),"DUPLICATE_SOURCE","El documento aparece repetido en sus fuentes.",true));continue;}
   if(d.date()==null){incidents.add(new Incident(d.id(),"MISSING_DOCUMENT_DATE","Falta la fecha original del documento.",true));continue;}
   var retained=d.retentions().stream().filter(r->r.date()!=null&&YearMonth.from(r.date()).equals(period)).toList();
   boolean initial=YearMonth.from(d.date()).equals(period);if(!initial&&retained.isEmpty())continue;
   var reason=initial?(d.kind()==DocumentKind.INVOICE?InclusionReason.VENTA_DEL_PERIODO:InclusionReason.NOTA_MODIFICADORA):InclusionReason.RETENCION_POSTERIOR;
   var issues=new ArrayList<Incident>();BigDecimal factor=d.conversion()==null?null:d.conversion().fiscalRate();
   var a=scale(d.amounts(),factor);BigDecimal itbisRetention=null,isrRetention=null;LocalDate retentionDate=null;var ids=new ArrayList<UUID>();var unique=new HashSet<UUID>();
   PaymentForms collected=emptyForms();
   for(var r:retained){
    if(!unique.add(r.id())){issue(issues,d,"DUPLICATE_RETENTION","La retención está repetida.");continue;}ids.add(r.id());
    if(r.fiscalRate()==null||r.fiscalRate().signum()<=0)issue(issues,d,"RETENTION_FX_MISSING","Falta la conversión histórica de una retención a DOP.");
    if(r.ruleVersion()==null||r.partialPolicy()==null)issue(issues,d,"RETENTION_RULE_MISSING","La retención parcial requiere regla y política históricas explícitas.");
    BigDecimal value=money(r.amount(),r.fiscalRate());
    if("ITBIS".equals(r.type()))itbisRetention=add(itbisRetention,value);else if("ISR".equals(r.type()))isrRetention=add(isrRetention,value);else issue(issues,d,"RETENTION_TYPE_UNSUPPORTED","Revisa el tipo de retención sufrida.");
    if(retentionDate==null||retentionDate.isBefore(r.date()))retentionDate=r.date();
   }
   // One collection can contain ITBIS and ISR: its payment distribution is consumed only once.
   var collections=new HashSet<UUID>();for(var r:retained)if(r.collectionId()!=null&&collections.add(r.collectionId()))collected=add(collected,scale(r.payments(),r.fiscalRate()));
   a=new Amounts(a.invoiced(),a.itbis(),itbisRetention,a.perceivedItbis(),isrRetention,a.perceivedIsr(),a.isc(),a.otherTaxes(),a.legalTip(),a.total());
   PaymentForms forms=d.kind()==DocumentKind.CREDIT_NOTE?emptyForms():initial?scale(d.payments(),factor):collected;
   if(d.kind()==DocumentKind.INVOICE&&forms==null)forms=emptyForms();
   boolean individual=reason==InclusionReason.RETENCION_POSTERIOR||d.kind()!=DocumentKind.INVOICE||!consumer(d.ncf())||policy==null||policy.consumerThreshold()==null||a.total()==null||a.total().compareTo(policy.consumerThreshold())>=0;
   validate(d,a,forms,reason,individual,period,issues);
   UUID occurrence=UUID.nameUUIDFromBytes((d.id()+":"+period+":"+reason).getBytes(java.nio.charset.StandardCharsets.UTF_8));
   rows.add(new Occurrence(occurrence,d,period,reason,retentionDate,a,forms,ids,individual,initial,issues));incidents.addAll(issues);
  }
  rows.sort(Comparator.comparing((Occurrence r)->r.source().date()).thenComparing(r->Objects.toString(r.source().ncf(),"" )).thenComparing(Occurrence::id));
  var ncf=new HashSet<String>();for(var row:rows)if(row.source().ncf()!=null&&!ncf.add(row.source().ncf()))incidents.add(new Incident(row.source().id(),"DUPLICATE_NCF","Un NCF aparece más de una vez en el período.",true));
  var summaryRows=rows.stream().filter(r->!r.individual()).toList();boolean detail=rows.stream().anyMatch(Occurrence::individual),summary=!summaryRows.isEmpty();
  OutputMode output=detail?(summary?OutputMode.TXT_AND_SUMMARY:OutputMode.TXT_ONLY):(summary?OutputMode.SUMMARY_ONLY:OutputMode.ZERO_ACTIVITY);
  String rule=policy==null?REVIEW:policy.ruleVersion();var summaryAmounts=emptyAmounts();var summaryForms=emptyForms();
  for(var row:summaryRows){summaryAmounts=add(summaryAmounts,row.fiscalAmounts());summaryForms=add(summaryForms,row.fiscalPayments());}
  var consumerSummary=new ConsumerSummary(FORMAT,rule,summaryRows.size(),summaryAmounts,summaryForms);
  var applicable=applicability(period,policy,conventional,electronic,output);
  BigDecimal economic=BigDecimal.ZERO,reported=BigDecimal.ZERO,itbis=BigDecimal.ZERO,retentions=BigDecimal.ZERO;long sales=0,retentionOnly=0;
  for(var row:rows){var a=row.fiscalAmounts();reported=reported.add(zero(a.invoiced()));itbis=itbis.add(zero(a.itbis()));retentions=retentions.add(zero(a.retainedItbis())).add(zero(a.retainedIsr()));
   if(row.economicSale()){economic=economic.add(zero(a.invoiced()).multiply(row.source().kind()==DocumentKind.CREDIT_NOTE?BigDecimal.ONE.negate():BigDecimal.ONE));if(row.source().kind()==DocumentKind.INVOICE)sales++;}else retentionOnly++;
  }
  if(applicable.status()==ApplicabilityStatus.REQUIRES_REVIEW)incidents.add(new Incident(null,applicable.reasonCode(),applicable.reasonDescription(),true));
  long errors=incidents.stream().filter(Incident::blocking).count();
  return new Prepared(period,applicable,rows,consumerSummary,new FiscalSummary(rows.stream().filter(Occurrence::individual).count(),sales,retentionOnly,economic,reported,itbis,retentions,errors,incidents.size()-errors),incidents,FORMAT,rule);
 }
 private Applicability applicability(YearMonth month,Policy p,boolean conventional,boolean electronic,OutputMode output){
  if(p==null||p.ruleVersion()==null||p.consumerThreshold()==null)return new Applicability(ApplicabilityStatus.REQUIRES_REVIEW,"FISCAL_CONFIGURATION_INCOMPLETE","No fue posible determinar las reglas fiscales aplicables para este período.",REVIEW,output);
  if(!"GENERAL".equals(p.regime())||"MIXTA".equals(p.electronicMode())||"TRADICIONAL".equals(p.electronicMode())&&electronic)
   return new Applicability(ApplicabilityStatus.REQUIRES_REVIEW,"FISCAL_REGIME_REQUIRES_REVIEW","Revisa el régimen y la modalidad de facturación vigentes para este período.",p.ruleVersion(),output);
  if("ELECTRONICA_TOTAL".equals(p.electronicMode())&&!conventional)return new Applicability(ApplicabilityStatus.NOT_APPLICABLE,"FULL_ELECTRONIC_INVOICING","El período está configurado con facturación 100 % electrónica; conserva la consulta y los históricos.",p.ruleVersion(),output);
  return new Applicability(ApplicabilityStatus.APPLICABLE,"REPORT_REQUIRED",output==OutputMode.ZERO_ACTIVITY?"No existen operaciones reportables para el período seleccionado. Consulta el procedimiento de Declaraciones en Cero.":"Prepara las salidas correspondientes al período completo.",p.ruleVersion(),output);
 }
 private void validate(SourceDocument d,Amounts a,PaymentForms f,InclusionReason reason,boolean individual,YearMonth period,List<Incident> issues){
  if(d.conversion()==null||d.conversion().fiscalRate()==null||d.conversion().fiscalRate().signum()<=0||!"DOP".equals(d.conversion().fiscalCurrency()))issue(issues,d,"FISCAL_FX_MISSING","Falta la conversión histórica de la moneda original a DOP; no se usará la tasa actual.");
  if(d.ncf()==null||!d.ncf().matches("B(01|02|03|04|14|15|16|17)[0-9]{8}|E(31|32|33|34|44|45|46|47)[0-9]{10}"))issue(issues,d,"INVALID_NCF","Asigna o corrige el NCF/e-CF desde el documento de origen.");
  if(d.incomeType()==null||!d.incomeType().matches("[1-6]"))issue(issues,d,"INVALID_INCOME_TYPE","Revisa el tipo de ingreso fiscal de la operación.");
  boolean anonymousConsumerCredit=d.kind()==DocumentKind.CREDIT_NOTE&&consumer(d.modifiedNcf())&&(d.identification()==null||d.identification().isBlank())&&(d.identificationType()==null||d.identificationType().isBlank());
  if(individual&&!anonymousConsumerCredit&&(d.identification()==null||d.identificationType()==null||!("1".equals(d.identificationType())&&d.identification().matches("[0-9]{9}")||"2".equals(d.identificationType())&&d.identification().matches("[0-9]{11}")||"3".equals(d.identificationType())&&d.identification().matches("[A-Za-z0-9-]{1,50}"))))issue(issues,d,"INVALID_CUSTOMER_ID","Completa la identificación fiscal del cliente en el origen.");
  if(d.kind()!=DocumentKind.INVOICE&&(d.modifiedNcf()==null||!d.modifiedNcf().matches("B[0-9]{10}|E[0-9]{12}")))issue(issues,d,"MODIFIED_NCF_MISSING","La nota requiere el comprobante modificado y su trazabilidad.");
  if(a.invoiced()==null||a.total()==null||a.invoiced().signum()<0||a.total().signum()<0)issue(issues,d,"INVALID_AMOUNTS","Revisa los importes confirmados del documento.");
  if(a.perceivedItbis()!=null||a.perceivedIsr()!=null)issue(issues,d,"PERCEPTIONS_NOT_ENABLED","La versión fiscal vigente requiere vacíos los campos de ITBIS e ISR percibidos, incluso cuando el valor sea cero.");
  BigDecimal calculated=zero(a.invoiced()).add(zero(a.itbis())).add(zero(a.isc())).add(zero(a.otherTaxes())).add(zero(a.legalTip()));
  if(a.total()!=null&&calculated.subtract(a.total()).abs().compareTo(new BigDecimal("0.02"))>0)issue(issues,d,"TAX_CLASSIFICATION_MISSING","Los impuestos no concilian. Revisa su clasificación fiscal y los importes en origen.");
  if(d.kind()!=DocumentKind.CREDIT_NOTE&&reason!=InclusionReason.RETENCION_POSTERIOR&&a.total()!=null){BigDecimal expected=a.total().subtract(zero(a.retainedItbis())).subtract(zero(a.retainedIsr()));if(sum(f).subtract(expected).abs().compareTo(new BigDecimal("0.02"))>0)issue(issues,d,"PAYMENT_FORMS_MISMATCH","Las formas de venta y las retenciones no concilian con el total del comprobante.");}
  if(reason==InclusionReason.RETENCION_POSTERIOR&&!YearMonth.from(d.date()).isBefore(period))issue(issues,d,"INVALID_RETENTION_PERIOD","Una retención posterior debe conservar la fecha del comprobante de un período anterior.");
 }
 private static void issue(List<Incident> issues,SourceDocument d,String code,String text){issues.add(new Incident(d.id(),code,text,true));}
 public static boolean consumer(String ncf){return ncf!=null&&(ncf.startsWith("B02")||ncf.startsWith("E32"));}
 public static BigDecimal zero(BigDecimal v){return v==null?BigDecimal.ZERO:v;}
 public static BigDecimal round(BigDecimal v){return v==null?null:v.setScale(2,RoundingMode.HALF_UP);}
 public static BigDecimal money(BigDecimal amount,BigDecimal rate){return amount==null||rate==null?null:round(amount.multiply(rate));}
 private static BigDecimal add(BigDecimal a,BigDecimal b){return a==null&&b==null?null:zero(a).add(zero(b));}
 public static Amounts emptyAmounts(){return new Amounts(null,null,null,null,null,null,null,null,null,null);}
 public static PaymentForms emptyForms(){return new PaymentForms(null,null,null,null,null,null,null);}
 public static Amounts scale(Amounts a,BigDecimal r){if(a==null)return emptyAmounts();return new Amounts(money(a.invoiced(),r),money(a.itbis(),r),money(a.retainedItbis(),r),money(a.perceivedItbis(),r),money(a.retainedIsr(),r),money(a.perceivedIsr(),r),money(a.isc(),r),money(a.otherTaxes(),r),money(a.legalTip(),r),money(a.total(),r));}
 public static PaymentForms scale(PaymentForms f,BigDecimal r){if(f==null)return emptyForms();return new PaymentForms(money(f.cash(),r),money(f.bank(),r),money(f.card(),r),money(f.credit(),r),money(f.vouchers(),r),money(f.barter(),r),money(f.other(),r));}
 public static PaymentForms add(PaymentForms a,PaymentForms b){if(a==null)a=emptyForms();if(b==null)b=emptyForms();return new PaymentForms(add(a.cash(),b.cash()),add(a.bank(),b.bank()),add(a.card(),b.card()),add(a.credit(),b.credit()),add(a.vouchers(),b.vouchers()),add(a.barter(),b.barter()),add(a.other(),b.other()));}
 public static Amounts add(Amounts a,Amounts b){return new Amounts(add(a.invoiced(),b.invoiced()),add(a.itbis(),b.itbis()),add(a.retainedItbis(),b.retainedItbis()),add(a.perceivedItbis(),b.perceivedItbis()),add(a.retainedIsr(),b.retainedIsr()),add(a.perceivedIsr(),b.perceivedIsr()),add(a.isc(),b.isc()),add(a.otherTaxes(),b.otherTaxes()),add(a.legalTip(),b.legalTip()),add(a.total(),b.total()));}
 public static BigDecimal sum(PaymentForms f){return f==null?BigDecimal.ZERO:zero(f.cash()).add(zero(f.bank())).add(zero(f.card())).add(zero(f.credit())).add(zero(f.vouchers())).add(zero(f.barter())).add(zero(f.other()));}
}
