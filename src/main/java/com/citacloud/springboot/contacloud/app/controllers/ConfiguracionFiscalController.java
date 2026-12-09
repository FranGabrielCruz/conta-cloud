package com.citacloud.springboot.contacloud.app.controllers;
import com.citacloud.springboot.contacloud.app.dto.ConfiguracionFiscalDto.*;
import com.citacloud.springboot.contacloud.app.services.ConfiguracionFiscalService;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/configuration/fiscal")
public class ConfiguracionFiscalController {
 private final ConfiguracionFiscalService service;public ConfiguracionFiscalController(ConfiguracionFiscalService service){this.service=service;}
 @GetMapping public Estado obtener(){return service.obtener();}
 @PutMapping public Estado guardar(@RequestBody Guardar request){return service.guardar(request);}
 @GetMapping("/history") public java.util.List<com.citacloud.springboot.contacloud.app.dto.Fiscal607ContextDto.CompanyFact> historial(){return service.obtener().historial();}
}
