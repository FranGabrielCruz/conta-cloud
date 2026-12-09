package com.citacloud.springboot.contacloud.app.services;

import com.citacloud.springboot.contacloud.app.dto.Fiscal607ContextDto.*;
import com.citacloud.springboot.contacloud.app.security.TenantContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.util.*;

/** Append-only, effective company facts; no report applicability or technical versions are editable. */
@Service
public class EmpresaSituacionFiscalService {
 private final JdbcTemplate jdbc;private final AuditoriaService audit;
 public EmpresaSituacionFiscalService(JdbcTemplate jdbc,AuditoriaService audit){this.jdbc=jdbc;this.audit=audit;}
 @Transactional(readOnly=true) @PreAuthorize("hasAuthority('EMPRESA_VER') or hasAuthority('EMPRESA_EDITAR')")
 public List<CompanyFact> historial(){var p=TenantContext.principalActual();return jdbc.query("SELECT id,desde,regimen,emisor_electronico,inicio_emisor_electronico,ingreso_operativo,referencia FROM empresa_situacion_fiscal WHERE tenant_id=? AND empresa_id=? ORDER BY desde DESC,registrada_en DESC,id DESC LIMIT 100",(r,n)->new CompanyFact(r.getObject(1,UUID.class),r.getObject(2,LocalDate.class),r.getString(3),r.getBoolean(4),r.getObject(5,LocalDate.class),r.getString(6),r.getString(7)),p.tenantId(),p.empresaId());}
 @Transactional @PreAuthorize("hasAuthority('EMPRESA_EDITAR')")
 public UUID registrar(CompanyFactInput input){
  if(input==null||input.effectiveFrom()==null||!Set.of("GENERAL","RST","OTRO").contains(Objects.toString(input.regime(),""))||input.defaultIncomeType()!=null&&!input.defaultIncomeType().matches("[1-6]")||input.reference()==null||input.reference().isBlank()||input.reference().length()>1000||!input.electronicIssuer()&&input.electronicIssuerSince()!=null)throw new ReglaNegocioException("Completa la vigencia, el régimen y la referencia de los datos fiscales.");
  if(!TenantContext.principalActual().accesoTodasSucursales())throw new ReglaNegocioException("La configuración fiscal de la empresa requiere acceso a todas las sucursales.");
  var p=TenantContext.principalActual();jdbc.queryForObject("SELECT revision FROM fiscal_607_revision WHERE tenant_id=? AND empresa_id=? FOR UPDATE",Long.class,p.tenantId(),p.empresaId());
  UUID id=UUID.randomUUID();jdbc.update("INSERT INTO empresa_situacion_fiscal(id,tenant_id,empresa_id,desde,regimen,emisor_electronico,inicio_emisor_electronico,ingreso_operativo,referencia,registrada_por) VALUES(?,?,?,?,?,?,?,?,?,?)",id,p.tenantId(),p.empresaId(),input.effectiveFrom(),input.regime(),input.electronicIssuer(),input.electronicIssuerSince(),input.defaultIncomeType(),input.reference().trim(),p.usuarioId());
  audit.registrar("CompanyFiscalFactsRecorded","EmpresaSituacionFiscal",id,"{\"effectiveFrom\":\""+input.effectiveFrom()+"\",\"traceId\":\""+com.citacloud.springboot.contacloud.app.errors.TraceContext.currentOrCreate()+"\"}");return id;
 }
}
