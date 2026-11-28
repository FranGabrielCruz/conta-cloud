package com.citacloud.springboot.contacloud.app.mappers;

import com.citacloud.springboot.contacloud.app.dto.SecuenciaFiscalDto;
import com.citacloud.springboot.contacloud.app.dto.SecuenciaFiscalInput;
import com.citacloud.springboot.contacloud.app.models.SecuenciaFiscal;
import com.citacloud.springboot.contacloud.app.models.TipoComprobanteFiscal;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class SecuenciaFiscalMapper {
    @org.springframework.beans.factory.annotation.Value("${contacloud.fiscal.ncf.umbral-alerta:25}")
    private long umbralAlerta=25;
    public SecuenciaFiscal toEntity(SecuenciaFiscalInput input,UUID tenantId,UUID empresaId,String codigo){
        var entity=new SecuenciaFiscal(tenantId,empresaId,input.comprobanteId(),codigo,input.numeroInicial(),input.numeroFinal());
        entity.setVencimiento(input.vencimiento());return entity;
    }
    public SecuenciaFiscalDto toDto(SecuenciaFiscal entity,TipoComprobanteFiscal comprobante){
        String estado=entity.agotada()?"Agotada":entity.vencida()?"Vencida":entity.isActivo()?"Activa":"Inactiva";
        String nombre=comprobante==null?"No disponible":comprobante.getCodigo()+" – "+comprobante.getNombre();
        return new SecuenciaFiscalDto(entity.getId(),entity.getComprobanteId(),nombre,entity.getNumeroInicial(),
            entity.getNumeroActual(),entity.siguiente(),entity.getNumeroFinal(),estado,comprobante==null?"":comprobante.getPrefijo(),entity.getVencimiento(),entity.disponibles(),entity.isActivo()&&!entity.vencida()&&entity.disponibles()!=null&&entity.disponibles()>0&&entity.disponibles()<=umbralAlerta,entity.isActivo());
    }
}
