package com.citacloud.springboot.contacloud.app.repositories;

import com.citacloud.springboot.contacloud.app.dto.FiscalIt1Dto.*;
import com.citacloud.springboot.contacloud.app.security.TenantContext;
import com.citacloud.springboot.contacloud.app.services.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import java.time.*;
import java.util.*;

@Repository
public class FiscalIt1Repository {
    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;
    private final String sources;
    private final tools.jackson.databind.json.JsonMapper json = tools.jackson.databind.json.JsonMapper.builder().build();
    public FiscalIt1Repository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        named = new NamedParameterJdbcTemplate(jdbc);
        try (var input = getClass().getResourceAsStream("/fiscal/it1/sources.sql")) {
            if (input == null) throw new IllegalStateException("Faltan las fuentes de consulta IT-1");
            sources = new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (java.io.IOException e) { throw new IllegalStateException("No fue posible leer las fuentes IT-1", e); }
    }
    private Map<String,Object> args(YearMonth period) {
        var p = TenantContext.principalActual();
        var a = new HashMap<String,Object>();
        a.put("tenant", p.tenantId()); a.put("company", p.empresaId());
        a.put("desde", period.atDay(1)); a.put("hasta", period.plusMonths(1).atDay(1));
        a.put("period", period.toString()); return a;
    }
    public void lock(YearMonth period) {
        var a = args(period);
        named.queryForObject("SELECT pg_advisory_xact_lock(hashtextextended(CAST(:tenant AS text)||CAST(:company AS text)||:period||'IT1',0))", a, (r,n)->true);
    }
    public String sourceFingerprint(YearMonth period) {
        return named.queryForObject("WITH fuente AS ("+sources+") SELECT encode(sha256(convert_to(coalesce(string_agg(encode(sha256(convert_to(to_jsonb(f)::text,'UTF8')),'hex'),'' ORDER BY origen,origen_id,evento),''),'UTF8')),'hex') FROM fuente f", args(period), String.class);
    }
    public Object reconciliationReferences(YearMonth period) {
        var a=args(period);
        var result=new LinkedHashMap<String,Object>();
        result.put("alcance", "Referencias locales. Sin conciliación confirmada con OFV.");
        result.put("606", named.queryForList("SELECT id,hash,fecha::text fecha FROM fiscal_606_generacion WHERE tenant_id=:tenant AND empresa_id=:company AND periodo=:period ORDER BY fecha DESC,id LIMIT 1",a));
        result.put("607", named.queryForList("SELECT id,version,source_revision,estado,hash FROM fiscal_607_dataset WHERE tenant_id=:tenant AND empresa_id=:company AND periodo=:period ORDER BY version DESC LIMIT 1",a));
        return result;
    }
    public Snapshot capture(YearMonth period, String revision, Object evidence) {
        var a=args(period); a.put("revision",revision);
        var prior=latest(period);
        if (prior.isPresent() && prior.get().revision().equals(revision)) return prior.get();
        named.update("INSERT INTO fiscal_it1_periodo(tenant_id,empresa_id,periodo) VALUES(:tenant,:company,:period) ON CONFLICT DO NOTHING",a);
        Long version=named.queryForObject("UPDATE fiscal_it1_periodo SET ultima_version=ultima_version+1 WHERE tenant_id=:tenant AND empresa_id=:company AND periodo=:period RETURNING ultima_version",a,Long.class);
        a.put("snapshot", UUID.randomUUID()); a.put("version", version); a.put("author", TenantContext.principalActual().usuarioId()); a.put("authorName",TenantContext.principalActual().nombre());
        a.put("trace",com.citacloud.springboot.contacloud.app.errors.TraceContext.currentOrCreate()); a.put("context",json.writeValueAsString(evidence));
        named.update("INSERT INTO fiscal_it1_snapshot(id,tenant_id,empresa_id,periodo,version,revision,contexto,autor,autor_nombre,trace_id) VALUES(:snapshot,:tenant,:company,:period,:version,:revision,CAST(:context AS jsonb),:author,:authorName,:trace)",a);
        named.update("INSERT INTO fiscal_it1_hecho(id,tenant_id,empresa_id,snapshot_id,origen,origen_id,numero,evento,fecha,moneda,base,impuestos,importe,estado,relacionado,evidencia) SELECT gen_random_uuid(),:tenant,:company,:snapshot,origen,origen_id,numero,evento,fecha,moneda,base,impuestos,importe,estado,relacionado,evidencia FROM ("+sources+") hechos",a);
        named.update("UPDATE fiscal_it1_snapshot SET sellado=TRUE WHERE tenant_id=:tenant AND empresa_id=:company AND id=:snapshot",a);
        return get((UUID)a.get("snapshot"));
    }
    public Optional<Snapshot> latest(YearMonth period) {
        return named.query("SELECT * FROM fiscal_it1_snapshot WHERE sellado AND tenant_id=:tenant AND empresa_id=:company AND periodo=:period ORDER BY version DESC LIMIT 1",args(period),this::snapshot).stream().findFirst();
    }
    public Snapshot get(UUID id) {
        var p=TenantContext.principalActual();
        return jdbc.query("SELECT * FROM fiscal_it1_snapshot WHERE sellado AND tenant_id=? AND empresa_id=? AND id=?",this::snapshot,p.tenantId(),p.empresaId(),id).stream().findFirst().orElseThrow(()->new RecursoNoEncontradoException("Consulta IT-1 no encontrada."));
    }
    private Snapshot snapshot(java.sql.ResultSet r,int n)throws java.sql.SQLException {
        var wrapper=json.readTree(r.getString("contexto"));
        return new Snapshot(r.getObject("id",UUID.class),YearMonth.parse(r.getString("periodo")),r.getLong("version"),r.getString("revision"),r.getObject("corte",OffsetDateTime.class),r.getObject("autor",UUID.class),r.getString("autor_nombre"),r.getString("trace_id"),json.treeToValue(wrapper.path("contexto"),Contexto.class));
    }
    public Pagina<Hecho> page(UUID snapshot,int page) {
        get(snapshot); var p=TenantContext.principalActual();
        Long count=jdbc.queryForObject("SELECT count(*) FROM fiscal_it1_hecho WHERE tenant_id=? AND empresa_id=? AND snapshot_id=?",Long.class,p.tenantId(),p.empresaId(),snapshot);
        var rows=jdbc.query("SELECT * FROM fiscal_it1_hecho WHERE tenant_id=? AND empresa_id=? AND snapshot_id=? ORDER BY fecha NULLS LAST,id LIMIT 10 OFFSET ?",this::fact,p.tenantId(),p.empresaId(),snapshot,(long)page*10);
        return new Pagina<>(rows,count==null?0:count,page);
    }
    public Hecho detail(UUID snapshot,UUID id) {
        get(snapshot); var p=TenantContext.principalActual();
        return jdbc.query("SELECT * FROM fiscal_it1_hecho WHERE tenant_id=? AND empresa_id=? AND snapshot_id=? AND id=?",this::fact,p.tenantId(),p.empresaId(),snapshot,id).stream().findFirst().orElseThrow(()->new RecursoNoEncontradoException("Hecho IT-1 no encontrado."));
    }
    private Hecho fact(java.sql.ResultSet r,int n)throws java.sql.SQLException {
        return new Hecho(r.getObject("id",UUID.class),r.getString("origen"),r.getObject("origen_id",UUID.class),r.getString("numero"),r.getString("evento"),r.getObject("fecha",LocalDate.class),r.getString("moneda"),r.getBigDecimal("base"),r.getBigDecimal("impuestos"),r.getBigDecimal("importe"),r.getString("estado"),r.getObject("relacionado",UUID.class),r.getString("evidencia"));
    }
    public List<Grupo> groups(UUID snapshot) {
        get(snapshot); var p=TenantContext.principalActual();
        return jdbc.query("SELECT origen,evento,moneda,estado,count(*) hechos,CASE WHEN count(base)=count(*) THEN sum(base) END base,CASE WHEN count(impuestos)=count(*) THEN sum(impuestos) END impuestos,CASE WHEN count(importe)=count(*) THEN sum(importe) END importe FROM fiscal_it1_hecho WHERE tenant_id=? AND empresa_id=? AND snapshot_id=? GROUP BY origen,evento,moneda,estado ORDER BY origen,evento,moneda,estado",(r,n)->new Grupo(r.getString(1),r.getString(2),r.getString(3),r.getString(4),r.getLong(5),r.getBigDecimal(6),r.getBigDecimal(7),r.getBigDecimal(8)),p.tenantId(),p.empresaId(),snapshot);
    }
    public Pagina<Snapshot> history(YearMonth period,int page) {
        var a=args(period); a.put("offset",(long)page*10);
        Long count=named.queryForObject("SELECT count(*) FROM fiscal_it1_snapshot WHERE sellado AND tenant_id=:tenant AND empresa_id=:company AND periodo=:period",a,Long.class);
        return new Pagina<>(named.query("SELECT * FROM fiscal_it1_snapshot WHERE sellado AND tenant_id=:tenant AND empresa_id=:company AND periodo=:period ORDER BY version DESC LIMIT 10 OFFSET :offset",a,this::snapshot),count==null?0:count,page);
    }
}
