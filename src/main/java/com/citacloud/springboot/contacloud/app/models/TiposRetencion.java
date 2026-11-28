package com.citacloud.springboot.contacloud.app.models;
import java.util.Set;
public final class TiposRetencion {
 private TiposRetencion(){}
 public enum Tipo {ISR,ITBIS}
 public enum Base {MONTO_GRAVADO("Monto gravado"),IMPORTE_SERVICIO("Importe del servicio"),IMPUESTO_CALCULADO("Impuesto calculado");private final String nombre;Base(String n){nombre=n;}public String nombre(){return nombre;}}
 public enum Operacion {COMPRA,PAGO,VENTA,COBRO}
 public enum Aplicacion {
  COMPRAS("Compras",Set.of(Operacion.COMPRA)),PAGOS("Pagos",Set.of(Operacion.PAGO)),VENTAS("Ventas",Set.of(Operacion.VENTA)),COBROS("Cobros",Set.of(Operacion.COBRO)),COMPRAS_PAGOS("Compras/Pagos",Set.of(Operacion.COMPRA,Operacion.PAGO)),VENTAS_COBROS("Ventas/Cobros",Set.of(Operacion.VENTA,Operacion.COBRO));
  private final String nombre;private final Set<Operacion> operaciones;Aplicacion(String n,Set<Operacion> o){nombre=n;operaciones=o;}public String nombre(){return nombre;}public boolean permite(Operacion o){return operaciones.contains(o);}
 }
 public enum Direccion {PRACTICADA,SUFRIDA}
 public enum Modo {MANUAL,AUTOMATICA}
}
