package com.citacloud.springboot.contacloud.app.services;

import com.citacloud.springboot.contacloud.app.security.TenantContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;

@Service
public class SecuenciaService {
    @org.springframework.beans.factory.annotation.Autowired private ComprobanteFiscalRegistroService registro;
    private static final org.slf4j.Logger LOG=org.slf4j.LoggerFactory.getLogger(SecuenciaService.class);
    private final JdbcTemplate jdbc;
    private final AuditoriaService auditoria;
    public SecuenciaService(JdbcTemplate jdbc, AuditoriaService auditoria) { this.jdbc = jdbc; this.auditoria = auditoria; }

    @Transactional @PreAuthorize("@empresaModuloService.habilitado('SECUENCIAS') and hasAnyAuthority('secuencias.editar','SECUENCIA_EDITAR')")
    public String siguiente(UUID secuenciaId) {
        UUID tenantId = TenantContext.requerirTenantId();
        UUID empresaId = TenantContext.requerirEmpresaId();
        var datos = jdbc.query("SELECT s.valor_actual,s.longitud,c.prefijo,s.numero_final,s.fecha_vencimiento,s.activo,c.activo FROM secuencias s " +
                "JOIN tipos_comprobantes_fiscales c ON c.id=s.tipo_comprobante_id AND c.tenant_id=s.tenant_id AND c.empresa_id=s.empresa_id " +
                "WHERE s.id=? AND s.tenant_id=? AND s.empresa_id=? FOR UPDATE OF s", rs -> {
            if (!rs.next()) throw new RecursoNoEncontradoException("Secuencia no encontrada");
            Long fin=rs.getObject(4,Long.class);
            return new DatosSecuencia(rs.getLong(1), rs.getInt(2), rs.getString(3),fin,rs.getObject(5,java.time.LocalDate.class),rs.getBoolean(6),rs.getBoolean(7));
        }, secuenciaId, tenantId, empresaId);
        if(datos.numeroFinal()!=null&&datos.valorActual()>=datos.numeroFinal())throw new ReglaNegocioException("La secuencia NCF se encuentra agotada. Registra una nueva secuencia para continuar utilizando este tipo de comprobante.");
        if(datos.vencimiento()!=null&&datos.vencimiento().isBefore(java.time.LocalDate.now()))throw new ReglaNegocioException("La secuencia NCF está vencida.");
        if(!datos.activo()||!datos.comprobanteActivo())throw new ReglaNegocioException("La secuencia NCF o su comprobante está inactivo.");
        long siguiente = Math.addExact(datos.valorActual(), 1);
        boolean agotada=datos.numeroFinal()!=null&&siguiente>=datos.numeroFinal();
        jdbc.update("UPDATE secuencias SET valor_actual=?,activo=?,actualizado_en=CURRENT_TIMESTAMP WHERE id=? AND tenant_id=? AND empresa_id=?",
            siguiente,!agotada,secuenciaId,tenantId,empresaId);
        String trace=com.citacloud.springboot.contacloud.app.errors.TraceContext.currentOrCreate();
        String detalle="{\"tenantId\":\""+tenantId+"\",\"traceId\":\""+trace+"\",\"oldNumber\":"+datos.valorActual()+",\"newNumber\":"+siguiente+"}";
        auditoria.registrar("GENERAR_NUMERO", "Secuencia", secuenciaId, detalle);
        if(agotada)auditoria.registrar("FISCAL_SEQUENCE_EXHAUSTED","Secuencia",secuenciaId,detalle);
        LOG.info("event=FiscalNumberAssigned tenantId={} companyId={} sequenceId={} number={} traceId={}",tenantId,empresaId,secuenciaId,siguiente,trace);
        String ncf=datos.prefijo() + String.format(java.util.Locale.ROOT,"%0" + datos.longitud() + "d", siguiente);if(registro!=null)registro.conservarNumero(secuenciaId,ncf);return ncf;
    }
    private record DatosSecuencia(long valorActual, int longitud, String prefijo,Long numeroFinal,java.time.LocalDate vencimiento,boolean activo,boolean comprobanteActivo) {}
}
