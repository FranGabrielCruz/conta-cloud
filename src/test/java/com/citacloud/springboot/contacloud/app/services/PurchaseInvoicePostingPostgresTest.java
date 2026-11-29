package com.citacloud.springboot.contacloud.app.services;

import com.citacloud.springboot.contacloud.app.dto.*;
import com.citacloud.springboot.contacloud.app.dto.ConfiguracionMotorDto.Modulo;
import com.citacloud.springboot.contacloud.app.models.*;
import com.citacloud.springboot.contacloud.app.repositories.*;
import com.citacloud.springboot.contacloud.app.mappers.FacturaProveedorMapper;
import com.citacloud.springboot.contacloud.app.security.*;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.orm.jpa.*;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionTemplate;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named="CONTACLOUD_POSTGRES_TESTS",matches="true")
class PurchaseInvoicePostingPostgresTest {
 private RetencionOperacionService motorRetenciones;
 @Test void exterior609ConfirmacionesConcurrentesNoDuplicanHechos() throws Exception {
  var tx=new TransactionTemplate(tm);var borrador=tx.execute(t->{
   preparar();recursosYCliente();operador();j.update("UPDATE monedas SET codigo_iso='DOP' WHERE id=? AND empresa_id=?",moneda,empresa);j.update("UPDATE supplier SET supplier_type='FOREIGN',tax_identification='US-LOCK',fiscal_country='840',foreign_tax_type='2' WHERE id=? AND empresa_id=?",proveedor,empresa);em.clear();
   var f=compras.create(input(false,null,"EXTERIOR-CONCURRENTE"));new FiscalExteriorService(j,new AuditoriaService(j)).configurarDocumento(f.id(),new Fiscal609Dto.Clasificacion("02","21",false),f.version());em.clear();f=compras.register(f.id(),compras.get(f.id()).version());pagos.integrarFiscal609(new Fiscal609HechoService(j,new AuditoriaService(j)));
   return pagos.create(new PagoProveedorInput(proveedor,fecha,moneda,new BigDecimal("100"),MedioPagoMovimiento.BANK_TRANSFER,TipoCuentaDinero.BANK_ACCOUNT,banco,null,null,null,List.of(new PagoProveedorInput.Aplicacion(f.id(),new BigDecimal("100"))),null,UUID.randomUUID()));
  });
  var lista=new CountDownLatch(1);var liberar=new CountDownLatch(1);
  try(var pool=Executors.newVirtualThreadPerTaskExecutor()){
   var primera=pool.submit(()->{operador();try{tx.executeWithoutResult(t->{t.setRollbackOnly();pagos.confirm(borrador.id(),borrador.version());assertThat(contar("fiscal_609_hecho")).isEqualTo(1);lista.countDown();esperar(liberar);});}finally{lista.countDown();SecurityContextHolder.clearContext();}});
   try{esperar(lista);var segunda=pool.submit(()->{operador();try{assertThatThrownBy(()->tx.executeWithoutResult(t->{j.execute("SET LOCAL lock_timeout='300ms'");pagos.confirm(borrador.id(),borrador.version());})).hasRootCauseInstanceOf(org.postgresql.util.PSQLException.class);}finally{SecurityContextHolder.clearContext();}});segunda.get(15,TimeUnit.SECONDS);}finally{liberar.countDown();}
   primera.get(15,TimeUnit.SECONDS);operador();assertThat(contar("fiscal_609_hecho")).isZero();tx.executeWithoutResult(t->{t.setRollbackOnly();pagos.confirm(borrador.id(),borrador.version());pagos.confirm(borrador.id(),borrador.version());assertThat(contar("fiscal_609_hecho")).isEqualTo(1);});
  }finally{liberar.countDown();tx.executeWithoutResult(t->{
   for(String tabla:List.of("auditoria","operaciones_idempotentes","supplier_payment_draft_allocation","supplier_payment","supplier_payment_sequence","accounts_payable","purchase_invoice","purchase_invoice_sequence","customer","warehouse","cuentas_bancarias","supplier","product","configuracion_contable_modulo","cuenta_contable_clave_empresa","asiento_secuencia","periodos_fiscales","cuenta_contable","configuracion_contable","sucursales","usuarios","monedas","condiciones_pago","unit_of_measure","inventory_adjustment_reason","sales_payment_method","sales_return_reason"))j.update("DELETE FROM "+tabla+" WHERE empresa_id=?",empresa);
   j.update("DELETE FROM empresas WHERE tenant_id=? AND id=?",tenant,empresa);
  });}
 }

