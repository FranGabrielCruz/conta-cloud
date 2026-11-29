package com.citacloud.springboot.contacloud.app.controllers;
import com.citacloud.springboot.contacloud.app.dto.Fiscal609Dto.*;
import com.citacloud.springboot.contacloud.app.services.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.*;
import java.time.*;
import java.util.*;
@RestController @RequestMapping("/api/fiscal/609")
public class Fiscal609Controller {
 private static final MediaType TXT=new MediaType("text","plain",java.nio.charset.StandardCharsets.ISO_8859_1);
 private final Fiscal609Service service;public Fiscal609Controller(Fiscal609Service s){service=s;}
 private static YearMonth periodo(String p){try{return YearMonth.parse(p);}catch(RuntimeException e){throw new ReglaNegocioException("Indica el período en formato AAAA-MM.");}}
 @GetMapping public Consulta consultar(@RequestParam String period,@RequestParam(required=false)String country,@RequestParam(required=false)String serviceType,@RequestParam(defaultValue="")String search,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="10")int pageSize){return service.consultar(new Filtro(periodo(period),country,serviceType,search,page,pageSize));}
 @GetMapping("/summary") public Resumen resumen(@RequestParam String period){return service.consultar(new Filtro(periodo(period),null,null,"",0,10)).resumen();}
 @GetMapping("/{id}") public Registro detalle(@PathVariable UUID id,@RequestParam String period){return service.detalle(periodo(period),id);}
 @GetMapping("/incidents") public Incidencias incidencias(@RequestParam String period,@RequestParam(defaultValue="0")int page){return service.incidencias(periodo(period),page);}
 @GetMapping("/preview") public ResponseEntity<byte[]> preview(@RequestParam String period){return ResponseEntity.ok().contentType(TXT).header(HttpHeaders.CACHE_CONTROL,"no-store").header("X-Content-Type-Options","nosniff").body(service.previsualizar(periodo(period)).contenido());}
 @PostMapping("/validate") public Consulta validar(@RequestBody Generar solicitud){if(solicitud==null)throw new ReglaNegocioException("Selecciona un período.");return service.validar(solicitud.periodo());}
 @PostMapping("/generate") public Generacion generar(@RequestBody Generar solicitud){return service.generar(solicitud);}
 @GetMapping("/history") public List<Generacion> historial(@RequestParam String period,@RequestParam(defaultValue="0")int page){return service.historial(periodo(period),page);}
 @GetMapping("/history/{id}/download") public ResponseEntity<byte[]> descargar(@PathVariable UUID id){var a=service.descargar(id);return ResponseEntity.ok().contentType(TXT).header(HttpHeaders.CACHE_CONTROL,"no-store").header("X-Content-Type-Options","nosniff").header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=\""+a.nombre()+"\"").body(a.contenido());}
}
