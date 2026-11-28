package com.citacloud.springboot.contacloud.app.services;

import com.citacloud.springboot.contacloud.app.dto.*;
import com.citacloud.springboot.contacloud.app.models.SecuenciaFiscal;
import com.citacloud.springboot.contacloud.app.mappers.SecuenciaFiscalMapper;
import com.citacloud.springboot.contacloud.app.repositories.*;
import com.citacloud.springboot.contacloud.app.security.*;
import jakarta.persistence.EntityManager;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.jpa.*;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named="CONTACLOUD_POSTGRES_TESTS",matches="true")
class NcfPostgresTest {
    static PGSimpleDataSource ds;static JdbcTemplate jdbc;static LocalContainerEntityManagerFactoryBean factory;static JpaTransactionManager tm;static EntityManager em;
    final UUID tenant=UUID.randomUUID(),empresa=UUID.randomUUID(),tipo=UUID.randomUUID(),secuencia=UUID.randomUUID();
    SecuenciaFiscalAdminService admin;SecuenciaService numeros;
    @BeforeAll static void conectar(){
        ds=new PGSimpleDataSource();ds.setURL(System.getenv().getOrDefault("DB_URL","jdbc:postgresql://localhost:5432/conta_cloud"));ds.setUser(System.getenv().getOrDefault("DB_USERNAME","postgres"));ds.setPassword(System.getenv("DB_PASSWORD"));jdbc=new JdbcTemplate(ds);
        assertThat(jdbc.queryForObject("select current_database()",String.class)).isEqualTo("conta_cloud");
        var antes=jdbc.queryForList("select id,tipo_comprobante_id,valor_actual,numero_inicial,numero_final from secuencias order by id");
        Flyway.configure().dataSource(ds).locations("classpath:db/migration").load().migrate();
        assertThat(jdbc.queryForList("select id,tipo_comprobante_id,valor_actual,numero_inicial,numero_final from secuencias order by id")).isEqualTo(antes);
        factory=new LocalContainerEntityManagerFactoryBean();factory.setDataSource(ds);factory.setPackagesToScan("com.citacloud.springboot.contacloud.app.models");factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());factory.setJpaPropertyMap(Map.of("hibernate.hbm2ddl.auto","validate","hibernate.physical_naming_strategy","org.hibernate.boot.model.naming.PhysicalNamingStrategySnakeCaseImpl"));factory.afterPropertiesSet();em=SharedEntityManagerCreator.createSharedEntityManager(factory.getObject());tm=new JpaTransactionManager(factory.getObject());tm.setDataSource(ds);
    }
    @AfterAll static void cerrar(){if(factory!=null)factory.destroy();}
    @BeforeEach void preparar(){
        login(tenant,empresa);var repos=new JpaRepositoryFactory(em);admin=new SecuenciaFiscalAdminService(repos.getRepository(SecuenciaFiscalRepository.class),repos.getRepository(TipoComprobanteFiscalRepository.class),new SecuenciaFiscalMapper(),mock(AuditoriaService.class));numeros=new SecuenciaService(jdbc,mock(AuditoriaService.class));
        tx(()->{jdbc.update("insert into empresas(id,tenant_id,codigo,nombre) values (?,?,?,'Prueba NCF')",empresa,tenant,"NCF-"+empresa.toString().substring(0,8));jdbc.update("insert into tipos_comprobantes_fiscales(id,tenant_id,empresa_id,codigo,nombre,prefijo,tipo,reglas_secuencia,activo,creado_en,actualizado_en) values (?,?,?,'CF','Crédito fiscal','B01','FISCAL','{}',true,current_timestamp,current_timestamp)",tipo,tenant,empresa);jdbc.update("insert into secuencias(id,tenant_id,empresa_id,tipo_comprobante_id,codigo,numero_inicial,valor_actual,numero_final,longitud,activo,creado_en,actualizado_en) values (?,?,?,?,'TEST',1,124,1000,8,true,current_timestamp,current_timestamp)",secuencia,tenant,empresa,tipo);});
    }
    @AfterEach void limpiar(){login(tenant,empresa);tx(()->{jdbc.update("delete from secuencias where empresa_id=?",empresa);jdbc.update("delete from tipos_comprobantes_fiscales where empresa_id=?",empresa);for(String tabla:List.of("cuenta_contable_clave_empresa","configuracion_contable_modulo","configuracion_contable","cuenta_contable","condiciones_pago","unit_of_measure","inventory_adjustment_reason","sales_payment_method","sales_return_reason"))jdbc.update("delete from "+tabla+" where empresa_id=?",empresa);jdbc.update("delete from auditoria where empresa_id=?",empresa);jdbc.update("delete from empresas where id=?",empresa);});SecurityContextHolder.clearContext();}
    @Test void cargaExistentesYFiltraDisponibilidadEnBackend(){tx(()->{var page=admin.buscarEstado("B01","Activa",0,10);assertThat(page.getTotalElements()).isEqualTo(1);assertThat(page.getContent().getFirst().numeroActual()).isEqualTo(124);assertThat(page.getContent().getFirst().disponibles()).isEqualTo(876);});}
    @Test void creaPersisteYConservaRelacion(){tx(()->{admin.cambiarEstado(secuencia,false);var x=admin.crear(new SecuenciaFiscalInput(tipo,1001,2000L,LocalDate.now().plusYears(1)));em.flush();assertThat(admin.obtener(x.id()).vencimiento()).isEqualTo(LocalDate.now().plusYears(1));assertThat(admin.obtener(x.id()).comprobanteId()).isEqualTo(tipo);});}
    @Test void asignaDosNumerosDistintosYNoRetrocedeAlDesactivar(){var valores=new ArrayList<String>();tx(()->valores.add(numeros.siguiente(secuencia)));tx(()->valores.add(numeros.siguiente(secuencia)));tx(()->{admin.cambiarEstado(secuencia,false);admin.cambiarEstado(secuencia,true);});assertThat(valores).containsExactly("B0100000125","B0100000126");assertThat(actual()).isEqualTo(126);}
    @Test void agotamientoVencimientoEInactividadBloqueanAsignacion(){
        tx(()->jdbc.update("update secuencias set valor_actual=1000 where id=?",secuencia));assertThatThrownBy(()->tx(()->numeros.siguiente(secuencia))).hasMessageContaining("agotada");
        tx(()->jdbc.update("update secuencias set valor_actual=124,fecha_vencimiento=? where id=?",LocalDate.now().minusDays(1),secuencia));assertThatThrownBy(()->tx(()->numeros.siguiente(secuencia))).hasMessageContaining("vencida");
        tx(()->jdbc.update("update secuencias set fecha_vencimiento=null,activo=false where id=?",secuencia));assertThatThrownBy(()->tx(()->numeros.siguiente(secuencia))).hasMessageContaining("inactivo");assertThat(actual()).isEqualTo(124);
    }
    @Test void rollbackNoConfirmaUnNumero(){assertThatThrownBy(()->tx(()->{numeros.siguiente(secuencia);throw new ReglaNegocioException("Prueba rollback");})).hasMessageContaining("rollback");assertThat(actual()).isEqualTo(124);}
    @Test void tenantYCompanyAjenosNoConsultanNiConsumen(){for(var scope:List.of(new UUID[]{UUID.randomUUID(),empresa},new UUID[]{tenant,UUID.randomUUID()})){login(scope[0],scope[1]);tx(()->assertThat(admin.buscarEstado("","Todos",0,10).getTotalElements()).isZero());assertThatThrownBy(()->tx(()->admin.obtener(secuencia))).isInstanceOf(RecursoNoEncontradoException.class);assertThatThrownBy(()->tx(()->numeros.siguiente(secuencia))).isInstanceOf(RecursoNoEncontradoException.class);assertThatThrownBy(()->tx(()->admin.crear(new SecuenciaFiscalInput(tipo,1001,2000L)))).isInstanceOf(ReglaNegocioException.class);}assertThat(actual()).isEqualTo(124);}
    @Test void cuarentaAsignacionesConcurrentesNoDuplicanNumeros() throws Exception {
        var pool=Executors.newFixedThreadPool(8);var inicio=new CountDownLatch(1);List<Future<String>> tareas=new ArrayList<>();
        try{for(int i=0;i<40;i++)tareas.add(pool.submit(()->{login(tenant,empresa);try{inicio.await();return new TransactionTemplate(tm).execute(s->numeros.siguiente(secuencia));}finally{SecurityContextHolder.clearContext();}}));inicio.countDown();Set<String> resultados=new HashSet<>();for(var t:tareas)resultados.add(t.get(25,TimeUnit.SECONDS));assertThat(resultados).hasSize(40);assertThat(actual()).isEqualTo(164);}finally{pool.shutdownNow();}
    }
    @Test void indiceDbImpideDosSecuenciasActivas(){assertThatThrownBy(()->tx(()->jdbc.update("insert into secuencias(id,tenant_id,empresa_id,tipo_comprobante_id,codigo,numero_inicial,valor_actual,numero_final,longitud,activo,creado_en,actualizado_en) values (?,?,?,?,'DUP',1001,1000,2000,8,true,current_timestamp,current_timestamp)",UUID.randomUUID(),tenant,empresa,tipo))).isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);}
    private long actual(){return jdbc.queryForObject("select valor_actual from secuencias where id=?",Long.class,secuencia);}
    private static void tx(Runnable r){new TransactionTemplate(tm).executeWithoutResult(s->r.run());}
    private static void login(UUID tenant,UUID empresa){var p=new TenantPrincipal(UUID.randomUUID(),tenant,empresa,null,"TEST","Prueba","test","",true,true,Set.of(),Set.of("secuencias.ver","secuencias.crear","secuencias.editar","secuencias.desactivar"));SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(p,null,p.getAuthorities()));}
}



