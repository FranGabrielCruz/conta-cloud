package com.citacloud.springboot.contacloud.app.services;
import com.citacloud.springboot.contacloud.app.dto.ImpuestoFiscalInput;
import com.citacloud.springboot.contacloud.app.repositories.ImpuestoRepository;
import com.citacloud.springboot.contacloud.app.mappers.ImpuestoMapper;
import com.citacloud.springboot.contacloud.app.security.TenantPrincipal;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.data.domain.Page;
import java.util.*;import java.math.BigDecimal;
import static org.assertj.core.api.Assertions.*;import static org.mockito.Mockito.*;
class ImpuestoFiscalAuthorizationTest {
 @Configuration @EnableMethodSecurity static class Config {
  @Bean EmpresaModuloService empresaModuloService(){var m=mock(EmpresaModuloService.class);when(m.habilitado("IMPUESTOS")).thenReturn(true);return m;}
  @Bean ImpuestoRepository repo(){var r=mock(ImpuestoRepository.class);when(r.buscar(any(),any(),any(),any(),any())).thenReturn(Page.empty());return r;}
  @Bean ImpuestoFiscalService service(ImpuestoRepository r){return new ImpuestoFiscalService(r,mock(AuditoriaService.class),new ImpuestoMapper());}
 }
 @AfterEach void limpiar(){SecurityContextHolder.clearContext();}
 @Test void backendRechazaOperacionesSinPermiso(){auth(Set.of());try(var c=new AnnotationConfigApplicationContext(Config.class)){var s=c.getBean(ImpuestoFiscalService.class);UUID id=UUID.randomUUID();var in=new ImpuestoFiscalInput("Prueba",BigDecimal.TEN,null);assertThatThrownBy(()->s.buscar("",null,0,10)).isInstanceOf(AccessDeniedException.class);assertThatThrownBy(()->s.obtener(id)).isInstanceOf(AccessDeniedException.class);assertThatThrownBy(()->s.crear(in)).isInstanceOf(AccessDeniedException.class);assertThatThrownBy(()->s.actualizar(id,in)).isInstanceOf(AccessDeniedException.class);assertThatThrownBy(()->s.desactivar(id,0)).isInstanceOf(AccessDeniedException.class);assertThatThrownBy(()->s.reactivar(id,0)).isInstanceOf(AccessDeniedException.class);verifyNoInteractions(c.getBean(ImpuestoRepository.class));}}
 @Test void permisoHistoricoSoloPermiteConsulta(){auth(Set.of("IMPUESTO_VER"));try(var c=new AnnotationConfigApplicationContext(Config.class)){var s=c.getBean(ImpuestoFiscalService.class);assertThat(s.buscar("",null,0,10)).isEmpty();assertThatThrownBy(()->s.crear(new ImpuestoFiscalInput("Prueba",BigDecimal.TEN,null))).isInstanceOf(AccessDeniedException.class);}}
 private void auth(Set<String> permisos){var p=new TenantPrincipal(UUID.randomUUID(),UUID.randomUUID(),"TEST","Prueba","test","",true,permisos);SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(p,null,p.getAuthorities()));}
}
