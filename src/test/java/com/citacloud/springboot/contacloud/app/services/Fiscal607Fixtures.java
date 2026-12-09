package com.citacloud.springboot.contacloud.app.services;
import com.citacloud.springboot.contacloud.app.dto.Fiscal607Dto.*;
import java.math.*;import java.time.*;import java.util.*;
final class Fiscal607Fixtures {
 static final YearMonth NOV=YearMonth.of(2026,11),DEC=YearMonth.of(2026,12);
 static BigDecimal n(String s){return new BigDecimal(s);}
 static Policy policy(){return new Policy(UUID.randomUUID(),LocalDate.of(2018,7,1),null,"GENERAL","TRADICIONAL","DGII-607-2018-07","1",n("250000"),"DOP","Referencia de prueba");}
 static SourceDocument invoice(String ncf,String total){BigDecimal value=n(total);UUID id=UUID.randomUUID();return new SourceDocument(id,id,UUID.randomUUID(),UUID.randomUUID(),DocumentKind.INVOICE,"Cliente prueba","101111111","1",ncf,null,"1",LocalDate.of(2026,11,15),LocalDate.of(2026,11,15),"2026-11",new Conversion("DOP","DOP","DOP",value,BigDecimal.ONE,BigDecimal.ONE,value,value,LocalDate.of(2026,11,15),"DOCUMENTO"),new Amounts(value,null,null,null,null,null,null,null,null,value),new PaymentForms(value,null,null,null,null,null,null),List.of(),"FAC-TEST","test-source");}
 static SourceDocument copy(SourceDocument d,DocumentKind kind,String ncf,String modified,LocalDate date,PaymentForms payments,List<Retention> retained){return new SourceDocument(d.id(),d.saleId(),d.customerId(),d.branchId(),kind,d.customer(),d.identification(),d.identificationType(),ncf,modified,d.incomeType(),date,d.originalIssueDate(),d.originalPeriod(),d.conversion(),d.amounts(),payments,retained,d.sourceNumber(),d.sourceRevision());}
 static Retention retention(UUID collection,LocalDate date,String type,String amount,PaymentForms payments){return new Retention(UUID.randomUUID(),collection,date,type,n("100"),n(amount),"DOP",BigDecimal.ONE,"3","PROPORCIONAL",payments);}
}
