package com.citacloud.springboot.contacloud.app.dto;
import com.citacloud.springboot.contacloud.app.models.TiposRetencion.*;
import java.util.UUID;
import java.time.LocalDate;
import java.math.BigDecimal;
public final class RetencionReporteDto {
 private RetencionReporteDto(){}
 public enum Destino {FORMATO_607,IR17,IT1}
 public record Hecho(UUID id,UUID documentoId,String documentoTipo,UUID operacionId,String operacionTipo,
  UUID asientoId,LocalDate fecha,String moneda,Tipo tipo,Direccion direccion,String nombre,
  BigDecimal base,BigDecimal tasa,BigDecimal importe,String conceptoIsr,String traceId){}
}
