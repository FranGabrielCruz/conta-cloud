package com.citacloud.springboot.contacloud.app.services;

import com.citacloud.springboot.contacloud.app.dto.Fiscal606Dto.*;
import com.citacloud.springboot.contacloud.app.repositories.Fiscal606Repository;
import com.citacloud.springboot.contacloud.app.security.*;
import com.citacloud.springboot.contacloud.app.errors.TraceContext;
import java.util.*;
import java.math.BigDecimal;
import java.time.*;
import java.security.MessageDigest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;

@Service
public class Fiscal606Service {
 private final Fiscal606Repository fuentes;private final Fiscal606Formato formato;private final JdbcTemplate jdbc;
 private final IdempotentOperationService idempotencia;private final AuditoriaService auditoria;
 private static final org.slf4j.Logger LOG=org.slf4j.LoggerFactory.getLogger(Fiscal606Service.class);
 public Fiscal606Service(Fiscal606Repository f,Fiscal606Formato v,JdbcTemplate j,IdempotentOperationService i,AuditoriaService a){fuentes=f;formato=v;jdbc=j;idempotencia=i;auditoria=a;}
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_606.ver')")
 public Consulta consultar(Filtro f){
  filtro(f);var seleccion=new ArrayList<Registro>();long total=0,todas=0,errores=0,advertencias=0;boolean errorGlobal=false;
  BigDecimal bienes=BigDecimal.ZERO,servicios=BigDecimal.ZERO,itbis=BigDecimal.ZERO,retenciones=BigDecimal.ZERO;
  var huella=new StringBuilder();long inicio=(long)f.pagina()*f.tamano();
  try(var flujo=fuentes.periodo(TenantContext.principalActual(),f.periodo())){
   var iterador=flujo.iterator();while(iterador.hasNext()){
    var r=formato.validar(iterador.next(),f.periodo());todas++;errorGlobal|=r.estado()==Estado.ERROR;huella.append(CommandFingerprint.sha256(r));
        bienes=bienes.add(cero(r.origen().bienes()));servicios=servicios.add(cero(r.origen().servicios()));itbis=itbis.add(cero(r.itbis()));retenciones=retenciones.add(r.origen().retenidoIsr()).add(r.origen().retenidoItbis());
    if(r.estado()==Estado.ERROR)errores++;if(r.estado()==Estado.ADVERTENCIA)advertencias++;
    if(coincide(r,f)){if(total>=inicio&&seleccion.size()<f.tamano())seleccion.add(r);total++;}
   }
  }
  String motivo=todas==0?"No existen operaciones reportables para el período seleccionado.":errorGlobal?"No se puede generar el 606: existen registros con errores.":!TenantContext.principalActual().accesoTodasSucursales()?"La generación requiere acceso a todas las sucursales de la empresa.":!emisorValido()?"Completa la identificación fiscal de la empresa.":"";
  String estado=motivo.isEmpty()?"VALIDADO":"EN PREPARACIÓN";
  if(motivo.isEmpty()){var p=TenantContext.principalActual();var ultimas=jdbc.queryForList("SELECT origen_hash || ':' || identificacion_emisor FROM fiscal_606_generacion WHERE tenant_id=? AND empresa_id=? AND periodo=? ORDER BY fecha DESC,id LIMIT 1",String.class,p.tenantId(),p.empresaId(),f.periodo().toString());if(!ultimas.isEmpty()&&ultimas.getFirst().equals(CommandFingerprint.sha256(huella.toString())+":"+emisor()))estado="GENERADO";}
  return new Consulta(List.copyOf(seleccion),new Resumen(todas,bienes,servicios,itbis,retenciones,errores,advertencias,estado,motivo),total);
 }
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_606.ver')")
 public Registro detalle(YearMonth periodo,UUID id){formato.vigencia(periodo);try(var fuente=fuentes.periodo(TenantContext.principalActual(),periodo)){return fuente.filter(o->o.id().equals(id)).findFirst().map(o->formato.validar(o,periodo)).orElseThrow(()->new RecursoNoEncontradoException("Registro 606 no encontrado."));}}
 @Transactional @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_606.ver')")
 public Consulta validar(YearMonth periodo){formato.vigencia(periodo);evento("Fiscal606ValidationStarted",periodo,null);var consulta=consultar(new Filtro(periodo,null,null,"",0,10));auditar("Fiscal606Validated",null,periodo,consulta.total(),null);evento("Fiscal606ValidationCompleted",periodo,null);return consulta;}
 @Transactional @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_606.generar')")
 public Generacion generar(Generar solicitud){
  if(solicitud==null||solicitud.idempotencia()==null)throw new ReglaNegocioException("Identifica la solicitud de generación.");
  formato.vigencia(solicitud.periodo());var p=TenantContext.principalActual();empresaCompleta(p);
  var inicio=idempotencia.begin(p.tenantId(),p.empresaId(),"FISCAL_606_GENERATE",solicitud.idempotencia(),CommandFingerprint.sha256(solicitud));
  if(inicio.replay())return generacion(inicio.resultId());
  evento("Fiscal606GenerationStarted",solicitud.periodo(),null);
  try { evento("Fiscal606ValidationStarted",solicitud.periodo(),null);
  var registros=registros(solicitud.periodo());evento("Fiscal606ValidationCompleted",solicitud.periodo(),null);var emisor=emisor();var archivo=formato.generar(emisor,solicitud.periodo(),registros);UUID id=UUID.randomUUID();String hash=hash(archivo),trace=TraceContext.currentOrCreate();
  jdbc.update("""
   INSERT INTO fiscal_606_generacion(id,tenant_id,empresa_id,periodo,version_formato,usuario_id,registros,hash,trace_id,archivo,origen_hash,identificacion_emisor)
   VALUES(?,?,?,?,?,?,?,?,?,?,?,?)
   """,id,p.tenantId(),p.empresaId(),solicitud.periodo().toString(),Fiscal606Formato.VERSION,p.usuarioId(),registros.size(),hash,trace,archivo,huella(registros),emisor);
  auditar("Fiscal606Generated",id,solicitud.periodo(),registros.size(),hash);
  idempotencia.complete(p.tenantId(),p.empresaId(),"FISCAL_606_GENERATE",solicitud.idempotencia(),"Fiscal606Generacion",id);evento("Fiscal606GenerationCompleted",solicitud.periodo(),id);return generacion(id);
  }catch(RuntimeException ex){evento("Fiscal606GenerationFailed",solicitud.periodo(),null);throw ex;}
 }
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_606.ver')")
 public List<Generacion> historial(YearMonth periodo,int pagina){formato.vigencia(periodo);empresaCompleta(TenantContext.principalActual());if(pagina<0)throw new ReglaNegocioException("Página inválida.");var p=TenantContext.principalActual();return jdbc.query("SELECT id,periodo,version_formato,fecha,registros,hash,trace_id FROM fiscal_606_generacion WHERE tenant_id=? AND empresa_id=? AND periodo=? ORDER BY fecha DESC,id LIMIT 10 OFFSET ?",(rs,n)->filaGeneracion(rs),p.tenantId(),p.empresaId(),periodo.toString(),(long)pagina*10);}
 @Transactional @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_606.generar')")
 public Archivo descargar(UUID id){var p=TenantContext.principalActual();empresaCompleta(p);var g=generacion(id);byte[] bytes=jdbc.queryForObject("SELECT archivo FROM fiscal_606_generacion WHERE tenant_id=? AND empresa_id=? AND id=?",byte[].class,p.tenantId(),p.empresaId(),id);if(!g.hash().equals(hash(bytes)))throw new ReglaNegocioException("No se pudo verificar la integridad del archivo.");auditar("Fiscal606Downloaded",id,g.periodo(),g.registros(),g.hash());String rnc=jdbc.queryForObject("SELECT identificacion_emisor FROM fiscal_606_generacion WHERE tenant_id=? AND empresa_id=? AND id=?",String.class,p.tenantId(),p.empresaId(),id);return new Archivo("DGII_F_606_"+rnc+"_"+g.periodo().toString().replace("-","")+".txt",bytes);}
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_606.ver')")
 public List<Proveedor> proveedores(String buscar,int pagina){if(buscar==null||buscar.length()>200||pagina<0)throw new ReglaNegocioException("Búsqueda inválida.");var p=TenantContext.principalActual();return jdbc.query("SELECT id,trade_name FROM supplier WHERE tenant_id=? AND empresa_id=? AND (trade_name ILIKE ? OR tax_identification ILIKE ?) ORDER BY trade_name,id LIMIT 25 OFFSET ?",(rs,n)->new Proveedor(rs.getObject(1,UUID.class),rs.getString(2)),p.tenantId(),p.empresaId(),"%"+buscar+"%","%"+buscar+"%",(long)pagina*25);}
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_606.ver')")
 public Archivo previsualizar(YearMonth periodo){formato.vigencia(periodo);empresaCompleta(TenantContext.principalActual());return new Archivo("Vista previa 606",formato.generar(emisor(),periodo,registros(periodo)));}
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_606.ver')")
 public PaginaIncidencias incidencias(YearMonth periodo,int pagina){formato.vigencia(periodo);if(pagina<0)throw new ReglaNegocioException("Página inválida.");var seleccion=new ArrayList<Registro>();long total=0;try(var fuentesPeriodo=fuentes.periodo(TenantContext.principalActual(),periodo)){var iterador=fuentesPeriodo.iterator();while(iterador.hasNext()){var r=formato.validar(iterador.next(),periodo);if(r.incidencias().isEmpty())continue;if(total>=(long)pagina*10&&seleccion.size()<10)seleccion.add(r);total++;}}return new PaginaIncidencias(List.copyOf(seleccion),total);}
 private List<Registro> registros(YearMonth periodo){try(var fuentesPeriodo=fuentes.periodo(TenantContext.principalActual(),periodo)){return fuentesPeriodo.map(o->formato.validar(o,periodo)).toList();}}
 private boolean emisorValido(){var e=emisor();return e!=null&&e.matches("[0-9]{9}|[0-9]{11}");}
 private String emisor(){var p=TenantContext.principalActual();String valor=jdbc.queryForObject("SELECT identificacion_fiscal FROM empresas WHERE tenant_id=? AND id=?",String.class,p.tenantId(),p.empresaId());return valor==null?null:valor.replaceAll("[^0-9]","");}
 private Generacion generacion(UUID id){var p=TenantContext.principalActual();var filas=jdbc.query("SELECT id,periodo,version_formato,fecha,registros,hash,trace_id FROM fiscal_606_generacion WHERE tenant_id=? AND empresa_id=? AND id=?",(rs,n)->filaGeneracion(rs),p.tenantId(),p.empresaId(),id);if(filas.isEmpty())throw new RecursoNoEncontradoException("Generación 606 no encontrada.");return filas.getFirst();}
 private static Generacion filaGeneracion(java.sql.ResultSet rs)throws java.sql.SQLException{return new Generacion(rs.getObject("id",UUID.class),YearMonth.parse(rs.getString("periodo")),rs.getString("version_formato"),rs.getObject("fecha",OffsetDateTime.class),rs.getInt("registros"),rs.getString("hash"),rs.getString("trace_id"));}
 private void filtro(Filtro f){if(f==null)throw new ReglaNegocioException("Selecciona un período.");formato.vigencia(f.periodo());if(f.pagina()<0||!Set.of(10,25,50,100).contains(f.tamano())||f.buscar()!=null&&f.buscar().length()>200)throw new ReglaNegocioException("Filtros inválidos.");}
 private static boolean coincide(Registro r,Filtro f){var o=r.origen();var texto=f.buscar()==null?"":f.buscar().trim().toLowerCase(Locale.ROOT);return (f.estado()==null||r.estado()==f.estado())&&(f.proveedor()==null||o.proveedorId().equals(f.proveedor()))&&(texto.isEmpty()||String.join(" ",Objects.toString(o.identificacion(),""),Objects.toString(o.proveedor(),""),Objects.toString(o.ncf(),""),Objects.toString(o.numero(),"")).toLowerCase(Locale.ROOT).contains(texto));}
 private static BigDecimal suma(List<Registro> filas,java.util.function.Function<Registro,BigDecimal> valor){return filas.stream().map(valor).filter(Objects::nonNull).reduce(BigDecimal.ZERO,BigDecimal::add);}
 private static String huella(List<Registro> filas){var texto=new StringBuilder();filas.forEach(r->texto.append(CommandFingerprint.sha256(r)));return CommandFingerprint.sha256(texto.toString());}
 private static BigDecimal cero(BigDecimal valor){return valor==null?BigDecimal.ZERO:valor;}
 private static String hash(byte[] bytes){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));}catch(java.security.NoSuchAlgorithmException ex){throw new IllegalStateException(ex);}}
 private static void empresaCompleta(TenantPrincipal p){if(!p.accesoTodasSucursales())throw new ReglaNegocioException("La generación y descarga del 606 requieren acceso a todas las sucursales de la empresa.");}
 private void auditar(String evento,UUID id,YearMonth periodo,long cantidad,String hash){var datos=new LinkedHashMap<String,Object>();datos.put("periodo",periodo.toString());datos.put("registros",cantidad);datos.put("version",Fiscal606Formato.VERSION);datos.put("hash",hash);datos.put("traceId",TraceContext.currentOrCreate());datos.put("tenantId",TenantContext.principalActual().tenantId());auditoria.registrar(evento,"606",id,tools.jackson.databind.json.JsonMapper.builder().build().writeValueAsString(datos));}
 private static void evento(String evento,YearMonth periodo,UUID id){var p=TenantContext.principalActual();LOG.info("event={} tenantId={} companyId={} period={} generationId={} traceId={}",evento,p.tenantId(),p.empresaId(),periodo,id,TraceContext.currentOrCreate());}
}
