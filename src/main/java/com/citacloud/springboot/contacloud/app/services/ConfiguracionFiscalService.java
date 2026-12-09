package com.citacloud.springboot.contacloud.app.services;
import com.citacloud.springboot.contacloud.app.dto.ConfiguracionFiscalDto.*;
import com.citacloud.springboot.contacloud.app.dto.Fiscal607ContextDto.CompanyFact;
import com.citacloud.springboot.contacloud.app.repositories.EmpresaFiscalRepository;
import com.citacloud.springboot.contacloud.app.security.TenantContext;
import com.citacloud.springboot.contacloud.app.errors.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;import java.util.*;

@Service
public class ConfiguracionFiscalService {
 private final JdbcTemplate jdbc;private final EmpresaFiscalRepository repository;private final AuditoriaService audit;
 public ConfiguracionFiscalService(JdbcTemplate jdbc,EmpresaFiscalRepository repository,AuditoriaService audit){this.jdbc=jdbc;this.repository=repository;this.audit=audit;}
 @Transactional(readOnly=true) @PreAuthorize("@empresaModuloService.habilitado('CONFIGURACION') and hasAnyAuthority('configuracion_fiscal.ver','configuracion_fiscal.editar','EMPRESA_VER','EMPRESA_EDITAR')")
 public Estado obtener(){return estado();}
 @Transactional @PreAuthorize("@empresaModuloService.habilitado('CONFIGURACION') and hasAnyAuthority('configuracion_fiscal.editar','EMPRESA_EDITAR')")
 public Estado guardar(Guardar request){
  validar(request);var p=TenantContext.principalActual();if(!p.accesoTodasSucursales())throw new org.springframework.security.access.AccessDeniedException("La configuración fiscal requiere acceso a toda la empresa.");
  // Same lock order as the existing source invalidation triggers: 607, then 608.
  jdbc.queryForObject("SELECT revision FROM fiscal_607_revision WHERE tenant_id=? AND empresa_id=? FOR UPDATE",Long.class,p.tenantId(),p.empresaId());
  jdbc.queryForObject("SELECT revision FROM fiscal_608_revision WHERE tenant_id=? AND empresa_id=? FOR UPDATE",Long.class,p.tenantId(),p.empresaId());
  var before=estado();if(!before.version().equals(request.expectedVersion()))throw new ReglaNegocioException(ErrorCode.FISCAL_CONFIGURATION_CONFLICT,"La configuración fiscal cambió. Recarga los datos antes de guardar.");
  String identity=request.identificacionFiscal().replaceAll("[-\\s]","");var f=request.situacion();
  Long conflicts=jdbc.queryForObject("SELECT count(*) FROM configuracion_ecf WHERE tenant_id=? AND empresa_id=? AND habilitada AND ambiente='PRODUCCION' AND rnc IS DISTINCT FROM ?",Long.class,p.tenantId(),p.empresaId(),identity);if(conflicts!=null&&conflicts>0)throw new ReglaNegocioException("La identificación fiscal no coincide con la configuración e-CF de producción vigente. Revisa esa configuración antes de guardar.");
  jdbc.update("UPDATE empresas SET identificacion_fiscal=?,actualizado_en=current_timestamp WHERE tenant_id=? AND id=? AND identificacion_fiscal IS DISTINCT FROM ?",identity,p.tenantId(),p.empresaId(),identity);
  
  UUID id=UUID.randomUUID();jdbc.update("INSERT INTO empresa_situacion_fiscal(id,tenant_id,empresa_id,desde,regimen,emisor_electronico,inicio_emisor_electronico,ingreso_operativo,referencia,registrada_por) VALUES(?,?,?,?,?,?,?,?,?,?)",id,p.tenantId(),p.empresaId(),f.effectiveFrom(),f.regime(),f.electronicIssuer(),f.electronicIssuerSince(),f.defaultIncomeType(),f.reference().trim(),p.usuarioId());
  var detail=new LinkedHashMap<String,Object>();detail.put("before",auditState(before.identificacionFiscal(),before.historial().isEmpty()?null:before.historial().getFirst()));
  detail.put("after",auditState(identity,new CompanyFact(id,f.effectiveFrom(),f.regime(),f.electronicIssuer(),f.electronicIssuerSince(),f.defaultIncomeType(),null)));detail.put("traceId",TraceContext.currentOrCreate());
  audit.registrar("FiscalConfigurationUpdated","EmpresaSituacionFiscal",id,tools.jackson.databind.json.JsonMapper.builder().build().writeValueAsString(detail));
  org.slf4j.LoggerFactory.getLogger(getClass()).info("event=FiscalConfigurationUpdated tenantId={} companyId={} factId={} actorId={} traceId={}",p.tenantId(),p.empresaId(),id,p.usuarioId(),TraceContext.currentOrCreate());return estado();
 }
 private Estado estado(){String identity=repository.identificacion();var history=repository.historial(LocalDate.of(9999,12,31));var p=TenantContext.principalActual();String version=CommandFingerprint.sha256(List.of(p.tenantId(),p.empresaId(),Objects.toString(identity,""),history.stream().map(CompanyFact::id).toList()));return new Estado(identity,version,List.copyOf(history));}
 public static void validar(Guardar r){if(r==null||r.expectedVersion()==null||r.expectedVersion().isBlank()||r.identificacionFiscal()==null||!r.identificacionFiscal().replaceAll("[-\\s]","").matches("[0-9]{9}|[0-9]{11}"))throw new ReglaNegocioException("Indica una identificación fiscal válida y recarga la configuración antes de guardar.");var f=r.situacion();if(f==null||f.effectiveFrom()==null||f.effectiveFrom().getYear()<1900||f.effectiveFrom().getYear()>9999||!Set.of("GENERAL","RST","OTRO").contains(Objects.toString(f.regime(),""))||f.reference()==null||f.reference().isBlank()||f.reference().length()>1000||f.defaultIncomeType()!=null&&!f.defaultIncomeType().matches("[1-6]"))throw new ReglaNegocioException("Completa la situación fiscal, su vigencia y la referencia.");if(f.electronicIssuer()&&f.electronicIssuerSince()==null)throw new ReglaNegocioException("Indica la fecha efectiva de inicio como emisor electrónico.");if(!f.electronicIssuer()&&f.electronicIssuerSince()!=null||f.electronicIssuerSince()!=null&&(f.electronicIssuerSince().getYear()<1900||f.electronicIssuerSince().getYear()>9999))throw new ReglaNegocioException("La fecha de inicio no es coherente con la condición de emisor electrónico.");}
 private static Map<String,Object> auditState(String identity,CompanyFact fact){var value=new LinkedHashMap<String,Object>();String id=Objects.toString(identity,"");value.put("identificacionFiscal",id.length()>4?"*".repeat(id.length()-4)+id.substring(id.length()-4):id);if(fact!=null){value.put("effectiveFrom",fact.effectiveFrom());value.put("regime",fact.regime());value.put("electronicIssuer",fact.electronicIssuer());value.put("electronicIssuerSince",fact.electronicIssuerSince());value.put("defaultIncomeType",fact.defaultIncomeType());}return value;}
}
