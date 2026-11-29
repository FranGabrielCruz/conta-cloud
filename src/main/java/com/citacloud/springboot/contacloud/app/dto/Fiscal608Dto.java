package com.citacloud.springboot.contacloud.app.dto;
import java.time.*;
import java.util.*;
public final class Fiscal608Dto {
 private Fiscal608Dto(){}
 public enum Estado {VALIDO,ADVERTENCIA,ERROR}
 public record Motivo(String codigo,String nombre,LocalDate desde,LocalDate hasta){}
 public record TipoComprobante(UUID id,String codigo,String nombre,String prefijo){}
 public record Comprobante(UUID id,UUID sucursalId,UUID tipoId,UUID secuenciaId,String ncf,LocalDate emision,String tipoNombre,String prefijo,String modulo,String origenTipo,UUID origenId,String numero,String estado,long version){}
 public record Anular(@jakarta.validation.constraints.NotNull LocalDate fecha,@jakarta.validation.constraints.NotBlank String motivo,String observacion,long version,@jakarta.validation.constraints.NotNull UUID idempotencia){}
 public record Anulacion(UUID id,UUID comprobanteId,UUID sucursalId,UUID tipoId,String ncf,LocalDate emision,LocalDate fecha,String tipoNombre,String prefijo,String versionFormato,String motivoCodigo,String motivoNombre,LocalDate motivoDesde,LocalDate motivoHasta,String observacion,String modulo,String origenTipo,UUID origenId,String numero,UUID usuario,OffsetDateTime anuladaEn,String traceId,String estadoComprobante,boolean origenAnulado,boolean duplicado){}
 public record Incidencia(String codigo,String mensaje,boolean bloqueante){}
 public record Registro(Anulacion origen,Estado estado,List<Incidencia> incidencias){}
 public record Filtro(YearMonth periodo,String motivo,UUID tipo,String buscar,int pagina,int tamano){}
 public record Resumen(long comprobantes,long errores,long advertencias,String estado,String motivo){}
 public record Consulta(List<Registro> registros,Resumen resumen,long total){}
 public record Incidencias(List<Registro> registros,long total){}
 public record Generar(YearMonth periodo,UUID idempotencia){}
 public record Generacion(UUID id,YearMonth periodo,String versionFormato,OffsetDateTime fecha,int registros,String hash,String traceId){}
 public record Archivo(String nombre,byte[] contenido){}
}
