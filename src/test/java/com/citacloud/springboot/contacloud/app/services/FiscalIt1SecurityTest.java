package com.citacloud.springboot.contacloud.app.services;

import com.citacloud.springboot.contacloud.app.dto.FiscalIt1Dto.*;
import com.citacloud.springboot.contacloud.app.repositories.*;
import com.citacloud.springboot.contacloud.app.security.*;
import org.junit.jupiter.api.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.access.AccessDeniedException;
import java.time.*;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class FiscalIt1SecurityTest {
    FiscalIt1Repository repo=mock(FiscalIt1Repository.class);EmpresaFiscalRepository facts=mock(EmpresaFiscalRepository.class);
    EmpresaModuloService modules=mock(EmpresaModuloService.class);AuditoriaService audit=mock(AuditoriaService.class);
    FiscalIt1Service service=new FiscalIt1Service(repo,facts,modules,audit);
    void login(boolean all,String... permissions){var p=new TenantPrincipal(UUID.randomUUID(),UUID.randomUUID(),UUID.randomUUID(),null,"TEST","Tester","test","",true,all,Set.of(),Set.of(permissions));SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(p,null,p.getAuthorities()));when(modules.habilitado("FISCAL")).thenReturn(true);}
    @AfterEach void clear(){SecurityContextHolder.clearContext();}
    @Test void unrelatedFiscalReportDoesNotGrantIT1Read(){login(true,"fiscal_607.ver");assertThatThrownBy(()->service.contexto(YearMonth.of(2026,12))).isInstanceOf(AccessDeniedException.class);verifyNoInteractions(repo,facts);}
    @Test void viewDoesNotGrantPreviewValidationOrPreparation(){login(true,"fiscal_it1.ver");assertThatThrownBy(()->service.vistaPrevia(UUID.randomUUID())).isInstanceOf(AccessDeniedException.class);assertThatThrownBy(()->service.validar(null)).isInstanceOf(AccessDeniedException.class);assertThatThrownBy(()->service.preparar(null)).isInstanceOf(AccessDeniedException.class);verifyNoInteractions(repo,facts);}
    @Test void branchRestrictedUserCannotReadFullCompany(){login(false,"fiscal_it1.ver");assertThatThrownBy(()->service.actualizar(YearMonth.of(2026,12))).isInstanceOf(AccessDeniedException.class);verifyNoInteractions(repo,facts);}
    @Test void disabledModuleBlocksOtherwiseAuthorizedUser(){login(true,"fiscal_it1.ver");when(modules.habilitado("FISCAL")).thenReturn(false);assertThatThrownBy(()->service.historial(YearMonth.of(2026,12),0)).isInstanceOf(AccessDeniedException.class);verifyNoInteractions(repo,facts);}
    @Test void directBackendPrepareStaysBlockedEvenWithPermission(){login(true,"fiscal_it1.preparar");var request=new Solicitud(YearMonth.of(2026,12),UUID.randomUUID(),"r",UUID.randomUUID());assertThatThrownBy(()->service.preparar(request)).isInstanceOf(ReglaNegocioException.class).hasMessageContaining("no están liberados");verifyNoInteractions(repo,facts,audit);}
    @Test void validationCannotClaimAnApprovedProfile(){login(true,"fiscal_it1.validar");assertThatThrownBy(()->service.validar(new Solicitud(YearMonth.of(2026,12),UUID.randomUUID(),"r",UUID.randomUUID()))).isInstanceOf(ReglaNegocioException.class).hasMessageContaining("expediente OFV");verifyNoInteractions(repo,facts,audit);}
    @Test void invalidPeriodAndPageAreRejectedBeforeQueries(){login(true,"fiscal_it1.ver");assertThatThrownBy(()->service.contexto(null)).isInstanceOf(ReglaNegocioException.class);assertThatThrownBy(()->service.historial(YearMonth.of(2026,12),-1)).isInstanceOf(ReglaNegocioException.class);assertThatThrownBy(()->FiscalIt1Service.period(YearMonth.of(10000,1))).isInstanceOf(ReglaNegocioException.class);verifyNoInteractions(repo,facts);}
}
