package com.citacloud.springboot.contacloud.app.services;

import com.citacloud.springboot.contacloud.app.repositories.*;
import com.citacloud.springboot.contacloud.app.security.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.*;
import org.springframework.transaction.support.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named="CONTACLOUD_POSTGRES_TESTS",matches="true")
class FiscalIr17PostgresTest {
    record Compra(UUID id,UUID proveedor,UUID moneda,UUID sucursal,UUID caja,UUID cuenta) {}
    Compra purchase(boolean foreign){
        UUID id=UUID.randomUUID(),supplier=UUID.randomUUID(),currency=UUID.randomUUID(),branch=UUID.randomUUID(),cash=UUID.randomUUID(),payable=UUID.randomUUID();
        jdbc.update("INSERT INTO sucursales(id,tenant_id,empresa_id,codigo,nombre) VALUES(?,?,?,'BTEST','IR17 TEST')",branch,principal.tenantId(),principal.empresaId());
        jdbc.update("INSERT INTO monedas(id,tenant_id,empresa_id,codigo_iso,nombre,simbolo) VALUES(?,?,?,'USD','TEST USD','$')",currency,principal.tenantId(),principal.empresaId());
        jdbc.update("INSERT INTO cajas(id,tenant_id,empresa_id,sucursal_id,moneda_id,codigo,nombre) VALUES(?,?,?,?,?,'CAJATEST','IR17 TEST')",cash,principal.tenantId(),principal.empresaId(),branch,currency);
        jdbc.update("INSERT INTO supplier(id,tenant_id,empresa_id,code,trade_name,supplier_type,created_by,updated_by) VALUES(?,?,?,'SUPTEST','PRIVADO PROVEEDOR',?,?,?)",supplier,principal.tenantId(),principal.empresaId(),foreign?"FOREIGN":"NATIONAL",principal.usuarioId(),principal.usuarioId());
        jdbc.update("INSERT INTO purchase_invoice(id,tenant_id,empresa_id,supplier_id,branch_id,supplier_invoice_number,normalized_supplier_invoice_number,internal_number,invoice_date,due_date,currency_id,subtotal,total,status,registered_at,registered_by,created_by,updated_by,payment_term_name_snapshot,payment_term_type_snapshot,payment_term_days_snapshot,financial_status) VALUES(?,?,?,?,?,'REF','REF','FPTEST',DATE '2026-10-01',DATE '2026-12-31',?,100000,100000,'REGISTERED','2026-10-01T12:00:00-04:00',?,?,?,'Crédito','CREDIT',90,'PENDING')",id,principal.tenantId(),principal.empresaId(),supplier,branch,currency,principal.usuarioId(),principal.usuarioId(),principal.usuarioId());
        jdbc.update("INSERT INTO accounts_payable(id,tenant_id,empresa_id,purchase_invoice_id,supplier_id,currency_id,due_date,original_amount,created_by) VALUES(?,?,?,?,?,?,DATE '2026-12-31',100000,?)",payable,principal.tenantId(),principal.empresaId(),id,supplier,currency,principal.usuarioId());
        return new Compra(id,supplier,currency,branch,cash,payable);
    }
    UUID payment(Compra f,YearMonth month,int amount,boolean assigned){
        UUID id=UUID.randomUUID();String number="P-"+id.toString().substring(0,12);
        jdbc.update("INSERT INTO supplier_payment(id,tenant_id,empresa_id,supplier_id,fecha,currency_id,monto,source_type,cash_register_id,status,idempotency_key,created_by,internal_number,payment_method,applied_amount,confirmed_at,confirmed_by,updated_by) VALUES(?,?,?,?,?,?,?,'CASH_REGISTER',?,?,?, ?,?,'CASH',?,'2026-11-02T12:00:00-04:00',?,?)",id,principal.tenantId(),principal.empresaId(),f.proveedor(),month.atDay(2),f.moneda(),amount,f.caja(),assigned?"APPLIED":"AVAILABLE",UUID.randomUUID(),principal.usuarioId(),number,assigned?amount:0,principal.usuarioId(),principal.usuarioId());
        if(assigned)jdbc.update("INSERT INTO supplier_payment_application(id,tenant_id,empresa_id,supplier_payment_id,purchase_invoice_id,accounts_payable_id,amount,applied_by,applied_at,previous_balance,remaining_balance) VALUES(?,?,?,?,?,?,?,?,?::timestamptz,100000,100000-?)",UUID.randomUUID(),principal.tenantId(),principal.empresaId(),id,f.id(),f.cuenta(),amount,principal.usuarioId(),month.atDay(2)+"T12:00:00-04:00",amount);return id;
    }
    @Test void partialPaymentsKeepOwnAmountsAndMissingRetentionIsAReviewNotAZero(){
        var f=purchase(false);payment(f,NOV,40000,true);payment(f,DEC,60000,true);
        var nov=service.actualizar(NOV);var dec=service.actualizar(DEC);
        var rows=service.hechosHistoricos(nov.id(),0).registros();assertThat(rows).hasSize(1);assertThat(rows.getFirst().importe()).isEqualByComparingTo("40000");assertThat(rows.getFirst().base()).isNull();
        assertThat(service.hechosHistoricos(dec.id(),0).registros()).hasSize(1).allMatch(h->h.importe().compareTo(new java.math.BigDecimal("60000"))==0);
        assertThat(nov.contexto().incidencias()).anyMatch(i->i.codigo().equals("ORIGIN_ELIGIBILITY_REVIEW"));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM retencion_aplicada WHERE tenant_id=? AND empresa_id=?",Long.class,principal.tenantId(),principal.empresaId())).isZero();
    }
    @Test void paymentWithoutAnInvoiceAssignmentIsStillObserved(){var f=purchase(false);payment(f,NOV,40000,false);var snap=service.actualizar(NOV);assertThat(service.hechosHistoricos(snap.id(),0).registros()).hasSize(1).allMatch(h->h.relacionado()==null&&h.importe().compareTo(new java.math.BigDecimal("40000"))==0);assertThat(snap.contexto().incidencias()).anyMatch(i->i.codigo().equals("ORIGIN_ELIGIBILITY_REVIEW"));}
    @Test void foreignPaymentWithNoPositiveRetentionDoesNotDisappearOrBecomeR9c(){
        var f=purchase(true);var pay=payment(f,NOV,40000,true);UUID app=jdbc.queryForObject("SELECT id FROM supplier_payment_application WHERE tenant_id=? AND empresa_id=? AND supplier_payment_id=?",UUID.class,principal.tenantId(),principal.empresaId(),pay);
        UUID exterior=UUID.randomUUID();String payload=FiscalExteriorService.json(Map.of("id",exterior,"pagoId",pay,"documentoId",f.id(),"proveedorId",f.proveedor(),"numero","FPTEST","moneda","USD","original",40000,"isr",0,"retenciones",List.of()));
        jdbc.update("INSERT INTO fiscal_609_hecho(id,tenant_id,empresa_id,aplicacion_id,pago_id,documento_id,proveedor_id,sucursal_id,fecha,snapshot,usuario_id,trace_id) VALUES(?,?,?,?,?,?,?,?,?,?::jsonb,?,'IR17TEST')",exterior,principal.tenantId(),principal.empresaId(),app,pay,f.id(),f.proveedor(),f.sucursal(),NOV.atDay(2),payload,principal.usuarioId());
        var snap=service.actualizar(NOV);var c=service.consultar(NOV,0);assertThat(c.hechos().total()).isEqualTo(2);
        assertThat(c.observados()).extracting(g->g.origen()).contains("EXTERIOR_REFERENCIA","PAGO_CANDIDATO");assertThat(c.observados()).allMatch(g->g.impuestos()==null);
        assertThat(snap.contexto().estadoR9c()).isEqualTo("PENDIENTE_VERIFICACION");assertThat(snap.contexto().incidencias()).anyMatch(i->i.codigo().equals("FOREIGN_TREATMENT_UNVERIFIED"));
        assertThat(c.hechos().registros()).allMatch(h->!h.evidencia().contains("PRIVADO PROVEEDOR"));
    }
    @Test void emptyPeriodRemainsUnknownAndRepeatedCaptureIsIdempotent(){
        var first=service.actualizar(NOV);var c=service.consultar(NOV,0);
        assertThat(c.hechos().total()).isZero();assertThat(c.snapshot().contexto().obligacion()).isEqualTo("PENDIENTE");
        assertThat(c.snapshot().contexto().retenciones()).allMatch(x->x.valor()==null);
        assertThat(service.actualizar(NOV).id()).isEqualTo(first.id());assertThat(service.historial(NOV,0).total()).isEqualTo(1);
        assertThat(c.capacidades().puedePreparar()).isFalse();verify(audit,times(1)).registrar(anyString(),anyString(),any(),anyString());
    }
    @Test void historicalTaxDirectionAndReversalsNeverBecomeOneOfficialTotal(){
        var isr=retention("ISR","PRACTICADA");retention("ISR","SUFRIDA");retention("ITBIS","PRACTICADA");
        var nov=service.actualizar(NOV);service.actualizar(DEC);
        jdbc.update("INSERT INTO retencion_reversion(id,tenant_id,empresa_id,aplicada_id,fecha,motivo,usuario_id,trace_id) VALUES(?,?,?,?,?,'TEST rollback',?,'IR17TEST')",UUID.randomUUID(),principal.tenantId(),principal.empresaId(),isr,DEC.atDay(2),principal.usuarioId());
        assertThat(service.consultar(NOV,0).obsoleto()).isTrue();assertThat(service.consultar(DEC,0).obsoleto()).isTrue();
        assertThat(service.hechosHistoricos(nov.id(),0).registros()).hasSize(3).allMatch(h->h.importe().signum()>0);
        var december=service.actualizar(DEC);var rows=service.hechosHistoricos(december.id(),0).registros();
        assertThat(rows).hasSize(1);assertThat(rows.getFirst().importe()).isEqualByComparingTo("-10");assertThat(rows.getFirst().relacionado()).isEqualTo(isr);
        assertThat(service.consultar(NOV,0).observados()).extracting(x->x.origen()).containsExactlyInAnyOrder("RETENCION_PRACTICADA_ISR","RETENCION_SUFRIDA_ISR","RETENCION_PRACTICADA_ITBIS");
    }
    @Test void currentRuleChangesDoNotRecalculateAppliedHistory(){
        retention("ISR","PRACTICADA");var first=service.actualizar(NOV);
        jdbc.update("UPDATE regla_retencion SET tasa=25,nombre='CAMBIO ACTUAL' WHERE tenant_id=? AND empresa_id=?",principal.tenantId(),principal.empresaId());
        assertThat(service.consultar(NOV,0).obsoleto()).isFalse();assertThat(service.actualizar(NOV).id()).isEqualTo(first.id());
        var h=service.hechosHistoricos(first.id(),0).registros().getFirst();assertThat(h.impuestos()).isEqualByComparingTo("10");assertThat(h.evidencia()).contains("TEST IR17").doesNotContain("CAMBIO ACTUAL");
    }
    @Test void missingFiscalDateIsNotReplacedByRegistrationDate(){
        var rule=UUID.randomUUID();jdbc.update("INSERT INTO regla_retencion(id,tenant_id,empresa_id,codigo,nombre,tipo,tasa,base,aplicacion,direccion,creado_por,actualizado_por) VALUES(?,?,?,'NULLDATE','TEST','ISR',10,'MONTO_GRAVADO','VENTAS','PRACTICADA',?,?)",rule,principal.tenantId(),principal.empresaId(),principal.usuarioId(),principal.usuarioId());
        jdbc.update("INSERT INTO retencion_aplicada(id,tenant_id,empresa_id,regla_id,origen_tipo,origen_id,origen_numero,moneda,direccion,tipo_snapshot,nombre_snapshot,tasa_snapshot,base_snapshot,base_importe,importe,modo,aplicada_por,trace_id,aplicada_en) VALUES(?,?,?,?,'VENTA',?,'LEGACY','USD','PRACTICADA','ISR','TEST',10,'MONTO_GRAVADO',100,10,'MANUAL',?,'IR17TEST','2026-11-20T15:00:00-04:00')",UUID.randomUUID(),principal.tenantId(),principal.empresaId(),rule,UUID.randomUUID(),principal.usuarioId());
        var snapshot=service.actualizar(NOV);assertThat(service.hechosHistoricos(snapshot.id(),0).registros().getFirst().fecha()).isNull();
        assertThat(snapshot.contexto().incidencias()).anyMatch(x->x.codigo().equals("RETENTION_DATE_UNVERIFIED"));
    }
    @Test void companyAndTenantManipulationCannotAccessAnotherHistoryOrEvidence(){
        retention("ISR","PRACTICADA");var snap=service.actualizar(NOV);var fact=service.hechosHistoricos(snap.id(),0).registros().getFirst();
        login(actor(principal.usuarioId(),principal.tenantId(),createCompany(principal.tenantId())));
        assertThatThrownBy(()->service.historico(snap.id())).isInstanceOf(RecursoNoEncontradoException.class);
        assertThatThrownBy(()->service.detalle(snap.id(),fact.id())).isInstanceOf(RecursoNoEncontradoException.class);
        assertThatThrownBy(()->service.vistaPrevia(snap.id())).isInstanceOf(RecursoNoEncontradoException.class);
        login(actor(principal.usuarioId(),UUID.randomUUID(),principal.empresaId()));
        assertThatThrownBy(()->service.hechosHistoricos(snap.id(),0)).isInstanceOf(RecursoNoEncontradoException.class);
    }
    @Test void failedAuditRollsBackSnapshotAndFacts(){
        retention("ISR","PRACTICADA");var broken=mock(AuditoriaService.class);doThrow(new IllegalStateException("TEST audit rollback")).when(broken).registrar(anyString(),anyString(),any(),anyString());
        var template=new TransactionTemplate(manager);template.setPropagationBehavior(TransactionDefinition.PROPAGATION_NESTED);
        assertThatThrownBy(()->template.execute(status->build(repo,broken).actualizar(NOV))).isInstanceOf(IllegalStateException.class);
        assertThat(repo.history(NOV,0).total()).isZero();assertThat(jdbc.queryForObject("SELECT count(*) FROM fiscal_ir17_hecho WHERE tenant_id=? AND empresa_id=?",Long.class,principal.tenantId(),principal.empresaId())).isZero();
    }
    @Test void sourceChangeAffectsOnlyItsMonthAndHistoricalContextSurvives(){
        var old=service.actualizar(NOV);service.actualizar(DEC);retention("ISR","PRACTICADA");
        assertThat(service.consultar(NOV,0).obsoleto()).isTrue();assertThat(service.consultar(DEC,0).obsoleto()).isFalse();
        var next=service.actualizar(NOV);assertThat(next.version()).isGreaterThan(old.version());assertThat(service.hechosHistoricos(old.id(),0).total()).isZero();assertThat(service.hechosHistoricos(next.id(),0).total()).isEqualTo(1);
    }
    static PGSimpleDataSource ds;
    static final YearMonth NOV=YearMonth.of(2026,11),DEC=YearMonth.of(2026,12);
    JdbcTemplate jdbc; DataSourceTransactionManager manager; TransactionStatus tx;
    TenantPrincipal principal; FiscalIr17Repository repo; FiscalIr17Service service; AuditoriaService audit;
    EmpresaModuloService modules;
    @BeforeAll static void migrate()throws Exception{
        ds=new PGSimpleDataSource();ds.setURL(System.getenv().getOrDefault("DB_URL","jdbc:postgresql://localhost:5432/conta_cloud"));ds.setUser(System.getenv().getOrDefault("DB_USERNAME","postgres"));ds.setPassword(System.getenv("DB_PASSWORD"));
        try(var c=ds.getConnection();var st=c.createStatement();var r=st.executeQuery("select current_database()")){r.next();assertThat(r.getString(1)).isEqualTo("conta_cloud");}
        org.flywaydb.core.Flyway.configure().dataSource(ds).locations("filesystem:src/main/resources/db/migration").load().migrate();
    }
    @BeforeEach void setup(){
        jdbc=new JdbcTemplate(ds);manager=new DataSourceTransactionManager(ds);tx=manager.getTransaction(new DefaultTransactionDefinition());
        var row=jdbc.queryForMap("SELECT e.tenant_id,u.id usuario FROM empresas e JOIN usuario_empresa ue ON ue.empresa_id=e.id JOIN usuarios u ON u.id=ue.usuario_id ORDER BY e.id LIMIT 1");
        UUID tenant=(UUID)row.get("tenant_id"),company=createCompany(tenant);
        principal=actor((UUID)row.get("usuario"),tenant,company);login(principal);
        modules=mock(EmpresaModuloService.class);when(modules.habilitado(anyString())).thenReturn(true);
        audit=mock(AuditoriaService.class);repo=new FiscalIr17Repository(jdbc);service=build(repo,audit);
    }
    FiscalIr17Service build(FiscalIr17Repository r,AuditoriaService a){return new FiscalIr17Service(r,new EmpresaFiscalRepository(jdbc),modules,a);}
    TenantPrincipal actor(UUID user,UUID tenant,UUID company){return new TenantPrincipal(user,tenant,company,null,"TESTIR17","IR17 Tester","test","",true,true,Set.of(),Set.of("fiscal_ir17.ver","fiscal_ir17.preview","fiscal_ir17.validar","fiscal_ir17.preparar","EMPRESA_EDITAR"));}
    UUID createCompany(UUID tenant){var id=UUID.randomUUID();jdbc.update("INSERT INTO empresas(id,tenant_id,codigo,nombre,identificacion_fiscal,pais_codigo) VALUES(?,?,?,'TEST IR17 rollback','101111111','DO')",id,tenant,"IR17-"+id.toString().substring(0,10));return id;}
    static void login(TenantPrincipal p){SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(p,null,p.getAuthorities()));}
    @AfterEach void rollback(){try{if(tx!=null&&!tx.isCompleted())manager.rollback(tx);}finally{SecurityContextHolder.clearContext();}}
    UUID retention(String type,String direction){UUID rule=UUID.randomUUID(),id=UUID.randomUUID();jdbc.update("INSERT INTO regla_retencion(id,tenant_id,empresa_id,codigo,nombre,tipo,tasa,base,aplicacion,direccion,creado_por,actualizado_por) VALUES(?,?,?,?,?,?,10,'MONTO_GRAVADO','VENTAS',?,?,?)",rule,principal.tenantId(),principal.empresaId(),"IR17-"+rule.toString().substring(0,12),"TEST IR17",type,direction,principal.usuarioId(),principal.usuarioId());
        jdbc.update("INSERT INTO retencion_aplicada(id,tenant_id,empresa_id,regla_id,origen_tipo,origen_id,origen_numero,moneda,direccion,tipo_snapshot,nombre_snapshot,tasa_snapshot,base_snapshot,base_importe,importe,modo,aplicada_por,trace_id,fecha_fiscal) VALUES(?,?,?,?,'VENTA',?,'TEST IR17','DOP',?,?, 'TEST IR17',10,'MONTO_GRAVADO',100,10,'MANUAL',?,'IR17TEST',?)",id,principal.tenantId(),principal.empresaId(),rule,UUID.randomUUID(),direction,type,principal.usuarioId(),NOV.atDay(20));return id;}
    @Test void sealedSnapshotCannotBeEdited(){var s=service.actualizar(NOV);assertThatThrownBy(()->jdbc.update("UPDATE fiscal_ir17_snapshot SET contexto='{}'::jsonb WHERE id=?",s.id())).isInstanceOf(org.springframework.dao.DataAccessException.class).hasMessageContaining("inmutable");}
    @Test void sealedSnapshotCannotReceiveAdditionalFacts(){var s=service.actualizar(NOV);assertThatThrownBy(()->jdbc.update("INSERT INTO fiscal_ir17_hecho(id,tenant_id,empresa_id,snapshot_id,origen,origen_id,evento,estado,evidencia) VALUES(?,?,?,?, 'TEST',?,'TEST','TEST','{}')",UUID.randomUUID(),principal.tenantId(),principal.empresaId(),s.id(),UUID.randomUUID())).isInstanceOf(org.springframework.dao.DataAccessException.class).hasMessageContaining("no admite");}
    @Test void captureHonorsConcurrentCompanyPeriodFence()throws Exception{UUID existing=jdbc.queryForObject("SELECT id FROM empresas WHERE tenant_id=? AND id<>? ORDER BY id LIMIT 1",UUID.class,principal.tenantId(),principal.empresaId());var actor=actor(principal.usuarioId(),principal.tenantId(),existing);login(actor);repo.lock(NOV);try(var pool=Executors.newSingleThreadExecutor()){String result=pool.submit(()->{login(actor);try{var template=new TransactionTemplate(new DataSourceTransactionManager(ds));return template.execute(status->{status.setRollbackOnly();var j=new JdbcTemplate(ds);j.execute("set local lock_timeout='300ms'");try{new FiscalIr17Repository(j).lock(NOV);return "unexpected";}catch(org.springframework.dao.DataAccessException e){return ((java.sql.SQLException)e.getMostSpecificCause()).getSQLState();}});}finally{SecurityContextHolder.clearContext();}}).get(10,TimeUnit.SECONDS);assertThat(result).isEqualTo("55P03");}}
    @Test void hundredThousandFactsRemainPaginatedAndAggregatedInDatabase(){var initial=service.actualizar(NOV);UUID synthetic=UUID.randomUUID();jdbc.update("INSERT INTO fiscal_ir17_snapshot(id,tenant_id,empresa_id,periodo,version,revision,contexto,autor,autor_nombre,trace_id) SELECT ?,tenant_id,empresa_id,periodo,version+1,'TEST100K',contexto,autor,autor_nombre,'IR17TEST' FROM fiscal_ir17_snapshot WHERE id=?",synthetic,initial.id());jdbc.update("INSERT INTO fiscal_ir17_hecho(id,tenant_id,empresa_id,snapshot_id,origen,origen_id,numero,evento,fecha,moneda,base,impuestos,importe,estado,evidencia) SELECT gen_random_uuid(),?,?,?,'TEST_VOLUME',gen_random_uuid(),'TEST-'||n,'EMISION',DATE '2026-11-15','DOP',100,18,118,'TEST','{}'::jsonb FROM generate_series(1,100000)n",principal.tenantId(),principal.empresaId(),synthetic);jdbc.update("UPDATE fiscal_ir17_snapshot SET sellado=TRUE WHERE id=?",synthetic);long begin=System.nanoTime();var page=repo.page(synthetic,9999);var groups=repo.groups(synthetic);long elapsed=(System.nanoTime()-begin)/1_000_000;var larger=repo.page(synthetic,3999,25);assertThat(larger.total()).isEqualTo(100000);assertThat(larger.registros()).hasSize(25);assertThat(larger.tamano()).isEqualTo(25);assertThat(larger.registros().stream().map(h->h.id())).containsAll(page.registros().stream().map(h->h.id()).toList());assertThat(page.total()).isEqualTo(100000);assertThat(page.registros()).hasSize(10);assertThat(groups).hasSize(1);assertThat(groups.getFirst().importe()).isEqualByComparingTo("11800000");System.out.println("IR17_VOLUME_TEST facts=100000 pageSize=10 aggregateAndLastPageMs="+elapsed+" scope=rollback-fixture notP95=true");}

}
