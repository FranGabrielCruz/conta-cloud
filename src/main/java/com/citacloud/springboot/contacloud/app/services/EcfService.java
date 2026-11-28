package com.citacloud.springboot.contacloud.app.services;
import com.citacloud.springboot.contacloud.app.dto.EcfDto.*;
import com.citacloud.springboot.contacloud.app.errors.*;
import com.citacloud.springboot.contacloud.app.models.EstadoEcf;
import com.citacloud.springboot.contacloud.app.repositories.EcfRepository;
import com.citacloud.springboot.contacloud.app.security.TenantContext;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.Page;
import java.util.*;
@Service
public class EcfService {
 private final EcfRepository repo;private final ObjectProvider<EcfIntegracion> integracion;private final AuditoriaService audit;
 public EcfService(EcfRepository repo,ObjectProvider<EcfIntegracion> integracion,AuditoriaService audit){this.repo=repo;this.integracion=integracion;this.audit=audit;}
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_ecf.ver')")
 public Disponibilidad disponibilidad(){var p=TenantContext.principalActual();var c=repo.configuracion(p.tenantId(),p.empresaId());boolean lista=lista(p.tenantId(),p.empresaId(),c);return new Disponibilidad(lista,lista?"":"La facturación electrónica aún no está configurada para esta empresa. Configura los requisitos de e-CF para comenzar a emitir comprobantes electrónicos.",c.ambiente(),repo.tipos(p.tenantId(),p.empresaId()));}
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_ecf.ver')")
 public Page<Resumen> buscar(Filtro f){validar(f);var p=TenantContext.principalActual();return repo.buscar(p.tenantId(),p.empresaId(),repo.configuracion(p.tenantId(),p.empresaId()).ambiente(),f);}
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_ecf.ver')")
 public Detalle obtener(UUID id){return seguro(id,false);}
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_ecf.configurar')")
 public Configuracion configuracion(){var p=TenantContext.principalActual();return repo.configuracion(p.tenantId(),p.empresaId());}
 @Transactional @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_ecf.configurar')")
 public Configuracion configurar(Configuracion c){
  if(c==null||!Set.of("CERTIFICACION","PRODUCCION").contains(c.ambiente())||c.rnc()!=null&&!c.rnc().matches("[0-9]{9}|[0-9]{11}")||c.secretoRef()!=null&&!c.secretoRef().matches("[A-Z][A-Z0-9_]{1,79}"))throw new ReglaNegocioException("Configuración e-CF inválida.");
  var p=TenantContext.principalActual();if(c.habilitada()&&!lista(p.tenantId(),p.empresaId(),c))throw falta();
  repo.configurar(p.tenantId(),p.empresaId(),c);audit.registrar("ECFConfigurationUpdated","ConfiguracionECF",p.empresaId(),"{\"ambiente\":\""+c.ambiente()+"\",\"habilitada\":"+c.habilitada()+",\"traceId\":\""+TraceContext.currentOrCreate()+"\"}");return c;
 }
 @Transactional @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_ecf.reintentar')")
 public void reintentar(UUID id){var d=seguro(id,true);var p=TenantContext.principalActual();var c=repo.configuracion(p.tenantId(),p.empresaId());if(!EstadoEcf.reintentable(d.resumen().proceso(),d.resumen().dgii(),d.reintentable()))throw new ReglaNegocioException(ErrorCode.ECF_INVALID_STATE,"Este comprobante no admite reintento de envío.");if(!lista(p.tenantId(),p.empresaId(),c))throw falta();if(repo.reintentar(p.tenantId(),p.empresaId(),id)){repo.traza(p.tenantId(),p.empresaId(),id,"ECFRetryScheduled","Reintento técnico programado.",TraceContext.currentOrCreate());audit.registrar("ECFRetryScheduled","ComprobanteElectronico",id,"{\"traceId\":\""+TraceContext.currentOrCreate()+"\"}");}}
 @Transactional @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_ecf.xml')")
 public byte[] xml(UUID id){var d=seguro(id,false);return artefacto(id,d.artefactos().contains("XML_FIRMADO")?"XML_FIRMADO":"XML");}
 @Transactional @PreAuthorize("@empresaModuloService.habilitado('FISCAL') and hasAuthority('fiscal_ecf.pdf')")
 public byte[] pdf(UUID id){seguro(id,false);return artefacto(id,"PDF");}
 private byte[] artefacto(UUID id,String tipo){var p=TenantContext.principalActual();var datos=repo.artefacto(p.tenantId(),p.empresaId(),id,tipo);audit.registrar("ECFArtifactViewed","ComprobanteElectronico",id,"{\"tipo\":\""+tipo+"\",\"traceId\":\""+TraceContext.currentOrCreate()+"\"}");return datos;}
 private Detalle seguro(UUID id,boolean lock){var p=TenantContext.principalActual();return repo.obtener(p.tenantId(),p.empresaId(),id,repo.configuracion(p.tenantId(),p.empresaId()).ambiente(),lock);}
 private boolean lista(UUID t,UUID e,Configuracion c){var i=integracion.getIfAvailable();return c.habilitada()&&c.rnc()!=null&&c.secretoRef()!=null&&i!=null&&i.disponible(t,e,c);}
 static void validar(Filtro f){if(f==null||f.desde()==null||f.hasta()==null||f.desde().isAfter(f.hasta())||f.pagina()<0||!Set.of(10,25,50,100).contains(f.tamano())||f.buscar()!=null&&f.buscar().length()>200)throw new ReglaNegocioException("Indica fechas y filtros válidos para consultar los comprobantes electrónicos.");}
 private static ReglaNegocioException falta(){return new ReglaNegocioException(ErrorCode.ECF_CONFIGURATION_MISSING,"La empresa todavía no dispone de una configuración e-CF válida.");}
}
