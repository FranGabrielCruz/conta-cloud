package com.citacloud.springboot.contacloud.app.views.components;

import com.citacloud.springboot.contacloud.app.dto.Fiscal609Dto.*;
import com.citacloud.springboot.contacloud.app.services.*;
import com.citacloud.springboot.contacloud.app.errors.UiErrorHandler;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.html.Div;
import java.util.*;

/** La clasificación se realiza en las pantallas de origen, antes de confirmar. */
public final class FiscalExteriorDialogs {
 private FiscalExteriorDialogs(){}
 public static void proveedor(UUID id,FiscalExteriorService s,Runnable despues){try{
  var actual=s.proveedor(id);var d=new Dialog();d.setHeaderTitle("DATOS FISCALES DEL PROVEEDOR EXTRANJERO");d.setWidth("min(700px,96vw)");
  var pais=new ComboBox<Opcion>("País");var paises=s.paises();pais.setItems(paises.stream().filter(p->!"214".equals(p.codigo())).toList());pais.setItemLabelGenerator(Opcion::nombre);pais.setRequired(true);
  paises.stream().filter(p->p.codigo().equals(actual.pais())).findFirst().ifPresent(pais::setValue);
  var tipo=new ComboBox<Opcion>("Tipo identificación tributaria");var tipos=List.of(new Opcion("1","Persona física"),new Opcion("2","Persona jurídica"));tipo.setItems(tipos);tipo.setItemLabelGenerator(Opcion::nombre);tipo.setRequired(true);tipos.stream().filter(t->t.codigo().equals(actual.tipoIdentificacion())).findFirst().ifPresent(tipo::setValue);
  var campos=new Div(pais,tipo);campos.addClassName("cc-fiscal-cancel-fields");d.add(campos);
  d.getFooter().add(new AppActionButton(ActionType.SAVE,ButtonSize.MAIN,"Guardar",e->{try{if(pais.getValue()==null||tipo.getValue()==null)throw new ReglaNegocioException("Selecciona país y tipo de identificación.");s.configurarProveedor(id,new ProveedorExterior(pais.getValue().codigo(),tipo.getValue().codigo()));d.close();despues.run();}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible guardar los datos fiscales.");}}),new AppActionButton(ActionType.CLOSE,ButtonSize.MAIN,"Cerrar",e->d.close()));d.open();
 }catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible consultar el proveedor extranjero.");}}
 public static void documento(UUID id,long version,FiscalExteriorService s,Runnable despues){try{
  var actual=s.documento(id);var d=new Dialog();d.setHeaderTitle("CLASIFICACIÓN DEL SERVICIO AL EXTERIOR");d.setWidth("min(900px,96vw)");
  var tipo=new ComboBox<Opcion>("Tipo servicio");var tipos=s.servicios();tipo.setItems(tipos);tipo.setItemLabelGenerator(t->t.codigo()+" — "+t.nombre());tipo.setRequired(true);
  var detalle=new ComboBox<Opcion>("Detalle servicio");detalle.setItemLabelGenerator(t->t.codigo()+" — "+t.nombre());detalle.setRequired(true);tipo.addValueChangeListener(e->{detalle.clear();detalle.setItems(e.getValue()==null?List.of():s.detalles(e.getValue().codigo()));});
  tipos.stream().filter(t->t.codigo().equals(actual.servicio())).findFirst().ifPresent(tipo::setValue);if(actual.servicio()!=null)s.detalles(actual.servicio()).stream().filter(t->t.codigo().equals(actual.detalle())).findFirst().ifPresent(detalle::setValue);
  var relacionada=new Checkbox("Parte relacionada",Boolean.TRUE.equals(actual.relacionada()));var campos=new Div(tipo,detalle,relacionada);campos.addClassName("cc-fiscal-cancel-fields");d.add(campos);
  d.getFooter().add(new AppActionButton(ActionType.SAVE,ButtonSize.MAIN,"Guardar",e->{try{if(tipo.getValue()==null||detalle.getValue()==null)throw new ReglaNegocioException("Selecciona el tipo y el detalle del servicio.");s.configurarDocumento(id,new Clasificacion(tipo.getValue().codigo(),detalle.getValue().codigo(),relacionada.getValue()),version);d.close();despues.run();}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible clasificar el servicio.");}}),new AppActionButton(ActionType.CLOSE,ButtonSize.MAIN,"Cerrar",e->d.close()));d.open();
 }catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible consultar la clasificación fiscal.");}}
}
