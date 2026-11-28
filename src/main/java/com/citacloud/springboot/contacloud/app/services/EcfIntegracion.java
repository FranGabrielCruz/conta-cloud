package com.citacloud.springboot.contacloud.app.services;
import com.citacloud.springboot.contacloud.app.dto.EcfDto.Configuracion;
import com.citacloud.springboot.contacloud.app.models.EstadoEcf.*;
import java.util.UUID;
/** Puerto de integración fiscal. No existe un proveedor ficticio ni una aceptación local por defecto. */
public interface EcfIntegracion {
 record Documento(UUID tenant,UUID empresa,UUID id,String ambiente,String encf,Tipo tipo,String snapshot){}
 record Recepcion(String trackId){}
 record Respuesta(Dgii estado,String codigo,String mensaje,byte[] evidencia){}
 boolean disponible(UUID tenant,UUID empresa,Configuracion configuracion);
 byte[] generar(Documento documento,Configuracion configuracion);
 void validar(Documento documento,byte[] xml);
 byte[] firmar(Documento documento,byte[] xml,Configuracion configuracion);
 Recepcion enviar(Documento documento,byte[] firmado,Configuracion configuracion);
 /** Con TrackID consulta recepción; sin él reconcilia por RNC/e-NCF antes de considerar otro envío. */
 Respuesta consultar(Documento documento,String trackId,Configuracion configuracion);
}
