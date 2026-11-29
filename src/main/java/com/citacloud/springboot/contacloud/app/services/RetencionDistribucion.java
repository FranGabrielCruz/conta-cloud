package com.citacloud.springboot.contacloud.app.services;

import com.citacloud.springboot.contacloud.app.dto.RetencionDto.*;
import com.citacloud.springboot.contacloud.app.models.TiposRetencion.*;
import java.math.*;

/** Reparto explícito por cobertura, con redondeo acumulado por versión de regla. */
public final class RetencionDistribucion {
 private RetencionDistribucion(){}
 public static Resultado calcular(Regla regla,Operacion operacion,Bases bases,BigDecimal cobertura,BigDecimal denominador,
                                  BigDecimal coberturaAnterior,BigDecimal retenidoAnterior){
  if(regla.momento()==null||regla.politicaParcial()==null)throw new ReglaNegocioException("Configura el momento de aplicación y la política de pagos parciales de la retención.");
  if(cobertura==null||denominador==null||cobertura.signum()<=0||denominador.signum()<=0||cobertura.compareTo(denominador)>0)
   throw new ReglaNegocioException("El importe a liquidar no permite calcular esta retención.");
  if(regla.politicaParcial()==PoliticaParcial.NO_PARCIALES&&cobertura.compareTo(denominador)!=0)
   throw new ReglaNegocioException("Esta regla solo permite la liquidación completa. Configura una política proporcional para utilizarla en pagos parciales.");
  BigDecimal acumulada=coberturaAnterior.add(cobertura);
  if(acumulada.compareTo(denominador)>0)throw new ReglaNegocioException("La retención excedería la cobertura disponible del documento.");
  var proporcion=acumulada.divide(denominador,16,RoundingMode.HALF_UP);
  var acumulado=RetencionCalculo.evaluar(regla,operacion,new Bases(escalar(bases.gravado(),proporcion),escalar(bases.servicio(),proporcion),escalar(bases.impuesto(),proporcion),bases.decimales()),true)
   .orElseThrow(()->new ReglaNegocioException("La regla de retención no está activa o no corresponde a esta operación."));
  var individual=RetencionCalculo.evaluar(regla,operacion,new Bases(escalar(bases.gravado(),cobertura.divide(denominador,16,RoundingMode.HALF_UP)),escalar(bases.servicio(),cobertura.divide(denominador,16,RoundingMode.HALF_UP)),escalar(bases.impuesto(),cobertura.divide(denominador,16,RoundingMode.HALF_UP)),bases.decimales()),true).orElseThrow();
  BigDecimal importe=acumulado.importe().subtract(retenidoAnterior);
  if(importe.signum()<0||importe.compareTo(cobertura)>0)throw new ReglaNegocioException("El importe de la retención no es coherente con la liquidación.");
  return new Resultado(individual.reglaId(),individual.tipo(),individual.nombre(),individual.tasa(),individual.base(),individual.baseImporte().setScale(4,RoundingMode.HALF_UP),importe,individual.direccion());
 }
 private static BigDecimal escalar(BigDecimal valor,BigDecimal proporcion){return valor==null?null:valor.multiply(proporcion);}
}
