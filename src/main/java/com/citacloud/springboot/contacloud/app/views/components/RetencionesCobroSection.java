package com.citacloud.springboot.contacloud.app.views.components;

import com.citacloud.springboot.contacloud.app.dto.*;
import com.citacloud.springboot.contacloud.app.errors.UiErrorHandler;
import com.citacloud.springboot.contacloud.app.services.*;
import com.citacloud.springboot.contacloud.app.security.TenantContext;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.*;
import java.math.BigDecimal;
import java.util.*;
import java.util.function.*;

/** Selecciones transitorias de un cobro todavía no confirmado. */
public class RetencionesCobroSection extends Div {
 private final CobroClienteService service;private final Supplier<List<CobroClienteInput.AplicacionFactura>> aplicaciones;
 private final Function<UUID,String> nombreDocumento;private static String dinero(BigDecimal v){return String.format(Locale.US,"%,.2f",v);}
 private final Consumer<BigDecimal> alCambiar;private final List<RetencionOperacionDto.Propuesta> propuestas=new ArrayList<>();
 public RetencionesCobroSection(CobroClienteService service,Supplier<List<CobroClienteInput.AplicacionFactura>> aplicaciones,Consumer<BigDecimal> alCambiar,Function<UUID,String> nombreDocumento){this.nombreDocumento=nombreDocumento;this.service=service;this.aplicaciones=aplicaciones;this.alCambiar=alCambiar;actualizar();}
 private void actualizar(){removeAll();add(new H4("RETENCIONES"));if(TenantContext.principalActual().permisos().contains("fiscal_retenciones.aplicar"))add(new AppActionButton(ActionType.NEW,ButtonSize.MAIN,"Agregar retención sufrida",e->seleccionar()));
  if(propuestas.isEmpty()){add(new Paragraph("Sin retenciones seleccionadas."));return;}
  var grid=new Grid<RetencionOperacionDto.Propuesta>(RetencionOperacionDto.Propuesta.class,false);grid.setAllRowsVisible(true);grid.setWidthFull();grid.addColumn(p->p.regla().nombre()).setHeader("Retención");grid.addColumn(p->dinero(p.base())).setHeader("Base");grid.addColumn(p->p.regla().tasa()+" %").setHeader("Tasa");grid.addColumn(p->dinero(p.importe())).setHeader("Importe");grid.addComponentColumn(p->new AppActionButton(ActionType.DELETE,ButtonSize.GRID_ACTION,"Quitar retención",e->{propuestas.remove(p);actualizar();alCambiar.accept(total());}));grid.setItems(propuestas);add(grid,new Paragraph("Cobertura de facturas = efectivo aplicado + retenciones sufridas."));
 }
 public BigDecimal total(){return propuestas.stream().map(RetencionOperacionDto.Propuesta::importe).reduce(BigDecimal.ZERO,BigDecimal::add);}
 public List<RetencionOperacionDto.ParaCobro> seleccionadas(){
  var apps=aplicaciones.get();for(var p:propuestas){var a=apps.stream().filter(x->x.facturaId().equals(p.documentoId())).findFirst().orElseThrow(()->new ReglaNegocioException("Una factura con retenciones ya no está aplicada. Quita su retención antes de continuar."));var actual=service.calcularRetencion(a.facturaId(),p.regla().id(),a.monto());if(actual.regla().version()!=p.regla().version()||actual.importe().compareTo(p.importe())!=0)throw new ReglaNegocioException("Cambió una retención o el importe aplicado. Quita y selecciona nuevamente la retención.");}
  return propuestas.stream().map(p->new RetencionOperacionDto.ParaCobro(p.documentoId(),p.regla().id(),p.regla().version())).toList();
 }
 private void seleccionar(){var apps=aplicaciones.get();if(apps.isEmpty()){com.vaadin.flow.component.notification.Notification.show("Selecciona primero las facturas y los importes a liquidar.");return;}
  var d=new Dialog();d.setHeaderTitle("Agregar retención sufrida");d.setWidth("min(680px,95vw)");var documento=new ComboBox<CobroClienteInput.AplicacionFactura>("Factura aplicada");documento.setWidthFull();documento.setItemLabelGenerator(a->nombreDocumento.apply(a.facturaId())+" · "+dinero(a.monto()));documento.setItems(apps);
  var regla=new ComboBox<RetencionDto.Regla>("Retención aplicable");regla.setWidthFull();regla.setPageSize(25);regla.setItemLabelGenerator(r->r.codigo()+" · "+r.nombre());regla.setEnabled(false);var detalle=new Paragraph();
  documento.addValueChangeListener(e->{regla.clear();regla.setEnabled(e.getValue()!=null);if(e.getValue()!=null)regla.setItems(q->service.retencionesAplicables(e.getValue().facturaId(),q.getPage(),q.getFilter().orElse("")).stream());});
  regla.addValueChangeListener(e->{if(e.getValue()!=null)try{var a=documento.getValue();var p=service.calcularRetencion(a.facturaId(),e.getValue().id(),a.monto());detalle.setText("Base: "+dinero(p.base())+" · Tasa: "+p.regla().tasa()+" % · Importe: "+dinero(p.importe()));}catch(RuntimeException ex){regla.clear();UiErrorHandler.show(ex,"No fue posible calcular la retención.");}});
  d.add(documento,regla,detalle);d.getFooter().add(new AppActionButton(ActionType.SAVE,ButtonSize.MAIN,"Agregar retención",e->{if(regla.getValue()==null||documento.getValue()==null)return;try{var a=documento.getValue();var r=regla.getValue();if(propuestas.stream().anyMatch(p->p.documentoId().equals(a.facturaId())&&p.regla().id().equals(r.id())))throw new ReglaNegocioException("La retención ya está seleccionada.");propuestas.add(service.calcularRetencion(a.facturaId(),r.id(),a.monto()));actualizar();alCambiar.accept(total());d.close();}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible agregar la retención.");}}),new AppActionButton(ActionType.CANCEL,ButtonSize.MAIN,"Cancelar",e->d.close()));if(apps.size()==1)documento.setValue(apps.getFirst());d.open();
 }
}
