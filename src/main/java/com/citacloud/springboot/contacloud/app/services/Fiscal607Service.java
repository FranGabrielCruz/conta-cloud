package com.citacloud.springboot.contacloud.app.services;

import com.citacloud.springboot.contacloud.app.dto.Fiscal607Dto.*;
import com.citacloud.springboot.contacloud.app.dto.Fiscal607ContextDto.*;
import com.citacloud.springboot.contacloud.app.repositories.Fiscal607Repository;
import com.citacloud.springboot.contacloud.app.security.*;
import com.citacloud.springboot.contacloud.app.errors.*;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.*;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.util.*;

@Service
public class Fiscal607Service {
 private final Fiscal607Repository sources;private final Fiscal607Motor motor;private final Fiscal607Formato format;
 private final JdbcTemplate jdbc;private final IdempotentOperationService idempotency;private final AuditoriaService audit;
 private static final org.slf4j.Logger LOG=org.slf4j.LoggerFactory.getLogger(Fiscal607Service.class);
 public Fiscal607Service(Fiscal607Repository s,Fiscal607Motor m,Fiscal607Formato f,JdbcTemplate j,IdempotentOperationService i,AuditoriaService a){sources=s;motor=m;format=f;jdbc=j;idempotency=i;audit=a;}
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_607.ver')")
 public Consultation consultar(Filter filter){
  validateFilter(filter);long revision=sources.revision(false);var latest=fullCompany()?latest(filter.period()):null;Prepared prepared;
  if(fullCompany()&&latest!=null&&latest.sourceRevision()==revision)prepared=latest.prepared();else prepared=prepare(filter.period());
  List<Occurrence> rows;long matchingTotal;
  if(fullCompany()&&latest!=null&&latest.sourceRevision()==revision){var page=sources.datasetPage(latest.id(),filter);rows=page.records();matchingTotal=page.total();}
  else{var matching=prepared.occurrences().stream().filter(Occurrence::individual).filter(row->matches(row,filter)).toList();rows=matching.stream().skip((long)filter.page()*filter.pageSize()).limit(filter.pageSize()).toList();matchingTotal=matching.size();}
  if(latest!=null&&latest.sourceRevision()!=revision)latest=new Dataset(latest.id(),latest.period(),latest.version(),latest.sourceRevision(),DatasetStatus.STALE,latest.hash(),latest.formatVersion(),latest.ruleVersion(),latest.calculatedAt(),null);
  else if(latest!=null)latest=new Dataset(latest.id(),latest.period(),latest.version(),latest.sourceRevision(),latest.status(),latest.hash(),latest.formatVersion(),latest.ruleVersion(),latest.calculatedAt(),null);
  boolean ready=certified(prepared.formatVersion(),prepared.ruleVersion());String block=!fullCompany()?"La preparación oficial requiere acceso a todas las sucursales.":prepared.applicability().status()!=ApplicabilityStatus.APPLICABLE?prepared.applicability().reasonDescription():latest==null?"Valida el período completo antes de generar.":latest.status()==DatasetStatus.STALE?staleMessage():latest.status()!=DatasetStatus.VALID?"Corrige las incidencias y valida nuevamente.":!ready&&prepared.applicability().outputMode().hasTxt()?"La exportación definitiva requiere evidencia de prevalidación DGII para esta versión.":"";
  // The paginated contract never embeds the full dataset again in its metadata.
  var overview=new Prepared(prepared.period(),prepared.applicability(),List.of(),prepared.consumerSummary(),prepared.summary(),prepared.incidents().stream().limit(20).toList(),prepared.formatVersion(),prepared.ruleVersion());
  return new Consultation(rows,matchingTotal,overview,latest,ready,block);
 }
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_607.ver')")
 public Occurrence detalle(YearMonth period,UUID id){period(period);var prepared=prepare(period);return prepared.occurrences().stream().filter(r->r.id().equals(id)||r.source().id().equals(id)).findFirst().orElseThrow(()->new RecursoNoEncontradoException("Venta 607 no encontrada."));}
 @Transactional @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_607.validar')")
 public Dataset validar(YearMonth period){
  period(period);requireFullCompany();long revision=sources.revision(true);event("Fiscal607ValidationStarted",period,null,null);var prepared=prepare(period);
  var status=prepared.applicability().status()!=ApplicabilityStatus.APPLICABLE?DatasetStatus.DRAFT:prepared.incidents().stream().anyMatch(Incident::blocking)?DatasetStatus.INVALID:DatasetStatus.VALID;
  return persist(period,revision,prepared,status,"Fiscal607Validated");
 }
 @Transactional @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_607.ver')")
 public Dataset preview(YearMonth period,long version){period(period);requireFullCompany();long revision=sources.revision(true);var ds=dataset(period,version);fresh(ds,revision);if(ds.prepared().applicability().status()==ApplicabilityStatus.REQUIRES_REVIEW)throw new ReglaNegocioException("No es posible mostrar la vista previa hasta resolver los datos fiscales del período.");return ds;}
 @Transactional @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_607.ver')")
 public File previewTxt(YearMonth period,long version){var ds=preview(period,version);if(ds.status()!=DatasetStatus.VALID)throw new ReglaNegocioException("La vista previa TXT requiere una versión válida.");return new File("Vista previa 607",format.generate(issuer(),ds.prepared()));}
 @Transactional @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_607.generar')")
 public Generation generar(Generate request){
  if(request==null||request.idempotencyKey()==null||request.fiscalDatasetVersion()<1)throw new ReglaNegocioException("Identifica la versión validada y la solicitud de generación.");period(request.period());requireFullCompany();var p=TenantContext.principalActual();
  var start=idempotency.begin(p.tenantId(),p.empresaId(),"FISCAL_607_GENERATE",request.idempotencyKey(),CommandFingerprint.sha256(request));if(start.replay())return generation(start.resultId());
  long revision=sources.revision(true);var ds=dataset(request.period(),request.fiscalDatasetVersion());fresh(ds,revision);
  if(ds.status()!=DatasetStatus.VALID||ds.prepared().applicability().status()!=ApplicabilityStatus.APPLICABLE)throw new ReglaNegocioException("La generación requiere un dataset válido y aplicable.");
  if(!Objects.equals(request.formatVersion(),ds.formatVersion())||!Objects.equals(request.ruleVersion(),ds.ruleVersion()))throw new ReglaNegocioException("Las versiones fiscales no corresponden al dataset validado.");
  var mode=ds.prepared().applicability().outputMode();if(mode==OutputMode.ZERO_ACTIVITY)throw new ReglaNegocioException("El período no tiene operaciones. Consulta el procedimiento de Declaraciones en Cero; no se generará un TXT vacío.");
  if(mode.hasTxt()&&!certified(ds.formatVersion(),ds.ruleVersion()))throw new ReglaNegocioException("La exportación definitiva está pendiente de validación técnica con el prevalidador DGII. Puedes consultar y validar el período.");
  byte[] bytes=mode.hasTxt()?format.generate(issuer(),ds.prepared()):null;String fileHash=bytes==null?null:hash(bytes);UUID id=UUID.randomUUID();event("Fiscal607GenerationStarted",request.period(),ds.id(),ds.version());
  jdbc.update("INSERT INTO fiscal_607_generacion(id,tenant_id,empresa_id,periodo,dataset_id,dataset_version,format_version,rule_version,output_mode,usuario_id,registros,validation_status,hash,archivo,resumen,trace_id) VALUES(?,?,?,?,?,?,?,?,?,?,?,'VALID',?,?,CAST(? AS jsonb),?)",id,p.tenantId(),p.empresaId(),request.period().toString(),ds.id(),ds.version(),ds.formatVersion(),ds.ruleVersion(),mode.name(),p.usuarioId(),ds.prepared().summary().txtRecords(),fileHash,bytes,json(ds.prepared().consumerSummary()),TraceContext.currentOrCreate());
  idempotency.complete(p.tenantId(),p.empresaId(),"FISCAL_607_GENERATE",request.idempotencyKey(),"FISCAL607_GENERATION",id);audit("Fiscal607Generated",id,request.period(),ds.version(),fileHash);event("Fiscal607GenerationCompleted",request.period(),id,ds.version());return generation(id);
 }
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_607.ver')")
 public List<Generation> historial(YearMonth period,int page){period(period);requireFullCompany();if(page<0)throw new ReglaNegocioException("Página inválida.");var p=TenantContext.principalActual();return jdbc.query("SELECT * FROM fiscal_607_generacion WHERE tenant_id=? AND empresa_id=? AND periodo=? ORDER BY generada_en DESC,id LIMIT 10 OFFSET ?",(r,n)->mapGeneration(r),p.tenantId(),p.empresaId(),period.toString(),(long)page*10);}
 @Transactional @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_607.descargar_historial')")
 public File descargar(UUID id){requireFullCompany();var p=TenantContext.principalActual();var g=generation(id);if(!g.outputMode().hasTxt())throw new ReglaNegocioException("La preparación de resumen no contiene un archivo TXT.");
  byte[] bytes=jdbc.queryForObject("SELECT archivo FROM fiscal_607_generacion WHERE tenant_id=? AND empresa_id=? AND id=?",byte[].class,p.tenantId(),p.empresaId(),id);if(bytes==null||!hash(bytes).equals(g.fileHash()))throw new ReglaNegocioException("No se pudo verificar la integridad del archivo histórico.");
  audit("Fiscal607Downloaded",id,g.period(),g.datasetVersion(),g.fileHash());return new File("DGII_F_607_"+issuerFromFile(bytes)+"_"+g.period().toString().replace("-","")+".txt",bytes);
 }
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_607.ver')")
 public List<Policy> politicas(){var p=TenantContext.principalActual();return jdbc.query("SELECT id,desde,hasta,regimen,modalidad,ingreso_operativo,referencia FROM fiscal_607_politica WHERE tenant_id=? AND empresa_id=? ORDER BY desde DESC LIMIT 100",(r,n)->new Policy(r.getObject(1,UUID.class),r.getObject(2,LocalDate.class),r.getObject(3,LocalDate.class),r.getString(4),r.getString(5),null,r.getString(6),null,null,r.getString(7)),p.tenantId(),p.empresaId());}
 @Transactional @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_607.configurar')")
 public UUID configurar(PolicyInput input){
  throw new ReglaNegocioException("La aplicabilidad del 607 se resuelve automáticamente. Registra únicamente los datos fiscales reales de la empresa.");
 }
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_607.ver')")
 public List<TaxMapping> impuestos(){var p=TenantContext.principalActual();return jdbc.query("SELECT k.id,i.id,i.nombre,k.desde,k.hasta,k.clasificacion FROM impuestos i LEFT JOIN fiscal_607_impuesto k ON k.tenant_id=i.tenant_id AND k.empresa_id=i.empresa_id AND k.impuesto_id=i.id WHERE i.tenant_id=? AND i.empresa_id=? ORDER BY i.nombre,k.desde LIMIT 1000",(r,n)->new TaxMapping(r.getObject(1,UUID.class),r.getObject(2,UUID.class),r.getString(3),r.getObject(4,LocalDate.class),r.getObject(5,LocalDate.class),r.getString(6)),p.tenantId(),p.empresaId());}
 @Transactional @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_607.configurar') and hasAuthority('impuestos.editar')")
 public UUID clasificarImpuesto(TaxMappingInput input){requireFullCompany();if(input==null||input.taxId()==null||!Set.of("ITBIS","ISC","OTROS","PROPINA").contains(Objects.toString(input.classification(),"")))throw new ReglaNegocioException("Selecciona el impuesto y su clasificación fiscal.");range(input.effectiveFrom(),input.effectiveTo());var p=TenantContext.principalActual();sources.revision(true);
  Integer visible=jdbc.queryForObject("SELECT count(*) FROM impuestos WHERE tenant_id=? AND empresa_id=? AND id=?",Integer.class,p.tenantId(),p.empresaId(),input.taxId());if(visible==null||visible!=1)throw new RecursoNoEncontradoException("Impuesto no encontrado.");Long overlap=jdbc.queryForObject("SELECT count(*) FROM fiscal_607_impuesto WHERE tenant_id=? AND empresa_id=? AND impuesto_id=? AND ((hasta IS NOT NULL AND desde<=? AND hasta>=?) OR (hasta IS NULL AND desde>=?))",Long.class,p.tenantId(),p.empresaId(),input.taxId(),input.effectiveTo()==null?LocalDate.of(9999,12,31):input.effectiveTo(),input.effectiveFrom(),input.effectiveFrom());if(overlap!=null&&overlap>0)throw new ReglaNegocioException("La vigencia se solapa con otra clasificación del impuesto.");
  UUID id=UUID.randomUUID();jdbc.update("INSERT INTO fiscal_607_impuesto(id,tenant_id,empresa_id,impuesto_id,desde,hasta,clasificacion,creada_por) VALUES(?,?,?,?,?,?,?,?)",id,p.tenantId(),p.empresaId(),input.taxId(),input.effectiveFrom(),input.effectiveTo(),input.classification(),p.usuarioId());audit("Fiscal607TaxClassified",id,YearMonth.from(input.effectiveFrom()),null,null);return id;
 }
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_607.ver')")
 public IncidentPage incidencias(YearMonth period,int page){
  period(period);if(page<0)throw new ReglaNegocioException("Página inválida.");var data=prepare(period);var issues=new ArrayList<>(data.incidents());
  if(data.applicability().status()==ApplicabilityStatus.APPLICABLE){
   if(data.applicability().outputMode().hasTxt()&&!certified(data.formatVersion(),data.ruleVersion()))issues.add(new Incident(null,"PREVALIDATION_REQUIRED","La generación definitiva está pendiente de prevalidación fiscal.",true));
   var previous=fullCompany()?latest(period):null;
   if(previous!=null&&(previous.status()==DatasetStatus.STALE||previous.sourceRevision()!=sources.revision(false)))issues.add(new Incident(null,"DATASET_CHANGED",staleMessage(),true));
  }
  return new IncidentPage(issues.stream().skip((long)page*10).limit(10).toList(),issues.size());
 }

