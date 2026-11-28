package com.citacloud.springboot.contacloud.app.services;
import com.citacloud.springboot.contacloud.app.dto.RetencionDto.*;import com.citacloud.springboot.contacloud.app.models.TiposRetencion.*;
import java.math.*;import java.util.Optional;
public final class RetencionCalculo {
 private RetencionCalculo(){}
 public static Optional<Resultado> evaluar(Regla r,Operacion operacion,Bases bases,boolean condicionesValidadas){
  if(!r.activa()||!r.aplicacion().permite(operacion)||!condicionesValidadas)return Optional.empty();
  if(bases==null||bases.decimales()<0||bases.decimales()>4)throw new ReglaNegocioException("La operación no dispone de una precisión monetaria válida.");
  BigDecimal base=switch(r.base()){case MONTO_GRAVADO->bases.gravado();case IMPORTE_SERVICIO->bases.servicio();case IMPUESTO_CALCULADO->bases.impuesto();};
  if(base==null||base.signum()<0)throw new ReglaNegocioException("La operación no dispone de la base fiscal requerida por esta retención.");
  BigDecimal monto=base.multiply(r.tasa()).divide(new BigDecimal("100"),bases.decimales(),RoundingMode.HALF_UP);
  return Optional.of(new Resultado(r.id(),r.tipo(),r.nombre(),r.tasa(),r.base(),base,monto,r.direccion()));
 }
}
