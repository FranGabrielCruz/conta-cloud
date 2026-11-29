package com.citacloud.springboot.contacloud.app.mappers;
import com.citacloud.springboot.contacloud.app.models.ReglaRetencion;
import com.citacloud.springboot.contacloud.app.dto.RetencionDto.*;
import java.util.UUID;
@org.springframework.stereotype.Component
public class RetencionMapper {
 public Regla toDto(ReglaRetencion r){return new Regla(r.getId(),r.getCodigo(),r.getNombre(),r.getTipo(),r.getTasa(),r.getBase(),r.getAplicacion(),r.getDireccion(),r.getDescripcion(),r.isActiva(),r.isProtegida(),r.getVersion(),r.getConceptoIsr(),r.getMomento(),r.getPoliticaParcial());}
 public ReglaRetencion toEntity(Entrada i,UUID t,UUID e,String codigo,UUID usuario){var r=new ReglaRetencion(t,e,codigo,usuario);actualizar(r,i,usuario);return r;}
 public void actualizar(ReglaRetencion r,Entrada i,UUID usuario){r.conceptoIsr(i.conceptoIsr());if(i.momento()!=null)r.momento(i.momento(),i.politicaParcial());r.configurar(i.nombre().trim().replaceAll("\\s+"," "),i.tipo(),i.tasa(),i.base(),i.aplicacion(),i.direccion(),i.descripcion()==null?null:i.descripcion().trim(),i.activa(),usuario);}
}
