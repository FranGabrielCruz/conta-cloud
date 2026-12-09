package com.citacloud.springboot.contacloud.app.services;
import com.citacloud.springboot.contacloud.app.dto.Fiscal607Dto.*;
import org.springframework.stereotype.Component;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** 23 fields and header inspected against the official DGII NG07-2018 / NG05-2019 workbook. */
@Component
public class Fiscal607Formato {
 public byte[] generate(String issuer,Prepared dataset){
  if(!Fiscal607Motor.FORMAT.equals(dataset.formatVersion()))throw new ReglaNegocioException("Versión de formato 607 no soportada.");
  if(!dataset.applicability().outputMode().hasTxt())throw new ReglaNegocioException("Esta salida no requiere archivo TXT; no se generará un archivo vacío.");
  if(issuer==null||!issuer.matches("[0-9]{9}|[0-9]{11}"))throw new ReglaNegocioException("Completa la identificación fiscal de la empresa.");
  if(dataset.incidents().stream().anyMatch(Incident::blocking))throw new ReglaNegocioException("Corrige las incidencias fiscales antes de preparar el TXT.");
  var rows=dataset.occurrences().stream().filter(Occurrence::individual).toList();if(rows.isEmpty()||rows.size()>65000)throw new ReglaNegocioException("El detalle 607 requiere entre 1 y 65 000 registros.");
  var text=new StringBuilder("607|"+issuer+"|"+dataset.period().toString().replace("-","")+"|"+rows.size());
  for(var row:rows){text.append("\r\n").append(line(row));}
  return text.toString().getBytes(StandardCharsets.US_ASCII);
 }
 public String line(Occurrence r){var d=r.source();var a=r.fiscalAmounts();var p=r.fiscalPayments();
  return String.join("|",field(d.identification()),field(d.identificationType()),field(d.ncf()),field(d.modifiedNcf()),field(d.incomeType()),
   d.date().format(DateTimeFormatter.BASIC_ISO_DATE),r.retentionDate()==null?"":r.retentionDate().format(DateTimeFormatter.BASIC_ISO_DATE),
   amount(a.invoiced()),amount(a.itbis()),amount(a.retainedItbis()),amount(a.perceivedItbis()),amount(a.retainedIsr()),amount(a.perceivedIsr()),
   amount(a.isc()),amount(a.otherTaxes()),amount(a.legalTip()),amount(p.cash()),amount(p.bank()),amount(p.card()),amount(p.credit()),amount(p.vouchers()),amount(p.barter()),amount(p.other()));
 }
 private static String field(String value){if(value==null)return "";if(value.length()>50||!value.matches("[A-Za-z0-9-]*"))throw new ReglaNegocioException("Un campo fiscal contiene caracteres no admitidos.");return value;}
 private static String amount(BigDecimal value){if(value==null)return "";if(value.signum()<0||value.precision()>19)throw new ReglaNegocioException("Importe fiscal fuera de límites.");return Fiscal607Motor.round(value).toPlainString();}
}
