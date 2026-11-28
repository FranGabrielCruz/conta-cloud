package com.citacloud.springboot.contacloud.app.views;
import com.citacloud.springboot.contacloud.app.services.*;import com.citacloud.springboot.contacloud.app.security.TenantPrincipal;import com.citacloud.springboot.contacloud.app.views.components.*;
import com.vaadin.flow.component.*;import com.vaadin.flow.component.datepicker.DatePicker;import com.vaadin.flow.component.textfield.TextField;
import org.junit.jupiter.api.*;import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;import org.springframework.security.core.context.SecurityContextHolder;
import java.util.*;import java.util.stream.Stream;import static org.assertj.core.api.Assertions.*;import static org.mockito.Mockito.*;
class EcfViewTest {
 @AfterEach void limpiar(){SecurityContextHolder.clearContext();}
 @Test void centroDeControlNoEsCrudYOfreceFiltrosDeFecha(){var p=new TenantPrincipal(UUID.randomUUID(),UUID.randomUUID(),"TEST","Test","test","",true,Set.of("fiscal_ecf.ver","fiscal_ecf.configurar"));SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(p,null,p.getAuthorities()));var vista=new EcfView(mock(EcfService.class),mock(EmpresaModuloService.class));assertThat(componentes(vista).filter(AppActionButton.class::isInstance).map(c->c.getElement().getAttribute("aria-label"))).doesNotContain("Nuevo e-CF","Nuevo registro");assertThat(componentes(vista).filter(DatePicker.class::isInstance)).hasSize(2);assertThat(componentes(vista).filter(TextField.class::isInstance).map(TextField.class::cast).map(TextField::getPlaceholder)).contains("e-NCF, cliente, RNC, documento, TrackID...");assertThat(componentes(vista).filter(AppGrid.class::isInstance)).hasSize(1);}
 private static Stream<Component> componentes(Component c){return Stream.concat(Stream.of(c),c.getChildren().flatMap(EcfViewTest::componentes));}
}
