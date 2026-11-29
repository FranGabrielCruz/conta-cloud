package com.citacloud.springboot.contacloud.app.views;

import com.citacloud.springboot.contacloud.app.dto.Fiscal606Dto.*;
import com.citacloud.springboot.contacloud.app.services.FiscalCompraService;
import com.citacloud.springboot.contacloud.app.views.components.*;
import com.citacloud.springboot.contacloud.app.errors.UiErrorHandler;
import com.vaadin.flow.component.Component;import com.vaadin.flow.component.combobox.ComboBox;import com.vaadin.flow.component.orderedlayout.*;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.router.*;import jakarta.annotation.security.PermitAll;import java.util.*;

@Route(value="facturas-proveedores/fiscal",layout=MainLayout.class) @PageTitle("Datos fiscales de compra | ContaCloud") @PermitAll
public class FiscalCompraView extends VerticalLayout implements BeforeEnterObserver {
 private final FiscalCompraService service;private UUID id;private long version;
 private final ComboBox<String> tipo=new ComboBox<>("Tipo de costo/gasto"),impuesto=new ComboBox<>("Impuesto aplicado"),tratamiento=new ComboBox<>("Tratamiento del ITBIS");
 public FiscalCompraView(FiscalCompraService service){this.service=service;addClassName("cc-page");setWidthFull();tipo.setRequired(true);impuesto.setRequired(true);tratamiento.setRequired(true);tipo.setItems("01","02","03","04","05","06","07","08","09","10","11");tipo.setItemLabelGenerator(c->c+" — "+switch(c){case "01"->"Gastos de personal";case "02"->"Trabajos, suministros y servicios";case "03"->"Arrendamientos";case "04"->"Gastos de activos fijos";case "05"->"Representación";case "06"->"Deducciones admitidas";case "07"->"Gastos financieros";case "08"->"Gastos extraordinarios";case "09"->"Costo de ventas";case "10"->"Adquisición de activos";default->"Seguros";});impuesto.setItems("ITBIS","ISC","OTROS","SIN_IMPUESTO");tratamiento.setItems("ADELANTAR","COSTO","PROPORCIONALIDAD","NO_APLICA");tratamiento.setItemLabelGenerator(c->switch(c){case "ADELANTAR"->"ITBIS por adelantar";case "COSTO"->"ITBIS llevado al costo";case "PROPORCIONALIDAD"->"ITBIS sujeto a proporcionalidad";default->"No aplica";});impuesto.setItemLabelGenerator(c->"SIN_IMPUESTO".equals(c)?"Sin impuesto":c);
  var guardar=new AppActionButton(ActionType.SAVE,ButtonSize.MAIN,"Guardar",e->{try{service.configurar(id,new Configurar(new Configuracion(tipo.getValue(),impuesto.getValue(),tratamiento.getValue()),version));Notification.show("Clasificación fiscal guardada. Puedes registrar la compra desde su detalle.");volver();}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible guardar la clasificación fiscal.");}});
  guardar.setVisible(com.citacloud.springboot.contacloud.app.security.TenantContext.principalActual().permisos().contains("facturas_proveedores.editar"));
  var cancelar=new AppActionButton(ActionType.CANCEL,ButtonSize.MAIN,"Cancelar",e->volver());add(new AppPageHeader("DATOS FISCALES DE LA COMPRA","Completa esta clasificación antes de registrar el documento."),campos(),new HorizontalLayout(guardar,cancelar));
 }
 private Component campos(){var form=new HorizontalLayout(tipo,impuesto,tratamiento);form.setWidthFull();form.getStyle().set("flex-wrap","wrap");return form;}
 @Override public void beforeEnter(BeforeEnterEvent e){try{id=UUID.fromString(e.getLocation().getQueryParameters().getSingleParameter("factura").orElse(""));var c=service.obtener(id);version=c.version();tipo.setValue(c.configuracion().tipoCompra());impuesto.setValue(c.configuracion().impuesto());tratamiento.setValue(c.configuracion().tratamientoItbis());}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible abrir la compra.");e.rerouteTo(FacturasProveedoresView.class);}}
 private void volver(){getUI().ifPresent(ui->ui.navigate("facturas-proveedores",QueryParameters.simple(Map.of("factura",id.toString()))));}
}
