package com.citacloud.springboot.contacloud.app.services;
import com.citacloud.springboot.contacloud.app.dto.EcfDto.*;
import com.citacloud.springboot.contacloud.app.models.EstadoEcf;
import com.citacloud.springboot.contacloud.app.models.EstadoEcf.*;
import com.citacloud.springboot.contacloud.app.repositories.EcfRepository;
import com.citacloud.springboot.contacloud.app.security.TenantPrincipal;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Page;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import java.time.*;import java.util.*;
import static org.assertj.core.api.Assertions.*;import static org.mockito.Mockito.*;
class EcfServiceTest {
 final UUID t=UUID.randomUUID(),e=UUID.randomUUID();final EcfRepository repo=mock(EcfRepository.class);final ObjectProvider<EcfIntegracion> provider=mock(ObjectProvider.class);final EcfService service=new EcfService(repo,provider,mock(AuditoriaService.class));
 @BeforeEach void preparar(){var p=new TenantPrincipal(UUID.randomUUID(),t,e,null,"TEST","Prueba","test","",true,true,Set.of(),Set.of("fiscal_ecf.ver"));SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(p,null,p.getAuthorities()));when(repo.configuracion(t,e)).thenReturn(new Configuracion(false,"CERTIFICACION",null,null));when(repo.tipos(t,e)).thenReturn(List.of());}
 @AfterEach void limpiar(){SecurityContextHolder.clearContext();}
 @Test void sinProveedorNoInventaConfiguracionNiEstados(){assertThat(service.disponibilidad().configurada()).isFalse();assertThat(service.disponibilidad().mensaje()).contains("aún no está configurada");assertThatThrownBy(()->service.configurar(new Configuracion(true,"PRODUCCION","123456789","EMPRESA_TEST"))).isInstanceOf(ReglaNegocioException.class);verify(repo,never()).configurar(any(),any(),any());}
 @Test void numeroElectronicoTieneDiezDigitosYSoloTiposCentralizados(){assertThat(Tipo.E31.numero(1)).isEqualTo("E310000000001");assertThat(Tipo.E34.numero(9999999999L)).isEqualTo("E349999999999");assertThatThrownBy(()->Tipo.E31.numero(10000000000L)).isInstanceOf(IllegalArgumentException.class);assertThatThrownBy(()->Tipo.E32.numero(0)).isInstanceOf(IllegalArgumentException.class);assertThat(Tipo.values()).hasSize(10);}
 @Test void aceptadoCondicionalYRechazadoNuncaPermitenReenvio(){for(var dgii:List.of(Dgii.ACCEPTED,Dgii.CONDITIONALLY_ACCEPTED,Dgii.REJECTED))assertThat(EstadoEcf.reintentable(Proceso.TECHNICAL_ERROR,dgii,true)).isFalse();assertThat(EstadoEcf.reintentable(Proceso.TECHNICAL_ERROR,null,true)).isTrue();assertThat(EstadoEcf.reintentable(Proceso.TECHNICAL_ERROR,null,false)).isFalse();assertThat(EstadoEcf.reintentable(Proceso.SENDING,Dgii.PROCESSING,true)).isFalse();}
 @Test void fechasYTamanoSonValidadosEnBackend(){var hoy=LocalDate.now();assertThatThrownBy(()->EcfService.validar(new Filtro(hoy.plusDays(1),hoy,null,null,"",0,10))).isInstanceOf(ReglaNegocioException.class);assertThatThrownBy(()->EcfService.validar(new Filtro(hoy,hoy,null,null,"",0,10000))).isInstanceOf(ReglaNegocioException.class);assertThatThrownBy(()->EcfService.validar(new Filtro(null,hoy,null,null,"",0,10))).isInstanceOf(ReglaNegocioException.class);}
 @Test void contextoYAmbienteProcedenDelBackend(){var hoy=LocalDate.now();var f=new Filtro(hoy,hoy,null,null,"E31",0,10);when(repo.buscar(t,e,"CERTIFICACION",f)).thenReturn(Page.empty());service.buscar(f);verify(repo).buscar(t,e,"CERTIFICACION",f);}
 @Test void xmlYPdfReautorizanIdAntesDeLeerArtefactos(){UUID id=UUID.randomUUID();when(repo.obtener(t,e,id,"CERTIFICACION",false)).thenThrow(new RecursoNoEncontradoException("No encontrado"));assertThatThrownBy(()->service.xml(id)).isInstanceOf(RecursoNoEncontradoException.class);assertThatThrownBy(()->service.pdf(id)).isInstanceOf(RecursoNoEncontradoException.class);verify(repo,never()).artefacto(any(),any(),any(),any());}
 @Test void configuracionNoAdmiteRutasNiSecretosComoReferencia(){assertThatThrownBy(()->service.configurar(new Configuracion(false,"CERTIFICACION","123456789","C:/certificado.p12"))).isInstanceOf(ReglaNegocioException.class);assertThatThrownBy(()->service.configurar(new Configuracion(false,"DESCONOCIDO",null,null))).isInstanceOf(ReglaNegocioException.class);}
}
