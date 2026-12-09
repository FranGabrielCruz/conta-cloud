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
 public record Anulacion(UUID id,UUID comprobanteId,UUID sucursalId,UUID tipoId,String ncf,LocalDate emision,LocalDate fecha,String tipoNombre,String prefijo,String versionFormato,String motivoCodigo,String motivoNombre,LocalDate motivoDesde,LocalDate motivoHasta,String observacion,String modulo,String origenTipo,UUID origenId,String numero,UUID usuario,OffsetDateTime anuladaEn,String traceId,String estadoComprobante,boolean origenAnulado,boolean duplicado,UUID secuenciaId){public Anulacion(UUID id,UUID comprobanteId,UUID sucursalId,UUID tipoId,String ncf,LocalDate emision,LocalDate fecha,String tipoNombre,String prefijo,String versionFormato,String motivoCodigo,String motivoNombre,LocalDate motivoDesde,LocalDate motivoHasta,String observacion,String modulo,String origenTipo,UUID origenId,String numero,UUID usuario,OffsetDateTime anuladaEn,String traceId,String estadoComprobante,boolean origenAnulado,boolean duplicado){this(id,comprobanteId,sucursalId,tipoId,ncf,emision,fecha,tipoNombre,prefijo,versionFormato,motivoCodigo,motivoNombre,motivoDesde,motivoHasta,observacion,modulo,origenTipo,origenId,numero,usuario,anuladaEn,traceId,estadoComprobante,origenAnulado,duplicado,null);}}
 public enum Severidad { INFO,WARNING,ERROR }
 public record Incidencia(String codigo,String mensaje,boolean bloqueante,Severidad severidad){public Incidencia(String codigo,String mensaje,boolean bloqueante){this(codigo,mensaje,bloqueante,bloqueante?Severidad.ERROR:Severidad.WARNING);}}
 public record Registro(Anulacion origen,Estado estado,List<Incidencia> incidencias){}
 public record Filtro(YearMonth periodo,String motivo,UUID tipo,String buscar,int pagina,int tamano){}
 public record Resumen(long comprobantes,long errores,long advertencias,String estado,String motivo){}
 public record Consulta(List<Registro> registros,Resumen resumen,long total,Fiscal608ContextoDto.Contexto contexto,Fiscal608ContextoDto.Dataset dataset,Fiscal608ContextoDto.Totales totales,List<Fiscal608ContextoDto.Evaluacion> evaluaciones,boolean tieneIncidencias){public Consulta(List<Registro> registros,Resumen resumen,long total,Fiscal608ContextoDto.Contexto contexto,Fiscal608ContextoDto.Dataset dataset,Fiscal608ContextoDto.Totales totales,List<Fiscal608ContextoDto.Evaluacion> evaluaciones){this(registros,resumen,total,contexto,dataset,totales,evaluaciones,totales!=null&&(totales.errores()>0||totales.advertencias()>0||totales.pendientes()>0)||dataset!=null&&dataset.estado()==Fiscal608ContextoDto.EstadoDataset.STALE||contexto!=null&&contexto.salida()==Fiscal608ContextoDto.Salida.TXT_ONLY&&contexto.certificacion()!=Fiscal608ContextoDto.Certificacion.VALIDATED); }public Consulta(List<Registro> registros,Resumen resumen,long total){this(registros,resumen,total,null,null,null,List.of(),false);}}
 public record Incidencias(List<Registro> registros,long total){}
 public record Generar(YearMonth periodo,UUID idempotencia,Long datasetVersion){public Generar(YearMonth periodo,UUID idempotencia){this(periodo,idempotencia,null);}}
 public record Generacion(UUID id,YearMonth periodo,String versionFormato,OffsetDateTime fecha,int registros,String hash,String traceId,Long datasetVersion,String regla,String catalogo,UUID usuario,String validacion,String estado){public Generacion(UUID id,YearMonth periodo,String versionFormato,OffsetDateTime fecha,int registros,String hash,String traceId){this(id,periodo,versionFormato,fecha,registros,hash,traceId,null,null,null,null,"LEGACY_UNVERIFIED","AVAILABLE");}}
 public record Archivo(String nombre,byte[] contenido){}
}
