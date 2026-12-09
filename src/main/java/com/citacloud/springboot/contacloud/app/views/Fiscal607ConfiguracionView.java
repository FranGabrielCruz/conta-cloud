package com.citacloud.springboot.contacloud.app.views;
import com.citacloud.springboot.contacloud.app.dto.Fiscal607Dto.*;
import com.citacloud.springboot.contacloud.app.services.*;
import com.citacloud.springboot.contacloud.app.errors.UiErrorHandler;
import com.citacloud.springboot.contacloud.app.security.TenantContext;
import com.citacloud.springboot.contacloud.app.views.components.*;
import com.vaadin.flow.component.html.*;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.textfield.*;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.router.*;
import jakarta.annotation.security.PermitAll;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Route(value="fiscal/607/configuracion",layout=MainLayout.class) @PageTitle("Configuración 607 | ContaCloud") @PermitAll
public class Fiscal607ConfiguracionView extends VerticalLayout implements BeforeEnterObserver {
 private final Fiscal607Service service;private final EmpresaModuloService modules;private final Div taxHistory=new Div();
 private final ComboBox<TaxMapping> tax=new ComboBox<>("Impuesto de origen");private final ComboBox<String> classification=new ComboBox<>("Clasificación fiscal");
 private final TextField taxFrom=new TextField("Vigente desde · MM/YYYY"),taxTo=new TextField("Vigente hasta · MM/YYYY");
 private static final DateTimeFormatter MONTH=DateTimeFormatter.ofPattern("MM/yyyy");
 public Fiscal607ConfiguracionView(Fiscal607Service s,EmpresaModuloService m){service=s;modules=m;addClassNames("cc-page","cc-fiscal-607");setWidthFull();setPadding(false);
  add(new AppPageHeader("CLASIFICACIÓN FISCAL DE IMPUESTOS","Clasifica los impuestos de origen. El contexto del 607 se determina automáticamente."),new Anchor("/fiscal/607","Volver a 607"));
  tax.setItemLabelGenerator(TaxMapping::taxName);classification.setItems("ITBIS","ISC","OTROS","PROPINA");taxFrom.setRequired(true);tax.setRequired(true);classification.setRequired(true);
  var taxFields=new Div(tax,classification,taxFrom,taxTo);taxFields.addClassName("cc-607-filters");var saveTax=new Button("Registrar clasificación fiscal",e->saveTax());saveTax.setVisible(TenantContext.principalActual().permisos().contains("impuestos.editar"));var taxes=new Div(new H2("CLASIFICACIÓN DE IMPUESTOS DE ORIGEN"),new Paragraph("Un impuesto porcentual no se interpretará automáticamente como ITBIS. Define la clasificación y su vigencia; los importes siguen procediendo de las líneas confirmadas."),taxFields,saveTax,taxHistory);taxes.addClassName("cc-607-card");add(taxes);
 }
 @Override public void beforeEnter(BeforeEnterEvent e){if(!TenantContext.principalActual().permisos().contains("fiscal_607.configurar")||!modules.habilitado("FISCAL")){e.rerouteTo(DashboardView.class);return;}load();}
 private void load(){try{taxHistory.removeAll();var mappings=service.impuestos();var choices=new LinkedHashMap<UUID,TaxMapping>();for(var t:mappings){choices.putIfAbsent(t.taxId(),t);if(t.id()!=null)taxHistory.add(new Paragraph(t.taxName()+" · "+t.classification()+" · "+t.effectiveFrom()+" — "+Objects.toString(t.effectiveTo(),"hasta reemplazo")));}tax.setItems(choices.values());}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible cargar la configuración fiscal.");}}
 private void saveTax(){try{service.clasificarImpuesto(new TaxMappingInput(tax.getValue()==null?null:tax.getValue().taxId(),start(taxFrom),end(taxTo),classification.getValue()));load();}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible registrar la clasificación fiscal.");}}
 private static LocalDate start(TextField f){try{return YearMonth.parse(f.getValue(),MONTH).atDay(1);}catch(RuntimeException ex){throw new ReglaNegocioException("Indica el inicio de vigencia en formato MM/YYYY.");}}
 private static LocalDate end(TextField f){try{return f.isEmpty()?null:YearMonth.parse(f.getValue(),MONTH).atEndOfMonth();}catch(RuntimeException ex){throw new ReglaNegocioException("Indica el final de vigencia en formato MM/YYYY.");}}
}
