package com.citacloud.springboot.contacloud.app.services;
import com.citacloud.springboot.contacloud.app.repositories.EcfRepository;
import com.citacloud.springboot.contacloud.app.security.TenantContext;
import com.citacloud.springboot.contacloud.app.errors.TraceContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.util.UUID;
/** Participa de la transacción operativa. Ninguna llamada externa ocurre antes del COMMIT. */
@Service
public class EcfOrigenService {
 private final EcfRepository repo;
 public EcfOrigenService(EcfRepository repo){this.repo=repo;}
 @Transactional(propagation=Propagation.MANDATORY)
 public void registrar(String tipo,UUID id){var p=TenantContext.principalActual();var c=repo.configuracion(p.tenantId(),p.empresaId());if(c.habilitada())repo.registrarOrigen(p.tenantId(),p.empresaId(),p.usuarioId(),tipo,id,c.ambiente(),TraceContext.currentOrCreate());}
}
