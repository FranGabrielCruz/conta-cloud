package com.citacloud.springboot.contacloud.app.services;
import com.citacloud.springboot.contacloud.app.dto.*;
import com.citacloud.springboot.contacloud.app.models.*;
import com.citacloud.springboot.contacloud.app.mappers.SecuenciaFiscalMapper;
import com.citacloud.springboot.contacloud.app.repositories.*;
import com.citacloud.springboot.contacloud.app.security.TenantPrincipal;
import org.junit.jupiter.api.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.data.domain.*;
import java.util.*;
import java.time.LocalDate;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class NcfAdminTest {
    final UUID tenant=UUID.randomUUID(),empresa=UUID.randomUUID(),tipo=UUID.randomUUID(),id=UUID.randomUUID();
    final SecuenciaFiscalRepository repo=mock(SecuenciaFiscalRepository.class);
    final TipoComprobanteFiscalRepository tipos=mock(TipoComprobanteFiscalRepository.class);
    final SecuenciaFiscalMapper mapper=new SecuenciaFiscalMapper();
    final SecuenciaFiscalAdminService service=new SecuenciaFiscalAdminService(repo,tipos,mapper,mock(AuditoriaService.class));
    @BeforeEach void login(){var p=new TenantPrincipal(UUID.randomUUID(),tenant,empresa,null,"TEST","Prueba","test","",true,true,Set.of(),Set.of("secuencias.ver"));SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(p,null,p.getAuthorities()));}
    @AfterEach void logout(){SecurityContextHolder.clearContext();}
    @Test void calculaSiguienteDisponibilidadYAgotamientoSinCambiarContadores(){var s=secuencia();s.setNumeroActual(124);var dto=mapper.toDto(s,null);assertThat(dto.siguiente()).isEqualTo(125);assertThat(dto.disponibles()).isEqualTo(876);assertThat(s.getNumeroActual()).isEqualTo(124);s.setNumeroActual(1000);assertThat(mapper.toDto(s,null).estado()).isEqualTo("Agotada");assertThat(s.disponibles()).isZero();}
    @Test void alertaCentralizadaYVencimiento(){var s=secuencia();s.setNumeroActual(980);assertThat(mapper.toDto(s,null).proximaAgotarse()).isTrue();s.setVencimiento(LocalDate.now().minusDays(1));assertThat(s.vencida()).isTrue();assertThat(mapper.toDto(s,null).estado()).isEqualTo("Vencida");assertThat(mapper.toDto(s,null).proximaAgotarse()).isFalse();s.setVencimiento(LocalDate.now());assertThat(s.vencida()).isFalse();}
    @Test void protegeComprobanteEInicialDeRangosConsumidos(){var s=secuencia();s.setNumeroActual(124);when(repo.bloquear(id,tenant,empresa)).thenReturn(Optional.of(s));assertThatThrownBy(()->service.actualizar(id,new SecuenciaFiscalInput(UUID.randomUUID(),1,1000L))).hasMessageContaining("comprobante");assertThatThrownBy(()->service.actualizar(id,new SecuenciaFiscalInput(tipo,2,1000L))).hasMessageContaining("inicial");assertThat(s.getNumeroActual()).isEqualTo(124);}
    @Test void consultaIdAjenoNoDevuelveDatos(){when(repo.findByIdAndTenantIdAndEmpresaId(id,tenant,empresa)).thenReturn(Optional.empty());assertThatThrownBy(()->service.obtener(id)).isInstanceOf(RecursoNoEncontradoException.class);verify(repo).findByIdAndTenantIdAndEmpresaId(id,tenant,empresa);}
    @Test void busquedaPaginadaMantieneTenantYCompany(){when(repo.buscarEstado(eq(tenant),eq(empresa),eq("B01"),eq("Agotada"),any(),any())).thenReturn(Page.empty());when(tipos.findAllByIdInAndTenantIdAndEmpresaId(any(),eq(tenant),eq(empresa))).thenReturn(List.of());service.buscarEstado(" B01 ","Agotada",0,10);verify(repo).buscarEstado(eq(tenant),eq(empresa),eq("B01"),eq("Agotada"),any(),argThat(p->p.getPageSize()==10));}
    @Test void noReactivaRangoAgotadoNiVencido(){var s=secuencia();when(repo.bloquear(id,tenant,empresa)).thenReturn(Optional.of(s));s.setNumeroActual(1000);assertThatThrownBy(()->service.cambiarEstado(id,true)).hasMessageContaining("agotada");s.setNumeroActual(50);s.setVencimiento(LocalDate.now().minusDays(1));assertThatThrownBy(()->service.cambiarEstado(id,true)).hasMessageContaining("vencida");}
    @Test void vencidaConservaEstadoActivoRealYPermiteDesactivarParaRenovarRango(){var s=secuencia();s.setVencimiento(LocalDate.now().minusDays(1));when(repo.bloquear(id,tenant,empresa)).thenReturn(Optional.of(s));assertThat(mapper.toDto(s,null).activo()).isTrue();assertThat(mapper.toDto(s,null).estado()).isEqualTo("Vencida");service.cambiarEstado(id,false);assertThat(s.isActivo()).isFalse();assertThat(mapper.toDto(s,null).activo()).isFalse();}
    private SecuenciaFiscal secuencia(){return new SecuenciaFiscal(tenant,empresa,tipo,"TEST",1,1000L);}
}
