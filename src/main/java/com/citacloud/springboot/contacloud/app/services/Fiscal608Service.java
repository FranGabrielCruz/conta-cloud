package com.citacloud.springboot.contacloud.app.services;

import com.citacloud.springboot.contacloud.app.dto.Fiscal608Dto.*;
import com.citacloud.springboot.contacloud.app.dto.Fiscal608ContextoDto.*;
import com.citacloud.springboot.contacloud.app.repositories.*;
import com.citacloud.springboot.contacloud.app.security.*;
import com.citacloud.springboot.contacloud.app.errors.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.*;
import java.security.*;

/** Read-only fiscal reporting; cancellation effects belong exclusively to the source workflow. */
@Service
public class Fiscal608Service {
 private final Fiscal608Repository fuentes;private final Fiscal608Formato formato;private final JdbcTemplate jdbc;
 private final IdempotentOperationService idempotencia;private final AuditoriaService auditoria;
 private final Fiscal608SnapshotRepository snapshots;private final Fiscal608Motor motor=new Fiscal608Motor();
 public Fiscal608Service(Fiscal608Repository f,Fiscal608Formato v,JdbcTemplate j,IdempotentOperationService i,AuditoriaService a){fuentes=f;formato=v;jdbc=j;idempotencia=i;auditoria=a;snapshots=new Fiscal608SnapshotRepository(j);}
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_608.ver')")
 public Consulta consultar(Filtro filter){
  filtro(filter);long revision=snapshots.revision(false);Dataset latest=completa()?snapshots.latest(filter.periodo()):null;
  Snapshot data=latest!=null&&latest.revision()==revision?latest.snapshot():calcular(filter.periodo(),revision);
  Pagina page=latest!=null&&latest.revision()==revision?snapshots.pagina(latest.id(),Clasificacion.REPORTABLE,filter):filtrar(data,Clasificacion.REPORTABLE,filter);
  if(latest!=null&&latest.revision()!=revision)latest=new Dataset(latest.id(),latest.periodo(),latest.version(),latest.revision(),EstadoDataset.STALE,latest.hash(),latest.calculado(),null);
  String block=bloqueo(data,latest);String state=latest!=null&&latest.estado()==EstadoDataset.VALID&&block.isEmpty()?"VALIDADO":"EN PREPARACIÓN";
  var t=data.totales();return new Consulta(page.registros().stream().map(Evaluacion::registro).toList(),new Resumen(t.reportables(),t.errores(),t.advertencias(),state,block),page.total(),data.contexto(),metadata(latest),t,page.registros(),t.errores()>0||t.advertencias()>0||t.pendientes()>0||latest!=null&&latest.estado()==EstadoDataset.STALE||data.contexto().salida()==Salida.TXT_ONLY&&!certificacion(data).isEmpty());
 }
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_608.ver')")
 public Contexto aplicabilidad(YearMonth period){formato.vigencia(period);return calcular(period,snapshots.revision(false)).contexto();}
 @Transactional @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_608.ver')")
 public Dataset preparar(YearMonth period){formato.vigencia(period);empresaCompleta();long revision=snapshots.revision(true);var previous=snapshots.latest(period);if(previous!=null&&previous.revision()==revision&&previous.estado()!=EstadoDataset.STALE)return metadata(previous);return metadata(guardar(calcular(period,revision),revision,EstadoDataset.DRAFT,"Fiscal608Prepared"));}
 @Transactional @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_608.validar')")
 public Consulta validar(YearMonth period){formato.vigencia(period);empresaCompleta();long revision=snapshots.revision(true);var data=calcular(period,revision);var state=data.contexto().datos()!=Disponibilidad.COMPLETE||data.totales().pendientes()>0||data.totales().errores()>0?EstadoDataset.INVALID:EstadoDataset.VALID;guardar(data,revision,state,"Fiscal608Validated");return consultar(new Filtro(period,null,null,"",0,10));}
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_608.ver')")
 public Evaluacion detalleEvaluado(YearMonth period,UUID id){formato.vigencia(period);return calcular(period,snapshots.revision(false)).registros().stream().filter(r->r.registro().origen().id().equals(id)).findFirst().orElseThrow(()->new RecursoNoEncontradoException("Hecho fiscal 608 no encontrado."));}
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_608.ver')")
 public Registro detalle(YearMonth period,UUID id){return detalleEvaluado(period,id).registro();}
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_608.ver')")
 public Pagina clasificados(YearMonth period,Clasificacion category,int page){formato.vigencia(period);if(page<0)throw new ReglaNegocioException("Página inválida.");var filter=new Filtro(period,null,null,"",page,10);var ds=completa()?snapshots.latest(period):null;long revision=snapshots.revision(false);return ds!=null&&ds.revision()==revision?snapshots.pagina(ds.id(),category,filter):filtrar(calcular(period,revision),category,filter);}
 public record Problema(UUID origen,String ncf,Incidencia incidencia){}
 public record Problemas(List<Problema> registros,long total){}
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_608.ver')")
 public Problemas problemas(YearMonth period,int page){
  formato.vigencia(period);if(page<0)throw new ReglaNegocioException("Página inválida.");var data=calcular(period,snapshots.revision(false));var list=new ArrayList<Problema>();data.contexto().incidencias().forEach(i->list.add(new Problema(null,null,i)));
  for(var r:data.registros()){r.registro().incidencias().forEach(i->list.add(new Problema(r.registro().origen().id(),r.registro().origen().ncf(),i)));if(r.clasificacion()==Clasificacion.REQUIRES_REVIEW&&r.registro().incidencias().isEmpty())list.add(new Problema(r.registro().origen().id(),r.registro().origen().ncf(),new Incidencia(r.codigo(),r.motivo(),true)));}
  if(data.contexto().salida()==Salida.TXT_ONLY){String technical=certificacion(data);if(!technical.isEmpty())list.add(new Problema(null,null,new Incidencia("PREVALIDATOR_VALIDATION_PENDING",technical,true)));}
  var latest=completa()?snapshots.latest(period):null;if(latest!=null&&(latest.estado()==EstadoDataset.STALE||latest.revision()!=snapshots.revision(false)))list.add(new Problema(null,null,new Incidencia("FISCAL_608_DATASET_STALE","La información fiscal cambió. Valida nuevamente el período.",true)));
  return new Problemas(list.stream().skip((long)page*10).limit(10).toList(),list.size());
 }
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_608.ver')")
 public Incidencias incidencias(YearMonth period,int page){var records=clasificados(period,Clasificacion.REQUIRES_REVIEW,page);return new Incidencias(records.registros().stream().map(Evaluacion::registro).toList(),records.total());}
 @Transactional @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_608.preview')")
 public Dataset vistaPrevia(YearMonth period,long version){formato.vigencia(period);empresaCompleta();long revision=snapshots.revision(true);var ds=snapshots.dataset(period,version);fresh(ds,revision);return ds;}
 @Transactional @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_608.preview')")
 public Archivo previsualizar(YearMonth period){formato.vigencia(period);empresaCompleta();long revision=snapshots.revision(true);var latest=snapshots.latest(period);if(latest==null)throw new ReglaNegocioException("Valida el período antes de solicitar el TXT.");var ds=snapshots.dataset(period,latest.version());fresh(ds,revision);exigirGenerable(ds);return new Archivo("Vista previa técnica 608",serializar(ds.snapshot()));}
 @Transactional @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_608.generar')")
 public Generacion generar(Generar request){
  if(request==null||request.idempotencia()==null||request.datasetVersion()==null||request.datasetVersion()<1)throw new ReglaNegocioException("Identifica el período, la versión validada y la solicitud de generación.");
  formato.vigencia(request.periodo());empresaCompleta();var p=TenantContext.principalActual();var ds=snapshots.dataset(request.periodo(),request.datasetVersion());var c=ds.snapshot().contexto();
  String fingerprint=CommandFingerprint.sha256(List.of(request.periodo().toString(),request.datasetVersion(),c.regla(),c.formato(),c.catalogo(),"GENERATION"));
  IdempotentOperationService.Start start;try{start=idempotencia.begin(p.tenantId(),p.empresaId(),"FISCAL_608_GENERATE_V3",request.idempotencia(),fingerprint);}catch(IdempotencyConflictException ex){throw new ReglaNegocioException(ErrorCode.FISCAL_608_IDEMPOTENCY_CONFLICT,"La clave de generación ya está asociada a otra versión fiscal.");}
  if(start.replay())return generacion(start.resultId());long revision=snapshots.revision(true);fresh(ds,revision);exigirGenerable(ds);
  // Mutations and publication serialize through the same company revision lock. BYTEA and metadata commit together.
  byte[] bytes=serializar(ds.snapshot());String name=nombre(ds.snapshot());UUID id=UUID.randomUUID();fresh(ds,snapshots.revision(true));
  jdbc.update("INSERT INTO fiscal_608_generacion(id,tenant_id,empresa_id,periodo,version_formato,usuario_id,registros,hash,trace_id,archivo,origen_hash,identificacion_emisor,dataset_id,dataset_version,rule_version,catalog_version,validation_status,idempotency_key,nombre_archivo) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",id,p.tenantId(),p.empresaId(),request.periodo().toString(),c.formato(),p.usuarioId(),ds.snapshot().totales().reportables(),hash(bytes),TraceContext.currentOrCreate(),bytes,ds.hash(),ds.snapshot().emisor(),ds.id(),ds.version(),c.regla(),c.catalogo(),"VALID",request.idempotencia(),name);
  idempotencia.complete(p.tenantId(),p.empresaId(),"FISCAL_608_GENERATE_V3",request.idempotencia(),"Fiscal608Generacion",id);auditar("Fiscal608Generated",id,request.periodo(),ds.version());return generacion(id);
 }
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_608.ver')")
 public List<Generacion> historial(YearMonth period,int page){formato.vigencia(period);empresaCompleta();if(page<0)throw new ReglaNegocioException("Página inválida.");var p=TenantContext.principalActual();return jdbc.query("SELECT * FROM fiscal_608_generacion WHERE tenant_id=? AND empresa_id=? AND periodo=? ORDER BY fecha DESC,id LIMIT 10 OFFSET ?",Fiscal608Service::mapGeneration,p.tenantId(),p.empresaId(),period.toString(),(long)page*10);}
 @Transactional @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_608.descargar')")
 public Archivo descargar(UUID id){empresaCompleta();var p=TenantContext.principalActual();var g=generacion(id);var row=jdbc.queryForMap("SELECT archivo,nombre_archivo,identificacion_emisor FROM fiscal_608_generacion WHERE tenant_id=? AND empresa_id=? AND id=?",p.tenantId(),p.empresaId(),id);byte[] bytes=(byte[])row.get("archivo");if(bytes==null||!hash(bytes).equals(g.hash()))throw new ReglaNegocioException("No fue posible verificar la integridad del archivo histórico.");String name=(String)row.get("nombre_archivo");if(name==null)name="DGII_F_608_"+row.get("identificacion_emisor")+"_"+g.periodo().toString().replace("-","")+".txt";auditar("Fiscal608Downloaded",id,g.periodo(),g.datasetVersion());return new Archivo(name,bytes);}
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_608.ver')")
 public List<Motivo> motivos(YearMonth period){formato.vigencia(period);return fuentes.motivosPeriodo(period);}
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_608.ver')")
 public List<TipoComprobante> tipos(){return fuentes.tipos();}
 private Snapshot calcular(YearMonth period,long revision){List<Anulacion> rows;try(var stream=fuentes.periodo(period)){rows=stream.toList();}var data=motor.evaluar(period,snapshots.facts(period),snapshots.cobertura(period,revision),snapshots.contratos(period),rows,snapshots.emitidosTradicionales(period));evento("Fiscal608ContextResolved",period,data.contexto().codigo(),revision);return data;}
 private Dataset guardar(Snapshot data,long revision,EstadoDataset state,String event){var ds=snapshots.save(data,revision,state);auditar(event,ds.id(),ds.periodo(),ds.version());return ds;}
 private static Dataset metadata(Dataset ds){return ds==null?null:new Dataset(ds.id(),ds.periodo(),ds.version(),ds.revision(),ds.estado(),ds.hash(),ds.calculado(),null);}
 private static String bloqueo(Snapshot data,Dataset ds){var c=data.contexto();if(c.obligacion()!=Obligacion.REQUIRED||c.datos()!=Disponibilidad.COMPLETE||c.salida()!=Salida.TXT_ONLY)return c.mensaje();if(data.totales().pendientes()>0||data.totales().errores()>0)return "Corrige las incidencias bloqueantes del período completo.";if(ds==null||ds.estado()!=EstadoDataset.VALID)return ds!=null&&ds.estado()==EstadoDataset.STALE?"La información fiscal cambió. Valida nuevamente el período.":"Valida el período completo antes de generar.";return certificacion(data);}
 public static String certificacion(Snapshot data){var c=data.contrato();if(c==null||c.certificacion()!=Certificacion.VALIDATED||c.fechaDetalle()==FechaDetalle.UNRESOLVED||c.codificacion()==null||c.salto()==null||c.saltoFinal()==null||c.nombreArchivo()==null||!Fiscal608Motor.GENERATOR.equals(c.generador())||c.evidenciaHash()==null||!c.evidenciaHash().matches("[0-9a-f]{64}")||c.evidenciaDesde()==null||c.evidenciaHasta()==null||c.evidenciaDesde().isAfter(data.periodo().atDay(1))||c.evidenciaHasta().isBefore(data.periodo().atEndOfMonth()))return "La exportación está pendiente de resolver el contrato de fecha y registrar evidencia técnica válida para esta versión y período.";
  var scenarios=data.contexto().escenarios();if(scenarios==null||!c.escenarios().containsAll(scenarios))return "La evidencia técnica no cubre todos los escenarios del período.";if(data.totales().reportables()>4999)return "El tratamiento de 5,000 o más registros requiere validación técnica; no se truncará ni dividirá el archivo.";return "";
 }
 private void exigirGenerable(Dataset ds){if(ds.estado()!=EstadoDataset.VALID)throw new ReglaNegocioException(ErrorCode.FISCAL_608_REQUIRES_REVIEW,"La generación requiere un snapshot válido.");String block=bloqueo(ds.snapshot(),ds);if(!block.isEmpty())throw new ReglaNegocioException(ds.snapshot().contexto().certificacion()!=Certificacion.VALIDATED?ErrorCode.FISCAL_608_FORMAT_NOT_CERTIFIED:ErrorCode.FISCAL_608_REQUIRES_REVIEW,block);var actual=snapshots.contratos(ds.periodo());if(actual.size()!=1||!actual.getFirst().equals(ds.snapshot().contrato()))throw new ReglaNegocioException(ErrorCode.FISCAL_608_DATASET_STALE,"El contrato fiscal cambió. Valida nuevamente el período.");}
 private byte[] serializar(Snapshot data){return formato.serializarCandidato(data.emisor(),data.periodo(),data.registros().stream().filter(r->r.clasificacion()==Clasificacion.REPORTABLE).map(Evaluacion::registro).toList(),data.contrato());}
 private static String nombre(Snapshot data){String pattern=data.contrato().nombreArchivo();if(pattern==null)throw new ReglaNegocioException("El contrato no define el nombre del archivo.");String name=pattern.replace("{RNC}",data.emisor()).replace("{YYYYMM}",data.periodo().toString().replace("-",""));if(!name.matches("[A-Za-z0-9_.-]{1,150}"))throw new ReglaNegocioException("El nombre del contrato no es válido.");return name;}
 private Generacion generacion(UUID id){var p=TenantContext.principalActual();var rows=jdbc.query("SELECT * FROM fiscal_608_generacion WHERE tenant_id=? AND empresa_id=? AND id=?",Fiscal608Service::mapGeneration,p.tenantId(),p.empresaId(),id);if(rows.isEmpty())throw new RecursoNoEncontradoException("Generación 608 no encontrada.");return rows.getFirst();}
 private static Generacion mapGeneration(java.sql.ResultSet r,int n)throws java.sql.SQLException{return new Generacion(r.getObject("id",UUID.class),YearMonth.parse(r.getString("periodo")),r.getString("version_formato"),r.getObject("fecha",OffsetDateTime.class),r.getInt("registros"),r.getString("hash"),r.getString("trace_id"),(Long)r.getObject("dataset_version"),r.getString("rule_version"),r.getString("catalog_version"),r.getObject("usuario_id",UUID.class),r.getString("validation_status"),r.getString("generation_status"));}
 private void filtro(Filtro f){if(f==null)throw new ReglaNegocioException("Selecciona un período.");formato.vigencia(f.periodo());if(f.pagina()<0||!Set.of(10,25,50,100).contains(f.tamano())||f.buscar()!=null&&f.buscar().length()>200||f.motivo()!=null&&!f.motivo().matches("0[1-9]|10"))throw new ReglaNegocioException("Filtros 608 inválidos.");}
 private static Pagina filtrar(Snapshot data,Clasificacion category,Filtro f){var matched=data.registros().stream().filter(r->category==null||r.clasificacion()==category).filter(r->{var a=r.registro().origen();String q=Objects.toString(f.buscar(),"").trim().toLowerCase(Locale.ROOT);return (f.motivo()==null||f.motivo().equals(a.motivoCodigo()))&&(f.tipo()==null||f.tipo().equals(a.tipoId()))&&(q.isEmpty()||(Objects.toString(a.ncf(),"")+" "+Objects.toString(a.numero(),"")+" "+r.tipoOrigen()).toLowerCase(Locale.ROOT).contains(q));}).toList();return new Pagina(matched.stream().skip((long)f.pagina()*f.tamano()).limit(f.tamano()).toList(),matched.size());}
 private static void fresh(Dataset ds,long revision){if(ds.estado()==EstadoDataset.STALE||ds.revision()!=revision)throw new ReglaNegocioException(ErrorCode.FISCAL_608_DATASET_STALE,"La información fiscal cambió. Valida nuevamente el período antes de generar.");}
 private static boolean completa(){return TenantContext.principalActual().accesoTodasSucursales();}
 private static void empresaCompleta(){if(!completa())throw new org.springframework.security.access.AccessDeniedException("La salida oficial requiere acceso a todas las sucursales.");}
 private static String hash(byte[] bytes){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));}catch(NoSuchAlgorithmException ex){throw new IllegalStateException(ex);}}
 private void auditar(String name,UUID id,YearMonth period,Long version){auditoria.registrar(name,"Fiscal608",id,tools.jackson.databind.json.JsonMapper.builder().build().writeValueAsString(Map.of("period",period.toString(),"datasetVersion",version==null?0:version,"traceId",TraceContext.currentOrCreate())));evento(name,period,null,version);}
 private static void evento(String name,YearMonth period,String reason,Long revision){var p=TenantContext.principalActual();org.slf4j.LoggerFactory.getLogger(Fiscal608Service.class).info("event={} tenantId={} companyId={} period={} reasonCode={} revision={} traceId={}",name,p.tenantId(),p.empresaId(),period,reason,revision,TraceContext.currentOrCreate());}
}
