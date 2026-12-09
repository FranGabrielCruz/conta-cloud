package com.citacloud.springboot.contacloud.app.services;

import com.citacloud.springboot.contacloud.app.dto.Fiscal607ContextDto.*;
import com.citacloud.springboot.contacloud.app.dto.Fiscal607Dto.*;
import java.time.*;
import java.util.*;
import static com.citacloud.springboot.contacloud.app.dto.Fiscal607ContextDto.ResolutionStatus.*;

/** Resolves effective company facts and normative metadata; never accepts a manual applicability. */
public class Fiscal607ContextResolver {
 public Context resolve(UUID tenant,UUID company,YearMonth period,CompanyFacts facts,List<Rule> rules,List<Format> formats) {
  if(facts==null||facts.fiscalId()==null||!facts.fiscalId().replaceAll("[-\\s]","").matches("[0-9]{9}|[0-9]{11}"))
   return failed(tenant,company,period,CONFIGURATION_REQUIRED,"COMPANY_FISCAL_ID_MISSING","La empresa no tiene una identificación fiscal válida.","/empresas");
  // Repository supplies latest recorded correction first for an identical effective date.
  var history=facts.history().stream().filter(f->!f.effectiveFrom().isAfter(period.atEndOfMonth())).sorted(Comparator.comparing(CompanyFact::effectiveFrom).reversed()).toList();
  if(history.isEmpty())return failed(tenant,company,period,CONFIGURATION_REQUIRED,"COMPANY_FISCAL_STATUS_MISSING","Falta la situación fiscal de la empresa vigente para este período.","/empresa/datos-fiscales");
  var fact=history.getFirst();
  boolean supportedTransition=history.size()>1&&history.get(1).effectiveFrom().compareTo(period.atDay(1))<=0&&"GENERAL".equals(history.get(1).regime())&&!history.get(1).electronicIssuer()&&fact.electronicIssuer()&&fact.effectiveFrom().equals(fact.electronicIssuerSince());
  if(fact.effectiveFrom().isAfter(period.atDay(1))&&!supportedTransition)return failed(tenant,company,period,FISCAL_REVIEW_REQUIRED,"HISTORICAL_FISCAL_DATA_INCONSISTENT","La situación fiscal cambia dentro del período; se requiere revisión fiscal.",null);
  if(!"GENERAL".equals(fact.regime()))return failed(tenant,company,period,FISCAL_REVIEW_REQUIRED,"FISCAL_REGIME_REQUIRES_REVIEW","El régimen fiscal de la empresa requiere revisión para determinar su obligación de envío.",null);
  if(fact.electronicIssuer()&&fact.electronicIssuerSince()==null)return failed(tenant,company,period,CONFIGURATION_REQUIRED,"ELECTRONIC_ISSUER_EFFECTIVE_DATE_MISSING","Falta la fecha de inicio como emisor electrónico.","/empresa/datos-fiscales");
  if(!fact.electronicIssuer()&&facts.productionElectronicEvidence())return failed(tenant,company,period,FISCAL_REVIEW_REQUIRED,"HISTORICAL_FISCAL_DATA_INCONSISTENT","Existen comprobantes electrónicos de producción incompatibles con la situación fiscal registrada.",null);
  var candidates=rules.stream().filter(r->overlaps(r.effectiveFrom(),r.effectiveTo(),period)).toList();
  if(candidates.size()!=1)return failed(tenant,company,period,SYSTEM_CONFIGURATION_ERROR,candidates.isEmpty()?"FISCAL_RULE_NOT_FOUND":"MULTIPLE_RULE_VERSIONS_FOUND","No fue posible determinar las reglas fiscales aplicables para este período.",null);
  var rule=candidates.getFirst();
  if(rule.threshold()==null||rule.threshold().signum()<=0||!"DOP".equals(rule.currency()))return failed(tenant,company,period,SYSTEM_CONFIGURATION_ERROR,"FISCAL_RULE_NOT_FOUND","No fue posible determinar las reglas fiscales aplicables para este período.",null);
  if(!covers(rule.effectiveFrom(),rule.effectiveTo(),period))return failed(tenant,company,period,SYSTEM_CONFIGURATION_ERROR,"FISCAL_RULE_NOT_FOUND","No fue posible determinar las reglas fiscales aplicables para todo el período.",null);
  var layouts=formats.stream().filter(f->f.active()&&overlaps(f.effectiveFrom(),f.effectiveTo(),period)).toList();
  if(layouts.size()!=1)return failed(tenant,company,period,SYSTEM_CONFIGURATION_ERROR,layouts.isEmpty()?"FORMAT_VERSION_NOT_FOUND":"MULTIPLE_FORMAT_VERSIONS_FOUND","No fue posible determinar el formato fiscal aplicable para este período.",null);
  var format=layouts.getFirst();
  if(!format.version().equals(rule.format())||!covers(format.effectiveFrom(),format.effectiveTo(),period)||!Fiscal607Motor.FORMAT.equals(format.version()))return failed(tenant,company,period,SYSTEM_CONFIGURATION_ERROR,"FORMAT_VERSION_NOT_FOUND","No fue posible determinar el formato fiscal aplicable para este período.",null);
  // A mid-month start keeps conventional documents reportable; electronic documents are excluded by the motor.
  boolean electronic=fact.electronicIssuer()&&!fact.electronicIssuerSince().isAfter(period.atEndOfMonth());
  String mode=electronic?(fact.electronicIssuerSince().isAfter(period.atDay(1))?"TRANSICION":"ELECTRONICA_TOTAL"):"TRADICIONAL";
  var policy=new Policy(fact.id(),fact.effectiveFrom(),null,fact.regime(),mode,rule.version(),fact.defaultIncomeType(),rule.threshold(),rule.currency(),fact.reference());
  return new Context(tenant,company,period,electronic&&mode.equals("ELECTRONICA_TOTAL")?ApplicabilityStatus.NOT_APPLICABLE:ApplicabilityStatus.APPLICABLE,RESOLVED,true,rule.version(),format.version(),fact.id(),electronic,fact.electronicIssuerSince(),policy,null);
 }
 public static Context failed(UUID tenant,UUID company,YearMonth period,ResolutionStatus category,String code,String message,String target){return new Context(tenant,company,period,ApplicabilityStatus.REQUIRES_REVIEW,category,false,null,null,null,false,null,null,new Issue(category,code,message,true,target));}
 private static boolean overlaps(LocalDate from,LocalDate to,YearMonth p){return !from.isAfter(p.atEndOfMonth())&&(to==null||!to.isBefore(p.atDay(1)));}
 private static boolean covers(LocalDate from,LocalDate to,YearMonth p){return !from.isAfter(p.atDay(1))&&(to==null||!to.isBefore(p.atEndOfMonth()));}
}
