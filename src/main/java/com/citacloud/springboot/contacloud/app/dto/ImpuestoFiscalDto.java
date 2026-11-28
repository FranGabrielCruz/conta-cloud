package com.citacloud.springboot.contacloud.app.dto;
import java.math.BigDecimal;import java.util.UUID;
public record ImpuestoFiscalDto(UUID id,String nombre,BigDecimal tasa,String tipo,String descripcion,boolean activo,long version,String codigo){
    public ImpuestoFiscalDto(UUID id,String nombre,BigDecimal tasa,String tipo,String descripcion,boolean activo,long version){this(id,nombre,tasa,tipo,descripcion,activo,version,null);}
    public ImpuestoFiscalDto(UUID id,String nombre,BigDecimal tasa,String tipo,String descripcion,boolean activo){this(id,nombre,tasa,tipo,descripcion,activo,0L);}
}
