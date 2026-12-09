package com.citacloud.springboot.contacloud.app.controllers;
import com.citacloud.springboot.contacloud.app.dto.Fiscal607Dto.*;
import com.citacloud.springboot.contacloud.app.services.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.*;
import java.time.YearMonth;
import java.util.*;

@RestController @RequestMapping("/api/fiscal/607")
public class Fiscal607Controller {
 private final Fiscal607Service service;public Fiscal607Controller(Fiscal607Service s){service=s;}
 private static YearMonth period(String s){try{return YearMonth.parse(s);}catch(RuntimeException e){throw new ReglaNegocioException("Indica el período en formato AAAA-MM.");}}
 @GetMapping public Consultation consultar(@RequestParam String period,@RequestParam(required=false)String documentType,@RequestParam(required=false)String incomeType,@RequestParam(defaultValue="")String search,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="10")int pageSize){return service.consultar(new Filter(period(period),documentType,incomeType,search,page,pageSize));}
 @GetMapping("/context") public com.citacloud.springboot.contacloud.app.dto.Fiscal607ContextDto.Context context(@RequestParam String period){return service.contexto(period(period));}
 @GetMapping("/applicability") public Applicability applicability(@RequestParam String period){return service.consultar(new Filter(period(period),null,null,"",0,10)).periodData().applicability();}
 @GetMapping("/summary") public FiscalSummary summary(@RequestParam String period){return service.consultar(new Filter(period(period),null,null,"",0,10)).periodData().summary();}
 @GetMapping("/consumer-summary") public ConsumerSummary consumerSummary(@RequestParam String period){return service.consultar(new Filter(period(period),null,null,"",0,10)).periodData().consumerSummary();}
 @GetMapping("/incidents") public IncidentPage incidents(@RequestParam String period,@RequestParam(defaultValue="0")int page){return service.incidencias(period(period),page);}
 @GetMapping("/{id}") public Occurrence detail(@PathVariable UUID id,@RequestParam String period){return service.detalle(period(period),id);}
 @PostMapping("/prepare") public Dataset prepare(@RequestBody Validate request){if(request==null)throw new ReglaNegocioException("Selecciona un período.");return service.preparar(request.period());}
 @PostMapping("/validate") public Dataset validate(@RequestBody Validate request){if(request==null)throw new ReglaNegocioException("Selecciona un período.");return service.validar(request.period());}
 @GetMapping("/preview") public Dataset preview(@RequestParam String period,@RequestParam long fiscalDatasetVersion){return service.preview(period(period),fiscalDatasetVersion);}
 @GetMapping("/preview/txt") public ResponseEntity<byte[]> previewTxt(@RequestParam String period,@RequestParam long fiscalDatasetVersion){return response(service.previewTxt(period(period),fiscalDatasetVersion),false);}
 @PostMapping("/generate") public Generation generate(@RequestBody Generate request){return service.generar(request);}
 @GetMapping({"/generations","/history"}) public List<Generation> history(@RequestParam String period,@RequestParam(defaultValue="0")int page){return service.historial(period(period),page);}
 @GetMapping("/generations/{id}/download") public ResponseEntity<byte[]> download(@PathVariable UUID id){return response(service.descargar(id),true);}
 @GetMapping("/policies") public List<Policy> policies(){return service.politicas();}
 @PostMapping("/policies") public UUID policy(@RequestBody PolicyInput request){return service.configurar(request);}
 @GetMapping("/tax-classification") public List<TaxMapping> taxes(){return service.impuestos();}
 @PostMapping("/tax-classification") public UUID tax(@RequestBody TaxMappingInput request){return service.clasificarImpuesto(request);}
 private static ResponseEntity<byte[]> response(File f,boolean download){var b=ResponseEntity.ok().contentType(new MediaType("text","plain",java.nio.charset.StandardCharsets.US_ASCII)).header(HttpHeaders.CACHE_CONTROL,"no-store").header("X-Content-Type-Options","nosniff");if(download)b.header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=\""+f.name()+"\"");return b.body(f.content());}
}
