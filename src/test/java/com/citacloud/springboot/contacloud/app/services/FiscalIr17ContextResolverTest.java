package com.citacloud.springboot.contacloud.app.services;
import com.citacloud.springboot.contacloud.app.dto.Fiscal607ContextDto.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class FiscalIr17ContextResolverTest {
    final YearMonth month=YearMonth.of(2026,12);
    final FiscalIr17ContextResolver resolver=new FiscalIr17ContextResolver();
    CompanyFacts facts(String regime){return new CompanyFacts("101111111",List.of(new CompanyFact(UUID.randomUUID(),LocalDate.of(2020,1,1),regime,false,null,null,"TEST")),false);}
    @Test void emptyObservedPeriodIsNotAZeroDeclarationOrNoObligation(){var c=resolver.resolver(month,facts("GENERAL"),Map.of());assertThat(c.obligacion()).isEqualTo("PENDIENTE");assertThat(c.estadoR9c()).isEqualTo("PENDIENTE_VERIFICACION");assertThat(c.puedePreparar()).isFalse();assertThat(c.retenciones()).allMatch(x->x.valor()==null);assertThat(c.retribuciones()).allMatch(x->x.valor()==null);assertThat(c.validacion()).isEqualTo("NO_VALIDADA");}
    @Test void coverageHasExplicitPeriodOwnerAndExtractorWithoutClaimingCompleteness(){var c=resolver.resolver(month,facts("GENERAL"),Map.of());assertThat(c.cobertura()).hasSize(8).allMatch(x->x.estado().equals("INCOMPLETA")&&x.desde().equals(month.atDay(1))&&x.hasta().equals(month.atEndOfMonth())&&x.responsable()!=null&&x.extractor()!=null&&x.obligatoria()==null);}
    @Test void unresolvedSourcesCreateOriginIncidentsAndNeverASettingsShortcut(){var c=resolver.resolver(month,facts("GENERAL"),Map.of("CANDIDATOS_SIN_ISR",3L,"SIN_FECHA_FISCAL",1L,"EXTERIOR",2L));assertThat(c.incidencias()).extracting(x->x.codigo()).contains("ORIGIN_ELIGIBILITY_REVIEW","RETENTION_DATE_UNVERIFIED","FOREIGN_TREATMENT_UNVERIFIED");assertThat(c.incidencias()).allMatch(x->x.accion()==null&&x.bloqueaPreparacion());assertThat(c.incidencias().stream().filter(x->x.codigo().equals("ORIGIN_ELIGIBILITY_REVIEW")).findFirst().orElseThrow().mensaje()).contains("no se presume una omisión confirmada");}
    @Test void missingBusinessHistoryOffersOnlyCentralFiscalConfiguration(){var c=resolver.resolver(month,new CompanyFacts(null,List.of(),false),Map.of());assertThat(c.incidencias()).filteredOn(x->"CONFIGURACION_FISCAL".equals(x.accion())).hasSize(2);assertThat(c.incidencias().getFirst().codigo()).isEqualTo("COMPANY_FISCAL_ID_MISSING");}
    @Test void regimeIsNotAnIR17OrR9cApplicabilityRule(){for(String regime:List.of("GENERAL","RST","OTRO")){var c=resolver.resolver(month,facts(regime),Map.of());assertThat(c.obligacion()).isEqualTo("PENDIENTE");assertThat(c.soporteEscenario()).isEqualTo("NO_LIBERADO");assertThat(c.puedePreparar()).isFalse();}}
    @Test void futureProfileDoesNotResolveHistoricalObligation(){var f=new CompanyFact(UUID.randomUUID(),LocalDate.of(2027,1,1),"GENERAL",false,null,null,"TEST");var c=resolver.resolver(month,new CompanyFacts("101111111",List.of(f),false),Map.of());assertThat(c.incidencias().getFirst().codigo()).isEqualTo("COMPANY_FISCAL_STATUS_MISSING");assertThat(c.puedePreparar()).isFalse();}
}
