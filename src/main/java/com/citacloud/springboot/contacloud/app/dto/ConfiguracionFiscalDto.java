package com.citacloud.springboot.contacloud.app.dto;
import com.citacloud.springboot.contacloud.app.dto.Fiscal607ContextDto.*;
import java.util.*;
public final class ConfiguracionFiscalDto {
 private ConfiguracionFiscalDto(){}
 public record Estado(String identificacionFiscal,String version,List<CompanyFact> historial){}
 public record Guardar(String identificacionFiscal,String expectedVersion,CompanyFactInput situacion){}
}
