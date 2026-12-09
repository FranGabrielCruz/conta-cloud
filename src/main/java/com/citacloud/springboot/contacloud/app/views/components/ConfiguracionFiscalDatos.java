package com.citacloud.springboot.contacloud.app.views.components;
import com.citacloud.springboot.contacloud.app.dto.ConfiguracionFiscalDto.*;
import com.citacloud.springboot.contacloud.app.dto.Fiscal607ContextDto.*;
import com.citacloud.springboot.contacloud.app.services.ConfiguracionFiscalService;
import com.citacloud.springboot.contacloud.app.errors.UiErrorHandler;
import com.vaadin.flow.component.html.*;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.QueryParameters;
import java.time.*;import java.time.format.DateTimeFormatter;import java.util.*;

/** Real enterprise facts only; no report versions, applicability flags or operational catalogs. */
public class ConfiguracionFiscalDatos extends Div {
 private final ConfiguracionFiscalService service;
 private final TextField identity=new TextField("Identificación fiscal"),reference=new TextField("Referencia o evidencia");
 private final DatePicker from=new DatePicker("Situación fiscal vigente desde"),since=new DatePicker("Inicio como emisor electrónico");
 private final ComboBox<String> regime=new ComboBox<>("Situación fiscal"),income=new ComboBox<>("Tipo de ingreso operativo habitual");
 private final Checkbox electronic=new Checkbox("Emisor electrónico autorizado por DGII");
 private final Div history=new Div();private Estado current;private QueryParameters returnContext=QueryParameters.empty();
 private final AppActionButton save,back;private boolean loaded;
 public ConfiguracionFiscalDatos(ConfiguracionFiscalService service){this.service=service;addClassName("cc-fiscal-config-data");setWidthFull();
  identity.setMaxLength(20);identity.setRequired(true);reference.setMaxLength(1000);reference.setRequired(true);from.setRequired(true);regime.setRequired(true);
  regime.setItems("GENERAL","RST","OTRO");regime.setItemLabelGenerator(v->switch(v){case "GENERAL"->"Régimen general";case "RST"->"Régimen simplificado de tributación";default->"Otro régimen";});
  income.setItems("1","2","3","4","5","6");income.setClearButtonVisible(true);income.setPlaceholder("Sin valor predeterminado");
  income.setItemLabelGenerator(v->switch(v){case "1"->"Operaciones";case "2"->"Financieros";case "3"->"Extraordinarios";case "4"->"Arrendamientos";case "5"->"Venta de activo depreciable";default->"Otros ingresos";});
  for(var date:List.of(from,since)){date.setLocale(Locale.forLanguageTag("es-DO"));date.setI18n(new DatePicker.DatePickerI18n().setDateFormat("dd/MM/yyyy"));}
  since.setEnabled(false);electronic.addValueChangeListener(e->{since.setEnabled(e.getValue()&&FiscalConfigurationNavigation.canEdit());since.setRequired(e.getValue());if(!e.getValue())since.clear();});
  var fields=new Div(identity,regime,from,electronic,since,income,reference);fields.addClassName("cc-fiscal-config-fields");
  save=new AppActionButton(ActionType.SAVE,ButtonSize.MAIN,"Guardar",e->save());save.setVisible(FiscalConfigurationNavigation.canEdit());
  back=new AppActionButton(ActionType.BACK,ButtonSize.MAIN,"Volver al reporte",e->returnToReport());back.setVisible(false);
  var actions=new Div(back,save);actions.addClassName("cc-fiscal-config-actions");var card=new Div(new H2("DATOS FISCALES"),new Paragraph("Estos datos se comparten entre los reportes fiscales. Las reglas de cada reporte se resuelven automáticamente según el período."),fields,actions);card.addClassName("cc-card");
  history.addClassName("cc-card");add(card,history);
  boolean edit=FiscalConfigurationNavigation.canEdit();identity.setReadOnly(!edit);reference.setReadOnly(!edit);from.setReadOnly(!edit);since.setReadOnly(!edit);regime.setReadOnly(!edit);income.setReadOnly(!edit);electronic.setReadOnly(!edit);
 }
 public void setReturnContext(QueryParameters parameters){returnContext=parameters;back.setVisible(FiscalConfigurationNavigation.report(parameters).isPresent()&&FiscalConfigurationNavigation.period(parameters).isPresent());}
 public void load(){try{current=service.obtener();identity.setValue(Objects.toString(current.identificacionFiscal(),""));var facts=current.historial();if(!facts.isEmpty()){var f=facts.getFirst();from.setValue(f.effectiveFrom());regime.setValue(f.regime());electronic.setValue(f.electronicIssuer());since.setValue(f.electronicIssuerSince());income.setValue(f.defaultIncomeType());reference.setValue(Objects.toString(f.reference(),""));}history.removeAll();history.add(new H2("HISTORIAL FISCAL"));var grid=new AppGrid<CompanyFact>(CompanyFact.class);grid.addColumn(f->f.effectiveFrom().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))).setHeader("Vigente desde").setAutoWidth(true);grid.addColumn(CompanyFact::regime).setHeader("Situación fiscal").setAutoWidth(true);grid.addColumn(f->f.electronicIssuer()?"Sí":"No").setHeader("Emisor electrónico").setAutoWidth(true);grid.addColumn(f->f.electronicIssuerSince()==null?"—":f.electronicIssuerSince().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))).setHeader("Inicio e-CF").setAutoWidth(true);grid.addColumn(CompanyFact::reference).setHeader("Referencia").setAutoWidth(true);var pager=new AppPagination(request->grid.setItems(facts.stream().skip((long)request.page()*request.size()).limit(request.size()).toList()));pager.setTotal(facts.size());grid.setItems(facts.stream().limit(10).toList());history.add(grid,pager);loaded=true;}catch(RuntimeException ex){save.setEnabled(false);UiErrorHandler.show(ex,"No fue posible cargar la configuración fiscal.");}}
 private void save(){if(!loaded||current==null)return;save.setEnabled(false);try{current=service.guardar(new Guardar(identity.getValue(),current.version(),new CompanyFactInput(from.getValue(),regime.getValue(),electronic.getValue(),since.getValue(),income.getValue(),reference.getValue())));com.vaadin.flow.component.notification.Notification.show("Configuración fiscal guardada.");if(FiscalConfigurationNavigation.report(returnContext).isPresent())returnToReport();else load();}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible guardar la configuración fiscal. Recarga si otro usuario modificó los datos.");}finally{save.setEnabled(true);}}
 private void returnToReport(){var report=FiscalConfigurationNavigation.report(returnContext);var period=FiscalConfigurationNavigation.period(returnContext);if(report.isPresent()&&period.isPresent())getUI().ifPresent(ui->ui.navigate("fiscal/"+report.get(),QueryParameters.simple(Map.of("period",period.get().toString()))));}
}
