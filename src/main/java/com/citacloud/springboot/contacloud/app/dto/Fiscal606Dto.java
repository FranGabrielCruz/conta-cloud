package com.citacloud.springboot.contacloud.app.dto;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;

public final class Fiscal606Dto {
 private Fiscal606Dto() {}
 public enum Estado { VALIDO, ADVERTENCIA, ERROR }
 public record Filtro(YearMonth periodo,Estado estado,UUID proveedor,String buscar,int pagina,int tamano) {}
 public record Configuracion(String tipoCompra,String impuesto,String tratamientoItbis) {}
 public record Configurar(Configuracion configuracion,long version) {}
 public record Origen(UUID id,UUID proveedorId,UUID sucursalId,String modulo,String documento,String numero,
  String identificacion,String proveedor,String ncf,String ncfModificado,LocalDate fecha,LocalDate pago,
  BigDecimal bienes,BigDecimal servicios,BigDecimal impuesto,BigDecimal total,BigDecimal retenidoItbis,BigDecimal retenidoIsr,
  String tipoCompra,String claseImpuesto,String tratamientoItbis,String formaPago,boolean snapshot,boolean monedaLocal,boolean pagoParcial,String conceptoIsr,boolean duplicado,boolean retencionParcialSoportada) {
  public Origen(UUID id,UUID proveedorId,UUID sucursalId,String modulo,String documento,String numero,
  String identificacion,String proveedor,String ncf,String ncfModificado,LocalDate fecha,LocalDate pago,
  BigDecimal bienes,BigDecimal servicios,BigDecimal impuesto,BigDecimal total,BigDecimal retenidoItbis,BigDecimal retenidoIsr,
  String tipoCompra,String claseImpuesto,String tratamientoItbis,String formaPago,boolean snapshot,boolean monedaLocal,boolean pagoParcial,String conceptoIsr,boolean duplicado){this(id,proveedorId,sucursalId,modulo,documento,numero,identificacion,proveedor,ncf,ncfModificado,fecha,pago,bienes,servicios,impuesto,total,retenidoItbis,retenidoIsr,tipoCompra,claseImpuesto,tratamientoItbis,formaPago,snapshot,monedaLocal,pagoParcial,conceptoIsr,duplicado,false);}
 }
 public record Incidencia(String codigo,String mensaje,boolean bloqueante) {}
 public record Registro(Origen origen,String tipoId,BigDecimal itbis,BigDecimal itbisCosto,BigDecimal itbisProporcional,
  BigDecimal itbisAdelantar,BigDecimal isc,BigDecimal otros,Estado estado,List<Incidencia> incidencias) {}
 public record Resumen(long registros,BigDecimal bienes,BigDecimal servicios,BigDecimal itbis,BigDecimal retenciones,
  long errores,long advertencias,String estado,String motivo) {}
 public record PaginaIncidencias(List<Registro> registros,long total) {}
 public record Consulta(List<Registro> registros,Resumen resumen,long total) {}
 public record Generar(YearMonth periodo,UUID idempotencia) {}
 public record Generacion(UUID id,YearMonth periodo,String versionFormato,OffsetDateTime fecha,int registros,String hash,String traceId) {}
 public record Archivo(String nombre,byte[] contenido) {}
 public record Proveedor(UUID id,String nombre) { @Override public String toString(){return nombre;} }
}
