package com.citacloud.springboot.contacloud.app.services;

import com.citacloud.springboot.contacloud.app.dto.Fiscal609Dto.*;
import org.springframework.stereotype.Component;
import java.math.*;
import java.nio.charset.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Norma 07-2018, Anexo D. La versión se resuelve por el período reportado. */
@Component
public class Fiscal609Formato {
 public static final String VERSION="DGII-609-2018-05";
 public void vigencia(YearMonth p){if(p==null||p.isBefore(YearMonth.of(2018,5))||p.isAfter(YearMonth.now(ZoneId.of("America/Santo_Domingo"))))throw new ReglaNegocioException("Selecciona un período vigente del 609 desde mayo de 2018.");}
 public Registro validar(Origen o,YearMonth p){vigencia(p);var e=new ArrayList<Incidencia>();
  if(o.proveedorId()==null||!campo(o.proveedor(),50))error(e,"PROVIDER_REQUIRED","Revisa la razón social del proveedor (máximo 50 caracteres).");
  if(!Set.of("1","2").contains(Objects.toString(o.tipoIdentificacion(),"")))error(e,"FOREIGN_TAX_TYPE_REQUIRED","Falta el tipo de identificación: persona física o jurídica.");
  if(!campo(o.identificacion(),50))error(e,"FOREIGN_TAX_ID_REQUIRED","Falta una identificación tributaria extranjera válida.");
  if(o.pais()==null||!o.pais().matches("[0-9]{3}")||"214".equals(o.pais())||o.paisNombre()==null)error(e,"COUNTRY_REQUIRED","Revisa el país extranjero en el proveedor.");
  if(o.servicio()==null||!o.servicio().matches("0[1-8]")||o.servicioNombre()==null)error(e,"SERVICE_TYPE_REQUIRED","Falta el tipo fiscal del servicio en el documento.");
  if(o.detalle()==null||!o.detalle().matches("[1-8][1-5]")||o.detalleNombre()==null||o.servicio()==null||!o.servicio().matches("0[1-8]")||o.detalle().charAt(0)!=o.servicio().charAt(1))error(e,"SERVICE_DETAIL_REQUIRED","Falta un detalle fiscal compatible con el servicio.");
  if(o.relacionada()==null)error(e,"RELATED_PARTY_REQUIRED","Indica en el documento si existe parte relacionada.");
  if(o.documentoId()==null||!campo(o.numero(),30)||o.documentoFecha()==null)error(e,"DOCUMENT_REQUIRED","Revisa el documento extranjero y su fecha (número de hasta 30 caracteres).");
  if(o.pagoId()==null||o.fecha()==null||!YearMonth.from(o.fecha()).equals(p)||o.documentoFecha()!=null&&o.fecha().isBefore(o.documentoFecha())||!o.vigente())error(e,"PAYMENT_REQUIRED","El pago no está vigente o no corresponde al período y al documento.");
  if(!importe(o.monto())||o.monto().signum()<=0||o.original()==null||o.original().signum()<=0||o.tasa()==null||o.tasa().signum()<=0||o.tasaFecha()==null||o.moneda()==null||o.monedaBase()==null)error(e,"AMOUNT_INVALID","Revisa el monto y la conversión histórica del pago.");
  if(!importe(o.renta())||!importe(o.isr())||o.monto()!=null&&o.renta()!=null&&o.renta().compareTo(o.monto())>0||o.renta()!=null&&o.isr()!=null&&o.isr().compareTo(o.renta())>0||o.isr()!=null&&o.isr().signum()>0&&(o.retenciones()==null||o.retenciones().isEmpty()))error(e,"RETENTION_INVALID","Revisa la base y el ISR del hecho de retención aplicado; no se recalculan desde el 609.");
  if(o.tasaFiscal()==null||o.tasaFiscal().signum()<=0)error(e,"FISCAL_RATE_REQUIRED","Falta la conversión fiscal histórica a pesos dominicanos.");
  if(!importe(fiscal(o.monto(),o))||!importe(fiscal(o.renta(),o))||!importe(fiscal(o.isr(),o)))error(e,"FISCAL_AMOUNT_INVALID","Los importes fiscales exceden la longitud admitida por el formato.");
  if(!VERSION.equals(o.versionFormato())||o.traceId()==null)error(e,"SNAPSHOT_REQUIRED","El pago no conserva un histórico fiscal compatible.");
  if(e.isEmpty()&&o.isr().signum()==0)e.add(new Incidencia("FISCAL_609_RETENTION_REVIEW","Pago sin ISR retenido. Verifica en su origen que corresponda este tratamiento fiscal.",false));
  return new Registro(o,e.stream().anyMatch(Incidencia::bloqueante)?Estado.ERROR:e.isEmpty()?Estado.VALIDO:Estado.ADVERTENCIA,List.copyOf(e));
 }
 public byte[] generar(String emisor,YearMonth p,List<Registro> filas){vigencia(p);if(emisor==null||!emisor.matches("[0-9]{9}|[0-9]{11}"))throw new ReglaNegocioException("Completa la identificación fiscal de la empresa.");if(filas==null||filas.isEmpty())throw new ReglaNegocioException("No existen pagos reportables; utiliza el proceso informativo correspondiente para períodos sin operaciones.");
  var ids=new HashSet<UUID>();var texto=new StringBuilder("609|"+emisor+"|"+p.format(DateTimeFormatter.ofPattern("yyyyMM"))+"|"+filas.size()+"\r\n");
  for(var fila:filas){var o=fila.origen();if(validar(o,p).estado()==Estado.ERROR||!ids.add(o.id()))throw new ReglaNegocioException("No se puede generar el 609 porque existen pagos con errores o duplicados.");
   texto.append(String.join("|",o.proveedor(),o.tipoIdentificacion(),o.identificacion(),o.pais(),o.servicio(),o.detalle(),o.relacionada()?"1":"0",o.numero(),fecha(o.documentoFecha()),dinero(fiscal(o.monto(),o)),fecha(o.fecha()),dinero(fiscal(o.renta(),o)),dinero(fiscal(o.isr(),o)))).append("\r\n");
  }return texto.toString().getBytes(StandardCharsets.ISO_8859_1);
 }
 public static BigDecimal fiscal(BigDecimal n,Origen o){return n==null||o.tasaFiscal()==null?BigDecimal.ZERO:n.multiply(o.tasaFiscal()).setScale(2,RoundingMode.HALF_UP);}
 static boolean campo(String s,int largo){return s!=null&&!s.isBlank()&&s.length()<=largo&&s.chars().noneMatch(c->c=='|'||Character.isISOControl(c))&&StandardCharsets.ISO_8859_1.newEncoder().canEncode(s);}
 private static boolean importe(BigDecimal n){return n!=null&&n.signum()>=0&&n.compareTo(new BigDecimal("999999999.99"))<=0;}
 private static String dinero(BigDecimal n){return n.setScale(2,RoundingMode.HALF_UP).toPlainString();}
 private static String fecha(LocalDate d){return d.format(DateTimeFormatter.BASIC_ISO_DATE);}
 private static void error(List<Incidencia> e,String c,String m){e.add(new Incidencia("FISCAL_609_"+c,m,true));}
}
