package com.citacloud.springboot.contacloud.app.views;
import com.citacloud.springboot.contacloud.app.dto.EcfDto.*;
import com.citacloud.springboot.contacloud.app.models.EstadoEcf.*;
import com.citacloud.springboot.contacloud.app.services.*;
import com.citacloud.springboot.contacloud.app.security.TenantContext;
import com.citacloud.springboot.contacloud.app.errors.UiErrorHandler;
import com.citacloud.springboot.contacloud.app.views.components.*;
import com.vaadin.flow.component.*;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.ColumnTextAlign;
import com.vaadin.flow.component.html.*;
import com.vaadin.flow.component.orderedlayout.*;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.*;
import jakarta.annotation.security.PermitAll;
import java.time.*;import java.time.format.DateTimeFormatter;import java.util.*;

@Route(value="fiscal/ecf",layout=MainLayout.class) @PageTitle("e-CF | ContaCloud") @PermitAll
public class EcfView extends VerticalLayout implements BeforeEnterObserver {
 private final EcfService service;private final EmpresaModuloService modulos;
 private final DatePicker desde=fecha("Desde"),hasta=fecha("Hasta");private final ComboBox<Tipo> tipo=new ComboBox<>("Tipo e-CF");private final ComboBox<Dgii> estado=new ComboBox<>("Estado DGII");
 private final TextField buscar=new TextField("Buscar");private final Paragraph aviso=new Paragraph();private final AppGrid<Resumen> grid=new AppGrid<>(Resumen.class);private final AppPagination paginacion=new AppPagination(r->cargar());
 private final Span ambiente=new Span();
 public EcfView(EcfService service,EmpresaModuloService modulos){this.service=service;this.modulos=modulos;addClassName("cc-page");setWidthFull();setPadding(false);setSpacing(true);
  var configurar=new AppActionButton(ActionType.CONFIGURE,ButtonSize.MAIN,"Configurar e-CF",e->configurar());configurar.setVisible(has("fiscal_ecf.configurar"));add(new AppPageHeader("e-CF","Consulta y controla los comprobantes fiscales electrónicos enviados a la DGII.",configurar));
  LocalDate hoy=LocalDate.now();desde.setValue(hoy.withDayOfMonth(1));hasta.setValue(hoy.withDayOfMonth(hoy.lengthOfMonth()));desde.setRequiredIndicatorVisible(true);hasta.setRequiredIndicatorVisible(true);
  tipo.setPlaceholder("Todos");tipo.setClearButtonVisible(true);tipo.setItemLabelGenerator(t->t.name()+" — "+t.nombre());estado.setPlaceholder("Todos");estado.setClearButtonVisible(true);estado.setItems(Dgii.values());estado.setItemLabelGenerator(Dgii::etiqueta);
  var filtros=new HorizontalLayout(desde,hasta,tipo,estado);filtros.addClassName("cc-filter-bar");filtros.getStyle().set("flex-wrap","wrap");filtros.setWidthFull();
  buscar.setPlaceholder("e-NCF, cliente, RNC, documento, TrackID...");buscar.setClearButtonVisible(true);buscar.setMaxLength(200);buscar.setValueChangeMode(ValueChangeMode.LAZY);buscar.setWidthFull();
  aviso.addClassName("cc-ecf-notice");ambiente.getElement().getThemeList().add("badge");add(ambiente,aviso,filtros,buscar);
  grid.addColumn(x->valor(x.encf())).setHeader("e-NCF").setAutoWidth(true);grid.addColumn(x->x.fecha().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))).setHeader("Fecha").setAutoWidth(true);grid.addColumn(Resumen::documento).setHeader("Documento").setAutoWidth(true);grid.addColumn(Resumen::receptor).setHeader("Cliente").setAutoWidth(true).setFlexGrow(1);grid.addColumn(EcfView::importe).setHeader("Total").setTextAlign(ColumnTextAlign.END).setAutoWidth(true);grid.addComponentColumn(EcfView::badge).setHeader("Estado DGII").setAutoWidth(true);grid.addComponentColumn(x->new AppActionButton(ActionType.VIEW,ButtonSize.GRID_ACTION,"Ver e-CF",e->detalle(x.id()))).setHeader("Acc.").setAutoWidth(true).setFlexGrow(0);
  add(grid,paginacion);desde.addValueChangeListener(e->reset());hasta.addValueChangeListener(e->reset());tipo.addValueChangeListener(e->reset());estado.addValueChangeListener(e->reset());buscar.addValueChangeListener(e->reset());
 }
 @Override public void beforeEnter(BeforeEnterEvent e){if(!modulos.habilitado("FISCAL")||!has("fiscal_ecf.ver")){Notification.show("No tienes permiso para acceder a esta opción.");e.rerouteTo(DashboardView.class);return;}actualizar();}
 private void actualizar(){try{var d=service.disponibilidad();aviso.setText(d.mensaje());aviso.setVisible(!d.configurada());tipo.setItems(d.tipos());ambiente.setText("PRODUCCION".equals(d.ambiente())?"Ambiente de producción":"Ambiente de certificación");grid.setEmptyStateText(d.configurada()?"No existen comprobantes fiscales electrónicos para los filtros seleccionados.":"No hay comprobantes electrónicos registrados.");cargar();}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible cargar el centro de control e-CF.");}}
 private void reset(){paginacion.reset();cargar();}
 private void cargar(){try{var p=paginacion.currentRequest();var r=service.buscar(new Filtro(desde.getValue(),hasta.getValue(),tipo.getValue(),estado.getValue(),buscar.getValue(),p.page(),p.size()));grid.setItems(r.getContent());paginacion.setTotal(r.getTotalElements());}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible consultar los comprobantes electrónicos.");}}
 private void detalle(UUID id){try{var d=service.obtener(id);var r=d.resumen();var dialog=new Dialog();dialog.setHeaderTitle("e-CF — "+valor(r.encf()));dialog.setWidth("min(1200px, 96vw)");
  var documento=new AppDetailSection("Documento").field("Tipo",d.tipo().name()+" — "+d.tipo().nombre()).field("e-NCF",valor(r.encf())).field("Fecha",r.fecha().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))).field("Documento origen",r.documento()).field("Módulo",d.moduloOrigen()).field("Moneda",r.moneda()).field("Subtotal",dinero(d.subtotal())).field("Impuestos",dinero(d.impuestos())).field("Total",importe(r));
  var receptor=new AppDetailSection("Receptor").field("Cliente/Receptor",r.receptor()).field("RNC/Identificación",identificacion(r.identificacion())).field("Tipo de receptor",valor(d.receptorTipo()));
  var dgii=new AppDetailSection("DGII").field("Estado DGII",r.dgii()==null?"Pendiente":r.dgii().etiqueta()).field("TrackID",valor(d.trackId())).field("Enviado",fecha(d.enviado())).field("Última consulta",fecha(d.consultado())).field("Respuesta",fecha(d.respondido())).field("Código",valor(d.codigo())).field("Mensaje",valor(d.mensaje())).field("Ambiente",d.ambiente());
  var columnas=new Div(documento,receptor,dgii);columnas.addClassName("cc-ecf-detail-columns");dialog.add(columnas);
  dialog.add(new AppDetailSection("Estado del proceso").field("ContaCloud",proceso(r.proceso())).field("Generado",paso(d.generado())).field("Firmado",paso(d.firmado())).field("Enviado",paso(d.enviado())).field("Recibido DGII",d.trackId()==null?"—":"✓ TrackID registrado").field("Resultado",r.dgii()==null?"Pendiente":r.dgii().etiqueta()).field("Intentos",Integer.toString(d.intentos())).field("Último intento",fecha(d.ultimoIntento())).field("Próximo intento",fecha(d.proximoIntento())).field("Error",valor(d.error())));
  dialog.add(new AppDetailSection("Documentos electrónicos").field("XML e-CF",d.artefactos().contains("XML")?"✓ Generado":"No disponible").field("Firma digital",d.firmado()==null?"No disponible":"✓ Aplicada").field("Representación impresa",d.artefactos().contains("PDF")?"✓ Disponible":"No disponible"));
  dialog.add(new AppDetailSection("Receptor electrónico").field("Acuse de recibo",valor(d.acuse())).field("Fecha del acuse",fecha(d.fechaAcuse())).field("Respuesta comercial",valor(d.comercial())).field("Fecha de respuesta comercial",fecha(d.fechaComercial())));
  var trazas=new VerticalLayout();trazas.setPadding(false);trazas.add(new H3("Trazabilidad"));for(var t:d.trazas())trazas.add(new Paragraph(fecha(t.fecha())+" · "+t.mensaje()+" · Ref. "+t.traceId()));dialog.add(trazas);
  if(has("fiscal_ecf.xml")&&(d.artefactos().contains("XML")||d.artefactos().contains("XML_FIRMADO"))){var xml=new AppActionButton(ActionType.VIEW,ButtonSize.MAIN,"Ver XML",null);xml.getElement().setAttribute("data-ecf-xml",id.toString());xml.getElement().executeJs("this.addEventListener('click',()=>window.open('/api/fiscal/ecf/'+this.getAttribute('data-ecf-xml')+'/xml','_blank','noopener'))");dialog.getFooter().add(xml);}
  if(has("fiscal_ecf.pdf")&&d.artefactos().contains("PDF")){var pdf=AppActionButton.verPdfEnlace();pdf.actualizarEnlacePdf("/api/fiscal/ecf/"+id+"/pdf",Map.of());dialog.getFooter().add(pdf);}
  if(has("fiscal_ecf.reintentar")&&com.citacloud.springboot.contacloud.app.models.EstadoEcf.reintentable(r.proceso(),r.dgii(),d.reintentable()))dialog.getFooter().add(new AppActionButton(ActionType.RETRY,ButtonSize.MAIN,"Reintentar envío",e->{try{service.reintentar(id);dialog.close();cargar();Notification.show("Reintento programado.");}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible programar el reintento.");}}));
  dialog.getFooter().add(new AppActionButton(ActionType.CLOSE,ButtonSize.MAIN,"Cerrar",e->dialog.close()));dialog.open();
 }catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible abrir el comprobante electrónico.");}}
 private void configurar(){try{var c=service.configuracion();var d=new Dialog();d.setHeaderTitle("Configuración e-CF");d.setWidth("min(720px, 96vw)");var habilitada=new Checkbox("Habilitar emisión electrónica",c.habilitada());var entorno=new ComboBox<String>("Ambiente");entorno.setItems("CERTIFICACION","PRODUCCION");entorno.setValue(c.ambiente());var rnc=new TextField("RNC del emisor");rnc.setValue(c.rnc()==null?"":c.rnc());rnc.setMaxLength(11);var ref=new TextField("Referencia de configuración segura");ref.setValue(c.secretoRef()==null?"":c.secretoRef());ref.setMaxLength(80);d.add(new Paragraph("La emisión requiere integración DGII, rangos electrónicos y certificado digital vigente. Los secretos se configuran en el servidor."));var f=new Div(entorno,rnc,ref,habilitada);f.addClassName("cc-dialog-form");d.add(f);d.getFooter().add(new AppActionButton(ActionType.SAVE,ButtonSize.MAIN,"Guardar",e->{try{service.configurar(new Configuracion(habilitada.getValue(),entorno.getValue(),rnc.isEmpty()?null:rnc.getValue().trim(),ref.isEmpty()?null:ref.getValue().trim()));d.close();actualizar();}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible guardar la configuración e-CF.");}}),new AppActionButton(ActionType.CANCEL,ButtonSize.MAIN,"Cancelar",e->d.close()));d.open();}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible abrir la configuración e-CF.");}}
 private static Span badge(Resumen r){var s=new Span(r.dgii()==null?(r.proceso()==Proceso.TECHNICAL_ERROR?"✕ Error técnico":"◷ Pendiente de envío"):r.dgii().etiqueta());String theme=r.dgii()==Dgii.ACCEPTED?"success":r.dgii()==Dgii.CONDITIONALLY_ACCEPTED?"contrast":r.dgii()==Dgii.REJECTED||r.proceso()==Proceso.TECHNICAL_ERROR?"error":"primary";s.getElement().getThemeList().add("badge "+theme);if(r.dgii()==Dgii.CONDITIONALLY_ACCEPTED)s.getStyle().set("color","#855400").set("background","#fff1c2");return s;}
 private static DatePicker fecha(String l){var d=new DatePicker(l);d.setLocale(Locale.forLanguageTag("es-DO"));d.setI18n(new DatePicker.DatePickerI18n().setDateFormat("dd/MM/yyyy"));return d;}
 private static String fecha(OffsetDateTime d){return d==null?"—":d.format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"));}
 private static String paso(OffsetDateTime d){return d==null?"—":"✓ "+fecha(d);}
 private static String valor(String s){return s==null||s.isBlank()?"—":s;}
 private static String identificacion(String s){if(s!=null&&s.matches("[0-9]{9}"))return s.substring(0,3)+"-"+s.substring(3,8)+"-"+s.substring(8);return valor(s);}
 private static String dinero(java.math.BigDecimal x){return x==null?"—":String.format(Locale.US,"%,.2f",x);}
 private static String importe(Resumen r){return r.moneda()+" "+dinero(r.total());}
 private static boolean has(String p){return TenantContext.principalActual().permisos().contains(p);}
 private static String proceso(Proceso p){return switch(p){case PENDING->"Pendiente";case GENERATED->"Generado";case SIGNED->"Firmado";case SENDING->"Envío iniciado";case SENT->"Enviado";case PROCESSING->"En proceso";case COMPLETED->"Completado";case TECHNICAL_ERROR->"Error técnico";};}
}



