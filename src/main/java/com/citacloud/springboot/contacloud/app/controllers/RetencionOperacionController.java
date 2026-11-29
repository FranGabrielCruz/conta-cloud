package com.citacloud.springboot.contacloud.app.controllers;
import com.citacloud.springboot.contacloud.app.dto.RetencionDto.Regla;
import com.citacloud.springboot.contacloud.app.dto.RetencionOperacionDto.*;
import com.citacloud.springboot.contacloud.app.models.TiposRetencion.Operacion;
import com.citacloud.springboot.contacloud.app.services.RetencionOperacionService;
import org.springframework.web.bind.annotation.*;import java.util.*;

@RestController @RequestMapping("/api/fiscal/retentions")
public class RetencionOperacionController {
 private final RetencionOperacionService service;public RetencionOperacionController(RetencionOperacionService service){this.service=service;}
 @GetMapping("/applicable") public List<Regla> aplicables(@RequestParam Operacion operationType,@RequestParam UUID documentId,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="")String search){return service.aplicables(operationType,documentId,page,search);}
 @PostMapping("/calculate") public Propuesta calcular(@RequestBody Elegir entrada){return service.calcularSeleccion(entrada);}
 /** Selecciona en borrador. El hecho fiscal se materializa solo al confirmar la operación. */
 @PostMapping("/apply") public Propuesta seleccionar(@RequestBody Elegir entrada){return service.seleccionar(entrada);}
 @GetMapping("/operations/{tipo}/{id}/selections") public List<Propuesta> propuestas(@PathVariable Operacion tipo,@PathVariable UUID id){return service.propuestas(tipo,id);}
 @DeleteMapping("/selections/{id}") public void quitar(@PathVariable UUID id){service.quitar(id);}
 @GetMapping("/operations/{tipo}/{id}/history") public List<Historica> historial(@PathVariable Operacion tipo,@PathVariable UUID id){return service.historicas(tipo,id);}
}
