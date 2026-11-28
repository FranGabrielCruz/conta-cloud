package com.citacloud.springboot.contacloud.app.services;
import com.citacloud.springboot.contacloud.app.dto.EcfDto.*;import com.citacloud.springboot.contacloud.app.repositories.EcfRepository;import com.citacloud.springboot.contacloud.app.security.TenantPrincipal;
import org.junit.jupiter.api.*;import org.springframework.beans.factory.ObjectProvider;import org.springframework.context.annotation.*;import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;import org.springframework.security.access.AccessDeniedException;import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;import org.springframework.security.core.context.SecurityContextHolder;
import java.time.LocalDate;import java.util.*;import static org.assertj.core.api.Assertions.*;import static org.mockito.Mockito.*;
class EcfSecurityTest {
 @Configuration @EnableMethodSecurity static class Config {
  @Bean EmpresaModuloService empresaModuloService(){var m=mock(EmpresaModuloService.class);when(m.habilitado("FISCAL")).thenReturn(true);return m;}
  @Bean EcfRepository repo(){return mock(EcfRepository.class);}
  @Bean EcfService service(EcfRepository r,ObjectProvider<EcfIntegracion> p){return new EcfService(r,p,mock(AuditoriaService.class));}
 }
 @AfterEach void limpiar(){SecurityContextHolder.clearContext();}
 @Test void cadaOperacionSensibleExigeSuPermisoEnBackend(){var p=new TenantPrincipal(UUID.randomUUID(),UUID.randomUUID(),UUID.randomUUID(),null,"TEST","Prueba","test","",true,true,Set.of(),Set.of());SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(p,null,p.getAuthorities()));try(var ctx=new AnnotationConfigApplicationContext(Config.class)){var s=ctx.getBean(EcfService.class);UUID id=UUID.randomUUID();assertThatThrownBy(()->s.disponibilidad()).isInstanceOf(AccessDeniedException.class);assertThatThrownBy(()->s.buscar(new Filtro(LocalDate.now(),LocalDate.now(),null,null,"",0,10))).isInstanceOf(AccessDeniedException.class);assertThatThrownBy(()->s.obtener(id)).isInstanceOf(AccessDeniedException.class);assertThatThrownBy(()->s.reintentar(id)).isInstanceOf(AccessDeniedException.class);assertThatThrownBy(()->s.xml(id)).isInstanceOf(AccessDeniedException.class);assertThatThrownBy(()->s.pdf(id)).isInstanceOf(AccessDeniedException.class);assertThatThrownBy(()->s.configurar(new Configuracion(false,"CERTIFICACION",null,null))).isInstanceOf(AccessDeniedException.class);verifyNoInteractions(ctx.getBean(EcfRepository.class));}}
}
