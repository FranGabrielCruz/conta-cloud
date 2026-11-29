package com.citacloud.springboot.contacloud.app.services;

import com.citacloud.springboot.contacloud.app.dto.RetencionDto.*;
import com.citacloud.springboot.contacloud.app.models.TiposRetencion.*;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class RetencionDistribucionTest {
 private Regla regla(PoliticaParcial politica){return new Regla(UUID.randomUUID(),"R1","ISR",Tipo.ISR,new BigDecimal("10"),Base.MONTO_GRAVADO,Aplicacion.COMPRAS_PAGOS,Direccion.PRACTICADA,null,true,false,0,"02",Momento.PAGO,politica);}
 @Test void liquidacionCompletaCalculaRetencionSobreBaseFiscal(){
  var r=RetencionDistribucion.calcular(regla(PoliticaParcial.PROPORCIONAL),Operacion.PAGO,new Bases(new BigDecimal("100000"),null,new BigDecimal("18000"),2),new BigDecimal("118000"),new BigDecimal("118000"),BigDecimal.ZERO,BigDecimal.ZERO);
  assertThat(r.importe()).isEqualByComparingTo("10000");
 }
 @Test void parcialAcumuladoCompensaCentavosAlCompletarDocumento(){
  var regla=regla(PoliticaParcial.PROPORCIONAL);var bases=new Bases(BigDecimal.ONE,null,BigDecimal.ZERO,2);BigDecimal retenido=BigDecimal.ZERO,cobertura=BigDecimal.ZERO;
  for(var importe:new String[]{"0.33","0.33","0.34"}){var pago=new BigDecimal(importe);var r=RetencionDistribucion.calcular(regla,Operacion.PAGO,bases,pago,BigDecimal.ONE,cobertura,retenido);retenido=retenido.add(r.importe());cobertura=cobertura.add(pago);}
  assertThat(retenido).isEqualByComparingTo("0.10");
 }
 @Test void reglaSinParcialesRechazaPagoIncompleto(){
  assertThatThrownBy(()->RetencionDistribucion.calcular(regla(PoliticaParcial.NO_PARCIALES),Operacion.PAGO,new Bases(BigDecimal.TEN,null,BigDecimal.ZERO,2),BigDecimal.ONE,BigDecimal.TEN,BigDecimal.ZERO,BigDecimal.ZERO)).isInstanceOf(ReglaNegocioException.class).hasMessageContaining("liquidación completa");
 }
 @Test void coberturaNoPuedeSuperarDocumento(){
  assertThatThrownBy(()->RetencionDistribucion.calcular(regla(PoliticaParcial.PROPORCIONAL),Operacion.PAGO,new Bases(BigDecimal.TEN,null,BigDecimal.ZERO,2),BigDecimal.TEN,BigDecimal.TEN,BigDecimal.ONE,BigDecimal.ZERO)).isInstanceOf(ReglaNegocioException.class).hasMessageContaining("cobertura disponible");
 }
}
