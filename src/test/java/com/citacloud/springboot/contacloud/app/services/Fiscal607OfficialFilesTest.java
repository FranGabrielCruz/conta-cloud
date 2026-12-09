package com.citacloud.springboot.contacloud.app.services;

import com.citacloud.springboot.contacloud.app.dto.Fiscal607Dto.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import static com.citacloud.springboot.contacloud.app.services.Fiscal607Fixtures.*;
import static org.assertj.core.api.Assertions.*;

/** Exports actual Java output for the independent, unchanged DGII parser. */
class Fiscal607OfficialFilesTest {
 private final Fiscal607Motor motor=new Fiscal607Motor();
 private final Fiscal607Formato format=new Fiscal607Formato();
 private final List<Map<String,Object>> cases=new ArrayList<>();
 private final Path directory=Path.of("target/fiscal607-build/official-java-cases");
 private SourceDocument amounts(SourceDocument d,Amounts a,PaymentForms f){return new SourceDocument(d.id(),d.saleId(),d.customerId(),d.branchId(),d.kind(),d.customer(),d.identification(),d.identificationType(),d.ncf(),d.modifiedNcf(),d.incomeType(),d.date(),d.originalIssueDate(),d.originalPeriod(),d.conversion(),a,f,d.retentions(),d.sourceNumber(),d.sourceRevision());}
 private void export(String name,YearMonth month,Policy p,SourceDocument... documents)throws Exception{
  var prepared=motor.prepare(month,p,List.of(documents));assertThat(prepared.incidents()).as(name).isEmpty();
  byte[] bytes=format.generate("101111111",prepared);Files.write(directory.resolve(name+".txt"),bytes);entry(name,month,true);
 }
 private void entry(String name,YearMonth month,boolean valid){cases.add(Map.of("name",name,"file",name+".txt","issuer","101111111","period",month.toString().replace("-",""),"expectedValid",valid));}
 @Test void generateIndependentPrevalidationMatrix()throws Exception{
  Files.createDirectories(directory);
  var base=invoice("B0100000001","100");
  export("invoice_exempt",NOV,policy(),base);
  var taxed=amounts(base,new Amounts(n("100"),n("18"),null,null,null,null,null,null,null,n("118")),new PaymentForms(n("118"),null,null,null,null,null,null));
  export("invoice_itbis",NOV,policy(),taxed);
  export("credit_note_fiscal",NOV,policy(),copy(base,DocumentKind.CREDIT_NOTE,"B0400000001","B0100000001",base.date(),null,List.of()));
  var credit=copy(base,DocumentKind.CREDIT_NOTE,"B0400000001","B0200000001",base.date(),null,List.of());
  export("credit_note_consumer",NOV,policy(),credit);
  var anonymous=new SourceDocument(credit.id(),credit.saleId(),credit.customerId(),credit.branchId(),credit.kind(),credit.customer(),null,null,credit.ncf(),credit.modifiedNcf(),credit.incomeType(),credit.date(),credit.originalIssueDate(),credit.originalPeriod(),credit.conversion(),credit.amounts(),credit.payments(),credit.retentions(),credit.sourceNumber(),credit.sourceRevision());
  export("credit_note_anonymous",NOV,policy(),anonymous);
  export("debit_note",NOV,policy(),copy(base,DocumentKind.DEBIT_NOTE,"B0300000001","B0100000001",base.date(),base.payments(),List.of()));
  export("consumer_boundary",NOV,policy(),invoice("B0200000001","250000"));
  assertThat(motor.prepare(NOV,policy(),List.of(invoice("B0200000001","249999.99"))).applicability().outputMode()).isEqualTo(OutputMode.SUMMARY_ONLY);
  var retained=copy(taxed,DocumentKind.INVOICE,taxed.ncf(),null,taxed.date(),new PaymentForms(n("108"),null,null,null,null,null,null),List.of(retention(UUID.randomUUID(),NOV.atDay(25),"ITBIS","10",new PaymentForms(n("108"),null,null,null,null,null,null))));
  export("same_month_retention",NOV,policy(),retained);
  export("later_retention",DEC,policy(),copy(taxed,DocumentKind.INVOICE,taxed.ncf(),null,taxed.date(),taxed.payments(),List.of(retention(UUID.randomUUID(),DEC.atDay(5),"ITBIS","10",new PaymentForms(n("108"),null,null,null,null,null,null)))));
  export("partial_retentions",NOV,policy(),copy(taxed,DocumentKind.INVOICE,taxed.ncf(),null,taxed.date(),new PaymentForms(n("108"),null,null,null,null,null,null),List.of(retention(UUID.randomUUID(),NOV.atDay(20),"ITBIS","4",new PaymentForms(n("40"),null,null,null,null,null,null)),retention(UUID.randomUUID(),NOV.atDay(25),"ITBIS","6",new PaymentForms(n("68"),null,null,null,null,null,null)))));
  export("taxes_payment_forms",NOV,policy(),amounts(base,new Amounts(n("100"),n("18"),null,null,null,null,n("5"),n("3"),n("10"),n("136")),new PaymentForms(n("50"),n("30"),n("20"),n("36"),null,null,null)));
  export("explicit_applicable_zero",NOV,policy(),amounts(base,new Amounts(n("100"),n("0"),null,null,null,null,n("0"),n("0"),n("0"),n("100")),base.payments()));
  var fx=new Conversion("EUR","USD","DOP",n("100"),n("1.10"),n("65"),n("110"),n("6500"),base.date(),"HISTORICA");
  var foreign=new SourceDocument(base.id(),base.saleId(),base.customerId(),base.branchId(),base.kind(),base.customer(),base.identification(),base.identificationType(),base.ncf(),null,base.incomeType(),base.date(),base.originalIssueDate(),base.originalPeriod(),fx,base.amounts(),base.payments(),List.of(),base.sourceNumber(),base.sourceRevision());
  export("foreign_currency_dop",NOV,policy(),foreign);
  export("multiple_detail_and_consumer",NOV,policy(),base,invoice("B0100000002","200"),invoice("B0200000003","100"));
  var may=YearMonth.of(2018,5);var old=copy(invoice("B0200000001","50000"),DocumentKind.INVOICE,"B0200000001",null,may.atDay(15),new PaymentForms(n("50000"),null,null,null,null,null,null),List.of());
  export("may2018_boundary",may,new Policy(UUID.randomUUID(),may.atDay(1),may.atEndOfMonth(),"GENERAL","TRADICIONAL","DGII-607-2018-05","1",n("50000"),"DOP","Official historical rule"),old);
  var invalid=amounts(base,new Amounts(n("100"),null,null,n("0"),null,null,null,null,null,n("100")),base.payments());
  assertThat(motor.prepare(NOV,policy(),List.of(invalid)).incidents()).extracting(Incident::code).contains("PERCEPTIONS_NOT_ENABLED");
  String valid=Files.readString(directory.resolve("invoice_exempt.txt"),StandardCharsets.US_ASCII);
  Files.writeString(directory.resolve("negative_missing_ncf.txt"),valid.replace("B0100000001",""),StandardCharsets.US_ASCII);entry("negative_missing_ncf",NOV,false);
  var fields=valid.split("\\r\\n")[1].split("\\|",-1);fields[10]="0.00";
  Files.writeString(directory.resolve("negative_perceived_zero.txt"),valid.split("\\r\\n")[0]+"\r\n"+String.join("|",fields),StandardCharsets.US_ASCII);entry("negative_perceived_zero",NOV,false);
  new ObjectMapper().writerWithDefaultPrettyPrinter().writeValue(directory.resolve("manifest.json").toFile(),cases);
 }
}
