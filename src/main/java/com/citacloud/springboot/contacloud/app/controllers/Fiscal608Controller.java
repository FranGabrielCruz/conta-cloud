package com.citacloud.springboot.contacloud.app.controllers;
import com.citacloud.springboot.contacloud.app.dto.Fiscal608Dto.*;
import com.citacloud.springboot.contacloud.app.services.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.*;
import java.time.*;
import java.util.*;
@RestController @RequestMapping("/api/fiscal/608")
public class Fiscal608Controller {
 private final Fiscal608Service service;public Fiscal608Controller(Fiscal608Service s){service=s;}
 private static YearMonth periodo(String p){try{return YearMonth.parse(p);}catch(RuntimeException e){throw new ReglaNegocioException("Indica el período en formato AAAA-MM.");}}
 @GetMapping public Consulta consultar(@RequestParam String period,@RequestParam(required=false)String cancellationReason,@RequestParam(required=false)UUID documentType,@RequestParam(defaultValue="")String search,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="10")int pageSize){return service.consultar(new Filtro(periodo(period),cancellationReason,documentType,search,page,pageSize));}
 @GetMapping("/applicability") public com.citacloud.springboot.contacloud.app.dto.Fiscal608ContextoDto.Contexto aplicabilidad(@RequestParam String period){return service.aplicabilidad(periodo(period));}
 @GetMapping("/excluded") public com.citacloud.springboot.contacloud.app.dto.Fiscal608ContextoDto.Pagina excluidos(@RequestParam String period,@RequestParam(defaultValue="0")int page){return service.clasificados(periodo(period),com.citacloud.springboot.contacloud.app.dto.Fiscal608ContextoDto.Clasificacion.EXCLUDED,page);}
 @GetMapping("/pending") public com.citacloud.springboot.contacloud.app.dto.Fiscal608ContextoDto.Pagina pendientes(@RequestParam String period,@RequestParam(defaultValue="0")int page){return service.clasificados(periodo(period),com.citacloud.springboot.contacloud.app.dto.Fiscal608ContextoDto.Clasificacion.REQUIRES_REVIEW,page);}
 @GetMapping("/issues") public Fiscal608Service.Problemas problemas(@RequestParam String period,@RequestParam(defaultValue="0")int page){return service.problemas(periodo(period),page);}
 @GetMapping("/summary") public Resumen resumen(@RequestParam String period){return service.consultar(new Filtro(periodo(period),null,null,"",0,10)).resumen();}
 @GetMapping("/{id}") public Registro detalle(@PathVariable UUID id,@RequestParam String period){return service.detalle(periodo(period),id);}
 @GetMapping("/incidents") public Incidencias incidencias(@RequestParam String period,@RequestParam(defaultValue="0")int page){return service.incidencias(periodo(period),page);}
 @GetMapping("/reasons") public List<Motivo> motivos(@RequestParam String period){return service.motivos(periodo(period));}
 @GetMapping("/document-types") public List<TipoComprobante> tipos(){return service.tipos();}
 @GetMapping("/preview") public com.citacloud.springboot.contacloud.app.dto.Fiscal608ContextoDto.Dataset preview(@RequestParam String period,@RequestParam long datasetVersion){return service.vistaPrevia(periodo(period),datasetVersion);}
 @GetMapping("/preview/txt") public ResponseEntity<byte[]> previewTxt(@RequestParam String period){return ResponseEntity.ok().contentType(MediaType.TEXT_PLAIN).header(HttpHeaders.CACHE_CONTROL,"no-store").body(service.previsualizar(periodo(period)).contenido());}
 @PostMapping("/validate") public Consulta validar(@RequestBody Generar solicitud){if(solicitud==null)throw new ReglaNegocioException("Selecciona un período.");return service.validar(solicitud.periodo());}
 @PostMapping("/generate") public Generacion generar(@RequestBody Generar solicitud){return service.generar(solicitud);}
 @GetMapping({"/history","/generations"}) public List<Generacion> historial(@RequestParam String period,@RequestParam(defaultValue="0")int page){return service.historial(periodo(period),page);}
 @GetMapping({"/history/{id}/download","/generations/{id}/download"}) public ResponseEntity<byte[]> descargar(@PathVariable UUID id){var a=service.descargar(id);return ResponseEntity.ok().contentType(MediaType.TEXT_PLAIN).header(HttpHeaders.CACHE_CONTROL,"no-store").header("X-Content-Type-Options","nosniff").header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=\""+a.nombre()+"\"").body(a.contenido());}
}
