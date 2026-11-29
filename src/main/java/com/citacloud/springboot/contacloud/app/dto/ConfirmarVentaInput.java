package com.citacloud.springboot.contacloud.app.dto;
import java.util.*;
public record ConfirmarVentaInput(String token,UUID almacenId,UUID clienteId,String nota,UUID idempotencia,UUID ventaGuardadaId,
                                  DescuentoVentaInput descuento,RecargoVentaInput recargo,UUID cotizacionOrigenId,boolean ventaCredito,
                                  List<LineaVentaInput> lineas,List<AplicacionCobroInput> aplicaciones,List<RetencionOperacionDto.ReglaSeleccionada> retenciones,UUID tipoComprobanteFiscalId){
    public ConfirmarVentaInput(String token,UUID almacenId,UUID clienteId,String nota,UUID idempotencia,UUID ventaGuardadaId,
                                  DescuentoVentaInput descuento,RecargoVentaInput recargo,UUID cotizacionOrigenId,boolean ventaCredito,
                                  List<LineaVentaInput> lineas,List<AplicacionCobroInput> aplicaciones,List<RetencionOperacionDto.ReglaSeleccionada> retenciones){this(token,almacenId,clienteId,nota,idempotencia,ventaGuardadaId,descuento,recargo,cotizacionOrigenId,ventaCredito,lineas,aplicaciones,retenciones,null);}

    public ConfirmarVentaInput(String token,UUID almacenId,UUID clienteId,String nota,UUID idempotencia,UUID ventaGuardadaId,
                                  DescuentoVentaInput descuento,RecargoVentaInput recargo,UUID cotizacionOrigenId,boolean ventaCredito,
                                  List<LineaVentaInput> lineas,List<AplicacionCobroInput> aplicaciones){this(token,almacenId,clienteId,nota,idempotencia,ventaGuardadaId,descuento,recargo,cotizacionOrigenId,ventaCredito,lineas,aplicaciones,List.of());}
    public ConfirmarVentaInput(String token,UUID almacenId,UUID clienteId,String nota,UUID idempotencia,UUID ventaGuardadaId,
                               List<LineaVentaInput> lineas,List<AplicacionCobroInput> aplicaciones){
        this(token,almacenId,clienteId,nota,idempotencia,ventaGuardadaId,null,null,null,false,lineas,aplicaciones);
    }
    public ConfirmarVentaInput(String token,UUID almacenId,UUID clienteId,String nota,UUID idempotencia,UUID ventaGuardadaId,
                               DescuentoVentaInput descuento,List<LineaVentaInput> lineas,List<AplicacionCobroInput> aplicaciones){this(token,almacenId,clienteId,nota,idempotencia,ventaGuardadaId,descuento,null,null,false,lineas,aplicaciones);}
    public ConfirmarVentaInput(String token,UUID almacenId,UUID clienteId,String nota,UUID idempotencia,UUID ventaGuardadaId,
                               DescuentoVentaInput descuento,RecargoVentaInput recargo,List<LineaVentaInput> lineas,List<AplicacionCobroInput> aplicaciones){this(token,almacenId,clienteId,nota,idempotencia,ventaGuardadaId,descuento,recargo,null,false,lineas,aplicaciones);}
}
