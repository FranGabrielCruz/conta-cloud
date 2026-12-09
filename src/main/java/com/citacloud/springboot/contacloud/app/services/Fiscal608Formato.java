package com.citacloud.springboot.contacloud.app.services;
import com.citacloud.springboot.contacloud.app.dto.Fiscal608Dto.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Component;

/** Candidate serialization only: detail date and byte contract require scoped external evidence. */
@Component
public class Fiscal608Formato {
 public static final String VERSION="DGII-608-2018-05";
 public void vigencia(YearMonth mes){if(mes==null||mes.isBefore(YearMonth.of(2018,5))||mes.isAfter(YearMonth.now(ZoneId.of("America/Santo_Domingo"))))throw new ReglaNegocioException("Selecciona un período válido desde mayo de 2018 hasta el mes actual.");}
 public Registro validar(Anulacion a,YearMonth mes){
  var incidencias=new ArrayList<Incidencia>();
  if(a.ncf()==null||!a.ncf().matches("B[0-9]{10}")||a.prefijo()==null||!a.ncf().startsWith(a.prefijo()))error(incidencias,"NCF_INVALIDO","El comprobante tradicional debe conservar un NCF serie B válido y su tipo fiscal.");
  if(!VERSION.equals(a.versionFormato()))error(incidencias,"VERSION_NO_SOPORTADA","La anulación utiliza una versión fiscal no soportada para este período.");
  if(a.motivoCodigo()==null||!a.motivoCodigo().matches("0[1-9]|10")||a.motivoNombre()==null||a.motivoNombre().isBlank())error(incidencias,"MOTIVO_INVALIDO","Falta el tipo estructurado de anulación y su descripción histórica.");
  if(a.fecha()==null||!"NCF".equals(a.origenTipo())&&a.emision()==null||a.emision()!=null&&a.fecha()!=null&&a.fecha().isBefore(a.emision())||!YearMonth.from(a.fecha()).equals(mes)||a.fecha().isAfter(LocalDate.now(ZoneId.of("America/Santo_Domingo"))))error(incidencias,"FECHA_INVALIDA","La fecha de anulación no es coherente con la emisión o el período seleccionado.");
  if(a.motivoDesde()==null||a.fecha()==null||a.fecha().isBefore(a.motivoDesde())||a.motivoHasta()!=null&&a.fecha().isAfter(a.motivoHasta()))error(incidencias,"MOTIVO_NO_VIGENTE","El motivo histórico no está vigente para la fecha de anulación.");
  if(!"ANULADO".equals(a.estadoComprobante())||!a.origenAnulado())error(incidencias,"ORIGEN_NO_ANULADO","El estado del comprobante y su documento origen no confirma la anulación.");
  if(a.comprobanteId()==null||a.origenTipo()==null||("NCF".equals(a.origenTipo())?a.secuenciaId()==null:a.origenId()==null||a.numero()==null||a.numero().isBlank())||a.usuario()==null||a.traceId()==null)error(incidencias,"TRAZABILIDAD_INCOMPLETA","La anulación no conserva la trazabilidad obligatoria del origen.");
  if(a.duplicado())error(incidencias,"NCF_DUPLICADO","El NCF tiene más de una anulación en el período.");
  return new Registro(a,incidencias.isEmpty()?Estado.VALIDO:Estado.ERROR,List.copyOf(incidencias));
 }
 public byte[] generar(String rnc,YearMonth mes,List<Registro> filas){throw new ReglaNegocioException("La exportación 608 está pendiente de reconciliar el contrato de fecha y registrar la validación técnica externa.");}
 public byte[] serializarCandidato(String rnc,YearMonth mes,List<Registro> filas,com.citacloud.springboot.contacloud.app.dto.Fiscal608ContextoDto.Contrato contrato){
  vigencia(mes);if(contrato==null||contrato.fechaDetalle()==com.citacloud.springboot.contacloud.app.dto.Fiscal608ContextoDto.FechaDetalle.UNRESOLVED||contrato.codificacion()==null||contrato.salto()==null||contrato.saltoFinal()==null)throw new ReglaNegocioException("El contrato técnico del TXT no está determinado.");
  if(rnc==null||!rnc.matches("[0-9]{9}|[0-9]{11}"))throw new ReglaNegocioException("Completa la identificación fiscal de la empresa.");
  if(filas.isEmpty())throw new ReglaNegocioException("No se genera un TXT vacío ni una rectificativa vacía.");
  if(filas.size()>Math.min(4999,contrato.limite()))throw new ReglaNegocioException("El tratamiento de 5,000 o más registros requiere validación técnica. No se truncará ni dividirá el archivo.");
  String ending=switch(contrato.salto()){case "CRLF"->"\r\n";case "LF"->"\n";default->throw new ReglaNegocioException("Salto de línea no soportado.");};
  var lines=new ArrayList<String>();lines.add("608|"+rnc+"|"+mes.format(DateTimeFormatter.ofPattern("yyyyMM"))+"|"+filas.size());
  var unique=new HashSet<String>();for(var r:filas){var a=r.origen();if(r.incidencias().stream().anyMatch(Incidencia::bloqueante)||validar(a,mes).incidencias().stream().anyMatch(Incidencia::bloqueante)||!unique.add(a.ncf()))throw new ReglaNegocioException("El snapshot conserva errores bloqueantes.");
   LocalDate date=contrato.fechaDetalle()==com.citacloud.springboot.contacloud.app.dto.Fiscal608ContextoDto.FechaDetalle.ISSUE_DATE?a.emision():a.fecha();
   if(date==null)throw new ReglaNegocioException("La fecha exigida por el contrato no existe para este origen. No se inventará una fecha de emisión.");
   lines.add(a.ncf()+"|"+date.format(DateTimeFormatter.BASIC_ISO_DATE)+"|"+a.motivoCodigo());
  }
  var text=String.join(ending,lines)+(contrato.saltoFinal()?ending:"");
  try{var encoder=java.nio.charset.Charset.forName(contrato.codificacion()).newEncoder().onMalformedInput(java.nio.charset.CodingErrorAction.REPORT).onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT);var buffer=encoder.encode(java.nio.CharBuffer.wrap(text));var bytes=new byte[buffer.remaining()];buffer.get(bytes);return bytes;}catch(java.nio.charset.CharacterCodingException|IllegalArgumentException ex){throw new ReglaNegocioException("La codificación del contrato no permite representar el archivo.");}
 }
 private static void error(List<Incidencia> incidencias,String codigo,String mensaje){incidencias.add(new Incidencia(codigo,mensaje,true));}
}
