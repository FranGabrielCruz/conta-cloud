package com.citacloud.springboot.contacloud.app.controllers;
import com.citacloud.springboot.contacloud.app.dto.Fiscal608Dto.*;
import com.citacloud.springboot.contacloud.app.services.AnulacionFiscalService;
import org.springframework.web.bind.annotation.*;
import jakarta.validation.Valid;
import java.util.*;
import java.time.LocalDate;
@RestController @RequestMapping("/api/fiscal/documents")
public class AnulacionFiscalController {
 private final AnulacionFiscalService service;public AnulacionFiscalController(AnulacionFiscalService s){service=s;}
 @GetMapping("/{id}/cancellation-eligibility") public com.citacloud.springboot.contacloud.app.dto.Fiscal608ContextoDto.Plan evaluar(@PathVariable UUID id,@RequestParam LocalDate date,@RequestParam(required=false)String reason){return service.evaluar(id,date,reason);}
 @GetMapping("/{id}/cancellation-reasons") public List<Motivo> motivos(@PathVariable UUID id,@RequestParam LocalDate date){return service.motivos(id,date);}
 @PostMapping("/{id}/cancel") public Map<String,UUID> anular(@PathVariable UUID id,@Valid @RequestBody Anular solicitud){return Map.of("id",service.anular(id,solicitud));}
}
