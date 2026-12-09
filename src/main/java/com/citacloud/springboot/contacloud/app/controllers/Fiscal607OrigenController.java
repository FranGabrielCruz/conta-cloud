package com.citacloud.springboot.contacloud.app.controllers;
import com.citacloud.springboot.contacloud.app.dto.Fiscal607Dto.DocumentKind;
import com.citacloud.springboot.contacloud.app.services.Fiscal607OrigenService;
import org.springframework.web.bind.annotation.*;import java.util.UUID;
@RestController @RequestMapping("/api/ventas/clasificacion-fiscal")
public class Fiscal607OrigenController {
 private final Fiscal607OrigenService service;public Fiscal607OrigenController(Fiscal607OrigenService s){service=s;}
 @GetMapping("/{kind}/{id}") public Fiscal607OrigenService.Classification get(@PathVariable DocumentKind kind,@PathVariable UUID id){return service.obtener(kind,id);}
 @PostMapping("/{kind}/{id}") public Fiscal607OrigenService.Classification update(@PathVariable DocumentKind kind,@PathVariable UUID id,@RequestBody Fiscal607OrigenService.Change input){return service.actualizar(kind,id,input);}
}
