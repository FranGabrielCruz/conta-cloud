package com.citacloud.springboot.contacloud.app.views;

import com.citacloud.springboot.contacloud.app.dto.Fiscal607ContextDto.*;
import com.citacloud.springboot.contacloud.app.services.*;
import com.citacloud.springboot.contacloud.app.security.TenantContext;
import com.citacloud.springboot.contacloud.app.errors.UiErrorHandler;
import com.citacloud.springboot.contacloud.app.views.components.*;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.html.*;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.*;
import jakarta.annotation.security.PermitAll;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Route(value="empresa/datos-fiscales",layout=MainLayout.class) @PageTitle("Datos fiscales de empresa | ContaCloud") @PermitAll
public class EmpresaSituacionFiscalView extends VerticalLayout implements BeforeEnterObserver {
 private final EmpresaSituacionFiscalService service;
 private final DatePicker from=new DatePicker("Situación fiscal vigente desde"),electronicSince=new DatePicker("Inicio autorizado como emisor electrónico");
 private final ComboBox<String> regime=new ComboBox<>("Régimen fiscal"),income=new ComboBox<>("Tipo de ingreso operativo habitual");
 private final Checkbox electronic=new Checkbox("Empresa autorizada como emisor electrónico por DGII");
 private final TextField reference=new TextField("Referencia o evidencia de la situación fiscal");private final Div history=new Div();
 public EmpresaSituacionFiscalView(EmpresaSituacionFiscalService s){service=s;addClassNames("cc-page","cc-fiscal-607");setWidthFull();setPadding(false);
  var save=new AppActionButton(ActionType.SAVE,ButtonSize.MAIN,"Guardar datos fiscales",e->save());
  var close=new AppActionButton(ActionType.CLOSE,ButtonSize.MAIN,"Cerrar",e->getUI().ifPresent(ui->ui.navigate("empresa")));
  add(new AppPageHeader("DATOS FISCALES DE LA EMPRESA","Registra hechos fiscales y su vigencia. Los reportes determinan automáticamente sus reglas y formatos.",save,close));
  regime.setItems("GENERAL","RST","OTRO");regime.setItemLabelGenerator(v->switch(v){case "GENERAL"->"Régimen general";case "RST"->"Régimen simplificado de tributación";default->"Otro régimen";});
  income.setItems("1","2","3","4","5","6");income.setPlaceholder("Sin valor predeterminado");income.setClearButtonVisible(true);
  income.setItemLabelGenerator(v->switch(v){case "1"->"Operaciones";case "2"->"Financieros";case "3"->"Extraordinarios";case "4"->"Arrendamientos";case "5"->"Venta de activo depreciable";default->"Otros ingresos";});
  for(var date:List.of(from,electronicSince)){date.setLocale(Locale.forLanguageTag("es-DO"));date.setI18n(new DatePicker.DatePickerI18n().setDateFormat("dd/MM/yyyy"));}
  electronicSince.setEnabled(false);electronic.addValueChangeListener(e->{electronicSince.setEnabled(e.getValue());if(!e.getValue())electronicSince.clear();});
  reference.setMaxLength(1000);reference.setRequired(true);regime.setRequired(true);from.setRequired(true);
  var fields=new Div(from,regime,income,electronic,electronicSince,reference);fields.addClassName("cc-dialog-form");
  var card=new Div(new Paragraph("La autorización fiscal es independiente del ambiente de pruebas y del botón de habilitar la integración e-CF. Para corregir una vigencia, registra los datos corregidos con la misma fecha; se conservará la evidencia anterior."),fields);card.addClassName("cc-607-card");add(card,history,new Anchor("/fiscal/607","Volver a 607"));
 }
 @Override public void beforeEnter(BeforeEnterEvent e){if(!TenantContext.principalActual().permisos().contains("EMPRESA_EDITAR")){e.rerouteTo(DashboardView.class);return;}load();}
 private void load(){try{history.removeAll();history.add(new H2("HISTORIAL DE DATOS FISCALES"));for(var f:service.historial())history.add(new Paragraph(f.effectiveFrom().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))+" · "+f.regime()+" · "+(f.electronicIssuer()?"Emisor electrónico desde "+(f.electronicIssuerSince()==null?"fecha pendiente":f.electronicIssuerSince().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))):"Sin autorización de emisor electrónico")+" · "+f.reference()));}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible consultar los datos fiscales.");}}
 private void save(){try{service.registrar(new CompanyFactInput(from.getValue(),regime.getValue(),electronic.getValue(),electronicSince.getValue(),income.getValue(),reference.getValue()));load();com.vaadin.flow.component.notification.Notification.show("Datos fiscales guardados. El 607 resolverá automáticamente el período al volver.");}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible guardar los datos fiscales.");}}
}
