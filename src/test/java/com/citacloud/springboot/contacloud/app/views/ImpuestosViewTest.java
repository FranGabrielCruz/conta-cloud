package com.citacloud.springboot.contacloud.app.views;
import com.citacloud.springboot.contacloud.app.dto.ImpuestoFiscalDto;
import com.citacloud.springboot.contacloud.app.security.TenantPrincipal;
import com.citacloud.springboot.contacloud.app.services.*;
import com.citacloud.springboot.contacloud.app.views.components.*;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.*;
import org.junit.jupiter.api.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.*;import java.util.stream.Stream;import java.math.BigDecimal;
import static org.assertj.core.api.Assertions.*;import static org.mockito.Mockito.*;
class ImpuestosViewTest {
 @BeforeEach void preparar(){var p=new TenantPrincipal(UUID.randomUUID(),UUID.randomUUID(),"TEST","Prueba","test","",true,Set.of("impuestos.ver","impuestos.crear","impuestos.editar","comprobantes_fiscales.ver"));SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(p,null,p.getAuthorities()));}
 @AfterEach void limpiar(){SecurityContextHolder.clearContext();}
 @Test void gridSoloOfreceVerAunqueExistaPermisoEditar(){var vista=new ImpuestosView(mock(ImpuestoFiscalService.class),mock(EmpresaModuloService.class));var x=new ImpuestoFiscalDto(UUID.randomUUID(),"ITBIS",new BigDecimal("18"),"PERCENTAGE",null,true);Component accion=vista.accion(x);assertThat(accion).isInstanceOf(AppActionButton.class);assertThat(accion.getElement().getAttribute("aria-label")).isEqualTo("Ver impuesto");assertThat(componentes(accion).filter(AppActionButton.class::isInstance)).hasSize(1);assertThat(((AppActionButton)accion).getText()).isEmpty();assertThat(accion.getClassNames()).contains("cc-action-grid");}
 @Test void configuracionNoMantienePestanaDeImpuestos(){var m=mock(EmpresaModuloService.class);when(m.habilitado(anyString())).thenReturn(true);var v=new ConfiguracionFiscalView(mock(ComprobanteFiscalService.class),m);assertThat(componentes(v).filter(Tab.class::isInstance).map(c->c.getElement().getTextRecursively())).containsExactly("Comprobantes fiscales");assertThat(v.getElement().getTextRecursively()).doesNotContain("Administra los impuestos");}
 @Test void nuevaUbicacionConservaBotonNuevoYPaginacion(){var vista=new ImpuestosView(mock(ImpuestoFiscalService.class),mock(EmpresaModuloService.class));assertThat(ImpuestosView.class.getAnnotation(Route.class).value()).isEqualTo("fiscal/impuestos");var nuevo=componentes(vista).filter(AppActionButton.class::isInstance).map(AppActionButton.class::cast).findFirst().orElseThrow();assertThat(nuevo.getElement().getAttribute("aria-label")).isEqualTo("Nuevo impuesto");assertThat(nuevo.getText()).isEmpty();assertThat(nuevo.getClassNames()).contains("cc-action-main");assertThat(componentes(vista).filter(TextField.class::isInstance).map(TextField.class::cast).map(TextField::getPlaceholder)).contains("Nombre o código...");var paginacion=componentes(vista).filter(AppPagination.class::isInstance).map(AppPagination.class::cast).findFirst().orElseThrow();assertThat(paginacion.currentRequest().size()).isEqualTo(10);}
 @Test void urlAntiguaSoloRedirige(){var event=mock(BeforeEnterEvent.class);new ImpuestosLegacyView().beforeEnter(event);verify(event).forwardTo(ImpuestosView.class);}
 private static Stream<Component> componentes(Component c){return Stream.concat(Stream.of(c),c.getChildren().flatMap(ImpuestosViewTest::componentes));}
}
