package com.citacloud.springboot.contacloud.app.repositories;

import com.citacloud.springboot.contacloud.app.dto.Fiscal607Dto.*;
import com.citacloud.springboot.contacloud.app.services.*;
import com.citacloud.springboot.contacloud.app.security.*;
import org.springframework.stereotype.Repository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import tools.jackson.databind.JsonNode;
import java.math.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.stream.Stream;

@Repository
public class Fiscal607Repository {
 private final JdbcTemplate jdbc;private final NamedParameterJdbcTemplate queries;private final String sourceSql;
 public Fiscal607Repository(JdbcTemplate j){jdbc=j;queries=new NamedParameterJdbcTemplate(Objects.requireNonNull(j.getDataSource()));queries.getJdbcTemplate().setFetchSize(100);
  try(var input=getClass().getResourceAsStream("/fiscal/607/sources.sql")){if(input==null)throw new IllegalStateException("Faltan las fuentes 607");sourceSql=new String(input.readAllBytes(),StandardCharsets.UTF_8);}catch(java.io.IOException ex){throw new IllegalStateException("No se pudieron cargar las fuentes 607",ex);}
 }
 public Optional<Policy> policy(YearMonth period){return Optional.ofNullable(context(period).policy());}
 public com.citacloud.springboot.contacloud.app.dto.Fiscal607ContextDto.Context context(YearMonth period){
  var p=TenantContext.principalActual();
  String fiscalId=jdbc.queryForObject("SELECT identificacion_fiscal FROM empresas WHERE tenant_id=? AND id=?",String.class,p.tenantId(),p.empresaId());
  var facts=jdbc.query("SELECT id,desde,regimen,emisor_electronico,inicio_emisor_electronico,ingreso_operativo,referencia FROM empresa_situacion_fiscal WHERE tenant_id=? AND empresa_id=? ORDER BY desde DESC,registrada_en DESC,id DESC",(r,n)->new com.citacloud.springboot.contacloud.app.dto.Fiscal607ContextDto.CompanyFact(r.getObject(1,UUID.class),r.getObject(2,LocalDate.class),r.getString(3),r.getBoolean(4),r.getObject(5,LocalDate.class),r.getString(6),r.getString(7)),p.tenantId(),p.empresaId());
  boolean electronic=Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM comprobante_electronico WHERE tenant_id=? AND empresa_id=? AND ambiente='PRODUCCION' AND fecha<=?)",Boolean.class,p.tenantId(),p.empresaId(),period.atEndOfMonth()));
  var rules=jdbc.query("SELECT version,desde,hasta,umbral,moneda,formato FROM fiscal_607_regla WHERE desde<=? AND (hasta IS NULL OR hasta>=?)",(r,n)->new com.citacloud.springboot.contacloud.app.dto.Fiscal607ContextDto.Rule(r.getString(1),r.getObject(2,LocalDate.class),r.getObject(3,LocalDate.class),r.getBigDecimal(4),r.getString(5),r.getString(6)),period.atEndOfMonth(),period.atDay(1));
  var formats=jdbc.query("SELECT version,desde,hasta,activo FROM fiscal_607_formato WHERE desde<=? AND (hasta IS NULL OR hasta>=?)",(r,n)->new com.citacloud.springboot.contacloud.app.dto.Fiscal607ContextDto.Format(r.getString(1),r.getObject(2,LocalDate.class),r.getObject(3,LocalDate.class),r.getBoolean(4)),period.atEndOfMonth(),period.atDay(1));
  return new Fiscal607ContextResolver().resolve(p.tenantId(),p.empresaId(),period,new com.citacloud.springboot.contacloud.app.dto.Fiscal607ContextDto.CompanyFacts(fiscalId,facts,electronic),rules,formats);
 }
 public long revision(boolean lock){var p=TenantContext.principalActual();var values=jdbc.queryForList("SELECT revision FROM fiscal_607_revision WHERE tenant_id=? AND empresa_id=?"+(lock?" FOR UPDATE":""),Long.class,p.tenantId(),p.empresaId());if(values.isEmpty())throw new RecursoNoEncontradoException("Empresa fiscal no encontrada.");return values.getFirst();}
 public Stream<SourceDocument> documents(YearMonth period,Policy policy){var p=TenantContext.principalActual();var args=new HashMap<String,Object>();args.put("tenant",p.tenantId());args.put("empresa",p.empresaId());args.put("fromDate",period.atDay(1));args.put("toDate",period.plusMonths(1).atDay(1));args.put("allBranches",p.accesoTodasSucursales());args.put("branches",p.sucursalIds().isEmpty()?Set.of(new UUID(0,0)):p.sucursalIds());
  return queries.queryForStream(sourceSql,args,(rs,n)->source(tools.jackson.databind.json.JsonMapper.builder().build().readTree(rs.getString(1)),policy));
 }
 public record DatasetPage(List<Occurrence> records,long total){}
 public DatasetPage datasetPage(UUID dataset,Filter filter){var p=TenantContext.principalActual();var args=new HashMap<String,Object>();args.put("tenant",p.tenantId());args.put("company",p.empresaId());args.put("dataset",dataset);args.put("type",filter.documentType());args.put("income",filter.incomeType());args.put("search",Objects.toString(filter.search(),"").trim().toLowerCase(Locale.ROOT));args.put("size",filter.pageSize());args.put("offset",(long)filter.page()*filter.pageSize());
  return queries.queryForObject("""
   WITH filtered AS MATERIALIZED (
    SELECT r.item,r.position FROM fiscal_607_dataset d CROSS JOIN LATERAL jsonb_array_elements(d.snapshot->'occurrences') WITH ORDINALITY r(item,position)
    WHERE d.tenant_id=:tenant AND d.empresa_id=:company AND d.id=:dataset AND r.item->>'individual'='true'
    AND (CAST(:type AS text) IS NULL OR left(r.item#>>'{source,ncf}',3)=:type)
    AND (CAST(:income AS text) IS NULL OR r.item#>>'{source,incomeType}'=:income)
    AND (CAST(:search AS text)='' OR position(CAST(:search AS text) IN lower(concat_ws(' ',r.item#>>'{source,identification}',r.item#>>'{source,customer}',r.item#>>'{source,ncf}',r.item#>>'{source,sourceNumber}')))>0)
   ) SELECT (SELECT count(*) FROM filtered),coalesce((SELECT jsonb_agg(item ORDER BY position) FROM (SELECT * FROM filtered ORDER BY position LIMIT :size OFFSET :offset) page),'[]'::jsonb)
   """,args,(rs,n)->new DatasetPage(Arrays.asList(tools.jackson.databind.json.JsonMapper.builder().build().readValue(rs.getString(2),Occurrence[].class)),rs.getLong(1)));
 }
 private static SourceDocument source(JsonNode j,Policy policy){
  var s=j.path("src");var original=j.path("original");DocumentKind kind=DocumentKind.valueOf(text(j,"kind"));LocalDate date=date(j,"date");
  BigDecimal total=number(s,kind==DocumentKind.DEBIT_NOTE?"amount":"total"),taxTotal=BigDecimal.ZERO,itbis=null,isc=null,other=null,tip=null;
  for(var tax:j.path("taxes")){var amount=number(tax,"amount");taxTotal=taxTotal.add(Fiscal607Motor.zero(amount));String c=text(tax,"classification");if("ITBIS".equals(c))itbis=sum(itbis,amount);else if("ISC".equals(c))isc=sum(isc,amount);else if("OTROS".equals(c))other=sum(other,amount);else if("PROPINA".equals(c))tip=sum(tip,amount);}
  if(kind!=DocumentKind.DEBIT_NOTE&&number(s,"tax_total")!=null)taxTotal=number(s,"tax_total");
  BigDecimal invoiced=total==null?null:total.subtract(taxTotal);var amounts=new Amounts(invoiced,itbis,null,null,null,null,isc,other,tip,total);
  var receipts=new HashMap<UUID,PaymentForms>();PaymentForms received=Fiscal607Motor.emptyForms();BigDecimal paid=BigDecimal.ZERO;
  for(var receipt:j.path("receipts")){var forms=forms(receipt.path("payments"));receipts.put(uuid(receipt,"receiptId"),forms);received=Fiscal607Motor.add(received,forms);paid=paid.add(Fiscal607Motor.zero(number(receipt,"amount")));}
  var retentions=new ArrayList<Retention>();BigDecimal allRetained=BigDecimal.ZERO;
  for(var r:j.path("retentions")){UUID collection="COBRO".equals(text(r,"origen_tipo"))?uuid(r,"origen_id"):null;allRetained=allRetained.add(Fiscal607Motor.zero(number(r,"importe")));
   retentions.add(new Retention(uuid(r,"id"),collection,date(r,"fecha_fiscal"),text(r,"tipo_snapshot"),number(r,"base_importe"),number(r,"importe"),text(r,"moneda"),number(r,"fiscalRate"),text(r,"regla_version_snapshot"),text(r,"politica_snapshot"),receipts.getOrDefault(collection,Fiscal607Motor.emptyForms())));
  }
  PaymentForms payments=forms(j.path("payments"));boolean credit="Crédito".equals(text(s,"payment_condition"))||"CREDIT".equals(text(s,"payment_condition"));
  if(kind!=DocumentKind.CREDIT_NOTE&&credit){BigDecimal outstanding=total==null?null:total.subtract(paid).subtract(allRetained);payments=Fiscal607Motor.add(received,new PaymentForms(null,null,null,outstanding,null,null,null));}
  var fx=s.path("fiscal_607_currency_snapshot");BigDecimal factor=number(j,"fiscalRate"),baseRate=number(fx,"baseRate");String currency=text(j,"currency");
  var conversion=new Conversion(currency,text(fx,"baseCurrency"),"DOP",total,baseRate,factor,Fiscal607Motor.money(total,baseRate),Fiscal607Motor.money(total,factor),date,text(fx,"rateSource")==null?"TASA_HISTORICA_FECHA_DOCUMENTO":text(fx,"rateSource"));
  String identity=text(s,"customer_identification");if(identity==null)identity=text(original,"customer_identification");String normalized=identity==null?null:identity.replaceAll("[-\\s]","");String idType=normalized!=null&&normalized.matches("[0-9]{9}")?"1":normalized!=null&&normalized.matches("[0-9]{11}")?"2":null;
  if(Set.of("PASAPORTE","IDENTIFICACION_EXTRANJERA").contains(Objects.toString(text(fx,"identificationType"),"")))idType="3";
  String name=text(s,"customer_name");if(name==null)name=text(original,"customer_name");UUID customer=uuid(s,"customer_id");if(customer==null)customer=uuid(original,"customer_id");
  String income=text(s,"fiscal_607_income_type");if(income==null&&kind!=DocumentKind.DEBIT_NOTE){income=kind==DocumentKind.CREDIT_NOTE?text(original,"fiscal_607_income_type"):null;if(income==null&&policy!=null)income=policy.defaultIncomeType();}
  String sourceNumber=text(s,kind==DocumentKind.INVOICE?"internal_number":kind==DocumentKind.CREDIT_NOTE?"return_number":"debit_note_number");
  return new SourceDocument(uuid(j,"id"),uuid(j,"saleId"),customer,uuid(j,"branchId"),kind,name,idType==null?identity:normalized,idType,text(j,"ncf"),kind==DocumentKind.INVOICE?null:text(j,"modifiedNcf"),income,date,date(j,"originalDate"),YearMonth.from(date(j,"originalDate")).toString(),conversion,amounts,payments,retentions,sourceNumber,CommandFingerprint.sha256(j.toString()));
 }
 private static PaymentForms forms(JsonNode entries){BigDecimal cash=null,bank=null,card=null,other=null;for(var line:entries){var amount=number(line,"amount");String type=text(line,"type");if("CASH".equals(type))cash=sum(cash,amount);else if(Set.of("BANK_TRANSFER","CHECK").contains(Objects.toString(type,"")))bank=sum(bank,amount);else if(Set.of("CREDIT_CARD","DEBIT_CARD").contains(Objects.toString(type,"")))card=sum(card,amount);else other=sum(other,amount);}return new PaymentForms(cash,bank,card,null,null,null,other);}
 private static BigDecimal sum(BigDecimal a,BigDecimal b){return a==null&&b==null?null:Fiscal607Motor.zero(a).add(Fiscal607Motor.zero(b));}
 private static String text(JsonNode n,String key){var v=n.path(key);return v.isMissingNode()||v.isNull()?null:v.asText();}
 private static BigDecimal number(JsonNode n,String key){String s=text(n,key);return s==null?null:new BigDecimal(s);}
 private static UUID uuid(JsonNode n,String key){String s=text(n,key);return s==null?null:UUID.fromString(s);}
 private static LocalDate date(JsonNode n,String key){String s=text(n,key);return s==null?null:LocalDate.parse(s);}
}
