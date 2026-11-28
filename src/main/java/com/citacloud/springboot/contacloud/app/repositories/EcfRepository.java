package com.citacloud.springboot.contacloud.app.repositories;

import com.citacloud.springboot.contacloud.app.dto.EcfDto.*;
import com.citacloud.springboot.contacloud.app.models.EstadoEcf.*;
import com.citacloud.springboot.contacloud.app.services.RecursoNoEncontradoException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.data.domain.*;
import java.sql.*;import java.time.*;import java.util.*;

@Repository
public class EcfRepository {
 private final JdbcTemplate jdbc;
 public EcfRepository(JdbcTemplate jdbc){this.jdbc=jdbc;}
 public Configuracion configuracion(UUID tenant,UUID empresa){return jdbc.query("SELECT habilitada,ambiente,rnc,secreto_ref FROM configuracion_ecf WHERE tenant_id=? AND empresa_id=?",rs->rs.next()?new Configuracion(rs.getBoolean(1),rs.getString(2),rs.getString(3),rs.getString(4)):new Configuracion(false,"CERTIFICACION",null,null),tenant,empresa);}
 public void configurar(UUID t,UUID e,Configuracion c){jdbc.update("INSERT INTO configuracion_ecf(tenant_id,empresa_id,habilitada,ambiente,rnc,secreto_ref) VALUES(?,?,?,?,?,?) ON CONFLICT(tenant_id,empresa_id) DO UPDATE SET habilitada=excluded.habilitada,ambiente=excluded.ambiente,rnc=excluded.rnc,secreto_ref=excluded.secreto_ref,actualizado_en=current_timestamp",t,e,c.habilitada(),c.ambiente(),c.rnc(),c.secretoRef());}
 public List<Tipo> tipos(UUID t,UUID e){return jdbc.query("SELECT DISTINCT prefijo FROM tipos_comprobantes_fiscales WHERE tenant_id=? AND empresa_id=? AND activo AND prefijo IN ('E31','E32','E33','E34','E41','E43','E44','E45','E46','E47') ORDER BY prefijo",(r,i)->Tipo.valueOf(r.getString(1)),t,e);}
 public Page<Resumen> buscar(UUID tenant,UUID empresa,String ambiente,Filtro f){
  String where=" FROM comprobante_electronico WHERE tenant_id=? AND empresa_id=? AND ambiente=? AND fecha BETWEEN ? AND ?";
  List<Object> args=new ArrayList<>(List.of(tenant,empresa,ambiente,f.desde(),f.hasta()));
  if(f.tipo()!=null){where+=" AND fiscal_type=?";args.add(f.tipo().name());}if(f.estado()!=null){where+=" AND dgii_status=?";args.add(f.estado().name());}
  if(f.buscar()!=null&&!f.buscar().isBlank()){where+=" AND (lower(coalesce(encf,'')||' '||source_number||' '||receptor||' '||coalesce(receptor_identificacion,'')||' '||coalesce(track_id,'')) LIKE ?)";args.add("%"+f.buscar().trim().toLowerCase(Locale.ROOT)+"%");}
  long total=jdbc.queryForObject("SELECT count(*)"+where,Long.class,args.toArray());args.add(f.tamano());args.add((long)f.pagina()*f.tamano());
  return new PageImpl<>(jdbc.query("SELECT id,encf,fecha,source_number,receptor,receptor_identificacion,currency_code,total,processing_status,dgii_status"+where+" ORDER BY fecha DESC,creado_en DESC,id LIMIT ? OFFSET ?",(r,i)->resumen(r),args.toArray()),PageRequest.of(f.pagina(),f.tamano()),total);
 }
 private static Resumen resumen(ResultSet r)throws SQLException{return new Resumen(r.getObject("id",UUID.class),r.getString("encf"),r.getObject("fecha",LocalDate.class),r.getString("source_number"),r.getString("receptor"),r.getString("receptor_identificacion"),r.getString("currency_code"),r.getBigDecimal("total"),Proceso.valueOf(r.getString("processing_status")),r.getString("dgii_status")==null?null:Dgii.valueOf(r.getString("dgii_status")));}
 public Detalle obtener(UUID t,UUID e,UUID id,String ambiente,boolean bloquear){
  Set<String> artifacts=new HashSet<>(jdbc.queryForList("SELECT tipo FROM ecf_artefacto WHERE tenant_id=? AND empresa_id=? AND documento_id=?",String.class,t,e,id));
  List<Traza> trazas=jdbc.query("SELECT evento,mensaje,fecha,trace_id FROM ecf_traza WHERE tenant_id=? AND empresa_id=? AND documento_id=? ORDER BY fecha,id",(r,i)->new Traza(r.getString(1),r.getString(2),r.getObject(3,OffsetDateTime.class),r.getString(4)),t,e,id);
  return jdbc.query("SELECT * FROM comprobante_electronico WHERE tenant_id=? AND empresa_id=? AND id=? AND ambiente=?"+(bloquear?" FOR UPDATE":""),r->{if(!r.next())throw new RecursoNoEncontradoException("Comprobante electrónico no encontrado.");var resumen=resumen(r);return new Detalle(resumen,Tipo.valueOf(r.getString("fiscal_type")),r.getString("ambiente"),r.getString("source_module"),r.getString("source_type"),r.getObject("source_id",UUID.class),r.getBigDecimal("subtotal"),r.getBigDecimal("impuesto"),r.getString("receptor_tipo"),r.getString("track_id"),fecha(r,"generated_at"),fecha(r,"signed_at"),fecha(r,"sent_at"),fecha(r,"checked_at"),fecha(r,"responded_at"),r.getString("response_code"),r.getString("response_message"),r.getInt("attempt_count"),fecha(r,"last_attempt_at"),fecha(r,"next_retry_at"),r.getString("last_error_code"),r.getBoolean("retryable"),r.getString("acuse_estado"),fecha(r,"acuse_fecha"),r.getString("comercial_estado"),fecha(r,"comercial_fecha"),artifacts,trazas);},t,e,id,ambiente);
 }
 private static OffsetDateTime fecha(ResultSet r,String c)throws SQLException{return r.getObject(c,OffsetDateTime.class);}
 public byte[] artefacto(UUID t,UUID e,UUID id,String tipo){return jdbc.query("SELECT contenido FROM ecf_artefacto WHERE tenant_id=? AND empresa_id=? AND documento_id=? AND tipo=?",r->{if(!r.next())throw new RecursoNoEncontradoException("El documento electrónico todavía no está disponible.");return r.getBytes(1);},t,e,id,tipo);}
 public void traza(UUID t,UUID e,UUID id,String evento,String mensaje,String trace){jdbc.update("INSERT INTO ecf_traza(tenant_id,empresa_id,documento_id,evento,mensaje,trace_id) VALUES(?,?,?,?,?,?)",t,e,id,evento,mensaje,trace);}
 public boolean reintentar(UUID t,UUID e,UUID id){return jdbc.update("INSERT INTO ecf_outbox(documento_id,tenant_id,empresa_id,modo) SELECT id,tenant_id,empresa_id,CASE WHEN track_id IS NOT NULL OR send_started_at IS NOT NULL THEN 'CONSULTAR' ELSE 'EMITIR' END FROM comprobante_electronico WHERE tenant_id=? AND empresa_id=? AND id=? ON CONFLICT(documento_id) DO UPDATE SET disponible_en=current_timestamp WHERE ecf_outbox.lease_id IS NULL OR ecf_outbox.lease_hasta<current_timestamp",t,e,id)>0;}
 public void registrarOrigen(UUID t,UUID e,UUID usuario,String origen,UUID id,String ambiente,String trace){
  // SQL identifiers are selected exclusively by this backend whitelist.
  String select;
  if("FACTURA".equals(origen))select="SELECT f.id,f.internal_number,f.invoice_date,f.currency_code,f.subtotal,f.tax_total,f.total,f.customer_name,f.customer_identification,CASE WHEN nullif(trim(f.customer_identification),'') IS NULL THEN 'E32' ELSE 'E31' END,jsonb_build_object('cabecera',to_jsonb(f),'lineas',(SELECT jsonb_agg(to_jsonb(l) ORDER BY l.line_order) FROM sales_invoice_line l WHERE l.tenant_id=f.tenant_id AND l.empresa_id=f.empresa_id AND l.sales_invoice_id=f.id)) FROM sales_invoice f WHERE f.tenant_id=? AND f.empresa_id=? AND f.id=? AND f.status='CONFIRMED'";
  else if(Set.of("NOTA_CREDITO","NOTA_DEBITO").contains(origen)){
   boolean credito="NOTA_CREDITO".equals(origen);String tabla=credito?"sales_credit_note":"sales_debit_note",numero=credito?"credit_note_number":"debit_note_number";
   select="SELECT n.id,n."+numero+",n.issue_date,f.currency_code,(n.document_snapshot::jsonb->>'subtotal')::numeric,(n.document_snapshot::jsonb->>'impuesto')::numeric,n.amount,f.customer_name,f.customer_identification,'"+(credito?"E34":"E33")+"',n.document_snapshot::jsonb FROM "+tabla+" n JOIN sales_invoice f ON f.tenant_id=n.tenant_id AND f.empresa_id=n.empresa_id AND f.id=n.sales_invoice_id WHERE n.tenant_id=? AND n.empresa_id=? AND n.id=? AND n.status='CONFIRMED' AND n.document_snapshot IS NOT NULL";
  }else throw new IllegalArgumentException("Origen e-CF no soportado");
  jdbc.query(select,r->{while(r.next()){
   UUID documento=UUID.randomUUID();
   int creado=jdbc.update("INSERT INTO comprobante_electronico(id,tenant_id,empresa_id,ambiente,source_module,source_type,source_id,source_number,fecha,currency_code,subtotal,impuesto,total,receptor,receptor_identificacion,fiscal_type,snapshot,creado_por,trace_id) VALUES(?,?,?,?,'VENTAS',?,?,?,?,?,?,?,?,?,?,?,CAST(? AS jsonb),?,?) ON CONFLICT(tenant_id,empresa_id,ambiente,source_type,source_id) DO NOTHING",documento,t,e,ambiente,origen,id,r.getString(2),r.getObject(3,LocalDate.class),r.getString(4),r.getBigDecimal(5),r.getBigDecimal(6),r.getBigDecimal(7),r.getString(8),r.getString(9),r.getString(10),r.getString(11),usuario,trace);
   if(creado>0){jdbc.update("INSERT INTO ecf_outbox(documento_id,tenant_id,empresa_id) VALUES(?,?,?)",documento,t,e);traza(t,e,documento,"ECFQueued","Documento operativo confirmado; emisión electrónica pendiente.",trace);}
  }return null;},t,e,id);
 }
}


