package com.citacloud.springboot.contacloud.app.views;
import com.citacloud.springboot.contacloud.app.services.*;
import com.citacloud.springboot.contacloud.app.security.TenantPrincipal;
import com.citacloud.springboot.contacloud.app.views.components.*;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.router.Route;
import org.junit.jupiter.api.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.*;
import java.util.stream.Stream;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class NcfViewTest {
    @BeforeEach void preparar(){var p=new TenantPrincipal(UUID.randomUUID(),UUID.randomUUID(),"TEST","Test","test","",true,Set.of("impuestos.ver","comprobantes_fiscales.ver","secuencias.ver","secuencias.crear"));SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(p,null,p.getAuthorities()));}
    @AfterEach void limpiar(){SecurityContextHolder.clearContext();}
    @Test void configuracionFiscalSoloContieneImpuestosYComprobantes(){var m=mock(EmpresaModuloService.class);when(m.habilitado(anyString())).thenReturn(true);var view=new ConfiguracionFiscalView(mock(ImpuestoFiscalService.class),mock(ComprobanteFiscalService.class),m);assertThat(componentes(view).filter(Tab.class::isInstance).map(c->c.getElement().getTextRecursively())).containsExactly("Impuestos","Comprobantes fiscales");}
    @Test void ncfTieneRutaPropiaGridConDisponibilidadYNuevoIconOnly(){var view=new NcfView(mock(SecuenciaFiscalAdminService.class),mock(ComprobanteFiscalService.class),mock(EmpresaModuloService.class));assertThat(NcfView.class.getAnnotation(Route.class).value()).isEqualTo("fiscal/ncf");var nuevo=componentes(view).filter(AppActionButton.class::isInstance).map(AppActionButton.class::cast).findFirst().orElseThrow();assertThat(nuevo.getText()).isEmpty();assertThat(nuevo.getElement().getAttribute("aria-label")).isEqualTo("Nueva secuencia NCF");assertThat(nuevo.getClassNames()).contains("cc-action-main");var grid=componentes(view).filter(AppGrid.class::isInstance).map(AppGrid.class::cast).findFirst().orElseThrow();assertThat(grid.getColumns()).hasSize(7);assertThat(grid.isAllRowsVisible()).isTrue();}
    private static Stream<Component> componentes(Component c){return Stream.concat(Stream.of(c),c.getChildren().flatMap(NcfViewTest::componentes));}
}

