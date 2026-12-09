package com.citacloud.springboot.contacloud.app.dto;

import com.citacloud.springboot.contacloud.app.dto.Fiscal608Dto.*;
import java.time.*;
import java.util.*;

public final class Fiscal608ContextoDto {
 private Fiscal608ContextoDto(){}
 public enum Obligacion { REQUIRED,NOT_REQUIRED,REQUIRES_REVIEW }
 public enum Salida { TXT_ONLY,ZERO_DECLARATION,NONE,REQUIRES_REVIEW }
 public enum Disponibilidad { COMPLETE,INCOMPLETE,INCONSISTENT,REQUIRES_REVIEW }
 public enum Clasificacion { REPORTABLE,EXCLUDED,REQUIRES_REVIEW }
 public enum EstadoDataset { DRAFT,VALID,INVALID,STALE }
 public enum FechaDetalle { ISSUE_DATE,CANCELLATION_DATE,UNRESOLVED }
 public enum Certificacion { PENDING_VALIDATION,VALIDATED,RETIRED }
 public record Contrato(String version,String regla,String catalogo,LocalDate desde,LocalDate hasta,
   Certificacion certificacion,FechaDetalle fechaDetalle,String codificacion,String salto,Boolean saltoFinal,
   String nombreArchivo,int limite,String generador,String evidenciaHash,LocalDate evidenciaDesde,LocalDate evidenciaHasta,List<String> escenarios) {}
 public record Cobertura(long revision,List<String> fuentes,OffsetDateTime corte,long origenesSinConciliar,long electronicosInciertos,boolean empresaCompleta) {}
 public record Contexto(Obligacion obligacion,Salida salida,Disponibilidad datos,String codigo,String mensaje,
   String regla,String formato,String catalogo,UUID situacionFiscal,FechaDetalle fechaDetalle,Certificacion certificacion,Cobertura cobertura,List<Incidencia> incidencias,List<String> escenarios) {}
 public record Evaluacion(Registro registro,Clasificacion clasificacion,String codigo,String motivo,String regla,
   String tipoOrigen,UUID documentoId,UUID secuenciaId,LocalDate fechaEmision,YearMonth periodo,FechaDetalle fechaDetalle) {}
 public record Totales(long reportables,long excluidos,long pendientes,long errores,long advertencias) {}
 public record Snapshot(YearMonth periodo,Contexto contexto,List<Evaluacion> registros,Totales totales,String emisor,Contrato contrato) {
  public Snapshot {registros=List.copyOf(registros);}
 }
 public record Dataset(UUID id,YearMonth periodo,long version,long revision,EstadoDataset estado,String hash,OffsetDateTime calculado,Snapshot snapshot) {}
 public record Pagina(List<Evaluacion> registros,long total) {}
 public enum Accion { CANCEL_TRADITIONAL_NCF,CANCEL_UNUSED_SEQUENCE,USE_ELECTRONIC_CANCELLATION,USE_ELECTRONIC_CREDIT_NOTE,USE_CREDIT_NOTE,NOT_ALLOWED,REQUIRES_REVIEW }
 public enum EvidenciaEstado { YES,NO,UNKNOWN }
 public record HechosElegibilidad(String ncf,String origen,String estadoFiscal,String estadoOperativo,
   EvidenciaEstado entregado,EvidenciaEstado enviadoDgii,EvidenciaEstado enviadoReceptor,String estadoElectronico,
   boolean efectosPendientes,boolean periodoAbierto,boolean reglaOperativaValidada,long revision,String motivo) {}
 public record Plan(boolean allowed,Accion accion,String codigo,String mensaje,String regla,long revision,
   Map<String,String> efectos,String destino) {}
}
