package com.citacloud.springboot.contacloud.app.views;
import com.citacloud.springboot.contacloud.app.services.*;
import com.citacloud.springboot.contacloud.app.security.TenantPrincipal;
import com.citacloud.springboot.contacloud.app.views.components.*;
import com.vaadin.flow.component.Component;
import org.junit.jupiter.api.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.*;import java.util.stream.Stream;
import static org.assertj.core.api.Assertions.*;import static org.mockito.Mockito.*;
class Fiscal609ViewTest {
 @AfterEach void limpiar(){SecurityContextHolder.clearContext();}
 @Test void consultaNoEsCrudYGeneracionRespetaPermiso(){var p=new TenantPrincipal(UUID.randomUUID(),UUID.randomUUID(),"TEST","Test","test","",true,Set.of("fiscal_609.ver"));SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(p,null,p.getAuthorities()));var service=mock(Fiscal609Service.class);var view=new Fiscal609View(service,mock(EmpresaModuloService.class),mock(FiscalExteriorService.class));var acciones=componentes(view).filter(AppActionButton.class::isInstance).map(AppActionButton.class::cast).toList();assertThat(acciones).allMatch(a->a.getText().isEmpty());assertThat(acciones.stream().filter(Component::isVisible).map(a->a.getElement().getAttribute("aria-label"))).contains("Vista previa 609").doesNotContain("Nuevo","Editar","Anular","Generar 609");var grid=componentes(view).filter(AppGrid.class::isInstance).map(AppGrid.class::cast).findFirst().orElseThrow();assertThat(grid.getColumns()).hasSize(8);assertThat(grid.isAllRowsVisible()).isTrue();verifyNoInteractions(service);}
 private static Stream<Component> componentes(Component c){return Stream.concat(Stream.of(c),c.getChildren().flatMap(Fiscal609ViewTest::componentes));}
}
