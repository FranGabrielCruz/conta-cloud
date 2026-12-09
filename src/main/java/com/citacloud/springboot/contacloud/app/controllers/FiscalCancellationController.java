package com.citacloud.springboot.contacloud.app.controllers;
import com.citacloud.springboot.contacloud.app.dto.Fiscal608Dto.Anular;
import com.citacloud.springboot.contacloud.app.dto.Fiscal608ContextoDto.Plan;
import com.citacloud.springboot.contacloud.app.services.*;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;import java.util.*;
@RestController @RequestMapping("/api/fiscal/cancellations")
public class FiscalCancellationController {
 private final AnulacionFiscalService service;
 public FiscalCancellationController(AnulacionFiscalService service){this.service=service;}
 public record Evaluar(UUID sourceId,String sourceType,LocalDate date,String reason){}
 public record Confirmar(UUID sourceId,String sourceType,Anular request,Long expectedRevision){}
 @PostMapping("/evaluate") public Plan evaluar(@RequestBody Evaluar input){if(input==null||input.sourceId()==null)throw new ReglaNegocioException("Identifica el origen fiscal.");if("ECF".equals(input.sourceType()))return service.evaluarEcf(input.sourceId());if(!"FISCAL_DOCUMENT".equals(input.sourceType()))throw new ReglaNegocioException("Tipo de origen no soportado.");return service.evaluar(input.sourceId(),input.date(),input.reason());}
 @PostMapping public Map<String,UUID> confirmar(@RequestBody Confirmar input){if(input==null||input.sourceId()==null||input.expectedRevision()==null||input.request()==null||!"FISCAL_DOCUMENT".equals(input.sourceType()))throw new ReglaNegocioException("Identifica el comprobante, su plan y la solicitud. Las operaciones e-CF se resuelven en su módulo de origen.");return Map.of("id",service.confirmar(input.sourceId(),input.request(),input.expectedRevision()));}
}
