package com.citacloud.springboot.contacloud.app.services;

import com.citacloud.springboot.contacloud.app.dto.Fiscal607ContextDto.*;
import org.junit.jupiter.api.Test;
import java.time.*;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

class FiscalIt1ContextResolverTest {
    final FiscalIt1ContextResolver resolver=new FiscalIt1ContextResolver();
    final YearMonth period=YearMonth.of(2026,12);
    CompanyFact fact(LocalDate date,String regime,boolean electronic,LocalDate since){return new CompanyFact(UUID.randomUUID(),date,regime,electronic,since,null,"TEST");}
    @Test void missingBusinessFactIsOneActionableBlockingIncident(){var c=resolver.resolver(period,new CompanyFacts("101111111",List.of(),false));assertThat(c.incidencias()).hasSize(1);assertThat(c.incidencias().getFirst().codigo()).isEqualTo("COMPANY_FISCAL_STATUS_MISSING");assertThat(c.incidencias().getFirst().accion()).isEqualTo("CONFIGURACION_FISCAL");assertThat(c.incidencias().getFirst().bloqueaPreparacion()).isTrue();}
    @Test void futureFactsDoNotResolveHistoricalPeriod(){var c=resolver.resolver(period,new CompanyFacts("101111111",List.of(fact(LocalDate.of(2027,1,1),"GENERAL",false,null)),false));assertThat(c.incidencias().getFirst().codigo()).isEqualTo("COMPANY_FISCAL_STATUS_MISSING");}
    @Test void intraPeriodStartDoesNotInventCoverageOfEarlierDays(){var c=resolver.resolver(period,new CompanyFacts("101111111",List.of(fact(LocalDate.of(2026,12,15),"GENERAL",false,null)),false));assertThat(c.puedePreparar()).isFalse();assertThat(c.incidencias().getFirst().codigo()).isEqualTo("COMPANY_FISCAL_STATUS_MISSING");}
    @Test void knownFactsNeverInventLiquidationOrZeroActivity(){var c=resolver.resolver(period,new CompanyFacts("101111111",List.of(fact(LocalDate.of(2020,1,1),"GENERAL",false,null)),false));assertThat(c.liquidacionPropia()).allMatch(i->i.valor()==null);assertThat(c.agente()).allMatch(i->i.valor()==null);assertThat(c.cobertura()).allMatch(i->i.estado().equals("INCOMPLETA"));assertThat(c.puedePreparar()).isFalse();assertThat(c.incidencias().getFirst().codigo()).isEqualTo("IT1_PROFILE_NOT_RELEASED");assertThat(c.incidencias().getFirst().accion()).isNull();}
    @Test void regimeDoesNotInherit607Applicability(){for(String regime:List.of("GENERAL","RST","OTRO")){var c=resolver.resolver(period,new CompanyFacts("101111111",List.of(fact(LocalDate.of(2020,1,1),regime,false,null)),false));assertThat(c.puedePreparar()).isFalse();assertThat(c.estado()).isEqualTo("CONSULTA_INCOMPLETA");}}
    @Test void electronicIssuerWithoutEffectiveDateNeedsRealConfiguration(){var c=resolver.resolver(period,new CompanyFacts("101111111",List.of(fact(LocalDate.of(2020,1,1),"GENERAL",true,null)),false));assertThat(c.incidencias().getFirst().codigo()).isEqualTo("ELECTRONIC_ISSUER_EFFECTIVE_DATE_MISSING");}
    @Test void transitionsNeedVerifiedAttributionRules(){var c=resolver.resolver(period,new CompanyFacts("101111111",List.of(fact(LocalDate.of(2026,12,15),"GENERAL",true,LocalDate.of(2026,12,15)),fact(LocalDate.of(2020,1,1),"GENERAL",false,null)),true));assertThat(c.incidencias()).anyMatch(i->i.codigo().equals("INTRAPERIOD_TRANSITION_UNVERIFIED")&&i.accion()==null);}
    @Test void identityIsACompanyFactNotATechnicalVersion(){var c=resolver.resolver(period,new CompanyFacts(null,List.of(fact(LocalDate.of(2020,1,1),"GENERAL",false,null)),false));assertThat(c.incidencias()).hasSize(1);assertThat(c.incidencias().getFirst().codigo()).isEqualTo("COMPANY_FISCAL_ID_MISSING");}
}
