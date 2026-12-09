package com.citacloud.springboot.contacloud.app.dto;

import com.citacloud.springboot.contacloud.app.dto.Fiscal607Dto.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

public final class Fiscal607ContextDto {
 private Fiscal607ContextDto() {}
 public enum ResolutionStatus { RESOLVED, CONFIGURATION_REQUIRED, SYSTEM_CONFIGURATION_ERROR, FISCAL_REVIEW_REQUIRED }
 public record CompanyFact(UUID id,LocalDate effectiveFrom,String regime,boolean electronicIssuer,
                           LocalDate electronicIssuerSince,String defaultIncomeType,String reference) {}
 public record CompanyFactInput(LocalDate effectiveFrom,String regime,boolean electronicIssuer,
                                LocalDate electronicIssuerSince,String defaultIncomeType,String reference) {}
 public record CompanyFacts(String fiscalId,List<CompanyFact> history,boolean productionElectronicEvidence) {}
 public record Rule(String version,LocalDate effectiveFrom,LocalDate effectiveTo,BigDecimal threshold,String currency,String format) {}
 public record Format(String version,LocalDate effectiveFrom,LocalDate effectiveTo,boolean active) {}
 public record Issue(ResolutionStatus category,String reasonCode,String message,boolean blocksGeneration,String configurationTarget,String traceId) {
  public Issue(ResolutionStatus category,String reasonCode,String message,boolean blocksGeneration,String configurationTarget){this(category,reasonCode,message,blocksGeneration,configurationTarget,null);}
 }
 public record Context(UUID tenantId,UUID companyId,YearMonth period,ApplicabilityStatus status,
                       ResolutionStatus resolutionStatus,boolean canCalculate,String ruleVersion,String formatVersion,
                       UUID fiscalRegimeVersion,boolean electronicIssuer,LocalDate electronicIssuerSince,Policy policy,Issue issue) {}
}
