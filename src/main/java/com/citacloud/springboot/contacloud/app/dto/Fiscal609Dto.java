package com.citacloud.springboot.contacloud.app.dto;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;

public final class Fiscal609Dto {
 private Fiscal609Dto(){}
 public enum Estado { VALIDO, ADVERTENCIA, ERROR }
 public record Opcion(String codigo,String nombre){}
 public record ProveedorExterior(String pais,String tipoIdentificacion){}
 public record Clasificacion(String servicio,String detalle,Boolean relacionada){}
 public record Origen(UUID id,UUID proveedorId,UUID documentoId,UUID pagoId,UUID sucursalId,
   String proveedor,String tipoIdentificacion,String identificacion,String pais,String paisNombre,
   String servicio,String servicioNombre,String detalle,String detalleNombre,Boolean relacionada,
   String numero,LocalDate documentoFecha,LocalDate fecha,BigDecimal monto,BigDecimal renta,BigDecimal isr,
   String moneda,BigDecimal original,BigDecimal tasa,LocalDate tasaFecha,String monedaBase,
   List<UUID> retenciones,String versionFormato,String traceId,boolean vigente,BigDecimal tasaFiscal){}
 public record Incidencia(String codigo,String mensaje,boolean bloqueante){}
 public record Registro(Origen origen,Estado estado,List<Incidencia> incidencias){}
 public record Filtro(YearMonth periodo,String pais,String servicio,String buscar,int pagina,int tamano){}
 public record Resumen(long pagos,BigDecimal monto,BigDecimal renta,BigDecimal isr,long errores,long advertencias,String estado,String motivo){}
 public record Consulta(List<Registro> registros,Resumen resumen,long total){}
 public record Incidencias(List<Registro> registros,long total){}
 public record Generar(YearMonth periodo,UUID idempotencia){}
 public record Generacion(UUID id,YearMonth periodo,String versionFormato,OffsetDateTime fecha,int registros,String hash,String traceId){}
 public record Archivo(String nombre,byte[] contenido){}
}
