package com.citacloud.springboot.contacloud.app.services;
import com.citacloud.springboot.contacloud.app.dto.ConfiguracionFiscalDto.*;
import com.citacloud.springboot.contacloud.app.dto.Fiscal607ContextDto.*;
import com.citacloud.springboot.contacloud.app.repositories.EmpresaFiscalRepository;
import com.citacloud.springboot.contacloud.app.security.TenantPrincipal;
import org.junit.jupiter.api.*;import org.springframework.context.annotation.*;import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.access.AccessDeniedException;import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.jdbc.core.JdbcTemplate;import java.time.*;import java.util.*;
import static org.assertj.core.api.Assertions.*;import static org.mockito.Mockito.*;
class ConfiguracionFiscalServiceTest {
 @Configuration @EnableMethodSecurity static class Config {
  @Bean EmpresaModuloService empresaModuloService(){var m=mock(EmpresaModuloService.class);when(m.habilitado(anyString())).thenReturn(true);return m;}
  @Bean JdbcTemplate jdbc(){return mock(JdbcTemplate.class);}
  @Bean EmpresaFiscalRepository repository(){return mock(EmpresaFiscalRepository.class);}
  @Bean ConfiguracionFiscalService service(JdbcTemplate jdbc,EmpresaFiscalRepository repo){return new ConfiguracionFiscalService(jdbc,repo,mock(AuditoriaService.class));}
 }
 @AfterEach void clear(){SecurityContextHolder.clearContext();}
 void login(String... permissions){var p=new TenantPrincipal(UUID.randomUUID(),UUID.randomUUID(),"TEST","TEST","test","",true,Set.of(permissions));SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(p,null,p.getAuthorities()));}
 Guardar request(boolean electronic,LocalDate date){return new Guardar("101-11111-1","version",new CompanyFactInput(LocalDate.of(2026,1,1),"GENERAL",electronic,date,"1","Referencia válida"));}
 @Test void validBusinessFactsDoNotContainReportVersions(){assertThatCode(()->ConfiguracionFiscalService.validar(request(false,null))).doesNotThrowAnyException();assertThatCode(()->ConfiguracionFiscalService.validar(request(true,LocalDate.of(2026,7,15)))).doesNotThrowAnyException();}
 @Test void electronicStartIsRequiredOnlyForElectronicIssuer(){assertThatThrownBy(()->ConfiguracionFiscalService.validar(request(true,null))).isInstanceOf(ReglaNegocioException.class).hasMessageContaining("fecha efectiva");assertThatThrownBy(()->ConfiguracionFiscalService.validar(request(false,LocalDate.of(2026,7,15)))).isInstanceOf(ReglaNegocioException.class).hasMessageContaining("coherente");}
 @Test void missingIdentityOrVersionIsRejected(){assertThatThrownBy(()->ConfiguracionFiscalService.validar(new Guardar("invalid","version",request(false,null).situacion()))).isInstanceOf(ReglaNegocioException.class);assertThatThrownBy(()->ConfiguracionFiscalService.validar(new Guardar("101111111",null,request(false,null).situacion()))).isInstanceOf(ReglaNegocioException.class);}
 @Test void reportViewPermissionsNeverGrantConfigurationAccess(){login("fiscal_607.ver","fiscal_608.ver");try(var c=new AnnotationConfigApplicationContext(Config.class)){var service=c.getBean(ConfiguracionFiscalService.class);assertThatThrownBy(service::obtener).isInstanceOf(AccessDeniedException.class);assertThatThrownBy(()->service.guardar(request(false,null))).isInstanceOf(AccessDeniedException.class);verifyNoInteractions(c.getBean(EmpresaFiscalRepository.class));}}
 @Test void configurationViewDoesNotGrantEdit(){login("configuracion_fiscal.ver");try(var c=new AnnotationConfigApplicationContext(Config.class)){assertThatThrownBy(()->c.getBean(ConfiguracionFiscalService.class).guardar(request(false,null))).isInstanceOf(AccessDeniedException.class);verifyNoInteractions(c.getBean(EmpresaFiscalRepository.class));}}
 @Test void disabledConfigurationModuleIsReauthorized(){login("configuracion_fiscal.editar");try(var c=new AnnotationConfigApplicationContext(Config.class)){when(c.getBean(EmpresaModuloService.class).habilitado("CONFIGURACION")).thenReturn(false);assertThatThrownBy(()->c.getBean(ConfiguracionFiscalService.class).guardar(request(false,null))).isInstanceOf(AccessDeniedException.class);}}
 @Test void editConflictIsASafe409(){var result=com.citacloud.springboot.contacloud.app.errors.ErrorClassifier.classify(new ReglaNegocioException(com.citacloud.springboot.contacloud.app.errors.ErrorCode.FISCAL_CONFIGURATION_CONFLICT,"Recarga los datos."));assertThat(result.status()).isEqualTo(org.springframework.http.HttpStatus.CONFLICT);assertThat(result.code()).isEqualTo(com.citacloud.springboot.contacloud.app.errors.ErrorCode.FISCAL_CONFIGURATION_CONFLICT);}
}
