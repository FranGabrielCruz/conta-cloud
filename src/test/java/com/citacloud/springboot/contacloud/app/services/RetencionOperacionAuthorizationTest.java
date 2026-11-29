package com.citacloud.springboot.contacloud.app.services;
import com.citacloud.springboot.contacloud.app.dto.RetencionOperacionDto.*;
import com.citacloud.springboot.contacloud.app.models.TiposRetencion.Operacion;
import com.citacloud.springboot.contacloud.app.repositories.*;
import com.citacloud.springboot.contacloud.app.mappers.RetencionMapper;
import com.citacloud.springboot.contacloud.app.security.TenantPrincipal;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class RetencionOperacionAuthorizationTest {
 @Configuration @EnableMethodSecurity static class Config {
  @Bean EmpresaModuloService empresaModuloService(){var m=mock(EmpresaModuloService.class);when(m.habilitado(anyString())).thenReturn(true);return m;}
  @Bean JdbcTemplate jdbc(){return mock(JdbcTemplate.class);}
  @Bean RetencionOperacionService service(JdbcTemplate j,EmpresaModuloService m){return new RetencionOperacionService(j,mock(ReglaRetencionRepository.class),new RetencionMapper(),mock(AccountsPayableRepository.class),mock(PurchaseInvoiceRepository.class),mock(jakarta.persistence.EntityManager.class),mock(AccountingPostingService.class),mock(AuditoriaService.class),m);}
 }
 @AfterEach void limpiar(){SecurityContextHolder.clearContext();}
 @Test void sinPermisosNoLeeSeleccionaCalculaNiQuitaRetenciones(){
  var p=new TenantPrincipal(UUID.randomUUID(),UUID.randomUUID(),"TEST","Test","test","",true,Set.of());SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(p,null,p.getAuthorities()));
  try(var c=new AnnotationConfigApplicationContext(Config.class)){var s=c.getBean(RetencionOperacionService.class);clearInvocations(c.getBean(JdbcTemplate.class));var id=UUID.randomUUID();
   assertThatThrownBy(()->s.aplicables(Operacion.PAGO,id,0,"")).isInstanceOf(AccessDeniedException.class);
   assertThatThrownBy(()->s.seleccionar(new Elegir(Operacion.PAGO,id,id,id,0))).isInstanceOf(AccessDeniedException.class);
   assertThatThrownBy(()->s.calcularSeleccion(new Elegir(Operacion.PAGO,id,id,id,0))).isInstanceOf(AccessDeniedException.class);
   assertThatThrownBy(()->s.quitar(id)).isInstanceOf(AccessDeniedException.class);
   assertThatThrownBy(()->s.propuestas(Operacion.PAGO,id)).isInstanceOf(AccessDeniedException.class);
   assertThatThrownBy(()->s.historicas(Operacion.PAGO,id)).isInstanceOf(AccessDeniedException.class);
   verifyNoInteractions(c.getBean(JdbcTemplate.class));
  }
 }
}
