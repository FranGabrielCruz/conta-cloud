package com.citacloud.springboot.contacloud.app.controllers;
import com.citacloud.springboot.contacloud.app.dto.RetencionReporteDto.*;
import com.citacloud.springboot.contacloud.app.services.*;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.*;
import java.time.YearMonth;
@RestController @RequestMapping("/api/fiscal/retentions/reports")
public class RetencionReporteController {
 private final RetencionReporteService service;public RetencionReporteController(RetencionReporteService service){this.service=service;}
 @GetMapping("/{destino}") public Page<Hecho> consultar(@PathVariable Destino destino,@RequestParam String period,@RequestParam(defaultValue="0")int page){
  YearMonth mes;try{mes=YearMonth.parse(period);}catch(java.time.DateTimeException ex){throw new ReglaNegocioException("Indica el período en formato AAAA-MM.");}return service.consultar(destino,mes,page);
 }
}
