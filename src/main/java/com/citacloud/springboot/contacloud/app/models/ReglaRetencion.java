package com.citacloud.springboot.contacloud.app.models;
import jakarta.persistence.*;import java.util.UUID;import java.math.BigDecimal;import java.time.OffsetDateTime;
import com.citacloud.springboot.contacloud.app.models.TiposRetencion.*;
@Entity @Table(name="regla_retencion")
public class ReglaRetencion {
 @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
 @Column(name="tenant_id",nullable=false,updatable=false) private UUID tenantId;
 @Column(name="empresa_id",nullable=false,updatable=false) private UUID empresaId;
 @Column(nullable=false,length=30,updatable=false) private String codigo;
 @Column(nullable=false,length=150) private String nombre;
 @Enumerated(EnumType.STRING) @Column(nullable=false,length=20) private Tipo tipo;
 @Column(nullable=false,precision=9,scale=6) private BigDecimal tasa;
 @Enumerated(EnumType.STRING) @Column(nullable=false,length=30) private Base base;
 @Enumerated(EnumType.STRING) @Column(nullable=false,length=30) private Aplicacion aplicacion;
 @Enumerated(EnumType.STRING) @Column(nullable=false,length=20) private Direccion direccion;
 @Enumerated(EnumType.STRING) @Column(length=20) private Momento momento;
 @Enumerated(EnumType.STRING) @Column(name="politica_parcial",length=20) private PoliticaParcial politicaParcial;
 public Momento getMomento(){return momento;}public PoliticaParcial getPoliticaParcial(){return politicaParcial;}public void momento(Momento m,PoliticaParcial politica){momento=m;politicaParcial=politica;}
 @Column(length=2) private String conceptoIsr;
 public String getConceptoIsr(){return conceptoIsr;} public void conceptoIsr(String valor){conceptoIsr=valor;}
 @Column(length=1000) private String descripcion;
 @Column(nullable=false) private boolean activa;
 @Column(nullable=false) private boolean protegida;
 @Version @Column(nullable=false) private long version;
 @Column(name="creado_en",nullable=false,updatable=false) private OffsetDateTime creadoEn;
 @Column(name="creado_por",nullable=false,updatable=false) private UUID creadoPor;
 @Column(name="actualizado_en",nullable=false) private OffsetDateTime actualizadoEn;
 @Column(name="actualizado_por",nullable=false) private UUID actualizadoPor;
 protected ReglaRetencion(){}
 public ReglaRetencion(UUID t,UUID e,String c,UUID usuario){tenantId=t;empresaId=e;codigo=c;creadoPor=usuario;creadoEn=OffsetDateTime.now();}
 public void configurar(String n,Tipo t,BigDecimal r,Base b,Aplicacion a,Direccion d,String desc,boolean activa,UUID usuario){nombre=n;tipo=t;tasa=r;base=b;aplicacion=a;direccion=d;descripcion=desc;this.activa=activa;actualizadoPor=usuario;actualizadoEn=OffsetDateTime.now();}
 public void estado(boolean valor,UUID usuario){activa=valor;actualizadoPor=usuario;actualizadoEn=OffsetDateTime.now();}
 public UUID getId(){return id;}public UUID getTenantId(){return tenantId;}public UUID getEmpresaId(){return empresaId;}public String getCodigo(){return codigo;}public String getNombre(){return nombre;}public Tipo getTipo(){return tipo;}public BigDecimal getTasa(){return tasa;}public Base getBase(){return base;}public Aplicacion getAplicacion(){return aplicacion;}public Direccion getDireccion(){return direccion;}public String getDescripcion(){return descripcion;}public boolean isActiva(){return activa;}public boolean isProtegida(){return protegida;}public long getVersion(){return version;}
}
