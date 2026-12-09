package com.citacloud.springboot.contacloud.app.services;

import com.citacloud.springboot.contacloud.app.dto.Fiscal608ContextoDto.*;
import java.util.*;

/** Versioned product matrix v3. A fiscal reason never substitutes evidence of delivery/transmission. */
public final class FiscalCancellationEligibility {
 public static final String RULE="CANCELLATION-MATRIX-v3";
 public Plan evaluate(HechosElegibilidad f){
  if(!"EMITIDO".equals(f.estadoFiscal()))return plan(f,false,Accion.NOT_ALLOWED,"ALREADY_CANCELLED","El comprobante ya no admite una nueva anulación.",null);
  if(f.ncf()==null)return review(f,"FISCAL_IDENTITY_MISSING","Falta la identidad fiscal del comprobante.");
  if(f.ncf().startsWith("E")){
   if(Set.of("SENDING","SENT","PROCESSING","TECHNICAL_ERROR").contains(Objects.toString(f.estadoElectronico(),"")))return review(f,"ECF_STATUS_UNCONFIRMED","Reconcilia el envío y la entrega en Fiscal > e-CF antes de solicitar otra acción.");
   if(f.enviadoDgii()==EvidenciaEstado.YES||f.enviadoReceptor()==EvidenciaEstado.YES)return plan(f,false,Accion.USE_ELECTRONIC_CREDIT_NOTE,"ELECTRONIC_CREDIT_NOTE_REQUIRED","Utiliza el flujo de nota de crédito electrónica; no corresponde anulación tradicional.","/fiscal/ecf");
   if(f.enviadoDgii()==EvidenciaEstado.UNKNOWN||f.enviadoReceptor()==EvidenciaEstado.UNKNOWN)return review(f,"ECF_STATUS_UNCONFIRMED","No se puede confirmar la ausencia de envío a DGII o al receptor.");
   return plan(f,false,Accion.USE_ELECTRONIC_CANCELLATION,"ANECF_CHANNEL_REQUIRED","La vía aplicable es ANECF en Fiscal > e-CF. El 608 no transmite esa operación.","/fiscal/ecf");
  }
  if(Set.of("EXPIRED_SEQUENCE","DISABLED_SEQUENCE").contains(Objects.toString(f.estadoOperativo(),"")))return plan(f,false,Accion.NOT_ALLOWED,"UNUSED_SEQUENCE_NOT_A_CANCELLATION","El vencimiento o la inhabilitación de una secuencia sin uso no crea un hecho de anulación 608.",null);
  if(!f.ncf().matches("B[0-9]{10}"))return review(f,"FISCAL_SERIES_UNSUPPORTED","La serie o el tipo fiscal requieren revisión.");
  if(!Set.of("FACTURA","NCF").contains(Objects.toString(f.origen(),"")))return review(f,"SOURCE_TYPE_REQUIRES_REVIEW","El origen requiere una regla operativa específica.");
  if("FACTURA".equals(f.origen())&&!"CONFIRMED".equals(f.estadoOperativo()))return plan(f,false,Accion.NOT_ALLOWED,"OPERATIONAL_STATE_NOT_ELIGIBLE","El estado operativo no admite anulación directa.",null);
  if(f.entregado()==EvidenciaEstado.YES)return plan(f,false,Accion.USE_CREDIT_NOTE,"DELIVERED_DOCUMENT_REQUIRES_CREDIT_NOTE","La factura entregada debe utilizar el flujo modificador autorizado; no se anula por elegir un motivo.","/notas-credito");
  if(!"NCF".equals(f.origen())&&f.entregado()==EvidenciaEstado.UNKNOWN)return review(f,"CUSTOMER_DELIVERY_UNKNOWN","No existe evidencia suficiente para confirmar que el comprobante no fue entregado al cliente.");
  if(f.efectosPendientes())return review(f,"OPERATIONAL_EFFECTS_REQUIRE_REVIEW","Existen cobros, inventario o documentos relacionados que requieren el procedimiento formal de reversión.");
  if(!f.periodoAbierto())return plan(f,false,Accion.NOT_ALLOWED,"PERIOD_CLOSED","La operación requiere un período fiscal abierto.",null);
  if(f.motivo()==null||!f.motivo().matches("0[1-9]|10"))return review(f,"CANCELLATION_REASON_REQUIRED","Selecciona un motivo fiscal vigente para evaluar la vía permitida.");
  if(!f.reglaOperativaValidada())return review(f,"CANCELLATION_RULE_VALIDATION_PENDING","La vía de anulación está pendiente de validar su matriz fiscal y sus efectos operativos. No se ejecutarán cambios.");
  return plan(f,true,"NCF".equals(f.origen())?Accion.CANCEL_UNUSED_SEQUENCE:Accion.CANCEL_TRADITIONAL_NCF,"CANCELLATION_ALLOWED","La vía y sus efectos requieren revalidación al confirmar.",null);
 }
 private static Plan review(HechosElegibilidad f,String code,String message){return plan(f,false,Accion.REQUIRES_REVIEW,code,message,null);}
 private static Plan plan(HechosElegibilidad f,boolean allowed,Accion action,String code,String message,String target){return new Plan(allowed,action,code,message,RULE,f.revision(),Map.of("inventory",f.efectosPendientes()?"REQUIRES_REVIEW":"NONE","payments",f.efectosPendientes()?"REQUIRES_REVIEW":"NONE","accounting","USE_SOURCE_REVERSAL_ONLY","fiscal",allowed?"CREATE_CANCELLATION_FACT":"NONE","reporting608","EVALUATE_SEPARATELY"),target);}
}
