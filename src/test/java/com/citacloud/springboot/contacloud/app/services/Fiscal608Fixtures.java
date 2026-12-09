package com.citacloud.springboot.contacloud.app.services;
import com.citacloud.springboot.contacloud.app.dto.Fiscal608Dto.*;
import com.citacloud.springboot.contacloud.app.dto.Fiscal608ContextoDto.*;
import com.citacloud.springboot.contacloud.app.dto.Fiscal607ContextDto.*;
import java.time.*;import java.util.*;
final class Fiscal608Fixtures {
 static final YearMonth MONTH=YearMonth.of(2026,11);
 static final LocalDate FROM=LocalDate.of(2018,5,1);
 static CompanyFacts company(boolean electronic,LocalDate since){return new CompanyFacts("101111111",List.of(new CompanyFact(UUID.randomUUID(),FROM,"GENERAL",electronic,since,"1","TEST ONLY fiscal facts")),false);}
 static Cobertura coverage(boolean complete,long missing,long uncertain){return new Cobertura(1,List.of("fiscal_anulacion","comprobante_fiscal_emitido","secuencias","comprobante_electronico"),OffsetDateTime.now(),missing,uncertain,complete);}
 static Contrato pending(){return new Contrato("608-CONSOLIDADO-v3","608-NG07-2018-v3",Fiscal608Formato.VERSION,FROM,null,Certificacion.PENDING_VALIDATION,FechaDetalle.UNRESOLVED,null,null,null,null,4999,Fiscal608Motor.GENERATOR,null,null,null,List.of());}
 static Contrato candidate(FechaDetalle date){return new Contrato("TEST-CANDIDATE","TEST-RULE",Fiscal608Formato.VERSION,FROM,null,Certificacion.PENDING_VALIDATION,date,"US-ASCII","CRLF",true,"TEST_608_{RNC}_{YYYYMM}.txt",4999,Fiscal608Motor.GENERATOR,null,null,null,List.of());}
 static Anulacion fact(String ncf){return new Anulacion(UUID.randomUUID(),UUID.randomUUID(),null,UUID.randomUUID(),ncf,LocalDate.of(2026,10,28),MONTH.atDay(3),"Crédito fiscal",ncf.startsWith("E")?"E31":"B01",Fiscal608Formato.VERSION,"04","Corrección de la información",FROM,null,"Observación privada no exportable","FACTURACIÓN","FACTURA",UUID.randomUUID(),"FAC-TEST",UUID.randomUUID(),OffsetDateTime.now(),"TRACE-TEST-608","ANULADO",true,false,UUID.randomUUID());}
 static Anulacion sequence(){var a=fact("B0100000125");return new Anulacion(a.id(),a.comprobanteId(),null,a.tipoId(),a.ncf(),null,a.fecha(),a.tipoNombre(),a.prefijo(),a.versionFormato(),a.motivoCodigo(),a.motivoNombre(),a.motivoDesde(),null,a.observacion(),"FISCAL_NCF","NCF",null,null,a.usuario(),a.anuladaEn(),a.traceId(),a.estadoComprobante(),true,false,a.secuenciaId());}
 static Snapshot snapshot(List<Anulacion> facts){return new Fiscal608Motor().evaluar(MONTH,company(false,null),coverage(true,0,0),List.of(pending()),facts,0);}
}
