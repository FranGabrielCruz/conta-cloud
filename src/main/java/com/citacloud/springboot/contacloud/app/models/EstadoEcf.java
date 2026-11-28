package com.citacloud.springboot.contacloud.app.models;
public final class EstadoEcf {
 private EstadoEcf(){}
 public enum Proceso {PENDING,GENERATED,SIGNED,SENDING,SENT,PROCESSING,COMPLETED,TECHNICAL_ERROR}
 public enum Dgii {
  PROCESSING("◷ En proceso"),ACCEPTED("✓ Aceptado"),CONDITIONALLY_ACCEPTED("⚠ Aceptado condicional"),REJECTED("✕ Rechazado");
  private final String etiqueta;Dgii(String etiqueta){this.etiqueta=etiqueta;}public String etiqueta(){return etiqueta;}
  public boolean finalizado(){return this!=PROCESSING;}
 }
 public enum Tipo {
  E31("Crédito fiscal"),E32("Consumo"),E33("Nota de débito"),E34("Nota de crédito"),E41("Compras"),E43("Gastos menores"),E44("Regímenes especiales"),E45("Gubernamental"),E46("Exportaciones"),E47("Pagos al exterior");
  private final String nombre;Tipo(String nombre){this.nombre=nombre;}public String nombre(){return nombre;}
  public String numero(long valor){if(valor<1||valor>9999999999L)throw new IllegalArgumentException("Secuencial electrónico inválido");return name()+String.format(java.util.Locale.ROOT,"%010d",valor);}
 }
 public static boolean reintentable(Proceso proceso,Dgii dgii,boolean transitorio){return proceso==Proceso.TECHNICAL_ERROR&&transitorio&&(dgii==null||!dgii.finalizado());}
}
