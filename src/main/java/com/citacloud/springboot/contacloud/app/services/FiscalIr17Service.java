package com.citacloud.springboot.contacloud.app.services;

import com.citacloud.springboot.contacloud.app.dto.FiscalIr17Dto.*;
import com.citacloud.springboot.contacloud.app.repositories.*;
import com.citacloud.springboot.contacloud.app.security.TenantContext;
import com.citacloud.springboot.contacloud.app.errors.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.security.access.AccessDeniedException;
import java.time.YearMonth;
import java.util.*;

@Service
public class FiscalIr17Service {
    private final FiscalIr17Repository repository;
    private final EmpresaFiscalRepository company;
    private final EmpresaModuloService modules;
    private final AuditoriaService audit;
    private final FiscalIr17ContextResolver resolver = new FiscalIr17ContextResolver();
    public FiscalIr17Service(FiscalIr17Repository repository, EmpresaFiscalRepository company,
                            EmpresaModuloService modules, AuditoriaService audit) {
        this.repository=repository; this.company=company; this.modules=modules; this.audit=audit;
    }
    private void authorize(String permission) {
        var p=TenantContext.principalActual();
        if (!modules.habilitado("FISCAL") || !p.permisos().contains("fiscal_ir17."+permission) || !p.accesoTodasSucursales())
            throw new AccessDeniedException("No tienes acceso a esta consulta fiscal de toda la empresa.");
    }
    public static void period(YearMonth p) {
        if(p==null || p.getYear()<1900 || p.getYear()>9999) throw new ReglaNegocioException("Indica un período válido en formato MM/YYYY.");
    }
    private static void page(int p) { if(p<0 || p>1_000_000) throw new ReglaNegocioException("Página inválida."); }
    private static void size(int size) { if(!Set.of(10,25,50,100).contains(size)) throw new ReglaNegocioException("Tamaño de página inválido."); }
    private record Inputs(Contexto contexto, Object empresa, Object conciliacion) {}
    private Inputs inputs(YearMonth period) {
        var facts=company.facts(period);
        return new Inputs(resolver.resolver(period,facts,repository.signals(period)), facts, repository.reconciliationReferences(period));
    }
    private String revision(YearMonth period,Inputs input) {
        var p=TenantContext.principalActual();
        return CommandFingerprint.sha256(List.of(FiscalIr17ContextResolver.VERSION,p.tenantId(),p.empresaId(),period.toString(),input.contexto(),input.empresa(),input.conciliacion(),repository.sourceFingerprint(period)));
    }
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Contexto contexto(YearMonth period) { authorize("ver"); period(period); return inputs(period).contexto(); }

    /** Capture is a read model, not an IR-17 preparation or a validation of tax liability. */
    @Transactional(isolation=Isolation.REPEATABLE_READ)
    public Snapshot actualizar(YearMonth period) {
        authorize("ver"); period(period); repository.lock(period);
        var input=inputs(period); String revision=revision(period,input);
        var previous=repository.latest(period); var result=repository.capture(period,revision,input);
        if(previous.isEmpty() || !previous.get().id().equals(result.id())) {
            var p=TenantContext.principalActual();
            audit.registrar("IR17ObservedSnapshotCaptured","FiscalIR17",result.id(),"{\"period\":\""+period+"\",\"version\":"+result.version()+",\"tenantId\":\""+p.tenantId()+"\",\"traceId\":\""+TraceContext.currentOrCreate()+"\"}");
            org.slf4j.LoggerFactory.getLogger(getClass()).info("event=IR17ObservedSnapshotCaptured tenantId={} companyId={} period={} snapshotId={} traceId={}",p.tenantId(),p.empresaId(),period,result.id(),TraceContext.currentOrCreate());
        }
        return result;
    }
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Consulta consultar(YearMonth period,int page) {
        return consultar(period,page,10);
    }
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Consulta consultar(YearMonth period,int page,int size) {
        authorize("ver"); period(period); page(page); size(size);
        var snap=repository.latest(period).orElseThrow(()->new ReglaNegocioException(ErrorCode.FISCAL_IR17_SNAPSHOT_REQUIRED,"Actualiza la consulta para observar los hechos del período."));
        boolean stale=!snap.revision().equals(revision(period,inputs(period)));
        return new Consulta(snap,stale,repository.groups(snap.id()),repository.page(snap.id(),page,size),
            new Capacidades(true,TenantContext.principalActual().permisos().contains("fiscal_ir17.preview"),false,false));
    }
    @Transactional(readOnly=true)
    public Pagina<Snapshot> historial(YearMonth period,int page) { authorize("ver"); period(period); page(page); return repository.history(period,page); }
    @Transactional(readOnly=true)
    public Snapshot historico(UUID id) { authorize("ver"); return repository.get(id); }
    @Transactional
    public Hecho detalle(UUID snapshot,UUID id) {
        authorize("ver"); var result=repository.detail(snapshot,id);
        audit.registrar("IR17ObservedFactViewed","FiscalIR17",snapshot,"{\"traceId\":\""+TraceContext.currentOrCreate()+"\"}");
        return result;
    }
    @Transactional(readOnly=true)
    public Snapshot vistaPrevia(UUID id) { authorize("preview"); return repository.get(id); }
    @Transactional(readOnly=true)
    public Pagina<Hecho> hechosHistoricos(UUID id,int page) { authorize("ver"); page(page); return repository.page(id,page); }
    @Transactional(readOnly=true)
    public Pagina<Hecho> hechosHistoricos(UUID id,int page,int size) { authorize("ver"); page(page); size(size); return repository.page(id,page,size); }
    @Transactional(readOnly=true)
    public Snapshot validar(Solicitud request) { authorize("validar"); return notReleased(request); }
    @Transactional(readOnly=true)
    public Snapshot preparar(Solicitud request) { authorize("preparar"); return notReleased(request); }
    private Snapshot notReleased(Solicitud request) {
        if(request==null) throw new ReglaNegocioException("Identifica el período y la consulta fiscal.");
        period(request.periodo());
        // Specification §180: no OFV dossier, approved form matrix or reviewed profile exists.
        throw new ReglaNegocioException(ErrorCode.FISCAL_IR17_PROFILE_NOT_RELEASED,"El cálculo y la preparación interna de IR-17 no están liberados. Se requiere el expediente OFV, la matriz completa del perfil y la revisión del responsable fiscal.");
    }
}
