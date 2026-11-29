package com.citacloud.springboot.contacloud.app.services;

import com.citacloud.springboot.contacloud.app.dto.EventoContable;
import com.citacloud.springboot.contacloud.app.dto.AsientoContableDto.LineaConfigurada;
import com.citacloud.springboot.contacloud.app.dto.ConfiguracionMotorDto.Modulo;
import com.citacloud.springboot.contacloud.app.models.TiposRetencion.Direccion;
import java.math.BigDecimal;import java.util.*;
import org.springframework.context.annotation.*;

/** La liquidación fiscal tiene su evento contable; no modifica el asiento original de la factura. */
@Configuration
public class RetencionesContables {
 private record Handler(Modulo modulo,CuentaFinancieraContableService recursos) implements IntegracionContableHandler {
  public Set<String> eventos(){return Set.of("RETENCION:APLICACION");}
  public List<LineaConfigurada> proponer(EventoContable evento){
   var r=(EventoContable.Retencion)evento.datos();boolean practicada=r.direccion()==Direccion.PRACTICADA;var importe=r.importe();
   String clave="RETENTION_"+r.tipo().name()+(practicada?"_PAYABLE":"_RECEIVABLE");
   UUID cuentaRecurso=r.recurso()==null?null:recursos.paraOperacion(r.recurso().tipo(),r.recurso().id());
   var contrapartida=new LineaConfigurada(cuentaRecurso==null?(practicada?"ACCOUNTS_PAYABLE_DEFAULT":"ACCOUNTS_RECEIVABLE_DEFAULT"):null,
    "Liquidación por retención",practicada?importe:BigDecimal.ZERO,practicada?BigDecimal.ZERO:importe,null,cuentaRecurso);
   var fiscal=new LineaConfigurada(clave,"Retención "+r.tipo().name(),practicada?BigDecimal.ZERO:importe,practicada?importe:BigDecimal.ZERO);
   return List.of(contrapartida,fiscal);
  }
 }
 @Bean IntegracionContableHandler retencionesCompras(CuentaFinancieraContableService r){return new Handler(Modulo.COMPRAS,r);}
 @Bean IntegracionContableHandler retencionesVentas(CuentaFinancieraContableService r){return new Handler(Modulo.VENTAS,r);}
 @Bean IntegracionContableHandler retencionesPagos(CuentaFinancieraContableService r){return new Handler(Modulo.CXP,r);}
 @Bean IntegracionContableHandler retencionesCobros(CuentaFinancieraContableService r){return new Handler(Modulo.CXC,r);}
}