 @Transactional @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_607.ver')")
 public Dataset preparar(YearMonth period){period(period);requireFullCompany();long revision=sources.revision(true);var previous=latest(period);if(previous!=null&&previous.sourceRevision()==revision&&previous.status()!=DatasetStatus.STALE)return new Dataset(previous.id(),previous.period(),previous.version(),previous.sourceRevision(),previous.status(),previous.hash(),previous.formatVersion(),previous.ruleVersion(),previous.calculatedAt(),null);var prepared=prepare(period);var ds=persist(period,revision,prepared,DatasetStatus.DRAFT,"Fiscal607Prepared");return new Dataset(ds.id(),ds.period(),ds.version(),ds.sourceRevision(),ds.status(),ds.hash(),ds.formatVersion(),ds.ruleVersion(),ds.calculatedAt(),null);}
 private Dataset persist(YearMonth period,long revision,Prepared prepared,DatasetStatus status,String auditEvent){
  var p=TenantContext.principalActual();jdbc.update("INSERT INTO fiscal_607_periodo(tenant_id,empresa_id,periodo) VALUES(?,?,?) ON CONFLICT DO NOTHING",p.tenantId(),p.empresaId(),period.toString());
  Long version=jdbc.queryForObject("UPDATE fiscal_607_periodo SET ultima_version=ultima_version+1 WHERE tenant_id=? AND empresa_id=? AND periodo=? RETURNING ultima_version",Long.class,p.tenantId(),p.empresaId(),period.toString());
  UUID id=UUID.randomUUID();String json=json(prepared),hash=hash(json.getBytes(StandardCharsets.UTF_8));
  jdbc.update("INSERT INTO fiscal_607_dataset(id,tenant_id,empresa_id,periodo,version,source_revision,estado,hash,format_version,rule_version,usuario_id,snapshot) VALUES(?,?,?,?,?,?,?,?,?,?,?,CAST(? AS jsonb))",id,p.tenantId(),p.empresaId(),period.toString(),version,revision,status.name(),hash,prepared.formatVersion(),prepared.ruleVersion(),p.usuarioId(),json);
  if(prepared.context()!=null){var c=prepared.context();var resolution=new LinkedHashMap<String,Object>();resolution.put("period",period.toString());resolution.put("status",prepared.applicability().status());resolution.put("ruleVersion",c.ruleVersion());resolution.put("formatVersion",c.formatVersion());resolution.put("fiscalRegimeVersion",c.fiscalRegimeVersion());resolution.put("reasonCode",c.issue()==null?null:c.issue().reasonCode());resolution.put("traceId",TraceContext.currentOrCreate());audit.registrar("Fiscal607ContextResolved","Fiscal607",id,json(resolution));}
  audit(auditEvent,id,period,version,hash);event(auditEvent,period,id,version);return dataset(period,version);
 }
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_607.ver')")
 public com.citacloud.springboot.contacloud.app.dto.Fiscal607ContextDto.Context contexto(YearMonth period){period(period);return authorizedContext(prepare(period).context());}
 private static com.citacloud.springboot.contacloud.app.dto.Fiscal607ContextDto.Context authorizedContext(com.citacloud.springboot.contacloud.app.dto.Fiscal607ContextDto.Context c){
  if(c==null||c.issue()==null)return c;
  var issue=c.issue();var permissions=TenantContext.principalActual().permisos();boolean permitted=fullCompany()&&("/empresas".equals(issue.configurationTarget())?permissions.containsAll(Set.of("empresas.ver","empresas.editar")):permissions.contains("EMPRESA_EDITAR"));
  var safe=new com.citacloud.springboot.contacloud.app.dto.Fiscal607ContextDto.Issue(issue.category(),issue.reasonCode(),issue.message(),issue.blocksGeneration(),permitted?issue.configurationTarget():null,TraceContext.currentOrCreate());
  return new com.citacloud.springboot.contacloud.app.dto.Fiscal607ContextDto.Context(c.tenantId(),c.companyId(),c.period(),c.status(),c.resolutionStatus(),c.canCalculate(),c.ruleVersion(),c.formatVersion(),c.fiscalRegimeVersion(),c.electronicIssuer(),c.electronicIssuerSince(),c.policy(),safe);
 }
 private Prepared prepare(YearMonth period){
  period(period);event("Fiscal607ContextResolutionStarted",period,null,null);
  Context context=sources.context(period);Prepared result;
  if(!context.canCalculate())result=unresolved(period,context);
  else {
   List<SourceDocument> documents;
   try(var stream=sources.documents(period,context.policy())){documents=stream.toList();}
   LocalDate electronicStart=context.electronicIssuerSince();
   boolean inconsistent=electronicStart!=null&&documents.stream().anyMatch(d->d.ncf()!=null&&d.ncf().startsWith("E")&&d.date()!=null&&d.date().isBefore(electronicStart));
   if(inconsistent){
    context=Fiscal607ContextResolver.failed(context.tenantId(),context.companyId(),period,ResolutionStatus.FISCAL_REVIEW_REQUIRED,"HISTORICAL_FISCAL_DATA_INCONSISTENT","Existen comprobantes electrónicos anteriores a la fecha de inicio autorizada.",null);
    result=unresolved(period,context);
   }else {
    result=motor.prepare(period,context.policy(),documents);
    boolean calculated=result.applicability().status()!=ApplicabilityStatus.REQUIRES_REVIEW;
    Issue issue=calculated?null:new Issue(ResolutionStatus.FISCAL_REVIEW_REQUIRED,result.applicability().reasonCode(),result.applicability().reasonDescription(),true,null);
    context=new Context(context.tenantId(),context.companyId(),period,result.applicability().status(),calculated?ResolutionStatus.RESOLVED:ResolutionStatus.FISCAL_REVIEW_REQUIRED,calculated,context.ruleVersion(),context.formatVersion(),context.fiscalRegimeVersion(),context.electronicIssuer(),context.electronicIssuerSince(),context.policy(),issue);
    result=new Prepared(period,result.applicability(),result.occurrences(),result.consumerSummary(),result.summary(),result.incidents(),context.formatVersion(),context.ruleVersion(),context);
   }
  }
  var principal=TenantContext.principalActual();
  LOG.info("event={} tenantId={} companyId={} period={} resolutionStatus={} ruleVersion={} formatVersion={} reasonCode={} traceId={}",context.canCalculate()?"Fiscal607ContextResolved":"Fiscal607ContextResolutionFailed",principal.tenantId(),principal.empresaId(),period,context.resolutionStatus(),context.ruleVersion(),context.formatVersion(),context.issue()==null?null:context.issue().reasonCode(),TraceContext.currentOrCreate());
  if(!fullCompany()){
   context=Fiscal607ContextResolver.failed(context.tenantId(),context.companyId(),period,ResolutionStatus.FISCAL_REVIEW_REQUIRED,"BRANCH_ACCESS_INCOMPLETE","La salida oficial requiere acceso a todas las sucursales.",null);
   return new Prepared(period,new Applicability(ApplicabilityStatus.REQUIRES_REVIEW,"BRANCH_ACCESS_INCOMPLETE",context.issue().message(),result.ruleVersion(),result.applicability().outputMode()),result.occurrences(),result.consumerSummary(),result.summary(),result.incidents(),result.formatVersion(),result.ruleVersion(),context);
  }
  return result;
 }
 private static Prepared unresolved(YearMonth period,Context context){
  var issue=context.issue();
  var applicability=new Applicability(ApplicabilityStatus.REQUIRES_REVIEW,issue.reasonCode(),issue.message(),Fiscal607Motor.REVIEW,OutputMode.ZERO_ACTIVITY);
  var summary=new FiscalSummary(0,0,0,null,null,null,null,1,0);
  var consumer=new ConsumerSummary(Fiscal607Motor.REVIEW,Fiscal607Motor.REVIEW,0,Fiscal607Motor.emptyAmounts(),Fiscal607Motor.emptyForms());
  return new Prepared(period,applicability,List.of(),consumer,summary,List.of(new Incident(null,issue.reasonCode(),issue.message(),true)),Fiscal607Motor.REVIEW,Fiscal607Motor.REVIEW,context);
 }
 private Dataset latest(YearMonth period){var p=TenantContext.principalActual();var rows=jdbc.query("SELECT id,periodo,version,source_revision,estado,hash,format_version,rule_version,calculada_en,jsonb_set(jsonb_set(snapshot,'{occurrences}','[]'::jsonb),'{incidents}',jsonb_path_query_array(snapshot,'$.incidents[0 to 19]')) snapshot FROM fiscal_607_dataset WHERE tenant_id=? AND empresa_id=? AND periodo=? ORDER BY version DESC LIMIT 1",(r,n)->mapDataset(r),p.tenantId(),p.empresaId(),period.toString());return rows.isEmpty()?null:rows.getFirst();}
 private Dataset dataset(YearMonth period,long version){var p=TenantContext.principalActual();var rows=jdbc.query("SELECT * FROM fiscal_607_dataset WHERE tenant_id=? AND empresa_id=? AND periodo=? AND version=?",(r,n)->mapDataset(r),p.tenantId(),p.empresaId(),period.toString(),version);if(rows.isEmpty())throw new RecursoNoEncontradoException("Versión fiscal 607 no encontrada.");return rows.getFirst();}
 private static Dataset mapDataset(java.sql.ResultSet r)throws java.sql.SQLException{return new Dataset(r.getObject("id",UUID.class),YearMonth.parse(r.getString("periodo")),r.getLong("version"),r.getLong("source_revision"),DatasetStatus.valueOf(r.getString("estado")),r.getString("hash"),r.getString("format_version"),r.getString("rule_version"),r.getObject("calculada_en",OffsetDateTime.class),tools.jackson.databind.json.JsonMapper.builder().build().readValue(r.getString("snapshot"),Prepared.class));}
 private Generation generation(UUID id){var p=TenantContext.principalActual();var rows=jdbc.query("SELECT * FROM fiscal_607_generacion WHERE tenant_id=? AND empresa_id=? AND id=?",(r,n)->mapGeneration(r),p.tenantId(),p.empresaId(),id);if(rows.isEmpty())throw new RecursoNoEncontradoException("Generación 607 no encontrada.");return rows.getFirst();}
 private static Generation mapGeneration(java.sql.ResultSet r)throws java.sql.SQLException{return new Generation(r.getObject("id",UUID.class),YearMonth.parse(r.getString("periodo")),r.getLong("dataset_version"),r.getString("format_version"),r.getString("rule_version"),OutputMode.valueOf(r.getString("output_mode")),r.getObject("generada_en",OffsetDateTime.class),r.getObject("usuario_id",UUID.class),r.getLong("registros"),r.getString("validation_status"),r.getString("hash"),tools.jackson.databind.json.JsonMapper.builder().build().readValue(r.getString("resumen"),ConsumerSummary.class),r.getString("trace_id"));}
 private boolean certified(String version,String rule){Integer count=jdbc.queryForObject("SELECT count(*) FROM fiscal_607_certificacion WHERE format_version=? AND rule_version=?",Integer.class,version,rule);return count!=null&&count>0;}
 private String issuer(){var p=TenantContext.principalActual();String value=jdbc.queryForObject("SELECT identificacion_fiscal FROM empresas WHERE tenant_id=? AND id=?",String.class,p.tenantId(),p.empresaId());return value==null?null:value.replaceAll("[^0-9]","");}
 private static String issuerFromFile(byte[] bytes){var header=new String(bytes,StandardCharsets.US_ASCII).split("\\r?\\n",2)[0].split("\\|",-1);if(header.length!=4||!header[1].matches("[0-9]{9}|[0-9]{11}"))throw new ReglaNegocioException("El encabezado histórico no es válido.");return header[1];}
 private static void fresh(Dataset ds,long revision){if(ds.status()==DatasetStatus.STALE||ds.sourceRevision()!=revision)throw new ReglaNegocioException(ErrorCode.FISCAL_607_DATASET_STALE,staleMessage());}
 private static String staleMessage(){return "La información fiscal cambió después de la última validación. Debe validar nuevamente el período antes de generar.";}
 private static boolean matches(Occurrence row,Filter f){var d=row.source();String type=d.ncf()==null?"":d.ncf().substring(0,Math.min(3,d.ncf().length()));String search=Objects.toString(f.search(),"").trim().toLowerCase(Locale.ROOT);return (f.documentType()==null||f.documentType().isBlank()||type.equals(f.documentType()))&&(f.incomeType()==null||f.incomeType().isBlank()||Objects.equals(f.incomeType(),d.incomeType()))&&(search.isEmpty()||String.join(" ",Objects.toString(d.identification(),""),Objects.toString(d.customer(),""),Objects.toString(d.ncf(),""),Objects.toString(d.sourceNumber(),"")).toLowerCase(Locale.ROOT).contains(search));}
 private static void validateFilter(Filter f){if(f==null)throw new ReglaNegocioException("Selecciona un período.");period(f.period());if(f.page()<0||!Set.of(10,25,50,100).contains(f.pageSize())||f.search()!=null&&f.search().length()>200||f.documentType()!=null&&!f.documentType().matches("[BE][0-9]{2}")||f.incomeType()!=null&&!f.incomeType().matches("[1-6]"))throw new ReglaNegocioException("Filtros 607 inválidos.");}
 private static void period(YearMonth p){if(p==null||p.getYear()<1900||p.getYear()>9999)throw new ReglaNegocioException("Selecciona un período fiscal válido.");}
 private static void range(LocalDate from,LocalDate to){if(from==null||from.getDayOfMonth()!=1||to!=null&&(to.isBefore(from)||to.getDayOfMonth()!=to.lengthOfMonth()))throw new ReglaNegocioException("La vigencia debe abarcar meses completos, sin invertir las fechas.");}
 private static boolean fullCompany(){return TenantContext.principalActual().accesoTodasSucursales();}
 private static void requireFullCompany(){if(!fullCompany())throw new ReglaNegocioException("La preparación, generación e historial oficiales requieren acceso a todas las sucursales de la empresa.");}
 private static String json(Object value){return tools.jackson.databind.json.JsonMapper.builder().build().writeValueAsString(value);}
 private static String hash(byte[] value){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value));}catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}}
 private void audit(String name,UUID id,YearMonth period,Long version,String hash){var data=new LinkedHashMap<String,Object>();data.put("period",period.toString());data.put("datasetVersion",version);data.put("hash",hash);data.put("traceId",TraceContext.currentOrCreate());audit.registrar(name,"Fiscal607",id,json(data));}
 private static void event(String name,YearMonth period,UUID id,Long version){var p=TenantContext.principalActual();LOG.info("event={} tenantId={} companyId={} period={} datasetId={} datasetVersion={} traceId={}",name,p.tenantId(),p.empresaId(),period,id,version,TraceContext.currentOrCreate());}
}
