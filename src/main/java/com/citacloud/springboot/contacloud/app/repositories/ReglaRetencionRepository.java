package com.citacloud.springboot.contacloud.app.repositories;
import com.citacloud.springboot.contacloud.app.models.ReglaRetencion;import com.citacloud.springboot.contacloud.app.models.TiposRetencion.*;
import org.springframework.data.jpa.repository.*;import org.springframework.data.repository.query.Param;import org.springframework.data.domain.*;import jakarta.persistence.LockModeType;import java.util.*;
public interface ReglaRetencionRepository extends JpaRepository<ReglaRetencion,UUID> {
 @Query("select r from ReglaRetencion r where r.tenantId=:t and r.empresaId=:e and r.activa=true and r.direccion=:direccion and r.momento in :momentos and r.politicaParcial is not null and r.aplicacion in :aplicaciones and (:q='' or lower(r.nombre) like lower(concat('%',:q,'%')) or lower(r.codigo) like lower(concat('%',:q,'%'))) order by r.nombre,r.id")
 List<ReglaRetencion> operativas(@Param("t")UUID tenant,@Param("e")UUID empresa,@Param("direccion")Direccion direccion,@Param("momentos")Set<Momento> momentos,@Param("aplicaciones")Set<Aplicacion> aplicaciones,@Param("q")String buscar,Pageable pagina);
 Optional<ReglaRetencion> findByIdAndTenantIdAndEmpresaId(UUID id,UUID tenant,UUID empresa);
 @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select r from ReglaRetencion r where r.id=:id and r.tenantId=:t and r.empresaId=:e") Optional<ReglaRetencion> bloquear(@Param("id")UUID id,@Param("t")UUID t,@Param("e")UUID e);
 @Query("select r from ReglaRetencion r where r.tenantId=:t and r.empresaId=:e and (:tipo is null or r.tipo=:tipo) and (:aplicacion is null or r.aplicacion=:aplicacion) and (:activa is null or r.activa=:activa) and (:q='' or lower(r.nombre) like lower(concat('%',:q,'%')) or lower(r.codigo) like lower(concat('%',:q,'%'))) order by r.nombre,r.id") Page<ReglaRetencion> buscar(@Param("t")UUID t,@Param("e")UUID e,@Param("tipo")Tipo tipo,@Param("aplicacion")Aplicacion aplicacion,@Param("activa")Boolean activa,@Param("q")String q,Pageable pageable);
}
