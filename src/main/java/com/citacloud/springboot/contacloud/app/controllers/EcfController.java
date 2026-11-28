package com.citacloud.springboot.contacloud.app.controllers;
import com.citacloud.springboot.contacloud.app.dto.EcfDto.*;
import com.citacloud.springboot.contacloud.app.models.EstadoEcf.*;
import com.citacloud.springboot.contacloud.app.services.EcfService;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.*;
import org.springframework.data.domain.Page;
import java.time.LocalDate;import java.util.UUID;
@RestController @RequestMapping("/api/fiscal/ecf")
public class EcfController {
 private final EcfService service;public EcfController(EcfService service){this.service=service;}
 @GetMapping public Page<Resumen> buscar(@RequestParam LocalDate from,@RequestParam LocalDate to,@RequestParam(required=false) Tipo type,@RequestParam(required=false) Dgii dgiiStatus,@RequestParam(defaultValue="") String search,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="10")int pageSize){return service.buscar(new Filtro(from,to,type,dgiiStatus,search,page,pageSize));}
 @GetMapping("/availability") public Disponibilidad disponibilidad(){return service.disponibilidad();}
 @GetMapping("/configuration") public Configuracion configuracion(){return service.configuracion();}
 @PutMapping("/configuration") public Configuracion configurar(@RequestBody Configuracion entrada){return service.configurar(entrada);}
 @GetMapping("/{id}") public Detalle obtener(@PathVariable UUID id){return service.obtener(id);}
 @PostMapping("/{id}/retry") @ResponseStatus(HttpStatus.ACCEPTED) public void retry(@PathVariable UUID id){service.reintentar(id);}
 @GetMapping("/{id}/xml") public ResponseEntity<byte[]> xml(@PathVariable UUID id){return archivo(service.xml(id),"application/xml",id,"xml");}
 @GetMapping("/{id}/pdf") public ResponseEntity<byte[]> pdf(@PathVariable UUID id){return archivo(service.pdf(id),"application/pdf",id,"pdf");}
 private static ResponseEntity<byte[]> archivo(byte[] datos,String tipo,UUID id,String extension){return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL,"no-store").header("X-Content-Type-Options","nosniff").header(HttpHeaders.CONTENT_DISPOSITION,"inline; filename=\""+id+"."+extension+"\"").contentType(MediaType.parseMediaType(tipo)).body(datos);}
}
