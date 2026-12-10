package com.citacloud.springboot.contacloud.app.controllers;

import com.citacloud.springboot.contacloud.app.services.*;
import org.junit.jupiter.api.Test;
import java.time.YearMonth;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.*;

class FiscalIt1ControllerTest {
    @Test void isoPeriodIsParsedWithoutClientCompanyContext(){var service=mock(FiscalIt1Service.class);var controller=new FiscalIt1Controller(service);controller.read("2026-12",0);verify(service).consultar(YearMonth.of(2026,12),0);}
    @Test void invalidPeriodIsRejectedBeforeQuery(){var service=mock(FiscalIt1Service.class);var controller=new FiscalIt1Controller(service);assertThatThrownBy(()->controller.context("12/2026")).isInstanceOf(ReglaNegocioException.class);assertThatThrownBy(()->controller.context("2026-13")).isInstanceOf(ReglaNegocioException.class);verifyNoInteractions(service);}
    @Test void nullCapturePayloadReachesBackendValidationInsteadOfThrowingNullPointer(){var service=mock(FiscalIt1Service.class);var controller=new FiscalIt1Controller(service);doThrow(new ReglaNegocioException("Indica un período válido.")).when(service).actualizar(null);assertThatThrownBy(()->controller.capture(null)).isInstanceOf(ReglaNegocioException.class);}
}
