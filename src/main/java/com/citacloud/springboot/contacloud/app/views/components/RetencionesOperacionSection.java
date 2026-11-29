package com.citacloud.springboot.contacloud.app.views.components;

import com.citacloud.springboot.contacloud.app.dto.RetencionDto.Regla;
import com.citacloud.springboot.contacloud.app.errors.UiErrorHandler;
import com.citacloud.springboot.contacloud.app.dto.RetencionOperacionDto.*;
import com.citacloud.springboot.contacloud.app.models.TiposRetencion.*;
import com.citacloud.springboot.contacloud.app.services.RetencionOperacionService;
import com.citacloud.springboot.contacloud.app.security.TenantContext;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.*;
import com.vaadin.flow.component.notification.Notification;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.*;

/** Selección de reglas; los importes se obtienen exclusivamente del servicio operativo. */
public class RetencionesOperacionSection extends Div {
 private final RetencionOperacionService service;private final Operacion op;private final UUID origen;
 private final Map<UUID,String> documentos;private final boolean borrador;
 public RetencionesOperacionSection(RetencionOperacionService service,Operacion op,UUID origen,Map<UUID,String> documentos,boolean borrador){
  this.service=service;this.op=op;this.origen=origen;this.documentos=Map.copyOf(documentos);this.borrador=borrador;addClassName("cc-detail-section");actualizar();
 }
 private static String dinero(BigDecimal n){return n==null?"—":NumberFormat.getNumberInstance(Locale.US).format(n.setScale(2,java.math.RoundingMode.HALF_UP));}
 private void actualizar(){removeAll();add(new H3("RETENCIONES"));
  if(borrador){
   if(TenantContext.principalActual().permisos().contains("fiscal_retenciones.aplicar"))add(new AppActionButton(ActionType.NEW,ButtonSize.MAIN,"Agregar retención",e->seleccionar()));
   var propuestas=service.propuestas(op,origen);if(propuestas.isEmpty()){add(new Paragraph("No hay retenciones seleccionadas."));return;}
   var grid=new Grid<Propuesta>(Propuesta.class,false);grid.setAllRowsVisible(true);grid.setWidthFull();
   grid.addColumn(p->p.regla().nombre()).setHeader("Retención");grid.addColumn(p->p.regla().momento()).setHeader("Momento");grid.addColumn(p->dinero(p.base())).setHeader("Base");grid.addColumn(p->p.regla().tasa().toPlainString()+" %").setHeader("Tasa");grid.addColumn(p->dinero(p.importe())).setHeader("Importe");grid.addColumn(p->p.aviso()==null?"Propuesta":p.aviso()).setHeader("Estado");
   if(TenantContext.principalActual().permisos().contains("fiscal_retenciones.aplicar"))grid.addComponentColumn(p->new AppActionButton(ActionType.DELETE,ButtonSize.GRID_ACTION,"Quitar retención",e->{try{service.quitar(p.seleccionId());actualizar();}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible quitar la retención.");}}));
   grid.setItems(propuestas);add(grid,new Paragraph("Las retenciones se confirman con la operación. En compras a crédito, las retenciones de momento Pago se seleccionan al preparar el pago."));
  }else{
   var historicas=service.historicas(op,origen);if(historicas.isEmpty()){add(new Paragraph("Este documento no tiene retenciones registradas en esta operación."));return;}
   var grid=new Grid<Historica>(Historica.class,false);grid.setAllRowsVisible(true);grid.setWidthFull();grid.addColumn(Historica::nombre).setHeader("Retención");grid.addColumn(Historica::momento).setHeader("Momento");grid.addColumn(p->dinero(p.base())).setHeader("Base");grid.addColumn(p->p.tasa().toPlainString()+" %").setHeader("Tasa");grid.addColumn(p->dinero(p.importe())).setHeader("Importe");grid.addColumn(p->p.revertida()?"Revertida":"Aplicada").setHeader("Estado");grid.setItems(historicas);add(grid);
  }
 }
 private void seleccionar(){Dialog d=new Dialog();d.setHeaderTitle("Agregar retención");d.setWidth("680px");d.setMaxWidth("95vw");
  var documento=new ComboBox<UUID>("Documento");documento.setItems(documentos.keySet());documento.setItemLabelGenerator(documentos::get);documento.setWidthFull();
  var regla=new ComboBox<Regla>("Retención aplicable");regla.setItemLabelGenerator(r->r.codigo()+" · "+r.nombre());regla.setWidthFull();regla.setHelperText("Solo se muestran reglas activas con dirección, aplicación y momento compatibles.");regla.setPageSize(25);regla.setEnabled(false);
  var calculo=new Paragraph("Selecciona una regla para consultar su base e importe.");
  documento.addValueChangeListener(e->{regla.clear();regla.setEnabled(e.getValue()!=null);if(e.getValue()!=null)regla.setItems(q->service.aplicables(op,e.getValue(),q.getOffset()/25,q.getFilter().orElse("")).stream().limit(q.getLimit()));});
  regla.addValueChangeListener(e->{if(e.getValue()!=null)try{var p=service.calcularSeleccion(new Elegir(op,origen,documento.getValue(),e.getValue().id(),e.getValue().version()));calculo.setText("Base: "+dinero(p.base())+" · Tasa: "+p.regla().tasa()+" % · Retención: "+dinero(p.importe()));}catch(RuntimeException ex){regla.clear();UiErrorHandler.show(ex,"No fue posible calcular la retención.");}});
  d.add(documento,regla,calculo);d.getFooter().add(new AppActionButton(ActionType.SAVE,ButtonSize.MAIN,"Agregar retención",e->{if(regla.getValue()==null||documento.getValue()==null){Notification.show("Selecciona el documento y una retención.");return;}try{var r=regla.getValue();service.seleccionar(new Elegir(op,origen,documento.getValue(),r.id(),r.version()));actualizar();d.close();}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible agregar la retención.");}}),new AppActionButton(ActionType.CANCEL,ButtonSize.MAIN,"Cancelar",e->d.close()));
  if(documentos.size()==1)documento.setValue(documentos.keySet().iterator().next());d.open();
 }
}
