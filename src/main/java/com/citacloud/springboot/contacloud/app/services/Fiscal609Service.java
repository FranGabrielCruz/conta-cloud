package com.citacloud.springboot.contacloud.app.services;
import com.citacloud.springboot.contacloud.app.dto.Fiscal609Dto.*;
import com.citacloud.springboot.contacloud.app.repositories.Fiscal609Repository;
import com.citacloud.springboot.contacloud.app.security.*;
import com.citacloud.springboot.contacloud.app.errors.TraceContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.sql.*;
import java.util.*;
import java.security.*;

@Service
public class Fiscal609Service {
 private final Fiscal609Repository fuentes;private final Fiscal609Formato formato;private final JdbcTemplate jdbc;private final IdempotentOperationService idempotencia;private final AuditoriaService auditoria;
 public Fiscal609Service(Fiscal609Repository f,Fiscal609Formato v,JdbcTemplate j,IdempotentOperationService i,AuditoriaService a){fuentes=f;formato=v;jdbc=j;idempotencia=i;auditoria=a;}
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_609.ver')")
 public Consulta consultar(Filtro f){
  filtro(f);var pagina=new ArrayList<Registro>();long todas=0,total=0,errores=0,advertencias=0;java.math.BigDecimal monto=java.math.BigDecimal.ZERO,renta=java.math.BigDecimal.ZERO,isr=java.math.BigDecimal.ZERO;var huella=digest();
  try(var fuente=fuentes.periodo(f.periodo())){var i=fuente.iterator();while(i.hasNext()){var r=formato.validar(i.next(),f.periodo());todas++;monto=monto.add(Fiscal609Formato.fiscal(r.origen().monto(),r.origen()));renta=renta.add(Fiscal609Formato.fiscal(r.origen().renta(),r.origen()));isr=isr.add(Fiscal609Formato.fiscal(r.origen().isr(),r.origen()));if(r.estado()==Estado.ERROR)errores++;if(r.estado()==Estado.ADVERTENCIA)advertencias++;huella.update(CommandFingerprint.sha256(r).getBytes(java.nio.charset.StandardCharsets.US_ASCII));if(coincide(r,f)){if(total>=(long)f.pagina()*f.tamano()&&pagina.size()<f.tamano())pagina.add(r);total++;}}}
  String motivo=todas==0?"No existen pagos al exterior reportables para el período seleccionado.":errores>0?"No se puede generar el 609 porque existen pagos con errores.":!TenantContext.principalActual().accesoTodasSucursales()?"La generación requiere acceso a todas las sucursales de la empresa.":!emisorValido()?"Completa la identificación fiscal de la empresa.":"";
  String estado=motivo.isEmpty()?"VALIDADO":"EN PREPARACIÓN";
  if(motivo.isEmpty()){var p=TenantContext.principalActual();var ultima=jdbc.queryForList("SELECT origen_hash||':'||identificacion_emisor FROM fiscal_609_generacion WHERE tenant_id=? AND empresa_id=? AND periodo=? ORDER BY fecha DESC,id LIMIT 1",String.class,p.tenantId(),p.empresaId(),f.periodo().toString());if(!ultima.isEmpty()&&ultima.getFirst().equals(HexFormat.of().formatHex(huella.digest())+":"+emisor()))estado="GENERADO";}
  evento("Fiscal609QueryExecuted",f.periodo(),null);return new Consulta(List.copyOf(pagina),new Resumen(todas,monto,renta,isr,errores,advertencias,estado,motivo),total);
 }
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_609.ver')")
 public Registro detalle(YearMonth mes,UUID id){formato.vigencia(mes);try(var f=fuentes.periodo(mes)){return f.filter(a->a.id().equals(id)).findFirst().map(a->formato.validar(a,mes)).orElseThrow(()->new RecursoNoEncontradoException("Pago al exterior no encontrado."));}}
 @Transactional @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_609.ver')")
 public Consulta validar(YearMonth mes){evento("Fiscal609ValidationStarted",mes,null);var r=consultar(new Filtro(mes,null,null,"",0,10));auditar("Fiscal609Validated",null,mes,r.resumen().pagos());evento("Fiscal609ValidationCompleted",mes,null);return r;}
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_609.ver')")
 public Incidencias incidencias(YearMonth mes,int pagina){formato.vigencia(mes);if(pagina<0)throw new ReglaNegocioException("Página inválida.");var resultados=new ArrayList<Registro>();long total=0;try(var f=fuentes.periodo(mes)){var i=f.iterator();while(i.hasNext()){var r=formato.validar(i.next(),mes);if(r.incidencias().isEmpty())continue;if(total>=(long)pagina*10&&resultados.size()<10)resultados.add(r);total++;}}return new Incidencias(List.copyOf(resultados),total);}
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_609.ver')")
 public Archivo previsualizar(YearMonth mes){formato.vigencia(mes);empresaCompleta();return new Archivo("Vista previa 609",formato.generar(emisor(),mes,registros(mes)));}
 @Transactional @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_609.generar')")
 public Generacion generar(Generar solicitud){
  if(solicitud==null||solicitud.idempotencia()==null)throw new ReglaNegocioException("Identifica la solicitud de generación.");formato.vigencia(solicitud.periodo());empresaCompleta();var p=TenantContext.principalActual();var inicio=idempotencia.begin(p.tenantId(),p.empresaId(),"FISCAL_609_GENERATE",solicitud.idempotencia(),CommandFingerprint.sha256(solicitud));if(inicio.replay())return generacion(inicio.resultId());
  evento("Fiscal609GenerationStarted",solicitud.periodo(),null);
  try{evento("Fiscal609ValidationStarted",solicitud.periodo(),null);var filas=registros(solicitud.periodo());String emisor=emisor();var bytes=formato.generar(emisor,solicitud.periodo(),filas);evento("Fiscal609ValidationCompleted",solicitud.periodo(),null);UUID id=UUID.randomUUID();var huella=digest();filas.forEach(r->huella.update(CommandFingerprint.sha256(r).getBytes(java.nio.charset.StandardCharsets.US_ASCII)));
   jdbc.update("INSERT INTO fiscal_609_generacion(id,tenant_id,empresa_id,periodo,version_formato,usuario_id,registros,hash,trace_id,archivo,origen_hash,identificacion_emisor) VALUES(?,?,?,?,?,?,?,?,?,?,?,?)",id,p.tenantId(),p.empresaId(),solicitud.periodo().toString(),Fiscal609Formato.VERSION,p.usuarioId(),filas.size(),hash(bytes),TraceContext.currentOrCreate(),bytes,HexFormat.of().formatHex(huella.digest()),emisor);
   auditar("Fiscal609Generated",id,solicitud.periodo(),filas.size());idempotencia.complete(p.tenantId(),p.empresaId(),"FISCAL_609_GENERATE",solicitud.idempotencia(),"Fiscal609Generacion",id);evento("Fiscal609GenerationCompleted",solicitud.periodo(),id);return generacion(id);
  }catch(RuntimeException ex){evento("Fiscal609GenerationFailed",solicitud.periodo(),null);throw ex;}
 }
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_609.ver')")
 public List<Generacion> historial(YearMonth mes,int pagina){formato.vigencia(mes);empresaCompleta();if(pagina<0)throw new ReglaNegocioException("Página inválida.");var p=TenantContext.principalActual();return jdbc.query("SELECT id,periodo,version_formato,fecha,registros,hash,trace_id FROM fiscal_609_generacion WHERE tenant_id=? AND empresa_id=? AND periodo=? ORDER BY fecha DESC,id LIMIT 10 OFFSET ?",Fiscal609Service::generacion,p.tenantId(),p.empresaId(),mes.toString(),(long)pagina*10);}
 @Transactional @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_609.generar')")
 public Archivo descargar(UUID id){empresaCompleta();var p=TenantContext.principalActual();var g=generacion(id);var bytes=jdbc.queryForObject("SELECT archivo FROM fiscal_609_generacion WHERE tenant_id=? AND empresa_id=? AND id=?",byte[].class,p.tenantId(),p.empresaId(),id);if(!hash(bytes).equals(g.hash()))throw new ReglaNegocioException("No se pudo verificar la integridad del archivo.");String rnc=jdbc.queryForObject("SELECT identificacion_emisor FROM fiscal_609_generacion WHERE tenant_id=? AND empresa_id=? AND id=?",String.class,p.tenantId(),p.empresaId(),id);auditar("Fiscal609Downloaded",id,g.periodo(),g.registros());return new Archivo("DGII_F_609_"+rnc+"_"+g.periodo().toString().replace("-","")+".txt",bytes);}
 private List<Registro> registros(YearMonth mes){try(var f=fuentes.periodo(mes)){return f.map(a->formato.validar(a,mes)).toList();}}
 private Generacion generacion(UUID id){var p=TenantContext.principalActual();var filas=jdbc.query("SELECT id,periodo,version_formato,fecha,registros,hash,trace_id FROM fiscal_609_generacion WHERE tenant_id=? AND empresa_id=? AND id=?",Fiscal609Service::generacion,p.tenantId(),p.empresaId(),id);if(filas.isEmpty())throw new RecursoNoEncontradoException("Generación 609 no encontrada.");return filas.getFirst();}
 private static Generacion generacion(ResultSet r,int n)throws SQLException{return new Generacion(r.getObject(1,UUID.class),YearMonth.parse(r.getString(2)),r.getString(3),r.getObject(4,OffsetDateTime.class),r.getInt(5),r.getString(6),r.getString(7));}
 private void filtro(Filtro f){if(f==null)throw new ReglaNegocioException("Selecciona un período.");formato.vigencia(f.periodo());if(f.pagina()<0||!Set.of(10,25,50,100).contains(f.tamano())||f.buscar()!=null&&f.buscar().length()>200||f.pais()!=null&&!f.pais().matches("[0-9]{3}")||f.servicio()!=null&&!f.servicio().matches("0[1-8]"))throw new ReglaNegocioException("Filtros inválidos.");}
 private static boolean coincide(Registro r,Filtro f){var a=r.origen();String q=f.buscar()==null?"":f.buscar().trim().toLowerCase(Locale.ROOT);return (f.pais()==null||f.pais().equals(a.pais()))&&(f.servicio()==null||f.servicio().equals(a.servicio()))&&(q.isEmpty()||(Objects.toString(a.proveedor(),"")+" "+Objects.toString(a.identificacion(),"")+" "+Objects.toString(a.numero(),"")).toLowerCase(Locale.ROOT).contains(q));}
 private static java.math.BigDecimal cero(java.math.BigDecimal n){return n==null?java.math.BigDecimal.ZERO:n;}
 private String emisor(){var p=TenantContext.principalActual();var r=jdbc.queryForObject("SELECT identificacion_fiscal FROM empresas WHERE tenant_id=? AND id=?",String.class,p.tenantId(),p.empresaId());return r==null?null:r.replaceAll("[^0-9]","");}
 private boolean emisorValido(){var r=emisor();return r!=null&&r.matches("[0-9]{9}|[0-9]{11}");}
 private static void empresaCompleta(){if(!TenantContext.principalActual().accesoTodasSucursales())throw new org.springframework.security.access.AccessDeniedException("La generación requiere acceso a todas las sucursales de la empresa.");}
 private static MessageDigest digest(){try{return MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}}
 private static String hash(byte[] bytes){return HexFormat.of().formatHex(digest().digest(bytes));}
 private void auditar(String evento,UUID id,YearMonth mes,long total){auditoria.registrar(evento,"Fiscal609Generacion",id,tools.jackson.databind.json.JsonMapper.builder().build().writeValueAsString(Map.of("periodo",mes.toString(),"registros",total,"traceId",TraceContext.currentOrCreate())));}
 private static void evento(String evento,YearMonth mes,UUID id){var p=TenantContext.principalActual();org.slf4j.LoggerFactory.getLogger(Fiscal609Service.class).info("event={} tenantId={} companyId={} period={} generationId={} traceId={}",evento,p.tenantId(),p.empresaId(),mes,id,TraceContext.currentOrCreate());}
}
