package com.citacloud.springboot.contacloud.app.controllers;

import com.citacloud.springboot.contacloud.app.dto.FiscalIt1Dto.*;
import com.citacloud.springboot.contacloud.app.services.FiscalIt1Service;
import org.springframework.web.bind.annotation.*;
import java.time.YearMonth;
import java.util.UUID;

@RestController
@RequestMapping("/api/fiscal/it1")
public class FiscalIt1Controller {
    private final FiscalIt1Service service;
    public FiscalIt1Controller(FiscalIt1Service service) { this.service=service; }
    private static YearMonth parsePeriod(String value) { try { return YearMonth.parse(value); } catch (RuntimeException ex) { throw new com.citacloud.springboot.contacloud.app.services.ReglaNegocioException("Indica un período válido en formato YYYY-MM."); } }
    public record Periodo(YearMonth periodo) {}
    @GetMapping("/context") public Contexto context(@RequestParam String period) { return service.contexto(parsePeriod(period)); }
    @PostMapping("/snapshots") public Snapshot capture(@RequestBody Periodo request) { return service.actualizar(request==null?null:request.periodo()); }
    @GetMapping public Consulta read(@RequestParam String period,@RequestParam(defaultValue="0") int page) { return service.consultar(parsePeriod(period),page); }
    @GetMapping("/preview/{snapshot}") public Snapshot preview(@PathVariable UUID snapshot) { return service.vistaPrevia(snapshot); }
    @GetMapping("/history") public Pagina<Snapshot> history(@RequestParam String period,@RequestParam(defaultValue="0") int page) { return service.historial(parsePeriod(period),page); }
    @GetMapping("/history/{id}") public Snapshot historical(@PathVariable UUID id) { return service.historico(id); }
    @GetMapping("/history/{id}/facts") public Pagina<Hecho> facts(@PathVariable UUID id,@RequestParam(defaultValue="0") int page) { return service.hechosHistoricos(id,page); }
    @GetMapping("/history/{snapshot}/facts/{id}") public Hecho fact(@PathVariable UUID snapshot,@PathVariable UUID id) { return service.detalle(snapshot,id); }
    @PostMapping("/validate") public Snapshot validate(@RequestBody Solicitud request) { return service.validar(request); }
    @PostMapping("/prepare") public Snapshot prepare(@RequestBody Solicitud request) { return service.preparar(request); }
}
