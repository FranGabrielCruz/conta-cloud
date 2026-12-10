package com.citacloud.springboot.contacloud.app.views;

import com.citacloud.springboot.contacloud.app.dto.FiscalIt1Dto.*;
import com.citacloud.springboot.contacloud.app.dto.Fiscal607ContextDto.*;
import com.citacloud.springboot.contacloud.app.services.*;
import com.citacloud.springboot.contacloud.app.security.*;
import com.citacloud.springboot.contacloud.app.views.components.*;
import com.vaadin.flow.component.*;
import com.vaadin.flow.router.*;
import org.junit.jupiter.api.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import java.time.*;
import java.util.*;
import java.util.stream.Stream;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class FiscalIt1ViewTest {
    final YearMonth period=YearMonth.of(2026,12);
    FiscalIt1Service service; EmpresaModuloService modules;
    void login(String... permissions){var p=new TenantPrincipal(UUID.randomUUID(),UUID.randomUUID(),"TEST","Tester","test","",true,Set.of(permissions));SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(p,null,p.getAuthorities()));}
    @AfterEach void clear(){UI.setCurrent(null);SecurityContextHolder.clearContext();}
    FiscalIt1View view(boolean configured,String... permissions){login(permissions);service=mock(FiscalIt1Service.class);modules=mock(EmpresaModuloService.class);when(modules.habilitado(anyString())).thenReturn(true);var history=configured?List.of(new CompanyFact(UUID.randomUUID(),LocalDate.of(2020,1,1),"GENERAL",false,null,null,"TEST")):List.<CompanyFact>of();var ctx=new FiscalIt1ContextResolver().resolver(period,new CompanyFacts("101111111",history,false));var snap=new Snapshot(UUID.randomUUID(),period,1,"r",OffsetDateTime.now(),UUID.randomUUID(),"Tester","TRACE",ctx);when(service.actualizar(any())).thenReturn(snap);when(service.consultar(any(),anyInt())).thenReturn(new Consulta(snap,false,List.of(),new Pagina<>(List.of(),0,0)));var view=new FiscalIt1View(service,modules);view.refresh();return view;}
    @Test void headerHasThreeIconOnlyActionsAndPreparationIsAlwaysDisabled(){var v=view(false,"fiscal_it1.ver","fiscal_it1.preview","fiscal_it1.preparar");var header=all(v).filter(c->c.getClassNames().contains("cc-page-header-actions")).findFirst().orElseThrow();assertThat(header.getChildren().map(c->c.getElement().getAttribute("aria-label"))).containsExactly("Historial IT-1","Vista previa IT-1","Preparar IT-1");assertThat(button(v,"Preparar IT-1").isEnabled()).isFalse();assertThat(button(v,"Preparar IT-1").getText()).isEmpty();assertThat(button(v,"Preparar IT-1").getIcon().getElement().getAttribute("icon")).isEqualTo("vaadin:file-text-o");}
    @Test void observedEmptyGridDoesNotInventAZeroLiquidation(){var v=view(false,"fiscal_it1.ver");assertThat(all(v).filter(c->c.getClassNames().contains("cc-it1-indicator"))).hasSize(9).allMatch(c->c.getElement().getTextRecursively().contains("—"));assertThat(v.getElement().getTextRecursively()).contains("LIQUIDACIÓN PROPIA","RETENCIONES Y PERCEPCIONES COMO AGENTE","No se observaron eventos locales").doesNotContain("0.00","Validado internamente","Declaración informativa sin operaciones");}
    @Test void realMissingCompanyFactShowsEyeThenSettingsForEditor(){var v=view(false,"fiscal_it1.ver","configuracion_fiscal.editar");var group=all(v).filter(c->c instanceof FiscalIssueActions).findFirst().orElseThrow();assertThat(group.getChildren().map(c->c.getElement().getAttribute("aria-label"))).containsExactly("Ver incidencias","Configurar datos fiscales");}
    @Test void readPermissionDoesNotGrantEditingOrPreview(){var v=view(false,"fiscal_it1.ver");assertThat(buttons(v).map(b->b.getElement().getAttribute("aria-label"))).doesNotContain("Configurar datos fiscales");assertThat(button(v,"Vista previa IT-1").isVisible()).isFalse();}
    @Test void unsupportedProfileDoesNotOfferBusinessSettings(){var v=view(true,"fiscal_it1.ver","configuracion_fiscal.editar");assertThat(buttons(v).map(b->b.getElement().getAttribute("aria-label"))).doesNotContain("Configurar datos fiscales");assertThat(button(v,"Ver incidencias").isVisible()).isTrue();}
    @Test void restoringCentralConfigurationReturnRefreshesSamePeriod(){var v=view(false,"fiscal_it1.ver");clearInvocations(service);var e=mock(BeforeEnterEvent.class);when(e.getLocation()).thenReturn(new Location("fiscal/it-1",QueryParameters.simple(Map.of("period","2026-12"))));v.beforeEnter(e);verify(service).actualizar(period);verify(service).consultar(period,0);assertThat(FiscalConfigurationNavigation.report(FiscalConfigurationNavigation.parameters("it-1",period))).contains("it-1");}
    @Test void detailsHaveServerPaginationAndFullWidth(){var v=view(false,"fiscal_it1.ver");assertThat(v.getWidth()).isEqualTo("100%");assertThat(all(v).filter(AppGrid.class::isInstance).map(c->(AppGrid<?>)c)).allMatch(g->g.isAllRowsVisible()&&g.getWidth().equals("100%"));verify(service).consultar(period,0);}
    @Test void staleSnapshotDoesNotOfferSettingsForAnOldBusinessIssue(){var v=view(false,"fiscal_it1.ver","configuracion_fiscal.editar");var previous=service.consultar(period,0);when(service.consultar(any(),anyInt())).thenReturn(new Consulta(previous.snapshot(),true,previous.observados(),previous.hechos()));v.load();assertThat(buttons(v).map(b->b.getElement().getAttribute("aria-label"))).doesNotContain("Configurar datos fiscales");assertThat(v.getElement().getTextRecursively()).contains("La información fiscal cambió desde la última consulta");assertThat(button(v,"Preparar IT-1").isEnabled()).isFalse();}
    private static Stream<Component> all(Component c){return Stream.concat(Stream.of(c),c.getChildren().flatMap(FiscalIt1ViewTest::all));}
    private static Stream<AppActionButton> buttons(Component c){return all(c).filter(AppActionButton.class::isInstance).map(AppActionButton.class::cast);}
    private static AppActionButton button(Component c,String label){return buttons(c).filter(b->label.equals(b.getElement().getAttribute("aria-label"))).findFirst().orElseThrow();}
}
