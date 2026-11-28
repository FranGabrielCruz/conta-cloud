package com.citacloud.springboot.contacloud.app.dto;
import com.citacloud.springboot.contacloud.app.models.TiposRetencion.*;
import java.util.UUID;import java.math.BigDecimal;import java.time.OffsetDateTime;
public final class RetencionDto {
 private RetencionDto(){}
 public record Entrada(String nombre,Tipo tipo,BigDecimal tasa,Base base,Aplicacion aplicacion,Direccion direccion,String descripcion,boolean activa,Long version,UUID idempotencia){}
 public record Regla(UUID id,String codigo,String nombre,Tipo tipo,BigDecimal tasa,Base base,Aplicacion aplicacion,Direccion direccion,String descripcion,boolean activa,boolean protegida,long version){}
 public record Filtro(Tipo tipo,Aplicacion aplicacion,Boolean activa,String buscar,int pagina,int tamano){}
 public record Estado(@jakarta.validation.constraints.NotNull @jakarta.validation.constraints.PositiveOrZero Long version){}
 /** Importes calculados por el adaptador backend de la operación, nunca fuente de un POST de aplicación. */
 public record Bases(BigDecimal gravado,BigDecimal servicio,BigDecimal impuesto,int decimales){}
 public record Resultado(UUID reglaId,Tipo tipo,String nombre,BigDecimal tasa,Base base,BigDecimal baseImporte,BigDecimal importe,Direccion direccion){}
 public record Aplicada(UUID id,UUID reglaId,Operacion origen,UUID origenId,String numero,String moneda,Resultado snapshot,Modo modo,OffsetDateTime fecha){}
}
