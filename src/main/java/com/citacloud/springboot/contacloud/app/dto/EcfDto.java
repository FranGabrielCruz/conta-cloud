package com.citacloud.springboot.contacloud.app.dto;
import com.citacloud.springboot.contacloud.app.models.EstadoEcf.*;
import java.util.*;import java.time.*;import java.math.BigDecimal;
public final class EcfDto {
 private EcfDto(){}
 public record Configuracion(boolean habilitada,String ambiente,String rnc,String secretoRef){}
 public record Disponibilidad(boolean configurada,String mensaje,String ambiente,List<Tipo> tipos){}
 public record Filtro(LocalDate desde,LocalDate hasta,Tipo tipo,Dgii estado,String buscar,int pagina,int tamano){}
 public record Resumen(UUID id,String encf,LocalDate fecha,String documento,String receptor,String identificacion,String moneda,BigDecimal total,Proceso proceso,Dgii dgii){}
 public record Traza(String evento,String mensaje,OffsetDateTime fecha,String traceId){}
 public record Detalle(Resumen resumen,Tipo tipo,String ambiente,String moduloOrigen,String tipoOrigen,UUID origenId,
  BigDecimal subtotal,BigDecimal impuestos,String receptorTipo,String trackId,OffsetDateTime generado,OffsetDateTime firmado,
  OffsetDateTime enviado,OffsetDateTime consultado,OffsetDateTime respondido,String codigo,String mensaje,int intentos,
  OffsetDateTime ultimoIntento,OffsetDateTime proximoIntento,String error,boolean reintentable,
  String acuse,OffsetDateTime fechaAcuse,String comercial,OffsetDateTime fechaComercial,Set<String> artefactos,List<Traza> trazas){}
}
