package com.citacloud.springboot.contacloud.app.repositories;
import com.citacloud.springboot.contacloud.app.dto.Fiscal607ContextDto.*;
import com.citacloud.springboot.contacloud.app.security.TenantContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.time.*;import java.util.*;

/** Single source of effective company facts. Report rules and datasets do not belong here. */
@Repository
public class EmpresaFiscalRepository {
 private final JdbcTemplate jdbc;
 public EmpresaFiscalRepository(JdbcTemplate jdbc){this.jdbc=jdbc;}
 public String identificacion(){var p=TenantContext.principalActual();var rows=jdbc.queryForList("SELECT identificacion_fiscal FROM empresas WHERE tenant_id=? AND id=?",String.class,p.tenantId(),p.empresaId());if(rows.isEmpty())throw new com.citacloud.springboot.contacloud.app.services.RecursoNoEncontradoException("Empresa no encontrada.");return rows.getFirst();}
 public List<CompanyFact> historial(LocalDate through){var p=TenantContext.principalActual();return jdbc.query("SELECT id,desde,regimen,emisor_electronico,inicio_emisor_electronico,ingreso_operativo,referencia FROM empresa_situacion_fiscal WHERE tenant_id=? AND empresa_id=? AND desde<=? ORDER BY desde DESC,registrada_en DESC,id DESC",(r,n)->new CompanyFact(r.getObject(1,UUID.class),r.getObject(2,LocalDate.class),r.getString(3),r.getBoolean(4),r.getObject(5,LocalDate.class),r.getString(6),r.getString(7)),p.tenantId(),p.empresaId(),through);}
 public CompanyFacts facts(YearMonth period){var p=TenantContext.principalActual();boolean electronic=Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM comprobante_electronico WHERE tenant_id=? AND empresa_id=? AND ambiente='PRODUCCION' AND fecha<=?)",Boolean.class,p.tenantId(),p.empresaId(),period.atEndOfMonth()));return new CompanyFacts(identificacion(),historial(period.atEndOfMonth()),electronic);}
}
