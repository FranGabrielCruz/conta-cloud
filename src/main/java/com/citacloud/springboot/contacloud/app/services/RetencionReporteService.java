package com.citacloud.springboot.contacloud.app.services;
import com.citacloud.springboot.contacloud.app.dto.RetencionReporteDto.*;
import com.citacloud.springboot.contacloud.app.repositories.RetencionReporteRepository;
import com.citacloud.springboot.contacloud.app.security.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.YearMonth;

@Service
public class RetencionReporteService {
 private final RetencionReporteRepository hechos;private final EmpresaModuloService modulos;
 public RetencionReporteService(RetencionReporteRepository hechos,EmpresaModuloService modulos){this.hechos=hechos;this.modulos=modulos;}
 @Transactional(readOnly=true)
 public Page<Hecho> consultar(Destino destino,YearMonth periodo,int pagina){
  if(destino==null||periodo==null||pagina<0)throw new ReglaNegocioException("Indica el reporte, período y página.");
  String permiso=switch(destino){case FORMATO_607->"fiscal_607.ver";case IR17->"fiscal_ir17.ver";case IT1->"fiscal_it1.ver";};
  var p=TenantContext.principalActual();if(!modulos.habilitado("FISCAL")||!p.permisos().contains(permiso))throw new AccessDeniedException("No tienes permiso para consultar este reporte fiscal.");
  return hechos.consultar(p,destino,periodo,pagina);
 }
}
