package com.citacloud.springboot.contacloud.app.dto;
import java.util.UUID;
public record SecuenciaFiscalDto(UUID id,UUID comprobanteId,String comprobante,long numeroInicial,long numeroActual,long siguiente,Long numeroFinal,String estado,String prefijo,java.time.LocalDate vencimiento,Long disponibles,boolean proximaAgotarse,boolean activo){
    public SecuenciaFiscalDto(UUID id,UUID comprobanteId,String comprobante,long numeroInicial,long numeroActual,long siguiente,Long numeroFinal,String estado){
        this(id,comprobanteId,comprobante,numeroInicial,numeroActual,siguiente,numeroFinal,estado,"",null,numeroFinal==null?null:Math.max(0,numeroFinal-numeroActual),false,"Activa".equals(estado));
    }
}
