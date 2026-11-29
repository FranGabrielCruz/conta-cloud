package com.citacloud.springboot.contacloud.app.controllers;
import com.citacloud.springboot.contacloud.app.dto.Fiscal606Dto.*;
import com.citacloud.springboot.contacloud.app.services.Fiscal606Service;
import java.time.YearMonth;import java.util.*;
import org.springframework.web.bind.annotation.*;import org.springframework.http.*;
@RestController @RequestMapping("/api/fiscal/606")
public class Fiscal606Controller {
 private static YearMonth periodo(String valor){try{return YearMonth.parse(valor);}catch(RuntimeException ex){throw new com.citacloud.springboot.contacloud.app.services.ReglaNegocioException("Indica un período válido en formato AAAA-MM.");}}
 private final Fiscal606Service service;public Fiscal606Controller(Fiscal606Service service){this.service=service;}
 @GetMapping public Consulta consultar(@RequestParam String period,@RequestParam(required=false)Estado status,@RequestParam(required=false)UUID supplierId,@RequestParam(defaultValue="")String search,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="10")int pageSize){return service.consultar(new Filtro(periodo(period),status,supplierId,search,page,pageSize));}
 @GetMapping("/summary") public Resumen resumen(@RequestParam String period){return service.consultar(new Filtro(periodo(period),null,null,"",0,10)).resumen();}
 @GetMapping("/{id}") public Registro detalle(@PathVariable UUID id,@RequestParam String period){return service.detalle(periodo(period),id);}
 @PostMapping("/validate") public Consulta validar(@RequestBody Generar solicitud){return service.validar(solicitud.periodo());}
 @PostMapping("/generate") public Generacion generar(@RequestBody Generar solicitud){return service.generar(solicitud);}
 @GetMapping("/incidents") public PaginaIncidencias incidencias(@RequestParam String period,@RequestParam(defaultValue="0")int page){return service.incidencias(periodo(period),page);}
 @GetMapping("/history") public List<Generacion> historial(@RequestParam String period,@RequestParam(defaultValue="0")int page){return service.historial(periodo(period),page);}
 @GetMapping("/history/{id}/download") public ResponseEntity<byte[]> descargar(@PathVariable UUID id){var a=service.descargar(id);return ResponseEntity.ok().contentType(MediaType.TEXT_PLAIN).header(HttpHeaders.CACHE_CONTROL,"no-store").header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=\""+a.nombre()+"\"").body(a.contenido());}
}
