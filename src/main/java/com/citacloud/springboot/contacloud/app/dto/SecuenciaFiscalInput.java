package com.citacloud.springboot.contacloud.app.dto;
import java.util.UUID;
public record SecuenciaFiscalInput(UUID comprobanteId,long numeroInicial,Long numeroFinal,java.time.LocalDate vencimiento){
    public SecuenciaFiscalInput(UUID comprobanteId,long numeroInicial,Long numeroFinal){this(comprobanteId,numeroInicial,numeroFinal,null);}
}
