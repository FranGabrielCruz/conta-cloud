package com.citacloud.springboot.contacloud.app.services;
import com.citacloud.springboot.contacloud.app.dto.SecuenciaFiscalInput;
import com.citacloud.springboot.contacloud.app.mappers.SecuenciaFiscalMapper;
import com.citacloud.springboot.contacloud.app.repositories.*;
import com.citacloud.springboot.contacloud.app.security.TenantPrincipal;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.*;

class NcfSecurityTest {
    @Configuration @EnableMethodSecurity static class Config {
        @Bean EmpresaModuloService empresaModuloService(){var m=mock(EmpresaModuloService.class);when(m.habilitado("SECUENCIAS")).thenReturn(true);return m;}
        @Bean SecuenciaFiscalRepository secuencias(){return mock(SecuenciaFiscalRepository.class);}
        @Bean TipoComprobanteFiscalRepository tipos(){return mock(TipoComprobanteFiscalRepository.class);}
        @Bean SecuenciaFiscalAdminService servicio(SecuenciaFiscalRepository r,TipoComprobanteFiscalRepository t){return new SecuenciaFiscalAdminService(r,t,new SecuenciaFiscalMapper(),mock(AuditoriaService.class));}
    }
    @AfterEach void limpiar(){SecurityContextHolder.clearContext();}
    @Test void sinPermisosBackendNiegaCadaOperacion(){
        var p=new TenantPrincipal(UUID.randomUUID(),UUID.randomUUID(),UUID.randomUUID(),null,"TEST","Prueba","test","",true,true,Set.of(),Set.of());SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(p,null,p.getAuthorities()));
        try(var context=new AnnotationConfigApplicationContext(Config.class)){
            var s=context.getBean(SecuenciaFiscalAdminService.class);UUID id=UUID.randomUUID();var in=new SecuenciaFiscalInput(id,1,100L);
            assertThatThrownBy(()->s.buscarEstado("","Todos",0,10)).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(()->s.obtener(id)).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(()->s.crear(in)).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(()->s.actualizar(id,in)).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(()->s.cambiarEstado(id,false)).isInstanceOf(AccessDeniedException.class);
            verifyNoInteractions(context.getBean(SecuenciaFiscalRepository.class));
        }
    }
}
