package com.citacloud.springboot.contacloud.app.services;

import com.citacloud.springboot.contacloud.app.dto.Fiscal606Dto.*;
import java.math.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.springframework.stereotype.Component;

/** Norma 07-18, anexo A; versión seleccionada por el período declarado. */
@Component
public class Fiscal606Formato {
 public static final String VERSION="DGII-606-2018-05";
 private static final BigDecimal CERO=BigDecimal.ZERO;
 public void vigencia(YearMonth periodo){if(periodo==null||periodo.isBefore(YearMonth.of(2018,5))||periodo.isAfter(YearMonth.now()))throw new ReglaNegocioException("Selecciona un período entre mayo de 2018 y el mes actual.");}
 public Registro validar(Origen o,YearMonth periodo){
  var errores=new ArrayList<Incidencia>();if(o.duplicado())error(errores,"COMPROBANTE_DUPLICADO","Existe más de un documento con el mismo proveedor fiscal y NCF.");
  if(!o.snapshot())error(errores,"SNAPSHOT_FALTANTE","El documento no conserva la información fiscal histórica requerida. Corrígelo mediante el flujo permitido en Compras.");
  String tipoId=o.identificacion()!=null&&o.identificacion().matches("[0-9]{9}")?"1":o.identificacion()!=null&&o.identificacion().matches("[0-9]{11}")?"2":null;
  if(tipoId==null)error(errores,"IDENTIFICACION_INVALIDA","Falta una identificación fiscal histórica válida del proveedor.");
  if(o.tipoCompra()==null||!o.tipoCompra().matches("0[1-9]|1[01]"))error(errores,"CLASIFICACION_FALTANTE","Falta la clasificación fiscal de costo/gasto en la compra de origen.");
  if(o.ncf()==null||!o.ncf().matches("B(01|03|04|11|13|14|15|17)[0-9]{8}|E(31|33|34|41|43|44|45|47)[0-9]{10}"))error(errores,"NCF_INVALIDO","El NCF no tiene una estructura admitida para compras.");
  if("NOTA_CREDITO".equals(o.documento())&&(o.ncf()==null||!o.ncf().matches("B04[0-9]{8}|E34[0-9]{10}")))error(errores,"TIPO_NOTA_INVALIDO","La nota de crédito debe conservar un comprobante fiscal de nota de crédito.");
  if("NOTA_CREDITO".equals(o.documento())&&(o.ncfModificado()==null||!o.ncfModificado().matches("B[0-9]{10}|E[0-9]{12}|[A-Z][0-9]{18}")))error(errores,"NCF_MODIFICADO_FALTANTE","Falta el comprobante modificado de la nota de crédito.");
  if(o.fecha()==null||o.fecha().isAfter(periodo.atEndOfMonth()))error(errores,"FECHA_INVALIDA","La fecha del comprobante no corresponde al período.");
  if(!o.monedaLocal())error(errores,"CONVERSION_FALTANTE","El documento requiere una conversión histórica a DOP; no se utilizará la tasa actual.");
  if(o.bienes()==null||o.servicios()==null)error(errores,"BASE_FALTANTE","Falta la clasificación histórica de bienes y servicios.");
  if(java.util.stream.Stream.of(o.bienes(),o.servicios(),o.impuesto(),o.total(),o.retenidoItbis(),o.retenidoIsr()).filter(Objects::nonNull).anyMatch(v->v.setScale(2,RoundingMode.HALF_UP).toPlainString().length()>12))error(errores,"IMPORTE_EXCEDE_FORMATO","Un importe excede la longitud permitida por el formato.");
  BigDecimal bienes=cero(o.bienes()),servicios=cero(o.servicios()),impuesto=cero(o.impuesto());
  if(bienes.signum()<0||servicios.signum()<0||impuesto.signum()<0||cero(o.total()).signum()<0)error(errores,"MONTO_INVALIDO","Los importes del documento deben ser no negativos.");
  if(bienes.add(servicios).add(impuesto).subtract(cero(o.total())).abs().compareTo(new BigDecimal("0.01"))>0)error(errores,"IMPORTES_INCOHERENTES","Bienes, servicios e impuestos no coinciden con el total del documento.");
  BigDecimal itbis=CERO,isc=CERO,otros=CERO,costo=CERO,proporcional=CERO;
  if(o.claseImpuesto()==null||!Set.of("ITBIS","ISC","OTROS","SIN_IMPUESTO").contains(o.claseImpuesto()))error(errores,"IMPUESTO_SIN_CLASIFICAR","Clasifica el impuesto aplicado desde la compra de origen.");
  else switch(o.claseImpuesto()) {case "ITBIS"->itbis=impuesto;case "ISC"->isc=impuesto;case "OTROS"->otros=impuesto;default->{if(impuesto.signum()!=0)error(errores,"IMPUESTO_INCOHERENTE","La compra declara ausencia de impuestos pero contiene un impuesto aplicado.");}}
  if(itbis.signum()>0){
   if("COSTO".equals(o.tratamientoItbis()))costo=itbis;
   else if("PROPORCIONALIDAD".equals(o.tratamientoItbis()))proporcional=itbis;
   else if(!"ADELANTAR".equals(o.tratamientoItbis()))error(errores,"TRATAMIENTO_ITBIS_FALTANTE","Define el tratamiento del ITBIS en el documento de origen.");
  }
  if(o.formaPago()==null)error(errores,"FORMA_PAGO_FALTANTE","No se puede determinar la forma de pago desde la operación.");
  if(cero(o.retenidoItbis()).signum()>0||cero(o.retenidoIsr()).signum()>0){
   if(o.pago()==null)error(errores,"FECHA_PAGO_FALTANTE","Una retención aplicada requiere la fecha de pago de la operación.");
   if(o.pagoParcial()&&!o.retencionParcialSoportada())error(errores,"RETENCION_PAGO_PARCIAL","Se requiere la distribución fiscal de la retención entre pagos parciales.");
  }
  if(cero(o.retenidoIsr()).signum()>0&&(o.conceptoIsr()==null||!o.conceptoIsr().matches("0[1-9]")))error(errores,"TIPO_ISR_FALTANTE","La retención ISR aplicada no conserva el concepto fiscal requerido por el 606.");
  if(cero(o.retenidoItbis()).compareTo(itbis)>0)error(errores,"RETENCION_EXCESIVA","El ITBIS retenido supera el ITBIS facturado.");
  if(o.pago()!=null&&o.fecha()!=null&&o.pago().isBefore(o.fecha()))error(errores,"FECHA_PAGO_INVALIDA","La fecha de pago es anterior al comprobante.");
  if(o.pagoParcial()&&cero(o.retenidoIsr()).signum()==0&&cero(o.retenidoItbis()).signum()==0)errores.add(new Incidencia("PAGO_PARCIAL","La compra tiene pagos parciales; se conserva la forma de adquisición a crédito y no se infieren retenciones.",false));
  var estado=errores.stream().anyMatch(Incidencia::bloqueante)?Estado.ERROR:errores.isEmpty()?Estado.VALIDO:Estado.ADVERTENCIA;
  boolean impuestoClasificado=errores.stream().noneMatch(i->i.codigo().equals("IMPUESTO_SIN_CLASIFICAR"));
  return new Registro(o,tipoId,impuestoClasificado?itbis:null,costo,proporcional,impuestoClasificado?itbis.subtract(costo):null,isc,otros,estado,List.copyOf(errores));
 }
 public byte[] generar(String emisor,YearMonth periodo,List<Registro> registros){
  vigencia(periodo);if(emisor==null||!emisor.matches("[0-9]{9}|[0-9]{11}"))throw new ReglaNegocioException("Completa la identificación fiscal de la empresa.");
  if(registros.isEmpty())throw new ReglaNegocioException("No existen operaciones reportables. Las declaraciones en cero se realizan por el mecanismo correspondiente de la DGII.");
  if(registros.stream().anyMatch(r->r.estado()==Estado.ERROR))throw new ReglaNegocioException("No se puede generar el 606: existen errores bloqueantes.");
  var txt=new StringBuilder("606|"+emisor+"|"+periodo.format(DateTimeFormatter.ofPattern("yyyyMM"))+"|"+registros.size()+"\r\n");
  for(var r:registros){var o=r.origen();
   var campos=List.of(o.identificacion(),r.tipoId(),o.tipoCompra(),o.ncf(),o.ncfModificado()==null?"":o.ncfModificado(),fecha(o.fecha()),fecha(o.pago()),
    monto(o.servicios()),monto(o.bienes()),monto(cero(o.servicios()).setScale(2,RoundingMode.HALF_UP).add(cero(o.bienes()).setScale(2,RoundingMode.HALF_UP))),monto(r.itbis()),monto(o.retenidoItbis()),monto(r.itbisProporcional()),monto(r.itbisCosto()),monto(r.itbisAdelantar()),"0.00",cero(o.retenidoIsr()).signum()>0?o.conceptoIsr():"",monto(o.retenidoIsr()),"0.00",monto(r.isc()),monto(r.otros()),"0.00",o.formaPago());
   txt.append(String.join("|",campos)).append("\r\n");
  }
  return txt.toString().getBytes(StandardCharsets.US_ASCII);
 }
 private static void error(List<Incidencia> e,String codigo,String mensaje){e.add(new Incidencia(codigo,mensaje,true));}
 private static String fecha(LocalDate d){return d==null?"":d.format(DateTimeFormatter.BASIC_ISO_DATE);}
 private static String monto(BigDecimal v){return cero(v).setScale(2,RoundingMode.HALF_UP).toPlainString();}
 private static BigDecimal cero(BigDecimal v){return v==null?CERO:v;}
}
