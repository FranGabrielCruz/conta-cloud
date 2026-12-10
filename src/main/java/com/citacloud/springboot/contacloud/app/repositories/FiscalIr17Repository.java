package com.citacloud.springboot.contacloud.app.repositories;

import com.citacloud.springboot.contacloud.app.dto.FiscalIr17Dto.*;
import com.citacloud.springboot.contacloud.app.security.TenantContext;
import com.citacloud.springboot.contacloud.app.services.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import java.time.*;
import java.util.*;

@Repository
public class FiscalIr17Repository {
    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;
    private final String sources;
    private final tools.jackson.databind.json.JsonMapper json = tools.jackson.databind.json.JsonMapper.builder().build();
    public FiscalIr17Repository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        named = new NamedParameterJdbcTemplate(jdbc);
        try (var input = getClass().getResourceAsStream("/fiscal/ir17/sources.sql")) {
            if (input == null) throw new IllegalStateException("Faltan las fuentes de consulta IR-17");
            sources = new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (java.io.IOException e) { throw new IllegalStateException("No fue posible leer las fuentes IR-17", e); }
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
        named.queryForObject("SELECT pg_advisory_xact_lock(hashtextextended(CAST(:tenant AS text)||CAST(:company AS text)||:period||'IR17',0))", a, (r,n)->true);
    }
    public String sourceFingerprint(YearMonth period) {
        return named.queryForObject("WITH fuente AS ("+sources+") SELECT encode(sha256(convert_to(coalesce(string_agg(encode(sha256(convert_to(to_jsonb(f)::text,'UTF8')),'hex'),'' ORDER BY origen,origen_id,evento),''),'UTF8')),'hex') FROM fuente f", args(period), String.class);
    }
    public Object reconciliationReferences(YearMonth period) {
        var a=args(period);
        var result=new LinkedHashMap<String,Object>();
        result.put("alcance", "Referencias locales. Sin conciliación confirmada con OFV.");
        result.put("606", named.queryForList("SELECT id,hash,fecha::text fecha FROM fiscal_606_generacion WHERE tenant_id=:tenant AND empresa_id=:company AND periodo=:period ORDER BY fecha DESC,id LIMIT 1",a));
        result.put("609", named.queryForList("SELECT id,hash,fecha::text fecha FROM fiscal_609_generacion WHERE tenant_id=:tenant AND empresa_id=:company AND periodo=:period ORDER BY fecha DESC,id LIMIT 1",a));
        result.put("cierre",named.queryForList("SELECT id,estado,fecha_inicial::text,fecha_final::text,fecha_cierre::text FROM periodos_fiscales WHERE tenant_id=:tenant AND empresa_id=:company AND fecha_inicial<:hasta AND fecha_final>=:desde ORDER BY fecha_inicial,id",a));
        return result;
    }
    public Map<String,Long> signals(YearMonth period) {
        return named.queryForObject("WITH fuente AS ("+sources+") SELECT count(*) FILTER(WHERE evento='RETENCION' AND fecha IS NULL) sin_fecha, count(*) FILTER(WHERE evidencia->>'sinIsrVinculado'='true' AND estado NOT IN ('VOIDED','REVERTIDA')) candidatos, count(*) FILTER(WHERE origen='EXTERIOR_REFERENCIA') exterior FROM fuente",args(period),
            (r,n)->Map.of("SIN_FECHA_FISCAL",r.getLong(1),"CANDIDATOS_SIN_ISR",r.getLong(2),"EXTERIOR",r.getLong(3)));
    }
    public Snapshot capture(YearMonth period, String revision, Object evidence) {
        var a=args(period); a.put("revision",revision);
        var prior=latest(period);
        if (prior.isPresent() && prior.get().revision().equals(revision)) return prior.get();
        named.update("INSERT INTO fiscal_ir17_periodo(tenant_id,empresa_id,periodo) VALUES(:tenant,:company,:period) ON CONFLICT DO NOTHING",a);
        Long version=named.queryForObject("UPDATE fiscal_ir17_periodo SET ultima_version=ultima_version+1 WHERE tenant_id=:tenant AND empresa_id=:company AND periodo=:period RETURNING ultima_version",a,Long.class);
        a.put("snapshot", UUID.randomUUID()); a.put("version", version); a.put("author", TenantContext.principalActual().usuarioId()); a.put("authorName",TenantContext.principalActual().nombre());
        a.put("trace",com.citacloud.springboot.contacloud.app.errors.TraceContext.currentOrCreate()); a.put("context",json.writeValueAsString(evidence));
        named.update("INSERT INTO fiscal_ir17_snapshot(id,tenant_id,empresa_id,periodo,version,revision,contexto,autor,autor_nombre,trace_id) VALUES(:snapshot,:tenant,:company,:period,:version,:revision,CAST(:context AS jsonb),:author,:authorName,:trace)",a);
        named.update("INSERT INTO fiscal_ir17_hecho(id,tenant_id,empresa_id,snapshot_id,origen,origen_id,numero,evento,fecha,moneda,base,impuestos,importe,estado,relacionado,evidencia) SELECT gen_random_uuid(),:tenant,:company,:snapshot,origen,origen_id,numero,evento,fecha,moneda,base,impuestos,importe,estado,relacionado,evidencia FROM ("+sources+") hechos",a);
        named.update("UPDATE fiscal_ir17_snapshot SET sellado=TRUE WHERE tenant_id=:tenant AND empresa_id=:company AND id=:snapshot",a);
        return get((UUID)a.get("snapshot"));
    }
    public Optional<Snapshot> latest(YearMonth period) {
        return named.query("SELECT * FROM fiscal_ir17_snapshot WHERE sellado AND tenant_id=:tenant AND empresa_id=:company AND periodo=:period ORDER BY version DESC LIMIT 1",args(period),this::snapshot).stream().findFirst();
    }
    public Snapshot get(UUID id) {
        var p=TenantContext.principalActual();
        return jdbc.query("SELECT * FROM fiscal_ir17_snapshot WHERE sellado AND tenant_id=? AND empresa_id=? AND id=?",this::snapshot,p.tenantId(),p.empresaId(),id).stream().findFirst().orElseThrow(()->new RecursoNoEncontradoException("Consulta IR-17 no encontrada."));
    }
    private Snapshot snapshot(java.sql.ResultSet r,int n)throws java.sql.SQLException {
        var wrapper=json.readTree(r.getString("contexto"));
        return new Snapshot(r.getObject("id",UUID.class),YearMonth.parse(r.getString("periodo")),r.getLong("version"),r.getString("revision"),r.getObject("corte",OffsetDateTime.class),r.getObject("autor",UUID.class),r.getString("autor_nombre"),r.getString("trace_id"),json.treeToValue(wrapper.path("contexto"),Contexto.class));
    }
    public Pagina<Hecho> page(UUID snapshot,int page) {
        return page(snapshot,page,10);
    }
    public Pagina<Hecho> page(UUID snapshot,int page,int size) {
        get(snapshot); var p=TenantContext.principalActual();
        Long count=jdbc.queryForObject("SELECT count(*) FROM fiscal_ir17_hecho WHERE tenant_id=? AND empresa_id=? AND snapshot_id=?",Long.class,p.tenantId(),p.empresaId(),snapshot);
        var rows=jdbc.query("SELECT * FROM fiscal_ir17_hecho WHERE tenant_id=? AND empresa_id=? AND snapshot_id=? ORDER BY fecha NULLS LAST,id LIMIT ? OFFSET ?",this::fact,p.tenantId(),p.empresaId(),snapshot,size,(long)page*size);
        return new Pagina<>(rows,count==null?0:count,page,size);
    }
    public Hecho detail(UUID snapshot,UUID id) {
        get(snapshot); var p=TenantContext.principalActual();
        return jdbc.query("SELECT * FROM fiscal_ir17_hecho WHERE tenant_id=? AND empresa_id=? AND snapshot_id=? AND id=?",this::fact,p.tenantId(),p.empresaId(),snapshot,id).stream().findFirst().orElseThrow(()->new RecursoNoEncontradoException("Hecho IR-17 no encontrado."));
    }
    private Hecho fact(java.sql.ResultSet r,int n)throws java.sql.SQLException {
        return new Hecho(r.getObject("id",UUID.class),r.getString("origen"),r.getObject("origen_id",UUID.class),r.getString("numero"),r.getString("evento"),r.getObject("fecha",LocalDate.class),r.getString("moneda"),r.getBigDecimal("base"),r.getBigDecimal("impuestos"),r.getBigDecimal("importe"),r.getString("estado"),r.getObject("relacionado",UUID.class),r.getString("evidencia"));
    }
    public List<Grupo> groups(UUID snapshot) {
        get(snapshot); var p=TenantContext.principalActual();
        return jdbc.query("SELECT origen,evento,moneda,estado,evidencia->>'concepto' concepto,count(*) hechos,CASE WHEN count(base)=count(*) THEN sum(base) END base,CASE WHEN count(impuestos)=count(*) THEN sum(impuestos) END impuestos,CASE WHEN count(importe)=count(*) THEN sum(importe) END importe FROM fiscal_ir17_hecho WHERE tenant_id=? AND empresa_id=? AND snapshot_id=? GROUP BY origen,evento,moneda,estado,evidencia->>'concepto' ORDER BY origen,evento,moneda,estado,concepto",(r,n)->new Grupo(r.getString(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5),r.getLong(6),r.getBigDecimal(7),r.getBigDecimal(8),r.getBigDecimal(9)),p.tenantId(),p.empresaId(),snapshot);
    }
    public Pagina<Snapshot> history(YearMonth period,int page) {
        var a=args(period); a.put("offset",(long)page*10);
        Long count=named.queryForObject("SELECT count(*) FROM fiscal_ir17_snapshot WHERE sellado AND tenant_id=:tenant AND empresa_id=:company AND periodo=:period",a,Long.class);
        return new Pagina<>(named.query("SELECT * FROM fiscal_ir17_snapshot WHERE sellado AND tenant_id=:tenant AND empresa_id=:company AND periodo=:period ORDER BY version DESC LIMIT 10 OFFSET :offset",a,this::snapshot),count==null?0:count,page);
    }
}
