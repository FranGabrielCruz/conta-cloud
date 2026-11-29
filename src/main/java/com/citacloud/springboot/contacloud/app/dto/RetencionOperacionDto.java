package com.citacloud.springboot.contacloud.app.dto;

import com.citacloud.springboot.contacloud.app.models.TiposRetencion.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

public final class RetencionOperacionDto {
 private RetencionOperacionDto(){}
 /** IDs y contexto comercial; nunca tasa, base fiscal ni importe calculado por el cliente. */
 public record Elegir(Operacion operacion,UUID origenId,UUID documentoId,UUID reglaId,long reglaVersion) {}
 public record ParaCobro(UUID documentoId,UUID reglaId,long reglaVersion) {}
 public record ReglaSeleccionada(UUID reglaId,long version) {}
 public record Propuesta(UUID seleccionId,UUID documentoId,RetencionDto.Regla regla,BigDecimal base,BigDecimal importe,BigDecimal cobertura,String aviso) {public Propuesta(UUID seleccionId,UUID documentoId,RetencionDto.Regla regla,BigDecimal base,BigDecimal importe,BigDecimal cobertura){this(seleccionId,documentoId,regla,base,importe,cobertura,null);}}
 public record Historica(UUID id,UUID documentoId,String codigo,String nombre,Tipo tipo,Direccion direccion,
  BigDecimal tasa,Base baseTipo,BigDecimal base,BigDecimal importe,Momento momento,LocalDate fecha,
  UUID origenId,String origenTipo,UUID asientoId,boolean revertida) {}
 public record Totales(BigDecimal documento,BigDecimal retenido,BigDecimal neto,List<Propuesta> propuestas) {}
}