 @Test void anulaciones608ConservanOrigenIdempotenciaYPeriodoCompleto(){
  ejecutar(()->{
   preparar();activarSeis();recursosYCliente();facturaCliente();integrarRetenciones();autenticar(tenant,empresa,Set.of("facturas.cobrar","facturas.ver","facturas.anular","secuencias.ver","secuencias.anular_comprobante","fiscal_608.ver","fiscal_608.generar"));
   j.update("UPDATE empresas SET identificacion_fiscal='101010101' WHERE tenant_id=? AND id=?",tenant,empresa);
   UUID tipo=UUID.randomUUID(),secuencia=UUID.randomUUID();j.update("INSERT INTO tipos_comprobantes_fiscales(id,tenant_id,empresa_id,codigo,nombre,prefijo,tipo) VALUES(?,?,?,'B01-608','Crédito fiscal','B01','VENTA')",tipo,tenant,empresa);
   j.update("INSERT INTO secuencias(id,tenant_id,empresa_id,tipo_comprobante_id,codigo,valor_actual,longitud,numero_final,fecha_vencimiento) VALUES(?,?,?,?,'RANGO-608',0,8,100,?)",secuencia,tenant,empresa,tipo,fecha.withDayOfMonth(30));
   j.update("UPDATE secuencias SET sucursal_id=? WHERE tenant_id=? AND empresa_id=? AND id=?",sucursal,tenant,empresa,secuencia);
   var repo608=new Fiscal608Repository(j);var audit=new AuditoriaService(j);var idem=new IdempotentOperationService(j,new io.micrometer.core.instrument.simple.SimpleMeterRegistry(),5000);var registro=new ComprobanteFiscalRegistroService(j,repo608,audit);var modulos=mock(EmpresaModuloService.class);when(modulos.habilitado(anyString())).thenReturn(true);var anulaciones=new AnulacionFiscalService(j,repo608,audit,idem,modulos,posting,motorRetenciones);
   registro.emitirFactura(facturaCliente,tipo);var emitido=registro.porFactura(facturaCliente);assertThat(emitido.ncf()).isEqualTo("B0100000001");var solicitud=new Fiscal608Dto.Anular(fecha.withDayOfMonth(29),"04","Corrección de prueba",emitido.version(),UUID.randomUUID());UUID id=anulaciones.anular(emitido.id(),solicitud);assertThat(anulaciones.anular(emitido.id(),solicitud)).isEqualTo(id);assertThat(j.queryForObject("SELECT status FROM sales_invoice WHERE id=? AND empresa_id=?",String.class,facturaCliente,empresa)).isEqualTo("VOIDED");assertThat(j.queryForObject("SELECT status FROM customer_accounts_receivable WHERE id=? AND empresa_id=?",String.class,cuentaCobrar,empresa)).isEqualTo("VOIDED");
   for(int i=2;i<=13;i++){String ncf="B01"+String.format(java.util.Locale.ROOT,"%08d",i);registro.conservarNumero(secuencia,ncf);var c=repo608.comprobante(j.queryForObject("SELECT id FROM comprobante_fiscal_emitido WHERE tenant_id=? AND empresa_id=? AND ncf=?",UUID.class,tenant,empresa,ncf),false);assertThat(c.sucursalId()).isEqualTo(sucursal);anulaciones.anular(c.id(),new Fiscal608Dto.Anular(java.time.LocalDate.now(java.time.ZoneId.of("America/Santo_Domingo")),"04",null,c.version(),UUID.randomUUID()));}
   // Los números suministrados al registro provienen aquí del fixture; no simulan avanzar ni rebobinar el contador.
   assertThat(j.queryForObject("SELECT valor_actual FROM secuencias WHERE id=?",Long.class,secuencia)).isEqualTo(1);
   j.execute("SET CONSTRAINTS ALL IMMEDIATE");var reporte=new Fiscal608Service(repo608,new Fiscal608Formato(),j,idem,audit);var mes=java.time.YearMonth.from(fecha);var c=reporte.consultar(new Fiscal608Dto.Filtro(mes,null,null,"",0,10));assertThat(c.registros()).hasSize(10);assertThat(c.resumen().comprobantes()).isEqualTo(13);assertThat(c.resumen().errores()).isZero();assertThat(reporte.consultar(new Fiscal608Dto.Filtro(mes,"01",null,"no coincide",0,10)).resumen()).isEqualTo(c.resumen());var g=reporte.generar(new Fiscal608Dto.Generar(mes,UUID.randomUUID()));assertThat(new String(reporte.descargar(g.id()).contenido(),java.nio.charset.StandardCharsets.US_ASCII).lines()).hasSize(14);var restringido=new TenantPrincipal(user,tenant,empresa,null,"TEST","Prueba","operador","",true,false,Set.of(UUID.randomUUID()),TenantContext.principalActual().permisos());SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(restringido,null,restringido.getAuthorities()));assertThat(reporte.consultar(new Fiscal608Dto.Filtro(mes,null,null,"",0,10)).registros()).isEmpty();assertThatThrownBy(()->registro.conservarNumero(secuencia,"B0100000014")).isInstanceOf(RecursoNoEncontradoException.class);autenticar(UUID.randomUUID(),empresa,Set.of("fiscal_608.ver","fiscal_608.generar"));assertThat(reporte.consultar(new Fiscal608Dto.Filtro(mes,null,null,"",0,10)).registros()).isEmpty();assertThatThrownBy(()->reporte.descargar(g.id())).isInstanceOf(RecursoNoEncontradoException.class);
  });
 }

 @Test void exterior609IntegraPagosParcialesRetencionesHistoricoYReporteCompleto(){
  ejecutar(()->{
   preparar();activarSeis();recursosYCliente();integrarRetenciones();
   autenticar(tenant,empresa,Set.of("facturas_proveedores.registrar","facturas_proveedores.ver","pagos_proveedores.confirmar","pagos_proveedores.ver","fiscal_retenciones.aplicar","fiscal_609.ver","fiscal_609.generar"));
   j.update("UPDATE empresas SET identificacion_fiscal='101010101' WHERE id=? AND tenant_id=?",empresa,tenant);
   j.update("UPDATE monedas SET codigo_iso='DOP' WHERE id=? AND empresa_id=?",moneda,empresa);em.clear();
   j.update("UPDATE supplier SET supplier_type='FOREIGN',tax_identification='US-ABC-009',tax_identification_normalized='USABC009',fiscal_country='840',foreign_tax_type='2' WHERE id=? AND empresa_id=?",proveedor,empresa);em.clear();
   var f=compras.create(input(false,null,"EXTERIOR-PARCIAL"));
   var exterior=new FiscalExteriorService(j,new AuditoriaService(j));exterior.configurarDocumento(f.id(),new Fiscal609Dto.Clasificacion("02","21",false),f.version());em.clear();
   f=compras.register(f.id(),compras.get(f.id()).version());
   var fuente=new Fiscal609Repository(new NamedParameterJdbcTemplate(j));var reporte=new Fiscal609Service(fuente,new Fiscal609Formato(),j,new IdempotentOperationService(j,new io.micrometer.core.instrument.simple.SimpleMeterRegistry(),5000),new AuditoriaService(j));
   var mes=java.time.YearMonth.from(fecha);assertThat(reporte.consultar(new Fiscal609Dto.Filtro(mes,null,null,"",0,10)).resumen().pagos()).isZero();
   pagos.integrarFiscal609(new Fiscal609HechoService(j,new AuditoriaService(j)));
   var reglas=new RetencionService(repo(ReglaRetencionRepository.class),new com.citacloud.springboot.contacloud.app.mappers.RetencionMapper(),j,new AuditoriaService(j),new IdempotentOperationService(j,new io.micrometer.core.instrument.simple.SimpleMeterRegistry(),5000));
   var regla=reglas.crear(new RetencionDto.Entrada("ISR exterior",TiposRetencion.Tipo.ISR,BigDecimal.TEN,TiposRetencion.Base.IMPORTE_SERVICIO,TiposRetencion.Aplicacion.COMPRAS_PAGOS,TiposRetencion.Direccion.PRACTICADA,null,true,null,UUID.randomUUID(),"03",TiposRetencion.Momento.PAGO,TiposRetencion.PoliticaParcial.PROPORCIONAL));
   for(int i=0;i<13;i++){
    var importe=new BigDecimal(i==12?"16":"7");var pago=pagos.create(new PagoProveedorInput(proveedor,fecha,moneda,importe,MedioPagoMovimiento.BANK_TRANSFER,TipoCuentaDinero.BANK_ACCOUNT,banco,null,null,null,List.of(new PagoProveedorInput.Aplicacion(f.id(),importe)),null,UUID.randomUUID()));
    motorRetenciones.seleccionar(new RetencionOperacionDto.Elegir(TiposRetencion.Operacion.PAGO,pago.id(),f.id(),regla.id(),regla.version()));
    pagos.confirm(pago.id(),pago.version());pagos.confirm(pago.id(),pago.version());
   }
   var c=reporte.consultar(new Fiscal609Dto.Filtro(mes,null,null,"",0,10));assertThat(c.registros()).hasSize(10);assertThat(c.resumen().pagos()).isEqualTo(13);assertThat(c.resumen().monto()).isEqualByComparingTo("100");assertThat(c.resumen().isr()).isEqualByComparingTo("10");assertThat(c.resumen().errores()).isZero();
   assertThat(reporte.consultar(new Fiscal609Dto.Filtro(mes,"724",null,"no coincide",0,10)).resumen()).isEqualTo(c.resumen());
   var segunda=reporte.consultar(new Fiscal609Dto.Filtro(mes,null,null,"",1,10));assertThat(segunda.registros()).hasSize(3);
   long asientos=contar("asiento_contable"),retenciones=contar("retencion_aplicada");
   var previo=reporte.previsualizar(mes);assertThat(reporte.historial(mes,0)).isEmpty();var solicitud=new Fiscal609Dto.Generar(mes,UUID.randomUUID());var g=reporte.generar(solicitud);assertThat(reporte.generar(solicitud)).isEqualTo(g);assertThat(reporte.descargar(g.id()).contenido()).isEqualTo(previo.contenido());assertThat(new String(previo.contenido(),java.nio.charset.StandardCharsets.ISO_8859_1).lines()).hasSize(14);
   reporte.generar(new Fiscal609Dto.Generar(mes,UUID.randomUUID()));assertThat(reporte.historial(mes,0)).hasSize(2);assertThat(reporte.consultar(new Fiscal609Dto.Filtro(mes,null,null,"",0,10)).resumen().estado()).isEqualTo("GENERADO");
   j.update("UPDATE supplier SET legal_name='Cambio posterior',fiscal_country='724' WHERE id=? AND empresa_id=?",proveedor,empresa);
   assertThat(reporte.detalle(mes,c.registros().getFirst().origen().id()).origen().pais()).isEqualTo("840");assertThat(contar("asiento_contable")).isEqualTo(asientos);assertThat(contar("retencion_aplicada")).isEqualTo(retenciones);
   var consulta606=new Fiscal606Repository(new NamedParameterJdbcTemplate(j));try(var datos=consulta606.periodo(TenantContext.principalActual(),mes)){assertThat(datos.toList()).isEmpty();}
   var id=c.registros().getFirst().origen().id();autenticar(UUID.randomUUID(),empresa,Set.of("fiscal_609.ver","fiscal_609.generar"));assertThat(reporte.consultar(new Fiscal609Dto.Filtro(mes,null,null,"",0,10)).registros()).isEmpty();assertThatThrownBy(()->reporte.detalle(mes,id)).isInstanceOf(RecursoNoEncontradoException.class);assertThatThrownBy(()->reporte.descargar(g.id())).isInstanceOf(RecursoNoEncontradoException.class);
   autenticar(tenant,UUID.randomUUID(),Set.of("fiscal_609.ver","fiscal_609.generar"));assertThat(reporte.consultar(new Fiscal609Dto.Filtro(mes,null,null,"",0,10)).resumen().pagos()).isZero();assertThatThrownBy(()->reporte.descargar(g.id())).isInstanceOf(RecursoNoEncontradoException.class);
  });
 }
 @Test void exterior609TasaHistoricaInversaYAnulacionDelPagoEliminaReportabilidad(){
  ejecutar(()->{
   preparar();activarSeis();recursosYCliente();operador();j.update("UPDATE supplier SET supplier_type='FOREIGN',tax_identification='ES-ABC',fiscal_country='724',foreign_tax_type='2' WHERE id=? AND empresa_id=?",proveedor,empresa);em.clear();
   var dop=UUID.randomUUID();j.update("INSERT INTO monedas(id,tenant_id,empresa_id,codigo_iso,nombre,simbolo,moneda_base) VALUES(?,?,?,'DOP','Peso','RD$',false)",dop,tenant,empresa);repo(TasaCambioRepository.class).saveAndFlush(new TasaCambio(tenant,empresa,moneda,dop,new BigDecimal("60"),fecha,true,user));
   var divisa=monedaExtranjera();var tasa=repo(TasaCambioRepository.class).saveAndFlush(new TasaCambio(tenant,empresa,moneda,divisa,new BigDecimal("0.4"),fecha,true,user));j.update("UPDATE cuentas_bancarias SET moneda_id=? WHERE id=? AND empresa_id=?",divisa,banco,empresa);em.clear();
   var f=compras.create(inputMoneda(divisa,"EXTERIOR-DIVISA"));new FiscalExteriorService(j,new AuditoriaService(j)).configurarDocumento(f.id(),new Fiscal609Dto.Clasificacion("02","21",false),f.version());em.clear();f=compras.register(f.id(),compras.get(f.id()).version());pagos.integrarFiscal609(new Fiscal609HechoService(j,new AuditoriaService(j)));
   var pago=pagos.createAndConfirm(new PagoProveedorInput(proveedor,fecha,divisa,new BigDecimal("40.01"),MedioPagoMovimiento.BANK_TRANSFER,TipoCuentaDinero.BANK_ACCOUNT,banco,null,null,null,List.of(new PagoProveedorInput.Aplicacion(f.id(),new BigDecimal("40.01"))),null,UUID.randomUUID()));
   var fuentes=new Fiscal609Repository(new NamedParameterJdbcTemplate(j));try(var datos=fuentes.periodo(java.time.YearMonth.from(fecha))){assertThat(datos.toList()).singleElement().satisfies(o->{assertThat(o.original()).isEqualByComparingTo("40.01");assertThat(o.tasa()).isEqualByComparingTo("2.5");assertThat(o.monto()).isEqualByComparingTo("100.025");assertThat(Fiscal609Formato.fiscal(o.monto(),o)).isEqualByComparingTo("6001.50");});}
   j.update("UPDATE tasas_cambio SET tasa=0.5 WHERE id=?",tasa.getId());try(var datos=fuentes.periodo(java.time.YearMonth.from(fecha))){assertThat(datos.findFirst().orElseThrow().tasa()).isEqualByComparingTo("2.5");}
   pagos.voidPayment(pago.id(),pago.version(),"Anulación de prueba");try(var datos=fuentes.periodo(java.time.YearMonth.from(fecha))){assertThat(datos.toList()).isEmpty();}assertThat(contar("fiscal_609_hecho")).isEqualTo(1);
  });
 }

 @Test void retencionAlDocumentoVentaLiquidaCreditoConHistoriaIndependiente(){retencionVentaDocumento(false);}
 @Test void retencionAlDocumentoVentaContadoConservaCobroNeto(){retencionVentaDocumento(true);}
 private void retencionVentaDocumento(boolean contado){
  ejecutar(()->{
   preparar();activarSeis();recursosYCliente();facturaCliente();integrarRetenciones();autenticar(tenant,empresa,Set.of("facturas.cobrar","facturas.ver","fiscal_retenciones.aplicar"));
   j.update("UPDATE sales_invoice SET subtotal=100000,tax_total=18000,total=118000,retencion_servicios_snapshot=100000,retenciones_total=15400 WHERE tenant_id=? AND empresa_id=? AND id=?",tenant,empresa,facturaCliente);
   j.update("UPDATE customer_accounts_receivable SET original_amount=118000 WHERE tenant_id=? AND empresa_id=? AND id=?",tenant,empresa,cuentaCobrar);
   if(contado){j.update("DELETE FROM customer_accounts_receivable WHERE tenant_id=? AND empresa_id=? AND id=?",tenant,empresa,cuentaCobrar);j.update("UPDATE sales_invoice SET payment_condition='Contado',payment_term_id=null,credit_days=null,due_date=null,received_amount=102600 WHERE tenant_id=? AND empresa_id=? AND id=?",tenant,empresa,facturaCliente);}
   var reglas=new RetencionService(repo(ReglaRetencionRepository.class),new com.citacloud.springboot.contacloud.app.mappers.RetencionMapper(),j,new AuditoriaService(j),new IdempotentOperationService(j,new io.micrometer.core.instrument.simple.SimpleMeterRegistry(),5000));
   var isr=reglas.crear(new RetencionDto.Entrada("ISR venta documento",TiposRetencion.Tipo.ISR,BigDecimal.TEN,TiposRetencion.Base.IMPORTE_SERVICIO,TiposRetencion.Aplicacion.VENTAS_COBROS,TiposRetencion.Direccion.SUFRIDA,null,true,null,UUID.randomUUID(),"02",TiposRetencion.Momento.DOCUMENTO,TiposRetencion.PoliticaParcial.NO_PARCIALES));
   var itbis=reglas.crear(new RetencionDto.Entrada("ITBIS venta documento",TiposRetencion.Tipo.ITBIS,new BigDecimal("30"),TiposRetencion.Base.IMPUESTO_CALCULADO,TiposRetencion.Aplicacion.VENTAS_COBROS,TiposRetencion.Direccion.SUFRIDA,null,true,null,UUID.randomUUID(),null,TiposRetencion.Momento.DOCUMENTO,TiposRetencion.PoliticaParcial.NO_PARCIALES));
   var seleccion=List.of(new RetencionOperacionDto.ReglaSeleccionada(isr.id(),isr.version()),new RetencionOperacionDto.ReglaSeleccionada(itbis.id(),itbis.version()));
   var vista=motorRetenciones.calcularVenta(seleccion,new RetencionDto.Bases(new BigDecimal("100000"),new BigDecimal("100000"),new BigDecimal("18000"),2),new BigDecimal("118000"),true);assertThat(vista.stream().map(RetencionOperacionDto.Propuesta::importe).reduce(BigDecimal.ZERO,BigDecimal::add)).isEqualByComparingTo("15400");
   motorRetenciones.confirmarVenta(facturaCliente,fecha,seleccion);assertThat(motorRetenciones.historicas(TiposRetencion.Operacion.VENTA,facturaCliente)).hasSize(2).allMatch(h->h.asientoId()!=null);
   if(contado){em.clear();var factura=repo(FacturaVentaRepository.class).findByIdAndTenantIdAndEmpresaId(facturaCliente,tenant,empresa).orElseThrow();var pago=repo(PagoVentaRepository.class).saveAndFlush(new PagoVenta(factura,new BigDecimal("102600"),BigDecimal.ZERO,user));assertThat(pago.getTotal()).isEqualByComparingTo("102600");}
   else assertThat(j.queryForObject("SELECT original_amount-applied_amount FROM customer_accounts_receivable WHERE id=?",BigDecimal.class,cuentaCobrar)).isEqualByComparingTo("102600");
  });
 }
 @Test void retencionAlDocumentoReduceSaldoInicialSinCambiarFactura(){retencionAlDocumento(false);}
 @Test void retencionAlDocumentoContadoReduceEgresoBancario(){retencionAlDocumento(true);}
 private void retencionAlDocumento(boolean contado){
  ejecutar(()->{
   preparar();activarSeis();recursosYCliente();integrarRetenciones();autenticar(tenant,empresa,Set.of("facturas_proveedores.registrar","facturas_proveedores.ver","pagos_proveedores.confirmar","pagos_proveedores.ver","fiscal_retenciones.aplicar"));
   var tax=repo(ImpuestoRepository.class).saveAndFlush(new Impuesto(tenant,empresa,"ITBIS-DOC","ITBIS documento","itbis documento",new BigDecimal("18"),TipoImpuesto.PERCENTAGE,null,true,user));
   var entrada=input(false,tax.getId(),"RET-DOCUMENTO");
   if(contado){var term=UUID.randomUUID();j.update("INSERT INTO condiciones_pago(id,tenant_id,empresa_id,codigo,nombre,dias,tipo) VALUES(?,?,?,'CONTADO-RET','Contado retenciones',0,'CASH')",term,tenant,empresa);entrada=new FacturaProveedorInput(entrada.proveedorId(),entrada.sucursalId(),entrada.numeroFactura(),null,fecha,fecha,term,moneda,null,null,null,entrada.lineas(),null);}
   var f=compras.create(entrada);var reglas=new RetencionService(repo(ReglaRetencionRepository.class),new com.citacloud.springboot.contacloud.app.mappers.RetencionMapper(),j,new AuditoriaService(j),new IdempotentOperationService(j,new io.micrometer.core.instrument.simple.SimpleMeterRegistry(),5000));
   var regla=reglas.crear(new RetencionDto.Entrada("ISR al documento",TiposRetencion.Tipo.ISR,BigDecimal.TEN,TiposRetencion.Base.MONTO_GRAVADO,TiposRetencion.Aplicacion.COMPRAS_PAGOS,TiposRetencion.Direccion.PRACTICADA,null,true,null,UUID.randomUUID(),"02",TiposRetencion.Momento.DOCUMENTO,TiposRetencion.PoliticaParcial.NO_PARCIALES));
   motorRetenciones.seleccionar(new RetencionOperacionDto.Elegir(TiposRetencion.Operacion.COMPRA,f.id(),f.id(),regla.id(),regla.version()));
   compras.register(f.id(),f.version(),contado?new PagoFacturaProveedorInput(TipoCuentaDinero.BANK_ACCOUNT,banco,MedioPagoMovimiento.BANK_TRANSFER,null,UUID.randomUUID()):null);
   assertThat(j.queryForObject("SELECT total FROM purchase_invoice WHERE tenant_id=? AND empresa_id=? AND id=?",BigDecimal.class,tenant,empresa,f.id())).isEqualByComparingTo("118");
   assertThat(motorRetenciones.historicas(TiposRetencion.Operacion.COMPRA,f.id())).singleElement().satisfies(h->assertThat(h.importe()).isEqualByComparingTo("10"));
   if(contado)assertThat(j.queryForObject("SELECT monto FROM supplier_payment WHERE tenant_id=? AND empresa_id=? AND purchase_invoice_id=?",BigDecimal.class,tenant,empresa,f.id())).isEqualByComparingTo("108");
   else assertThat(repo(AccountsPayableRepository.class).findByFacturaIdAndTenantIdAndEmpresaId(f.id(),tenant,empresa).orElseThrow().saldo()).isEqualByComparingTo("108");
  });
 }
 @Test void pagosParcialesConCambioDeReglaConservanImportesDeCadaVersion(){
  ejecutar(()->{
   preparar();activarSeis();recursosYCliente();integrarRetenciones();autenticar(tenant,empresa,Set.of("facturas_proveedores.registrar","facturas_proveedores.ver","pagos_proveedores.confirmar","pagos_proveedores.ver","fiscal_retenciones.aplicar"));
   var tax=repo(ImpuestoRepository.class).saveAndFlush(new Impuesto(tenant,empresa,"ITBIS-PARCIAL","ITBIS parcial","itbis parcial",new BigDecimal("18"),TipoImpuesto.PERCENTAGE,null,true,user));
   var f=compras.createAndRegister(input(false,tax.getId(),"PAGO-PARCIAL-RET"));
   var reglas=new RetencionService(repo(ReglaRetencionRepository.class),new com.citacloud.springboot.contacloud.app.mappers.RetencionMapper(),j,new AuditoriaService(j),new IdempotentOperationService(j,new io.micrometer.core.instrument.simple.SimpleMeterRegistry(),5000));
   var regla=reglas.crear(new RetencionDto.Entrada("ISR parcial",TiposRetencion.Tipo.ISR,BigDecimal.TEN,TiposRetencion.Base.MONTO_GRAVADO,TiposRetencion.Aplicacion.COMPRAS_PAGOS,TiposRetencion.Direccion.PRACTICADA,null,true,null,UUID.randomUUID(),"02",TiposRetencion.Momento.PAGO,TiposRetencion.PoliticaParcial.PROPORCIONAL));
   var primero=pagos.create(new PagoProveedorInput(proveedor,fecha,moneda,new BigDecimal("59"),MedioPagoMovimiento.BANK_TRANSFER,TipoCuentaDinero.BANK_ACCOUNT,banco,null,null,null,List.of(new PagoProveedorInput.Aplicacion(f.id(),new BigDecimal("59"))),null,UUID.randomUUID()));
   motorRetenciones.seleccionar(new RetencionOperacionDto.Elegir(TiposRetencion.Operacion.PAGO,primero.id(),f.id(),regla.id(),regla.version()));
   assertThat(pagos.confirm(primero.id(),primero.version()).monto()).isEqualByComparingTo("54");
   var cambiada=reglas.actualizar(regla.id(),new RetencionDto.Entrada("ISR posterior",regla.tipo(),new BigDecimal("20"),regla.base(),regla.aplicacion(),regla.direccion(),null,true,regla.version(),null,"02",regla.momento(),regla.politicaParcial()));
   assertThat(motorRetenciones.aplicables(TiposRetencion.Operacion.PAGO,f.id(),0,"")).anyMatch(r->r.id().equals(regla.id()));
   var segundo=pagos.create(new PagoProveedorInput(proveedor,fecha,moneda,new BigDecimal("59"),MedioPagoMovimiento.BANK_TRANSFER,TipoCuentaDinero.BANK_ACCOUNT,banco,null,null,null,List.of(new PagoProveedorInput.Aplicacion(f.id(),new BigDecimal("59"))),null,UUID.randomUUID()));
   motorRetenciones.seleccionar(new RetencionOperacionDto.Elegir(TiposRetencion.Operacion.PAGO,segundo.id(),f.id(),cambiada.id(),cambiada.version()));
   assertThat(pagos.confirm(segundo.id(),segundo.version()).monto()).isEqualByComparingTo("49");
   assertThat(repo(AccountsPayableRepository.class).findByFacturaIdAndTenantIdAndEmpresaId(f.id(),tenant,empresa).orElseThrow().saldo()).isEqualByComparingTo("0");
   assertThat(motorRetenciones.historicas(TiposRetencion.Operacion.PAGO,primero.id())).singleElement().satisfies(h->{assertThat(h.tasa()).isEqualByComparingTo("10");assertThat(h.importe()).isEqualByComparingTo("5");});
   assertThat(motorRetenciones.historicas(TiposRetencion.Operacion.PAGO,segundo.id())).singleElement().satisfies(h->{assertThat(h.tasa()).isEqualByComparingTo("20");assertThat(h.importe()).isEqualByComparingTo("10");});
  });
 }
 @Test void retencionesSufridasLiquidacionCobroNetoYReversion(){
  ejecutar(()->{
   preparar();activarSeis();recursosYCliente();facturaCliente();integrarRetenciones();
   autenticar(tenant,empresa,Set.of("recibos.crear","recibos.ver","fiscal_retenciones.aplicar"));
   j.update("UPDATE sales_invoice SET subtotal=100000,tax_total=18000,total=118000,retencion_servicios_snapshot=100000 WHERE tenant_id=? AND empresa_id=? AND id=?",tenant,empresa,facturaCliente);
   j.update("UPDATE customer_accounts_receivable SET original_amount=118000 WHERE tenant_id=? AND empresa_id=? AND id=?",tenant,empresa,cuentaCobrar);
   var reglas=new RetencionService(repo(ReglaRetencionRepository.class),new com.citacloud.springboot.contacloud.app.mappers.RetencionMapper(),j,new AuditoriaService(j),new IdempotentOperationService(j,new io.micrometer.core.instrument.simple.SimpleMeterRegistry(),5000));
   var isr=reglas.crear(new RetencionDto.Entrada("ISR sufrido",TiposRetencion.Tipo.ISR,BigDecimal.TEN,TiposRetencion.Base.IMPORTE_SERVICIO,TiposRetencion.Aplicacion.VENTAS_COBROS,TiposRetencion.Direccion.SUFRIDA,null,true,null,UUID.randomUUID(),"02",TiposRetencion.Momento.COBRO,TiposRetencion.PoliticaParcial.PROPORCIONAL));
   var itbis=reglas.crear(new RetencionDto.Entrada("ITBIS sufrido",TiposRetencion.Tipo.ITBIS,new BigDecimal("30"),TiposRetencion.Base.IMPUESTO_CALCULADO,TiposRetencion.Aplicacion.VENTAS_COBROS,TiposRetencion.Direccion.SUFRIDA,null,true,null,UUID.randomUUID(),null,TiposRetencion.Momento.COBRO,TiposRetencion.PoliticaParcial.PROPORCIONAL));
   var servicio=cobros();servicio.integrarRetenciones(motorRetenciones);
   var input=new CobroClienteInput(cliente,moneda,sucursal,fecha,new BigDecimal("102600"),null,null,null,null,UUID.randomUUID(),List.of(new CobroClienteInput.AplicacionFactura(cuentaCobrar,facturaCliente,new BigDecimal("118000"))),List.of(new AplicacionCobroInput(metodoBanco,new BigDecimal("102600"),new BigDecimal("102600"),banco,null,null)),List.of(new RetencionOperacionDto.ParaCobro(facturaCliente,isr.id(),isr.version()),new RetencionOperacionDto.ParaCobro(facturaCliente,itbis.id(),itbis.version())));
   var recibo=servicio.confirmar(input);assertThat(recibo.recibido()).isEqualByComparingTo("102600");assertThat(recibo.disponible()).isEqualByComparingTo("0");
   assertThat(j.queryForObject("SELECT applied_amount FROM customer_accounts_receivable WHERE id=?",BigDecimal.class,cuentaCobrar)).isEqualByComparingTo("118000");
   assertThat(servicio.confirmar(input).id()).isEqualTo(recibo.id());assertThat(motorRetenciones.historicas(TiposRetencion.Operacion.COBRO,recibo.id())).hasSize(2);
   servicio.anular(recibo.id(),"Anulación de prueba");assertThat(j.queryForObject("SELECT applied_amount FROM customer_accounts_receivable WHERE id=?",BigDecimal.class,cuentaCobrar)).isEqualByComparingTo("0");
  });
 }
 private void integrarRetenciones(){
  var modulos=mock(EmpresaModuloService.class);when(modulos.habilitado(anyString())).thenReturn(true);
  motorRetenciones=new RetencionOperacionService(j,repo(ReglaRetencionRepository.class),new com.citacloud.springboot.contacloud.app.mappers.RetencionMapper(),repo(AccountsPayableRepository.class),repo(PurchaseInvoiceRepository.class),em,posting,new AuditoriaService(j),modulos);
  compras.integrarRetenciones(motorRetenciones);pagos.integrarRetenciones(motorRetenciones);
 }
 @Test void retencionesOperativasLiquidacionNetaYAnulacionConservanFactura(){
  ejecutar(()->{
   preparar();activarSeis();recursosYCliente();integrarRetenciones();
   autenticar(tenant,empresa,Set.of("facturas_proveedores.registrar","facturas_proveedores.ver","fiscal_retenciones.aplicar","pagos_proveedores.confirmar","pagos_proveedores.ver","fiscal_ir17.ver"));
   var tax=repo(ImpuestoRepository.class).saveAndFlush(new Impuesto(tenant,empresa,"ITBIS-OP","ITBIS operativo","itbis operativo",new BigDecimal("18"),TipoImpuesto.PERCENTAGE,null,true,user));
   var base=input(false,tax.getId(),"RET-OPERATIVA");
   var f=compras.createAndRegister(new FacturaProveedorInput(base.proveedorId(),base.sucursalId(),base.numeroFactura(),null,base.fecha(),base.vencimiento(),base.condicionPagoId(),base.monedaId(),null,null,null,List.of(new LineaFacturaProveedorInput(servicioProducto,"Servicio",BigDecimal.ONE,new BigDecimal("100000"),BigDecimal.ZERO,tax.getId())),null));
   var reglas=new RetencionService(repo(ReglaRetencionRepository.class),new com.citacloud.springboot.contacloud.app.mappers.RetencionMapper(),j,new AuditoriaService(j),new IdempotentOperationService(j,new io.micrometer.core.instrument.simple.SimpleMeterRegistry(),5000));
   var isr=reglas.crear(new RetencionDto.Entrada("ISR operativo",TiposRetencion.Tipo.ISR,BigDecimal.TEN,TiposRetencion.Base.MONTO_GRAVADO,TiposRetencion.Aplicacion.COMPRAS_PAGOS,TiposRetencion.Direccion.PRACTICADA,null,true,null,UUID.randomUUID(),"02",TiposRetencion.Momento.PAGO,TiposRetencion.PoliticaParcial.PROPORCIONAL));
   var itbis=reglas.crear(new RetencionDto.Entrada("ITBIS operativo",TiposRetencion.Tipo.ITBIS,new BigDecimal("30"),TiposRetencion.Base.IMPUESTO_CALCULADO,TiposRetencion.Aplicacion.COMPRAS_PAGOS,TiposRetencion.Direccion.PRACTICADA,null,true,null,UUID.randomUUID(),null,TiposRetencion.Momento.PAGO,TiposRetencion.PoliticaParcial.PROPORCIONAL));
   var pago=pagos.create(new PagoProveedorInput(proveedor,fecha,moneda,new BigDecimal("118000"),MedioPagoMovimiento.BANK_TRANSFER,TipoCuentaDinero.BANK_ACCOUNT,banco,null,null,null,List.of(new PagoProveedorInput.Aplicacion(f.id(),new BigDecimal("118000"))),null,UUID.randomUUID()));
   for(var regla:List.of(isr,itbis))motorRetenciones.seleccionar(new RetencionOperacionDto.Elegir(TiposRetencion.Operacion.PAGO,pago.id(),f.id(),regla.id(),regla.version()));
   var autorizacion=SecurityContextHolder.getContext().getAuthentication();try{autenticar(UUID.randomUUID(),empresa,Set.of("pagos_proveedores.confirmar","pagos_proveedores.ver","fiscal_retenciones.aplicar"));assertThat(motorRetenciones.propuestas(TiposRetencion.Operacion.PAGO,pago.id())).isEmpty();assertThatThrownBy(()->motorRetenciones.seleccionar(new RetencionOperacionDto.Elegir(TiposRetencion.Operacion.PAGO,pago.id(),f.id(),isr.id(),isr.version()))).isInstanceOf(RecursoNoEncontradoException.class);autenticar(tenant,UUID.randomUUID(),Set.of("pagos_proveedores.confirmar","pagos_proveedores.ver","fiscal_retenciones.aplicar"));assertThat(motorRetenciones.historicas(TiposRetencion.Operacion.PAGO,pago.id())).isEmpty();}finally{SecurityContextHolder.getContext().setAuthentication(autorizacion);}
   var confirmado=pagos.confirm(pago.id(),pago.version());
   var fiscal606=new Fiscal606Service(new Fiscal606Repository(new NamedParameterJdbcTemplate(j)),new Fiscal606Formato(),j,new IdempotentOperationService(j,new io.micrometer.core.instrument.simple.SimpleMeterRegistry(),5000),new AuditoriaService(j));
   var fiscal=fiscal606.detalle(java.time.YearMonth.from(fecha),f.id());assertThat(fiscal.origen().retenidoIsr()).isEqualByComparingTo("10000");assertThat(fiscal.origen().retenidoItbis()).isEqualByComparingTo("5400");assertThat(fiscal.origen().pagoParcial()).isFalse();
   var habilitados=mock(EmpresaModuloService.class);when(habilitados.habilitado("FISCAL")).thenReturn(true);var reporteRetenciones=new RetencionReporteService(new RetencionReporteRepository(new NamedParameterJdbcTemplate(j)),habilitados);var reporteIr17=reporteRetenciones.consultar(RetencionReporteDto.Destino.IR17,java.time.YearMonth.from(fecha),0);assertThat(reporteIr17.getContent()).singleElement().satisfies(h->{assertThat(h.importe()).isEqualByComparingTo("10000");assertThat(h.documentoId()).isEqualTo(f.id());assertThat(h.asientoId()).isNotNull();});
   assertThat(confirmado.monto()).isEqualByComparingTo("102600");assertThat(confirmado.aplicado()).isEqualByComparingTo("102600");
   assertThat(j.queryForObject("SELECT total FROM purchase_invoice WHERE id=?",BigDecimal.class,f.id())).isEqualByComparingTo("118000");
   assertThat(repo(AccountsPayableRepository.class).findByFacturaIdAndTenantIdAndEmpresaId(f.id(),tenant,empresa).orElseThrow().saldo()).isEqualByComparingTo("0");
   assertThat(motorRetenciones.historicas(TiposRetencion.Operacion.PAGO,pago.id())).hasSize(2).allMatch(h->!h.revertida()&&h.asientoId()!=null);
   pagos.voidPayment(pago.id(),confirmado.version(),"Anulación de prueba");
   assertThat(repo(AccountsPayableRepository.class).findByFacturaIdAndTenantIdAndEmpresaId(f.id(),tenant,empresa).orElseThrow().saldo()).isEqualByComparingTo("118000");
   assertThat(motorRetenciones.historicas(TiposRetencion.Operacion.PAGO,pago.id())).allMatch(RetencionOperacionDto.Historica::revertida);assertThat(reporteRetenciones.consultar(RetencionReporteDto.Destino.IR17,java.time.YearMonth.from(fecha),0)).isEmpty();
  });
 }
 @Test void reporte606IntegraPagoYRetencionesHistoricasSinLeerReglasActuales(){
  ejecutar(()->{
   preparar();recursosYCliente();operador();
   j.update("UPDATE monedas SET codigo_iso='DOP' WHERE tenant_id=? AND empresa_id=? AND id=?",tenant,empresa,moneda);
   j.update("UPDATE empresas SET identificacion_fiscal='101010101' WHERE tenant_id=? AND id=?",tenant,empresa);
   j.update("UPDATE supplier SET tax_identification_normalized='101010101' WHERE tenant_id=? AND empresa_id=? AND id=?",tenant,empresa,proveedor);
   var tax=repo(ImpuestoRepository.class).saveAndFlush(new Impuesto(tenant,empresa,"ITBIS-606","ITBIS 606","itbis 606",new BigDecimal("18"),TipoImpuesto.PERCENTAGE,null,true,user));
   var base=input(false,tax.getId(),"606-RETENCIONES");var f=compras.create(new FacturaProveedorInput(base.proveedorId(),base.sucursalId(),base.numeroFactura(),"B0100000020",base.fecha(),base.vencimiento(),base.condicionPagoId(),base.monedaId(),null,null,null,List.of(new LineaFacturaProveedorInput(servicioProducto,"Servicio",BigDecimal.ONE,new BigDecimal("10000"),BigDecimal.ZERO,tax.getId())),null));
   new FiscalCompraService(j,new AuditoriaService(j)).configurar(f.id(),new com.citacloud.springboot.contacloud.app.dto.Fiscal606Dto.Configurar(new com.citacloud.springboot.contacloud.app.dto.Fiscal606Dto.Configuracion("02","ITBIS","ADELANTAR"),f.version()));em.clear();compras.register(f.id(),f.version()+1,null);em.clear();
   var mapper=new com.citacloud.springboot.contacloud.app.mappers.RetencionMapper();var reglas=repo(ReglaRetencionRepository.class);var reglasService=new RetencionService(reglas,mapper,j,new AuditoriaService(j),new IdempotentOperationService(j,new io.micrometer.core.instrument.simple.SimpleMeterRegistry(),5000));
   var regla=reglasService.crear(new com.citacloud.springboot.contacloud.app.dto.RetencionDto.Entrada("ISR",TiposRetencion.Tipo.ISR,BigDecimal.TEN,TiposRetencion.Base.MONTO_GRAVADO,TiposRetencion.Aplicacion.COMPRAS,TiposRetencion.Direccion.PRACTICADA,null,true,null,UUID.randomUUID(),"02"));
   var aplicador=new RetencionAplicacionService(reglas,j,mapper,new AuditoriaService(j));aplicador.aplicar(regla.id(),TiposRetencion.Operacion.COMPRA,f.id(),TiposRetencion.Modo.MANUAL,true);
   var pago=pagos.createAndConfirm(new PagoProveedorInput(proveedor,fecha.plusDays(1),moneda,new BigDecimal("11800"),MedioPagoMovimiento.BANK_TRANSFER,TipoCuentaDinero.BANK_ACCOUNT,banco,null,null,null,List.of(new PagoProveedorInput.Aplicacion(f.id(),new BigDecimal("11800"))),null,UUID.randomUUID()));
   reglasService.actualizar(regla.id(),new com.citacloud.springboot.contacloud.app.dto.RetencionDto.Entrada("ISR nuevo",regla.tipo(),new BigDecimal("20"),regla.base(),regla.aplicacion(),regla.direccion(),null,true,regla.version(),null,"03"));
   j.update("UPDATE impuestos SET porcentaje=20 WHERE tenant_id=? AND empresa_id=? AND id=?",tenant,empresa,tax.getId());
   var svc=new Fiscal606Service(new Fiscal606Repository(new NamedParameterJdbcTemplate(j)),new Fiscal606Formato(),j,new IdempotentOperationService(j,new io.micrometer.core.instrument.simple.SimpleMeterRegistry(),5000),new AuditoriaService(j));var mes=java.time.YearMonth.from(fecha);var registro=svc.detalle(mes,f.id());
   assertThat(registro.origen().pago()).isEqualTo(fecha.plusDays(1));assertThat(registro.origen().retenidoIsr()).isEqualByComparingTo("1000");assertThat(registro.itbis()).isEqualByComparingTo("1800");assertThat(registro.origen().conceptoIsr()).isEqualTo("02");assertThat(registro.estado()).withFailMessage("%s",registro.incidencias()).isNotEqualTo(com.citacloud.springboot.contacloud.app.dto.Fiscal606Dto.Estado.ERROR);
   var g=svc.generar(new com.citacloud.springboot.contacloud.app.dto.Fiscal606Dto.Generar(mes,UUID.randomUUID()));assertThat(new String(svc.descargar(g.id()).contenido(),java.nio.charset.StandardCharsets.US_ASCII)).contains("|02|1000.00|");
  });
 }
 @Test void reporte606ConservaSnapshotGeneraTodoElPeriodoYReautorizaDescarga(){
  ejecutar(()->{
   preparar();operador();
   j.update("UPDATE monedas SET codigo_iso='DOP' WHERE id=? AND tenant_id=? AND empresa_id=?",moneda,tenant,empresa);
   j.update("UPDATE empresas SET identificacion_fiscal='101010101' WHERE tenant_id=? AND id=?",tenant,empresa);
   var f=compras.create(input(false,null,"606-HISTORICO"));
   j.update("UPDATE supplier SET tax_identification_normalized='101010101',legal_name='Proveedor histórico 606' WHERE tenant_id=? AND empresa_id=? AND id=?",tenant,empresa,f.proveedorId());
   j.update("UPDATE purchase_invoice SET fiscal_number='B0100000001' WHERE tenant_id=? AND empresa_id=? AND id=?",tenant,empresa,f.id());
   var origen=new FiscalCompraService(j,new AuditoriaService(j));origen.configurar(f.id(),new com.citacloud.springboot.contacloud.app.dto.Fiscal606Dto.Configurar(new com.citacloud.springboot.contacloud.app.dto.Fiscal606Dto.Configuracion("09","SIN_IMPUESTO","NO_APLICA"),f.version()));em.clear();
   compras.register(f.id(),f.version()+1,null);em.clear();
   j.update("UPDATE supplier SET tax_identification_normalized='999999999',legal_name='Nombre cambiado' WHERE tenant_id=? AND empresa_id=? AND id=?",tenant,empresa,f.proveedorId());
   var svc=new Fiscal606Service(new Fiscal606Repository(new NamedParameterJdbcTemplate(j)),new Fiscal606Formato(),j,new IdempotentOperationService(j,new io.micrometer.core.instrument.simple.SimpleMeterRegistry(),5000),new AuditoriaService(j));
   var mes=java.time.YearMonth.from(f.fecha());var filtro=new com.citacloud.springboot.contacloud.app.dto.Fiscal606Dto.Filtro(mes,null,null,"",0,10);
   var consulta=svc.consultar(filtro);assertThat(consulta.total()).isEqualTo(1);var fila=consulta.registros().getFirst();assertThat(fila.origen().proveedor()).isEqualTo("Proveedor histórico 606");assertThat(fila.origen().identificacion()).isEqualTo("101010101");assertThat(fila.estado()).withFailMessage("Incidencias: %s",fila.incidencias()).isNotEqualTo(com.citacloud.springboot.contacloud.app.dto.Fiscal606Dto.Estado.ERROR);
      for(int numero=2;numero<=13;numero++){
    var otra=compras.create(input(numero%2==0,null,"606-"+numero));
    j.update("UPDATE purchase_invoice SET fiscal_number=? WHERE tenant_id=? AND empresa_id=? AND id=?",String.format(java.util.Locale.ROOT,"B01%08d",numero),tenant,empresa,otra.id());
    origen.configurar(otra.id(),new com.citacloud.springboot.contacloud.app.dto.Fiscal606Dto.Configurar(new com.citacloud.springboot.contacloud.app.dto.Fiscal606Dto.Configuracion("09","SIN_IMPUESTO","NO_APLICA"),otra.version()));em.clear();compras.register(otra.id(),otra.version()+1,null);em.clear();
   }
      j.update("UPDATE supplier SET tax_identification_normalized='101010101' WHERE tenant_id=? AND empresa_id=? AND id=?",tenant,empresa,proveedor);
   UUID nota=UUID.randomUUID();
   j.update("INSERT INTO supplier_credit_note(id,tenant_id,empresa_id,internal_number,supplier_id,related_invoice_id,credit_date,supplier_credit_number,normalized_supplier_credit_number,fiscal_number,currency_id,reason,subtotal,total,created_by,updated_by) VALUES(?,?,?,'NCP-606',?,?,?,'NC-606','nc606','B0400000001',?,'GOODS_RETURN',10,10,?,?)",nota,tenant,empresa,proveedor,f.id(),fecha,moneda,user,user);
   j.update("INSERT INTO supplier_credit_note_line(supplier_credit_note_id,tenant_id,empresa_id,product_id,description_snapshot,quantity,unit_price,line_subtotal,line_total,line_order) VALUES(?,?,?,?,'Servicio devuelto',1,10,10,10,1)",nota,tenant,empresa,servicioProducto);
   j.update("UPDATE supplier_credit_note SET status='AVAILABLE',confirmed_at=current_timestamp,confirmed_by=? WHERE tenant_id=? AND empresa_id=? AND id=?",user,tenant,empresa,nota);
   var notaFiscal=svc.detalle(mes,nota);assertThat(notaFiscal.origen().ncfModificado()).isEqualTo("B0100000001");assertThat(notaFiscal.origen().servicios()).isEqualByComparingTo("10");assertThat(notaFiscal.estado()).withFailMessage("%s",notaFiscal.incidencias()).isNotEqualTo(com.citacloud.springboot.contacloud.app.dto.Fiscal606Dto.Estado.ERROR);
   assertThat(svc.consultar(filtro).total()).isEqualTo(14);assertThat(svc.consultar(filtro).registros()).hasSize(10);
   var filtrada=svc.consultar(new com.citacloud.springboot.contacloud.app.dto.Fiscal606Dto.Filtro(mes,null,UUID.randomUUID(),"sin coincidencias",0,10));assertThat(filtrada.total()).isZero();assertThat(filtrada.resumen().registros()).isEqualTo(14);assertThat(filtrada.resumen().servicios()).isEqualByComparingTo(svc.consultar(filtro).resumen().servicios());
   var segundaPagina=svc.consultar(new com.citacloud.springboot.contacloud.app.dto.Fiscal606Dto.Filtro(mes,null,null,"",1,10));assertThat(segundaPagina.registros()).hasSize(4);assertThat(segundaPagina.resumen().registros()).isEqualTo(14);assertThat(segundaPagina.resumen().errores()).isZero();
   assertThat(svc.incidencias(mes,0).total()).isZero();assertThat(svc.previsualizar(mes).contenido()).isNotEmpty();assertThat(svc.historial(mes,0)).isEmpty();
   var solicitud=new com.citacloud.springboot.contacloud.app.dto.Fiscal606Dto.Generar(mes,UUID.randomUUID());var generada=svc.generar(solicitud);assertThat(svc.generar(solicitud).id()).isEqualTo(generada.id());assertThat(svc.historial(mes,0)).hasSize(1);assertThat(generada.registros()).isEqualTo(14);assertThat(new String(svc.descargar(generada.id()).contenido(),java.nio.charset.StandardCharsets.US_ASCII).split("\\r\\n")).hasSize(15);assertThat(svc.descargar(generada.id()).contenido()).isNotEmpty();assertThat(svc.consultar(filtro).resumen().estado()).isEqualTo("GENERADO");
   assertThatThrownBy(()->origen.configurar(f.id(),new com.citacloud.springboot.contacloud.app.dto.Fiscal606Dto.Configurar(new com.citacloud.springboot.contacloud.app.dto.Fiscal606Dto.Configuracion("01","SIN_IMPUESTO","NO_APLICA"),f.version()+1))).isInstanceOf(ReglaNegocioException.class);
   autenticar(UUID.randomUUID(),empresa,Set.of());assertThat(svc.consultar(filtro).registros()).isEmpty();assertThatThrownBy(()->svc.descargar(generada.id())).isInstanceOf(RecursoNoEncontradoException.class);autenticar(tenant,UUID.randomUUID(),Set.of());assertThat(svc.consultar(filtro).registros()).isEmpty();assertThatThrownBy(()->svc.descargar(generada.id())).isInstanceOf(RecursoNoEncontradoException.class);operador();assertThatThrownBy(()->j.update("UPDATE fiscal_606_generacion SET hash=' WHERE tenant_id=? AND empresa_id=? AND id=?",tenant,empresa,generada.id())).isInstanceOf(org.springframework.dao.DataAccessException.class);
  });
 }
 @Test void retencionesGuardanHechosHistoricosConBasesDistintasYSinModificarFactura() {
  ejecutar(()->{
   preparar();operador();
   var impuestos=new ImpuestoFiscalService(repo(ImpuestoRepository.class),new AuditoriaService(j),new com.citacloud.springboot.contacloud.app.mappers.ImpuestoMapper());
   var tax=impuestos.crear(new ImpuestoFiscalInput("ITBIS prueba retención",new BigDecimal("18"),"PERCENTAGE",null,true,null));
   var base=input(false,tax.id(),"RETENCION-HISTORICA");var f=compras.createAndRegister(new FacturaProveedorInput(base.proveedorId(),base.sucursalId(),base.numeroFactura(),null,base.fecha(),base.vencimiento(),base.condicionPagoId(),base.monedaId(),null,null,null,List.of(new LineaFacturaProveedorInput(servicioProducto,"Servicio",BigDecimal.ONE,new BigDecimal("10000"),BigDecimal.ZERO,tax.id())),null));
   var mapper=new com.citacloud.springboot.contacloud.app.mappers.RetencionMapper();var rr=repo(ReglaRetencionRepository.class);var svc=new RetencionService(rr,mapper,j,new AuditoriaService(j),new IdempotentOperationService(j,new io.micrometer.core.instrument.simple.SimpleMeterRegistry(),5000));
   var a=svc.crear(new com.citacloud.springboot.contacloud.app.dto.RetencionDto.Entrada("ISR prueba",com.citacloud.springboot.contacloud.app.models.TiposRetencion.Tipo.ISR,new BigDecimal("10"),com.citacloud.springboot.contacloud.app.models.TiposRetencion.Base.MONTO_GRAVADO,com.citacloud.springboot.contacloud.app.models.TiposRetencion.Aplicacion.COMPRAS_PAGOS,com.citacloud.springboot.contacloud.app.models.TiposRetencion.Direccion.PRACTICADA,null,true,null,UUID.randomUUID()));
   var b=svc.crear(new com.citacloud.springboot.contacloud.app.dto.RetencionDto.Entrada("ITBIS prueba",com.citacloud.springboot.contacloud.app.models.TiposRetencion.Tipo.ITBIS,new BigDecimal("30"),com.citacloud.springboot.contacloud.app.models.TiposRetencion.Base.IMPUESTO_CALCULADO,com.citacloud.springboot.contacloud.app.models.TiposRetencion.Aplicacion.COMPRAS_PAGOS,com.citacloud.springboot.contacloud.app.models.TiposRetencion.Direccion.PRACTICADA,null,true,null,UUID.randomUUID()));
   var aplicador=new RetencionAplicacionService(rr,j,mapper,new AuditoriaService(j));var tipo=com.citacloud.springboot.contacloud.app.models.TiposRetencion.Operacion.COMPRA;var modo=com.citacloud.springboot.contacloud.app.models.TiposRetencion.Modo.MANUAL;
   var resultado=aplicador.aplicar(a.id(),tipo,f.id(),modo,true);aplicador.aplicar(b.id(),tipo,f.id(),modo,true);
   assertThat(resultado.snapshot().importe()).isEqualByComparingTo("1000");assertThat(aplicador.historicas(tipo,f.id()).stream().map(x->x.snapshot().importe()).reduce(BigDecimal.ZERO,BigDecimal::add)).isEqualByComparingTo("1540");
   assertThat(aplicador.aplicar(a.id(),tipo,f.id(),modo,true).id()).isEqualTo(resultado.id());
   var cambiada=svc.actualizar(a.id(),new com.citacloud.springboot.contacloud.app.dto.RetencionDto.Entrada("ISR posterior",a.tipo(),new BigDecimal("20"),a.base(),a.aplicacion(),a.direccion(),null,true,a.version(),null));svc.estado(a.id(),cambiada.version(),false);
   assertThat(aplicador.historicas(tipo,f.id()).stream().filter(x->x.reglaId().equals(a.id())).findFirst().orElseThrow().snapshot().tasa()).isEqualByComparingTo("10");
   assertThat(j.queryForObject("SELECT total FROM purchase_invoice WHERE tenant_id=? AND empresa_id=? AND id=?",BigDecimal.class,tenant,empresa,f.id())).isEqualByComparingTo("11800");
   assertThat(j.queryForObject("SELECT count(*) FROM retencion_aplicada WHERE tenant_id=? AND empresa_id=?",Long.class,tenant,empresa)).isEqualTo(2);
   assertThatThrownBy(()->j.update("UPDATE retencion_aplicada SET importe=0 WHERE tenant_id=? AND empresa_id=?",tenant,empresa)).isInstanceOf(org.springframework.dao.DataAccessException.class);
  });
 }
 @Test void reubicacionImpuestosConservaIdentificadorProductoYValoresHistoricos() {
  ejecutar(()->{
   preparar();operador();
   var impuestos=new ImpuestoFiscalService(repo(ImpuestoRepository.class),new AuditoriaService(j),new com.citacloud.springboot.contacloud.app.mappers.ImpuestoMapper());
   var creado=impuestos.crear(new ImpuestoFiscalInput("ITBIS histórico",new BigDecimal("18"),"PERCENTAGE",null,true,null));
   j.update("UPDATE product SET purchase_tax_id=?,sales_tax_id=? WHERE tenant_id=? AND empresa_id=? AND id=?",creado.id(),creado.id(),tenant,empresa,servicioProducto);
   var base=input(false,creado.id(),"HISTORICO-IMPUESTO");
   var entrada=new FacturaProveedorInput(base.proveedorId(),base.sucursalId(),base.numeroFactura(),base.numeroFiscal(),base.fecha(),base.vencimiento(),base.condicionPagoId(),base.monedaId(),null,null,null,List.of(new LineaFacturaProveedorInput(servicioProducto,"Servicio histórico",BigDecimal.ONE,new BigDecimal("10000"),BigDecimal.ZERO,creado.id())),null);
   var factura=compras.createAndRegister(entrada);
   assertThat(impuestos.buscar(creado.codigo(),null,0,10).getContent()).singleElement().satisfies(x->assertThat(x.id()).isEqualTo(creado.id()));
   var actualizado=impuestos.actualizar(creado.id(),new ImpuestoFiscalInput("ITBIS posterior",new BigDecimal("20"),"PERCENTAGE",null,true,creado.version()));
   impuestos.desactivar(actualizado.id(),actualizado.version());
   assertThat(impuestos.obtener(creado.id()).codigo()).isEqualTo(creado.codigo());
   assertThat(j.queryForObject("SELECT purchase_tax_id FROM product WHERE tenant_id=? AND empresa_id=? AND id=?",UUID.class,tenant,empresa,servicioProducto)).isEqualTo(creado.id());
   assertThat(j.queryForObject("SELECT tax_rate_snapshot FROM purchase_invoice_line WHERE tenant_id=? AND empresa_id=? AND purchase_invoice_id=?",BigDecimal.class,tenant,empresa,factura.id())).isEqualByComparingTo("18");
   assertThat(j.queryForObject("SELECT tax_amount FROM purchase_invoice_line WHERE tenant_id=? AND empresa_id=? AND purchase_invoice_id=?",BigDecimal.class,tenant,empresa,factura.id())).isEqualByComparingTo("1800");
   assertThat(repo(ImpuestoRepository.class).findAllByTenantIdAndEmpresaIdAndActivoTrueOrderByNombre(tenant,empresa)).noneMatch(x->x.getId().equals(creado.id()));
   autenticar(UUID.randomUUID(),empresa,Set.of("impuestos.ver"));assertThatThrownBy(()->impuestos.obtener(creado.id())).isInstanceOf(RecursoNoEncontradoException.class);
   autenticar(tenant,UUID.randomUUID(),Set.of("impuestos.editar"));assertThatThrownBy(()->impuestos.actualizar(creado.id(),new ImpuestoFiscalInput("Ajeno",BigDecimal.ZERO,null))).isInstanceOf(RecursoNoEncontradoException.class);
   operador();
  });
 }
 @Test void facturaConfirmadaRegistraOutboxEcfUnaSolaVezCuandoEmpresaHabilitada() {
  ejecutar(()->{
   preparar();activarSeis();recursosYCliente();facturaCliente();operador();
   var repoEcf=new EcfRepository(j);var origenEcf=new EcfOrigenService(repoEcf);
   origenEcf.registrar("FACTURA",facturaCliente);
   assertThat(j.queryForObject("SELECT count(*) FROM comprobante_electronico WHERE tenant_id=? AND empresa_id=?",Long.class,tenant,empresa)).isZero();
   repoEcf.configurar(tenant,empresa,new com.citacloud.springboot.contacloud.app.dto.EcfDto.Configuracion(true,"CERTIFICACION","123456789","SOLO_PRUEBA"));
   origenEcf.registrar("FACTURA",facturaCliente);origenEcf.registrar("FACTURA",facturaCliente);
   assertThat(j.queryForObject("SELECT count(*) FROM comprobante_electronico WHERE tenant_id=? AND empresa_id=? AND source_id=?",Long.class,tenant,empresa,facturaCliente)).isEqualTo(1);
   assertThat(j.queryForObject("SELECT count(*) FROM ecf_outbox WHERE tenant_id=? AND empresa_id=?",Long.class,tenant,empresa)).isEqualTo(1);
   assertThat(j.queryForObject("SELECT currency_code FROM comprobante_electronico WHERE tenant_id=? AND empresa_id=?",String.class,tenant,empresa)).isEqualTo("USD");
  });
 }
 private static PGSimpleDataSource ds;
 private static LocalContainerEntityManagerFactoryBean factory;
 private static EntityManager em;
 private static JpaTransactionManager tm;
 private static JpaRepositoryFactory repositories;
 private final UUID tenant=UUID.randomUUID(),empresa=UUID.randomUUID(),user=UUID.randomUUID(),moneda=UUID.randomUUID(),
  sucursal=UUID.randomUUID(),proveedor=UUID.randomUUID(),producto=UUID.randomUUID(),servicioProducto=UUID.randomUUID();
 private final LocalDate fecha=LocalDate.of(2026,11,21);
 private UUID condicion;
 private JdbcTemplate j;
 private ConfiguracionMotorService config;
 private PurchaseInvoiceService compras;
 private AccountingPostingService posting;
 private ContabilizacionTesoreriaService tesoreria;
 private InventarioEventoContableService eventosInventario;
 private SupplierPaymentService pagos;
 private UUID banco,almacen,cliente,facturaCliente,cuentaCobrar,metodoBanco;
 @BeforeAll static void conectar() {
  ds=new PGSimpleDataSource();ds.setURL(System.getenv().getOrDefault("DB_URL","jdbc:postgresql://localhost:5432/conta_cloud"));
  ds.setUser(System.getenv().getOrDefault("DB_USERNAME","postgres"));ds.setPassword(System.getenv("DB_PASSWORD"));
  assertThat(new JdbcTemplate(ds).queryForObject("select current_database()",String.class)).isEqualTo("conta_cloud");
  Flyway.configure().dataSource(ds).locations("classpath:db/migration").load().migrate();
  factory=new LocalContainerEntityManagerFactoryBean();factory.setDataSource(ds);
  factory.setPackagesToScan("com.citacloud.springboot.contacloud.app.models");
  factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
  factory.setJpaPropertyMap(Map.of("hibernate.hbm2ddl.auto","validate","hibernate.physical_naming_strategy",
   "org.hibernate.boot.model.naming.PhysicalNamingStrategySnakeCaseImpl"));
  factory.afterPropertiesSet();
  em=SharedEntityManagerCreator.createSharedEntityManager(factory.getObject());
  tm=new JpaTransactionManager(factory.getObject());tm.setDataSource(ds);
  repositories=new JpaRepositoryFactory(em);
 }
 @AfterAll static void cerrar(){if(factory!=null)factory.destroy();}
 @AfterEach void limpiar(){SecurityContextHolder.clearContext();}
 @Test void borradorNoContabilizaRegistroCreditoGeneraUnaObligacionYAnulacionUnaReversion() {
  ejecutar(()->{
   preparar();activar();operador();
   var borrador=compras.create(input(false,null,"DRAFT-1"));
   assertThat(contar("asiento_contable")).isZero();assertThat(contar("accounts_payable")).isZero();
   var registrada=compras.register(borrador.id(),borrador.version());
   var id=asiento(registrada.id());
   assertThat(id).isNotNull();assertThat(contar("accounts_payable")).isEqualTo(1);
   assertThat(j.queryForObject("SELECT fuente_version FROM asiento_contable WHERE id=?",Long.class,id)).isGreaterThanOrEqualTo(1);
   assertThat(j.queryForObject("SELECT fuente_trace_id FROM asiento_contable WHERE id=?",String.class,id)).isNotBlank();
   assertThat(j.queryForObject("SELECT sum(debito)-sum(credito) FROM asiento_contable_linea WHERE asiento_id=?",BigDecimal.class,id)).isEqualByComparingTo("0");
   assertThat(compras.register(registrada.id(),borrador.version()).id()).isEqualTo(registrada.id());
   assertThat(contar("asiento_contable")).isEqualTo(1);
   // Una preferencia apagada después del registro no suprime la reversión histórica.
   j.update("UPDATE configuracion_contable SET contabilizacion_automatica=false WHERE empresa_id=?",empresa);
   var anulada=compras.voidInvoice(registrada.id(),registrada.version(),"Prueba de anulación");
   assertThat(anulada.estado()).isEqualTo(EstadoFacturaProveedor.VOIDED);
   assertThat(j.queryForObject("SELECT estado FROM asiento_contable WHERE id=?",String.class,id)).isEqualTo("REVERSADO");
   assertThat(j.queryForObject("SELECT count(*) FROM asiento_contable WHERE reversa_de=?",Long.class,id)).isEqualTo(1);
   compras.voidInvoice(registrada.id(),registrada.version(),"Reintento");
   assertThat(contar("asiento_contable")).isEqualTo(2);
  });
 }
 @Test void inventarioUsaActivoYGastoUsaGastoSinExigirPermisoDeAdministrarAutomatizacion() {
  ejecutar(()->{
   preparar();activar();operador();
   var inventario=compras.createAndRegister(input(true,null,"INV-1"));
   var gasto=compras.createAndRegister(input(false,null,"GAS-1"));
   assertThat(claseDebito(asiento(inventario.id()))).isEqualTo("ACTIVO");
   assertThat(claseDebito(asiento(gasto.id()))).isEqualTo("GASTOS");
   assertThat(contar("accounts_payable")).isEqualTo(2);
   assertThat(j.queryForObject("SELECT count(*) FROM inventory_movement WHERE empresa_id=?",Long.class,empresa)).isZero();
  });
 }
 @Test void errorDePeriodoRevierteFacturaCuentaPorPagarYSecuenciaEnLaMismaTransaccion() {
  new TransactionTemplate(tm).executeWithoutResult(t->{
   preparar();activar();operador();
   j.update("UPDATE periodos_fiscales SET estado='CERRADO' WHERE empresa_id=?",empresa);
   assertThatThrownBy(()->compras.createAndRegister(input(false,null,"CERRADO-1")))
    .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("período fiscal abierto");
   assertThat(t.isRollbackOnly()).isTrue();
   t.setRollbackOnly();
  });
  assertThat(contar("purchase_invoice")).isZero();assertThat(contar("accounts_payable")).isZero();
  assertThat(contar("asiento_contable")).isZero();assertThat(contar("purchase_invoice_sequence")).isZero();
 }
 @Test void sinAutomatizacionRegistraOperacionSinAsientoYAislaTenantEmpresa() {
  ejecutar(()->{
   preparar();operador();
   var f=compras.createAndRegister(input(false,null,"OFF-1"));
   assertThat(contar("asiento_contable")).isZero();assertThat(contar("accounts_payable")).isEqualTo(1);
   autenticar(UUID.randomUUID(),empresa,Set.of("facturas_proveedores.ver"));
   assertThatThrownBy(()->compras.get(f.id())).isInstanceOf(RecursoNoEncontradoException.class);
   autenticar(tenant,UUID.randomUUID(),Set.of("facturas_proveedores.ver"));
   assertThatThrownBy(()->compras.get(f.id())).isInstanceOf(RecursoNoEncontradoException.class);
  });
 }
 @Test void opcionalesVaciasNoBloqueanGastoSinImpuesto() {
  ejecutar(()->{
   preparar();activar();operador();
   j.update("DELETE FROM cuenta_contable_clave_empresa WHERE empresa_id=? AND clave IN ('INVENTORY_DEFAULT','RECOVERABLE_TAX','PURCHASE_DISCOUNTS')",empresa);
   var f=compras.createAndRegister(input(false,null,"SIN-OPCIONALES"));
   assertThat(asiento(f.id())).isNotNull();
  });
 }
 @Test void inventarioSinCuentaCondicionalRevierteTodaLaOperacion() {
  new TransactionTemplate(tm).executeWithoutResult(t->{
   preparar();activar();operador();
   j.update("DELETE FROM cuenta_contable_clave_empresa WHERE empresa_id=? AND clave='INVENTORY_DEFAULT'",empresa);
   assertThatThrownBy(()->compras.createAndRegister(input(true,null,"SIN-INVENTARIO")))
    .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("Inventario");
   assertThat(t.isRollbackOnly()).isTrue();
   t.setRollbackOnly();
  });
  assertThat(contar("purchase_invoice")).isZero();assertThat(contar("accounts_payable")).isZero();assertThat(contar("asiento_contable")).isZero();
 }
 @Test void impuestoSinCuentaCondicionalFallaConMensajeClaro() {
  new TransactionTemplate(tm).executeWithoutResult(t->{
   preparar();activar();operador();
   var impuesto=repo(ImpuestoRepository.class).saveAndFlush(new Impuesto(tenant,empresa,"TAX-PRUEBA","Impuesto prueba","impuesto prueba",new BigDecimal("18"),TipoImpuesto.PERCENTAGE,null,true,user));
   j.update("DELETE FROM cuenta_contable_clave_empresa WHERE empresa_id=? AND clave='RECOVERABLE_TAX'",empresa);
   assertThatThrownBy(()->compras.createAndRegister(input(false,impuesto.getId(),"SIN-IMPUESTO")))
    .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("Impuesto recuperable");
   assertThat(t.isRollbackOnly()).isTrue();
   t.setRollbackOnly();
  });
  assertThat(contar("purchase_invoice")).isZero();assertThat(contar("accounts_payable")).isZero();assertThat(contar("asiento_contable")).isZero();
 }
 @Test void anularEnPeriodoCerradoConservaFacturaObligacionYAsientoOriginal() {
  ejecutar(()->{
   preparar();activar();operador();var f=compras.createAndRegister(input(false,null,"ANULAR-CERRADO"));var id=asiento(f.id());
   j.update("UPDATE periodos_fiscales SET estado='CERRADO' WHERE empresa_id=?",empresa);
   assertThatThrownBy(()->compras.voidInvoice(f.id(),f.version(),"Anular prueba")).hasMessageContaining("período fiscal abierto");
   assertThat(j.queryForObject("SELECT status FROM purchase_invoice WHERE id=?",String.class,f.id())).isEqualTo("REGISTERED");
   assertThat(j.queryForObject("SELECT estado FROM asiento_contable WHERE id=?",String.class,id)).isEqualTo("CONTABILIZADO");
   assertThat(j.queryForObject("SELECT voided FROM accounts_payable WHERE purchase_invoice_id=?",Boolean.class,f.id())).isFalse();
   assertThat(j.queryForObject("SELECT count(*) FROM asiento_contable WHERE reversa_de=?",Long.class,id)).isZero();
  });
 }
 @Test void solicitudesConcurrentesNoAtraviesanElBloqueoDeRegistroYAnulacion() throws Exception {
  var tx=new TransactionTemplate(tm);
  var borrador=tx.execute(t->{preparar();activar();operador();return compras.create(input(false,null,"CONCURRENTE"));});
  var listo=new CountDownLatch(1);var liberar=new CountDownLatch(1);
  try(var executor=Executors.newVirtualThreadPerTaskExecutor()) {
   var primera=executor.submit(()->{
    operador();
    try {tx.executeWithoutResult(t->{
     t.setRollbackOnly();var f=compras.register(borrador.id(),borrador.version());
     var id=asiento(f.id());assertThat(compras.register(f.id(),borrador.version()).id()).isEqualTo(f.id());
     compras.voidInvoice(f.id(),f.version(),"Concurrencia de prueba");
     assertThat(j.queryForObject("SELECT count(*) FROM asiento_contable WHERE reversa_de=?",Long.class,id)).isEqualTo(1);
     listo.countDown();esperar(liberar);
    });}finally{SecurityContextHolder.clearContext();}
   });
   try {
    esperar(listo);
    var segunda=executor.submit(()->{
     operador();
     try {
      for(boolean anular:List.of(false,true))assertThatThrownBy(()->tx.executeWithoutResult(t->{
       j.execute("SET LOCAL lock_timeout = '300ms'");
       if(anular)compras.voidInvoice(borrador.id(),borrador.version(),"Solicitud simultánea");
       else compras.register(borrador.id(),borrador.version());
      })).hasRootCauseInstanceOf(org.postgresql.util.PSQLException.class);
     }finally{SecurityContextHolder.clearContext();}
    });
    segunda.get(15,TimeUnit.SECONDS);
   }finally{liberar.countDown();}
   primera.get(15,TimeUnit.SECONDS);operador();
   assertThat(j.queryForObject("SELECT status FROM purchase_invoice WHERE id=?",String.class,borrador.id())).isEqualTo("DRAFT");
   assertThat(contar("asiento_contable")).isZero();assertThat(contar("accounts_payable")).isZero();
  }finally {
   liberar.countDown();
   tx.executeWithoutResult(t->{
    for(String tabla:List.of("auditoria","purchase_invoice","purchase_invoice_sequence","supplier","product",
     "configuracion_contable_modulo","cuenta_contable_clave_empresa","asiento_secuencia","periodos_fiscales","cuenta_contable",
     "configuracion_contable","sucursales","usuarios","monedas","condiciones_pago","unit_of_measure",
     "inventory_adjustment_reason","sales_payment_method","sales_return_reason"))
     j.update("DELETE FROM "+tabla+" WHERE empresa_id=?",empresa);
    j.update("DELETE FROM empresas WHERE id=? AND tenant_id=?",empresa,tenant);
   });
  }
 }
 private static void esperar(CountDownLatch señal) {
  try {if(!señal.await(15,TimeUnit.SECONDS))throw new IllegalStateException("Tiempo de prueba excedido.");}
  catch(InterruptedException ex){Thread.currentThread().interrupt();throw new IllegalStateException(ex);}
 }
 private void ejecutar(Runnable accion) {
  new TransactionTemplate(tm).executeWithoutResult(t->{t.setRollbackOnly();accion.run();});
 }
 @Test void convierteCompraConTasaExactaDirectaOInversaYReversionConservaImportesHistoricos() {
  ejecutar(()->{
   preparar();activar();operador();var extranjera=monedaExtranjera();
   var tasa=repo(TasaCambioRepository.class).saveAndFlush(new TasaCambio(tenant,empresa,extranjera,moneda,new BigDecimal("2.5"),fecha,true,user));
   var f=compras.createAndRegister(inputMoneda(extranjera,"DIVISA-DIRECTA"));var id=asiento(f.id());
   assertThat(j.queryForObject("SELECT moneda_id FROM asiento_contable WHERE id=?",UUID.class,id)).isEqualTo(moneda);
   assertThat(j.queryForObject("SELECT fuente_moneda_id FROM asiento_contable WHERE id=?",UUID.class,id)).isEqualTo(extranjera);
   assertThat(j.queryForObject("SELECT fuente_tasa_cambio FROM asiento_contable WHERE id=?",BigDecimal.class,id)).isEqualByComparingTo("2.5");
   assertThat(j.queryForObject("SELECT sum(debito) FROM asiento_contable_linea WHERE asiento_id=?",BigDecimal.class,id)).isEqualByComparingTo("250");
   j.update("UPDATE tasas_cambio SET activo=false WHERE id=?",tasa.getId());
   repo(TasaCambioRepository.class).saveAndFlush(new TasaCambio(tenant,empresa,moneda,extranjera,new BigDecimal("0.4"),fecha,true,user));
   var segunda=compras.createAndRegister(inputMoneda(extranjera,"DIVISA-INVERSA"));
   assertThat(j.queryForObject("SELECT fuente_tasa_cambio FROM asiento_contable WHERE id=?",BigDecimal.class,asiento(segunda.id()))).isEqualByComparingTo("2.5");
   j.update("UPDATE tasas_cambio SET tasa=0.5 WHERE empresa_id=? AND activo",empresa);
   compras.voidInvoice(f.id(),f.version(),"Reversión histórica divisa");
   assertThat(j.queryForObject("SELECT sum(l.debito) FROM asiento_contable_linea l JOIN asiento_contable a ON a.id=l.asiento_id WHERE a.reversa_de=?",BigDecimal.class,id)).isEqualByComparingTo("250");
  });
 }
 @Test void compraEnDivisaSinTasaNoInventaraUnaConversionYRevierteDocumento() {
  new TransactionTemplate(tm).executeWithoutResult(t->{
   preparar();activar();operador();var extranjera=monedaExtranjera();
   assertThatThrownBy(()->compras.createAndRegister(inputMoneda(extranjera,"DIVISA-SIN-TASA"))).hasMessageContaining("tasa de cambio disponible");
   assertThat(t.isRollbackOnly()).isTrue();t.setRollbackOnly();
  });
  assertThat(contar("purchase_invoice")).isZero();assertThat(contar("accounts_payable")).isZero();assertThat(contar("asiento_contable")).isZero();
 }
 private UUID monedaExtranjera() {
  var id=UUID.randomUUID();j.update("INSERT INTO monedas(id,tenant_id,empresa_id,codigo_iso,nombre,simbolo,moneda_base) VALUES (?,?,?,'EUR','Euro','€',false)",id,tenant,empresa);return id;
 }
 private FacturaProveedorInput inputMoneda(UUID id,String numero) {
  var i=input(false,null,numero);return new FacturaProveedorInput(i.proveedorId(),i.sucursalId(),i.numeroFactura(),i.numeroFiscal(),i.fecha(),i.vencimiento(),i.condicionPagoId(),id,i.ordenCompraId(),i.referencia(),i.notas(),i.lineas(),i.version());
 }
 private void preparar() {
  j=new JdbcTemplate(ds);autenticar(tenant,empresa,Set.of("configuracion_contable.editar","configuracion_contable.automatizacion"));
  j.update("INSERT INTO empresas(id,tenant_id,codigo,nombre) VALUES (?,?,?,'Prueba compras')",empresa,tenant,"TEST-"+empresa.toString().substring(0,8));
  j.update("INSERT INTO usuarios(id,tenant_id,empresa_id,usuario,nombre,password_hash) VALUES (?,?,?,'prueba','Prueba','inutilizado')",user,tenant,empresa);
  j.update("INSERT INTO monedas(id,tenant_id,empresa_id,codigo_iso,nombre,simbolo,moneda_base) VALUES (?,?,?,'USD','Dólar','$',true)",moneda,tenant,empresa);
  j.update("INSERT INTO configuracion_contable(tenant_id,empresa_id,moneda_base_id) VALUES (?,?,?) ON CONFLICT DO NOTHING",tenant,empresa,moneda);
  j.update("INSERT INTO sucursales(id,tenant_id,empresa_id,codigo,nombre) VALUES (?,?,?,'PRUEBA','Prueba')",sucursal,tenant,empresa);
  j.update("INSERT INTO periodos_fiscales(tenant_id,empresa_id,anio,mes,nombre,fecha_inicial,fecha_final,estado) VALUES (?,?,2026,11,'Noviembre',?,?,'ABIERTO')",tenant,empresa,fecha.withDayOfMonth(1),fecha.withDayOfMonth(30));
  condicion=UUID.randomUUID();
  j.update("INSERT INTO condiciones_pago(id,tenant_id,empresa_id,codigo,nombre,dias,tipo) VALUES (?,?,?,'CREDITO-PRUEBA','Crédito prueba',30,'CREDIT')",condicion,tenant,empresa);
  j.update("INSERT INTO supplier(id,tenant_id,empresa_id,code,trade_name,supplier_type,created_by,updated_by) VALUES (?,?,?,'PROV-1','Proveedor','NATIONAL',?,?)",proveedor,tenant,empresa,user,user);
  var unidad=UUID.randomUUID();
  j.update("INSERT INTO unit_of_measure(id,tenant_id,empresa_id,name,normalized_name,abbreviation,normalized_abbreviation) VALUES (?,?,?,'Unidad prueba','unidad prueba','ut','ut')",unidad,tenant,empresa);
  for(var id:List.of(producto,servicioProducto)) {
   boolean stock=id.equals(producto);
   j.update("INSERT INTO product(id,tenant_id,empresa_id,code,name,product_type,unit_of_measure_id,track_inventory,created_by,updated_by) VALUES (?,?,?,?,?,?,?,?,?,?)",
    id,tenant,empresa,stock?"PROD-1":"SERV-1",stock?"Mercancía":"Servicio",stock?"PRODUCT":"SERVICE",unidad,stock,user,user);
  }
  var n=new NamedParameterJdbcTemplate(j);var audit=new AuditoriaService(j);
  var modulos=mock(EmpresaModuloService.class);when(modulos.habilitado(anyString())).thenReturn(true);
  var recursos=new CuentaFinancieraContableService(n,new ConfiguracionMotorRepository(n),new CuentaContableRepository(n),modulos,audit);
  var registro=IntegracionesContablesTestSupport.registro(recursos);
  config=new ConfiguracionMotorService(new ConfiguracionMotorRepository(n),new CuentaContableRepository(n),mock(ConfiguracionContableService.class),audit,registro);
  var empresas=mock(EmpresaRepository.class);var emisor=mock(Empresa.class);when(emisor.getNombre()).thenReturn("Prueba");when(emisor.getZonaHoraria()).thenReturn("America/Caracas");
  when(empresas.findByIdAndTenantId(empresa,tenant)).thenReturn(Optional.of(emisor));
  var asientos=new AsientoContableService(new AsientoContableRepository(n),new CuentaContableRepository(n),empresas,mock(DatosEmpresaRepository.class),audit,config);
  posting=new AccountingPostingService(registro,config,asientos);
  tesoreria=new ContabilizacionTesoreriaService(posting);
  eventosInventario=new InventarioEventoContableService(config,posting,new ValoracionInventarioContableService(repo(ProductRepository.class),new AsientoContableRepository(n)));
  var cuentasDinero=new CuentaDineroResolver(repo(CashRegisterRepository.class),repo(BankAccountRepository.class));
  pagos=transaccional(new SupplierPaymentService(repo(SupplierPaymentRepository.class),repo(SupplierPaymentApplicationRepository.class),repo(SupplierPaymentDraftAllocationRepository.class),
   repo(FinancialMovementRepository.class),cuentasDinero,mock(CashRegisterSessionService.class),audit,repo(SupplierRepository.class),repo(MonedaRepository.class),
   repo(PurchaseInvoiceRepository.class),repo(AccountsPayableRepository.class),repo(SupplierCreditNoteRepository.class),new SupplierPaymentNumberService(em),
   repo(BankReconciliationMatchRepository.class),new IdempotentOperationService(j,new io.micrometer.core.instrument.simple.SimpleMeterRegistry(),5000),tesoreria));
  var target=new PurchaseInvoiceService(repo(PurchaseInvoiceRepository.class),repo(AccountsPayableRepository.class),repo(SupplierRepository.class),
   repo(SucursalRepository.class),repo(MonedaRepository.class),repo(CondicionPagoRepository.class),repo(ImpuestoRepository.class),
   repo(ProductRepository.class),repo(PurchaseOrderRepository.class),new PurchaseOrderCalculationService(),new FacturaProveedorMapper(),
   audit,pagos,cuentasDinero,new PurchaseInvoiceNumberService(em),
   new CompraEventoContableService(repo(ProductRepository.class),config,posting));
  var proxy=new ProxyFactory(target);proxy.setProxyTargetClass(true);
  proxy.addAdvice(new TransactionInterceptor(tm,new AnnotationTransactionAttributeSource()));
  compras=(PurchaseInvoiceService)proxy.getProxy();
 }
 private void activar() {
  var actual=config.obtener();var gasto=j.queryForObject("SELECT id FROM cuenta_contable WHERE empresa_id=? AND clasificacion='GASTOS' AND tipo='MOVIMIENTO' AND activo LIMIT 1",UUID.class,empresa);
  var inventario=j.queryForObject("SELECT cuenta_id FROM cuenta_contable_clave_empresa WHERE empresa_id=? AND clave='INVENTORY_DEFAULT'",UUID.class,empresa);
  config.guardar(new ConfiguracionMotorDto.Entrada(actual.version(),"DEVENGADO",true,Map.of("PURCHASE_EXPENSE",gasto,"INVENTORY_DEFAULT",inventario),Map.of(Modulo.COMPRAS,true)));
 }
 private void activarSeis() {
  var actual=config.obtener();Map<String,UUID> cuentas=new HashMap<>();Map<Modulo,Boolean> flags=new EnumMap<>(Modulo.class);
  for(var m:Modulo.automatizables())flags.put(m,true);
  for(var f:FuncionesContables.TODAS)if(f.modulos().stream().anyMatch(Modulo.automatizables()::contains)) {
   if(actual.cuentas().containsKey(f.clave())&&FuncionesContables.compatible(f,actual.cuentas().get(f.clave())))continue;
   var clase=f.clasificaciones().iterator().next();
   cuentas.put(f.clave(),j.queryForObject("SELECT id FROM cuenta_contable WHERE empresa_id=? AND clasificacion=? AND tipo='MOVIMIENTO' AND activo LIMIT 1",UUID.class,empresa,clase));
  }
  var guardada=config.guardar(new ConfiguracionMotorDto.Entrada(actual.version(),"DEVENGADO",true,cuentas,flags));
  assertThat(guardada.modulos()).hasSize(6).allMatch(m->m.integrationAvailable()&&m.completo()&&m.efectivo());
  assertThat(config.obtener().modulos()).extracting(ConfiguracionMotorDto.EstadoModulo::modulo).containsExactlyElementsOf(Modulo.automatizables());
 }
 private void recursosYCliente() {
  banco=UUID.randomUUID();almacen=UUID.randomUUID();cliente=UUID.randomUUID();
  var cuenta=j.queryForObject("SELECT cuenta_id FROM cuenta_contable_clave_empresa WHERE empresa_id=? AND clave='CASH_DEFAULT'",UUID.class,empresa);
  j.update("INSERT INTO cuentas_bancarias(id,tenant_id,empresa_id,moneda_id,codigo,banco_nombre,nombre_cuenta,tipo_cuenta,numero_cuenta_cifrado,numero_cuenta_ultimos4,numero_cuenta_fingerprint,cuenta_contable_id) VALUES (?,?,?,?,'BANCO-TEST','Banco prueba','Banco prueba','CHECKING','dato-prueba','0001',?,?)",banco,tenant,empresa,moneda,UUID.randomUUID().toString(),cuenta);
  j.update("INSERT INTO warehouse(id,tenant_id,empresa_id,code,name,normalized_name,branch_id,warehouse_type,active) VALUES (?,?,?,'ALM-TEST','Almacén prueba','almacén prueba',?,'GENERAL',true)",almacen,tenant,empresa,sucursal);
  j.update("INSERT INTO customer(id,tenant_id,empresa_id,code,person_type,first_names,last_names,payment_term_id,currency_id,created_by,updated_by) VALUES (?,?,?,'CLI-TEST','FISICA','Cliente','Prueba',?,?,?,?)",cliente,tenant,empresa,condicion,moneda,user,user);
  metodoBanco=UUID.randomUUID();
  j.update("INSERT INTO sales_payment_method(id,tenant_id,empresa_id,code,name,type,active,display_order,requires_reference,requires_bank_account,allows_change,is_cash,is_electronic,is_default) VALUES (?,?,?,'BANK-TEST','Banco prueba','BANK_TRANSFER',true,1,false,true,false,false,true,false)",metodoBanco,tenant,empresa);
 }
 private CobroClienteService cobros() {
  return transaccional(new CobroClienteService(new CobroClienteRepository(j),repo(ClienteRepository.class),repo(MonedaRepository.class),repo(SucursalRepository.class),repo(MetodoPagoVentaRepository.class),
   new CuentaDineroResolver(repo(CashRegisterRepository.class),repo(BankAccountRepository.class)),mock(CashRegisterSessionService.class),repo(FinancialMovementRepository.class),repo(BankReconciliationMatchRepository.class),new AuditoriaService(j),tesoreria));
 }
 private void facturaCliente() {
  var caja=UUID.randomUUID();var sesion=UUID.randomUUID();var terminal=UUID.randomUUID();facturaCliente=UUID.randomUUID();cuentaCobrar=UUID.randomUUID();
  j.update("INSERT INTO cajas(id,tenant_id,empresa_id,sucursal_id,moneda_id,codigo,nombre) VALUES (?,?,?,?,?,'CAJA-TEST','Caja sin cuenta no utilizada')",caja,tenant,empresa,sucursal,moneda);
  j.update("INSERT INTO cash_register_session(id,tenant_id,empresa_id,cash_register_id,branch_id,currency_id,business_date,shift_number,display_code,opened_by,opening_amount) VALUES (?,?,?,?,?,?,?,1,'CAJA-TEST',?,0)",sesion,tenant,empresa,caja,sucursal,moneda,fecha,user);
  j.update("INSERT INTO pos_terminal(id,tenant_id,empresa_id,branch_id,cash_register_id,token_hash,name,created_by) VALUES (?,?,?,?,?,?,'Terminal prueba',?)",terminal,tenant,empresa,sucursal,caja,UUID.randomUUID().toString(),user);
  j.update("""
   INSERT INTO sales_invoice(id,tenant_id,empresa_id,internal_number,status,invoice_date,confirmed_at,confirmed_by,terminal_id,cash_register_id,cash_register_session_id,branch_id,warehouse_id,customer_id,customer_name,seller_name,currency_id,currency_code,currency_symbol,payment_condition,payment_term_id,credit_days,due_date,subtotal,discount_total,surcharge_total,tax_total,total,received_amount,change_amount,idempotency_key)
   VALUES (?,?,?,'FV-TEST','CONFIRMED',?,CURRENT_TIMESTAMP,?,?,?,?,?,?,?,'Cliente Prueba','Prueba',?,'USD','$','Crédito',?,30,?,100,0,0,0,100,0,0,?)
   """,facturaCliente,tenant,empresa,fecha,user,terminal,caja,sesion,sucursal,almacen,cliente,moneda,condicion,fecha.plusDays(30),UUID.randomUUID());
  j.update("INSERT INTO customer_accounts_receivable(id,tenant_id,empresa_id,sales_invoice_id,customer_id,currency_id,original_amount,applied_amount,due_date,status) VALUES (?,?,?,?,?,?,100,0,?,'PENDING')",cuentaCobrar,tenant,empresa,facturaCliente,cliente,moneda,fecha.plusDays(30));
 }
 private UUID asientoOrigen(UUID documento,String origen) {return j.queryForObject("SELECT id FROM asiento_contable WHERE tenant_id=? AND empresa_id=? AND fuente_id=? AND origen=? AND tipo='AUTOMATICO'",UUID.class,tenant,empresa,documento,origen);}
 @Test void cxpConfirmaPagoAplicadoABancoYRevierteSinDuplicarLaCompra() {
  ejecutar(()->{
   preparar();activarSeis();recursosYCliente();operador();var compra=compras.createAndRegister(input(false,null,"COMPRA-PAGADA"));
   var i=new PagoProveedorInput(proveedor,fecha,moneda,new BigDecimal("120"),MedioPagoMovimiento.BANK_TRANSFER,TipoCuentaDinero.BANK_ACCOUNT,banco,null,null,null,
    List.of(new PagoProveedorInput.Aplicacion(compra.id(),new BigDecimal("100"))),null,UUID.randomUUID());
   var d=pagos.createAndConfirm(i);var id=asientoOrigen(d.id(),"CXP");
   assertThat(j.queryForObject("SELECT sum(debito) FROM asiento_contable_linea WHERE asiento_id=?",BigDecimal.class,id)).isEqualByComparingTo("120");
   assertThat(pagos.confirm(d.id(),d.version()).id()).isEqualTo(d.id());assertThat(contar("asiento_contable")).isEqualTo(2);
   var otra=compras.createAndRegister(input(false,null,"COMPRA-ANTICIPO"));
   var aplicada=pagos.apply(d.id(),new AplicarPagoProveedorInput(List.of(new PagoProveedorInput.Aplicacion(otra.id(),new BigDecimal("20"))),d.version()));
   assertThat(j.queryForObject("SELECT count(*) FROM asiento_contable WHERE empresa_id=? AND origen='CXP' AND tipo='AUTOMATICO'",Long.class,empresa)).isEqualTo(2);
   pagos.voidPayment(d.id(),aplicada.version(),"Anulación pago prueba");
   assertThat(j.queryForObject("SELECT estado FROM asiento_contable WHERE id=?",String.class,id)).isEqualTo("REVERSADO");
   assertThat(j.queryForObject("SELECT applied_amount FROM accounts_payable WHERE purchase_invoice_id=?",BigDecimal.class,compra.id())).isEqualByComparingTo("0");
   assertThat(j.queryForObject("SELECT applied_amount FROM accounts_payable WHERE purchase_invoice_id=?",BigDecimal.class,otra.id())).isEqualByComparingTo("0");
  });
 }
 @Test void cxcConfirmaCobroAplicadoYAnticipoConBancoSinBloquearCajaNoUtilizada() {
  ejecutar(()->{
   preparar();activarSeis();recursosYCliente();facturaCliente();operador();var servicio=cobros();
   var input=new CobroClienteInput(cliente,moneda,sucursal,fecha,new BigDecimal("120"),null,null,null,null,UUID.randomUUID(),
    List.of(new CobroClienteInput.AplicacionFactura(cuentaCobrar,facturaCliente,new BigDecimal("100"))),
    List.of(new AplicacionCobroInput(metodoBanco,new BigDecimal("120"),new BigDecimal("120"),banco,null,null)));
   var d=servicio.confirmar(input);var id=asientoOrigen(d.id(),"CXC");
   assertThat(j.queryForObject("SELECT count(*) FROM asiento_contable_linea WHERE asiento_id=?",Long.class,id)).isEqualTo(3);
   assertThat(servicio.confirmar(input).id()).isEqualTo(d.id());assertThat(contar("asiento_contable")).isEqualTo(1);
   var otraFactura=UUID.randomUUID();var otraCuenta=UUID.randomUUID();
   j.update("INSERT INTO sales_invoice SELECT (jsonb_populate_record(NULL::sales_invoice,to_jsonb(f)||jsonb_build_object('id',?::uuid,'internal_number','FV-TEST-2','idempotency_key',?::uuid))).* FROM sales_invoice f WHERE f.tenant_id=? AND f.empresa_id=? AND f.id=?",otraFactura,UUID.randomUUID(),tenant,empresa,facturaCliente);
   j.update("INSERT INTO customer_accounts_receivable(id,tenant_id,empresa_id,sales_invoice_id,customer_id,currency_id,original_amount,applied_amount,due_date,status) VALUES (?,?,?,?,?,?,100,0,?,'PENDING')",otraCuenta,tenant,empresa,otraFactura,cliente,moneda,fecha.plusDays(30));
   servicio.aplicarDisponible(d.id(),new AplicarSaldoClienteInput(List.of(new CobroClienteInput.AplicacionFactura(otraCuenta,otraFactura,new BigDecimal("20")))));
   assertThat(contar("asiento_contable")).isEqualTo(2);
   servicio.anular(d.id(),"Anulación cobro prueba");
   assertThat(j.queryForObject("SELECT estado FROM asiento_contable WHERE id=?",String.class,id)).isEqualTo("REVERSADO");
   assertThat(j.queryForObject("SELECT applied_amount FROM customer_accounts_receivable WHERE id=?",BigDecimal.class,cuentaCobrar)).isEqualByComparingTo("0");
   assertThat(j.queryForObject("SELECT applied_amount FROM customer_accounts_receivable WHERE id=?",BigDecimal.class,otraCuenta)).isEqualByComparingTo("0");
   assertThat(j.queryForObject("SELECT count(*) FROM asiento_contable WHERE empresa_id=? AND tipo='REVERSION'",Long.class,empresa)).isEqualTo(2);
  });
 }
 @Test void inventarioConfirmaAjustePropioYRevierteValorHistoricoAunqueCambieCosto() {
  ejecutar(()->{
   preparar();activarSeis();recursosYCliente();operador();j.update("UPDATE product SET purchase_cost=10,currency_id=? WHERE id=?",moneda,producto);
   var motivo=UUID.randomUUID();j.update("INSERT INTO inventory_adjustment_reason(id,tenant_id,empresa_id,code,name,allowed_direction) VALUES (?,?,?,'RAZON-TEST','Prueba','BOTH')",motivo,tenant,empresa);
   var movimientos=repo(InventoryMovementRepository.class);
   var servicio=transaccional(new AjusteInventarioService(repo(AjusteInventarioRepository.class),repo(LineaAjusteInventarioRepository.class),repo(MotivoAjusteInventarioRepository.class),repo(AlmacenRepository.class),repo(ProductRepository.class),movimientos,
    new InventoryMovementService(movimientos,new InventoryMovementNumberService(j)),new AjusteInventarioNumeroService(j),new AuditoriaService(j),mock(IdempotentOperationService.class),eventosInventario));
   var creado=servicio.crear(new AjusteInventarioInput(fecha,almacen,motivo,null,null,null,List.of(new AjusteInventarioInput.Linea(producto,null,new BigDecimal("2")))));
   servicio.confirmar(creado.id());var id=asientoOrigen(creado.id(),"INVENTARIO");
   assertThat(j.queryForObject("SELECT sum(debito) FROM asiento_contable_linea WHERE asiento_id=?",BigDecimal.class,id)).isEqualByComparingTo("20");
   assertThat(j.queryForObject("SELECT fuente_datos->'valoraciones'->0->>'costoUnitario' FROM asiento_contable WHERE id=?",String.class,id)).isNotBlank();
   servicio.confirmar(creado.id());assertThat(contar("asiento_contable")).isEqualTo(1);
   j.update("UPDATE product SET purchase_cost=100 WHERE id=?",producto);
   servicio.revertir(creado.id(),"Prueba histórica");
   assertThat(j.queryForObject("SELECT estado FROM asiento_contable WHERE id=?",String.class,id)).isEqualTo("REVERSADO");
   assertThat(j.queryForObject("SELECT sum(l.debito) FROM asiento_contable_linea l JOIN asiento_contable a ON a.id=l.asiento_id WHERE a.reversa_de=?",BigDecimal.class,id)).isEqualByComparingTo("20");
  });
 }
 @Test void facturaAlContadoTieneUnReconocimientoEnComprasYUnaLiquidacionEnCxP() {
  ejecutar(()->{
   preparar();activarSeis();recursosYCliente();operador();var contado=UUID.randomUUID();
   j.update("INSERT INTO condiciones_pago(id,tenant_id,empresa_id,codigo,nombre,dias,tipo) VALUES (?,?,?,'CASH-TEST','Contado prueba',0,'CASH')",contado,tenant,empresa);
   var i=input(false,null,"CONTADO-TEST");
   var entrada=new FacturaProveedorInput(i.proveedorId(),i.sucursalId(),i.numeroFactura(),null,fecha,fecha,contado,moneda,null,null,null,i.lineas(),null);
   var f=compras.createAndRegister(entrada,new PagoFacturaProveedorInput(TipoCuentaDinero.BANK_ACCOUNT,banco,MedioPagoMovimiento.BANK_TRANSFER,null,UUID.randomUUID()));
   assertThat(contar("asiento_contable")).isEqualTo(2);
   assertThat(j.queryForList("SELECT origen FROM asiento_contable WHERE empresa_id=? AND tipo='AUTOMATICO' ORDER BY origen",String.class,empresa)).containsExactly("COMPRAS","CXP");
   var ap=j.queryForObject("SELECT cuenta_id FROM cuenta_contable_clave_empresa WHERE empresa_id=? AND clave='ACCOUNTS_PAYABLE_DEFAULT'",UUID.class,empresa);
   assertThat(j.queryForObject("SELECT sum(l.debito-l.credito) FROM asiento_contable_linea l WHERE l.empresa_id=? AND l.cuenta_id=?",BigDecimal.class,empresa,ap)).isEqualByComparingTo("0");
   compras.voidInvoice(f.id(),f.version(),"Anular contado prueba");
   assertThat(j.queryForObject("SELECT count(*) FROM asiento_contable WHERE empresa_id=? AND estado='REVERSADO'",Long.class,empresa)).isEqualTo(2);
  });
 }
 private FacturaProveedorInput input(boolean stock,UUID impuesto,String numero) {
  return new FacturaProveedorInput(proveedor,sucursal,numero,null,fecha,fecha.plusDays(30),condicion,moneda,null,null,null,
   List.of(new LineaFacturaProveedorInput(stock?producto:servicioProducto,"Compra prueba",BigDecimal.ONE,new BigDecimal("100"),BigDecimal.ZERO,impuesto)),null);
 }
 private UUID asiento(UUID factura) { return j.queryForObject("SELECT id FROM asiento_contable WHERE tenant_id=? AND empresa_id=? AND fuente_id=? AND fuente_evento='REGISTRO'",UUID.class,tenant,empresa,factura); }
 private String claseDebito(UUID asiento) { return j.queryForObject("SELECT c.clasificacion FROM asiento_contable_linea l JOIN cuenta_contable c ON (c.tenant_id,c.empresa_id,c.id)=(l.tenant_id,l.empresa_id,l.cuenta_id) WHERE l.asiento_id=? AND l.debito>0 LIMIT 1",String.class,asiento); }
 private long contar(String tabla) { return j.queryForObject("SELECT count(*) FROM "+tabla+" WHERE empresa_id=?",Long.class,empresa); }
 private static <T>T repo(Class<T> tipo){return repositories.getRepository(tipo);}
 @SuppressWarnings("unchecked") private static <T>T transaccional(T target) {
  var proxy=new ProxyFactory(target);proxy.setProxyTargetClass(true);proxy.addAdvice(new TransactionInterceptor(tm,new AnnotationTransactionAttributeSource()));return (T)proxy.getProxy();
 }
 private void operador(){autenticar(tenant,empresa,Set.of("facturas_proveedores.crear","facturas_proveedores.registrar","facturas_proveedores.anular","facturas_proveedores.ver"));}
 private void autenticar(UUID t,UUID e,Set<String> permisos) {
  var p=new TenantPrincipal(user,t,e,null,"TEST","Prueba","operador","",true,true,Set.of(),permisos);
  SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(p,null,p.getAuthorities()));
 }
}
