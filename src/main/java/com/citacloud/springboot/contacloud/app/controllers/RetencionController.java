package com.citacloud.springboot.contacloud.app.controllers;
import com.citacloud.springboot.contacloud.app.dto.RetencionDto.*;import com.citacloud.springboot.contacloud.app.models.TiposRetencion.*;import com.citacloud.springboot.contacloud.app.services.RetencionService;
import org.springframework.web.bind.annotation.*;import org.springframework.data.domain.Page;import java.util.UUID;
@RestController @RequestMapping("/api/fiscal/retentions")
public class RetencionController {
 private final RetencionService service;public RetencionController(RetencionService s){service=s;}
 @GetMapping public Page<Regla> buscar(@RequestParam(required=false)Tipo type,@RequestParam(required=false)Aplicacion application,@RequestParam(required=false)Boolean status,@RequestParam(defaultValue="")String search,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="10")int pageSize){return service.buscar(new Filtro(type,application,status,search,page,pageSize));}
 @GetMapping("/{id}") public Regla obtener(@PathVariable UUID id){return service.obtener(id);}
 @PostMapping public Regla crear(@RequestBody Entrada entrada){return service.crear(entrada);}
 @PutMapping("/{id}") public Regla editar(@PathVariable UUID id,@RequestBody Entrada entrada){return service.actualizar(id,entrada);}
 @PostMapping("/{id}/deactivate") public Regla desactivar(@PathVariable UUID id,@jakarta.validation.Valid @RequestBody Estado estado){return service.estado(id,estado.version(),false);}
 @PostMapping("/{id}/activate") public Regla activar(@PathVariable UUID id,@jakarta.validation.Valid @RequestBody Estado estado){return service.estado(id,estado.version(),true);}
}
