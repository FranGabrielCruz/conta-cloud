package com.citacloud.springboot.contacloud.app.services;
import com.citacloud.springboot.contacloud.app.dto.Fiscal608Dto.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Component;

/** Norma 07-2018, anexo C: fecha de anulación; e-CF utiliza su circuito electrónico. */
@Component
public class Fiscal608Formato {
 public static final String VERSION="DGII-608-2018-05";
 public void vigencia(YearMonth mes){if(mes==null||mes.isBefore(YearMonth.of(2018,5))||mes.isAfter(YearMonth.now(ZoneId.of("America/Santo_Domingo"))))throw new ReglaNegocioException("Selecciona un período válido desde mayo de 2018 hasta el mes actual.");}
 public Registro validar(Anulacion a,YearMonth mes){
  var incidencias=new ArrayList<Incidencia>();
  if(a.ncf()==null||!a.ncf().matches("B[0-9]{10}")||a.prefijo()==null||!a.ncf().startsWith(a.prefijo()))error(incidencias,"NCF_INVALIDO","El comprobante tradicional debe conservar un NCF serie B válido y su tipo fiscal.");
  if(!VERSION.equals(a.versionFormato()))error(incidencias,"VERSION_NO_SOPORTADA","La anulación utiliza una versión fiscal no soportada para este período.");
  if(a.motivoCodigo()==null||!a.motivoCodigo().matches("0[1-9]|10")||a.motivoNombre()==null||a.motivoNombre().isBlank())error(incidencias,"MOTIVO_INVALIDO","Falta el tipo estructurado de anulación y su descripción histórica.");
  if(a.fecha()==null||a.emision()==null||a.fecha().isBefore(a.emision())||!YearMonth.from(a.fecha()).equals(mes)||a.fecha().isAfter(LocalDate.now(ZoneId.of("America/Santo_Domingo"))))error(incidencias,"FECHA_INVALIDA","La fecha de anulación no es coherente con la emisión o el período seleccionado.");
  if(a.motivoDesde()==null||a.fecha()==null||a.fecha().isBefore(a.motivoDesde())||a.motivoHasta()!=null&&a.fecha().isAfter(a.motivoHasta()))error(incidencias,"MOTIVO_NO_VIGENTE","El motivo histórico no está vigente para la fecha de anulación.");
  if(!"ANULADO".equals(a.estadoComprobante())||!a.origenAnulado())error(incidencias,"ORIGEN_NO_ANULADO","El estado del comprobante y su documento origen no confirma la anulación.");
  if(a.comprobanteId()==null||a.origenId()==null||a.origenTipo()==null||a.numero()==null||a.numero().isBlank()||a.usuario()==null||a.traceId()==null)error(incidencias,"TRAZABILIDAD_INCOMPLETA","La anulación no conserva la trazabilidad obligatoria del origen.");
  if(a.duplicado())error(incidencias,"NCF_DUPLICADO","El NCF tiene más de una anulación en el período.");
  return new Registro(a,incidencias.isEmpty()?Estado.VALIDO:Estado.ERROR,List.copyOf(incidencias));
 }
 public byte[] generar(String rnc,YearMonth mes,List<Registro> filas){
  vigencia(mes);if(rnc==null||!rnc.matches("[0-9]{9}|[0-9]{11}"))throw new ReglaNegocioException("Completa la identificación fiscal de la empresa.");
  if(filas.isEmpty())throw new ReglaNegocioException("No existen comprobantes fiscales anulados para el período seleccionado. La remisión informativa se realiza mediante el proceso fiscal correspondiente.");
  if(filas.size()>999999)throw new ReglaNegocioException("La cantidad de comprobantes supera la longitud admitida por el formato.");
  var unicos=new HashSet<String>();for(var r:filas){if(validar(r.origen(),mes).estado()==Estado.ERROR||!unicos.add(r.origen().ncf()))throw new ReglaNegocioException("No se puede generar el 608 porque existen comprobantes con errores.");}
  var txt=new StringBuilder("608|").append(rnc).append('|').append(mes.format(DateTimeFormatter.ofPattern("yyyyMM"))).append('|').append(filas.size()).append("\r\n");
  for(var r:filas){var a=r.origen();txt.append(a.ncf()).append('|').append(a.fecha().format(DateTimeFormatter.BASIC_ISO_DATE)).append('|').append(a.motivoCodigo()).append("\r\n");}
  return txt.toString().getBytes(StandardCharsets.US_ASCII);
 }
 private static void error(List<Incidencia> incidencias,String codigo,String mensaje){incidencias.add(new Incidencia(codigo,mensaje,true));}
}
