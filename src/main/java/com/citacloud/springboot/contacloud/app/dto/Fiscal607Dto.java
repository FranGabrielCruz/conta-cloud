package com.citacloud.springboot.contacloud.app.dto;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;

/** Contracts distinguish economic sales, fiscal occurrences and the two official outputs. */
public final class Fiscal607Dto {
 private Fiscal607Dto(){}
 public enum ApplicabilityStatus { APPLICABLE, NOT_APPLICABLE, REQUIRES_REVIEW }
 public enum OutputMode { TXT_ONLY, TXT_AND_SUMMARY, SUMMARY_ONLY, ZERO_ACTIVITY; public boolean hasTxt(){return this==TXT_ONLY||this==TXT_AND_SUMMARY;} }
 public enum DatasetStatus { DRAFT, VALID, INVALID, STALE }
 public enum DocumentKind { INVOICE, CREDIT_NOTE, DEBIT_NOTE }
 public enum InclusionReason { VENTA_DEL_PERIODO, RETENCION_POSTERIOR, NOTA_MODIFICADORA }
 public record Applicability(ApplicabilityStatus status,String reasonCode,String reasonDescription,String ruleVersion,OutputMode outputMode){}
 public record IncidentPage(List<Incident> records,long total){}
 public record Incident(UUID documentId,String code,String description,boolean blocking){}
 public record Conversion(String originalCurrency,String baseCurrency,String fiscalCurrency,BigDecimal originalAmount,
   BigDecimal baseRate,BigDecimal fiscalRate,BigDecimal baseAmount,BigDecimal fiscalAmount,LocalDate rateDate,String rateSource){}
 public record Amounts(BigDecimal invoiced,BigDecimal itbis,BigDecimal retainedItbis,BigDecimal perceivedItbis,
   BigDecimal retainedIsr,BigDecimal perceivedIsr,BigDecimal isc,BigDecimal otherTaxes,BigDecimal legalTip,BigDecimal total){}
 public record PaymentForms(BigDecimal cash,BigDecimal bank,BigDecimal card,BigDecimal credit,BigDecimal vouchers,BigDecimal barter,BigDecimal other){}
 public record Retention(UUID id,UUID collectionId,LocalDate date,String type,BigDecimal base,BigDecimal amount,
   String currency,BigDecimal fiscalRate,String ruleVersion,String partialPolicy,PaymentForms payments){}
 public record SourceDocument(UUID id,UUID saleId,UUID customerId,UUID branchId,DocumentKind kind,String customer,
   String identification,String identificationType,String ncf,String modifiedNcf,String incomeType,LocalDate date,
   LocalDate originalIssueDate,String originalPeriod,Conversion conversion,Amounts amounts,PaymentForms payments,
   List<Retention> retentions,String sourceNumber,String sourceRevision) {
  public SourceDocument {retentions=retentions==null?List.of():List.copyOf(retentions);}
 }
 public record Occurrence(UUID id,SourceDocument source,YearMonth reportingPeriod,InclusionReason reason,LocalDate retentionDate,
   Amounts fiscalAmounts,PaymentForms fiscalPayments,List<UUID> retentionIds,boolean individual,boolean economicSale,List<Incident> incidents) {
  public Occurrence {retentionIds=List.copyOf(retentionIds);incidents=List.copyOf(incidents);}
 }
 /** Independent of RFCE and never appended as artificial TXT rows. */
 public record ConsumerSummary(String formatVersion,String ruleVersion,long count,Amounts amounts,PaymentForms payments){}
 public record FiscalSummary(long txtRecords,long economicSales,long retentionOnlyRecords,BigDecimal economicInvoiced,
   BigDecimal reportedInvoiced,BigDecimal itbis,BigDecimal retentions,long errors,long warnings){}
 public record Prepared(YearMonth period,Applicability applicability,List<Occurrence> occurrences,ConsumerSummary consumerSummary,
   FiscalSummary summary,List<Incident> incidents,String formatVersion,String ruleVersion,Fiscal607ContextDto.Context context) {
  public Prepared(YearMonth period,Applicability applicability,List<Occurrence> occurrences,ConsumerSummary consumerSummary,FiscalSummary summary,List<Incident> incidents,String formatVersion,String ruleVersion){this(period,applicability,occurrences,consumerSummary,summary,incidents,formatVersion,ruleVersion,null);}
  public Prepared {occurrences=List.copyOf(occurrences);incidents=List.copyOf(incidents);}
 }
 public record Dataset(UUID id,YearMonth period,long version,long sourceRevision,DatasetStatus status,String hash,
   String formatVersion,String ruleVersion,OffsetDateTime calculatedAt,Prepared prepared){}
 public record Filter(YearMonth period,String documentType,String incomeType,String search,int page,int pageSize){}
 public record Consultation(List<Occurrence> records,long total,Prepared periodData,Dataset dataset,boolean productionReady,String generationBlockReason){}
 public record Validate(YearMonth period){}
 public record Generate(YearMonth period,long fiscalDatasetVersion,String formatVersion,String ruleVersion,UUID idempotencyKey){}
 public record Generation(UUID id,YearMonth period,long datasetVersion,String formatVersion,String ruleVersion,OutputMode outputMode,
   OffsetDateTime generatedAt,UUID generatedBy,long recordCount,String validationStatus,String fileHash,ConsumerSummary summarySnapshot,String traceId){}
 public record File(String name,byte[] content){@Override public String toString(){return "Fiscal607File[name="+name+"]";}}
 public record PolicyInput(LocalDate effectiveFrom,LocalDate effectiveTo,String regime,String electronicMode,String defaultIncomeType,String reference){}
 public record TaxMapping(UUID id,UUID taxId,String taxName,LocalDate effectiveFrom,LocalDate effectiveTo,String classification){}
 public record TaxMappingInput(UUID taxId,LocalDate effectiveFrom,LocalDate effectiveTo,String classification){}
 public record Policy(UUID id,LocalDate effectiveFrom,LocalDate effectiveTo,String regime,String electronicMode,String ruleVersion,
   String defaultIncomeType,BigDecimal consumerThreshold,String fiscalCurrency,String reference){}
}
