package com.citacloud.springboot.contacloud.app.views;
import com.citacloud.springboot.contacloud.app.dto.Fiscal609Dto.*;
import com.citacloud.springboot.contacloud.app.services.*;
import com.citacloud.springboot.contacloud.app.security.TenantContext;
import com.citacloud.springboot.contacloud.app.errors.UiErrorHandler;
import com.citacloud.springboot.contacloud.app.views.components.*;
import com.vaadin.flow.component.*;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.html.*;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.textfield.*;
import com.vaadin.flow.component.button.*;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.*;
import jakarta.annotation.security.PermitAll;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Route(value="fiscal/609",layout=MainLayout.class) @PageTitle("609 | ContaCloud") @PermitAll
public class Fiscal609View extends VerticalLayout implements BeforeEnterObserver {
 private final Fiscal609Service service;private final EmpresaModuloService modulos;private final FiscalExteriorService exterior;
 private final TextField periodo=new TextField("Período"),buscar=new TextField("Buscar");
 private final ComboBox<Opcion> pais=new ComboBox<>("País destino"),servicio=new ComboBox<>("Tipo servicio");
 private final AppGrid<Registro> grid=new AppGrid<>(Registro.class);private final AppPagination paginacion=new AppPagination(r->cargar());
 private final Div resumen=new Div(),validacion=new Div();private final Span contexto=new Span();private final Anchor descarga=new Anchor();
 private final AppActionButton generar,preview;private static final DateTimeFormatter MES=DateTimeFormatter.ofPattern("MM/yyyy"),FECHA=DateTimeFormatter.ofPattern("dd/MM/yyyy");
 public Fiscal609View(Fiscal609Service service,EmpresaModuloService modulos,FiscalExteriorService exterior){
  this.service=service;this.modulos=modulos;this.exterior=exterior;addClassNames("cc-page","cc-fiscal-606","cc-fiscal-609");setWidthFull();setPadding(false);
  var historial=new AppActionButton(ActionType.VIEW,ButtonSize.MAIN,"Historial de generaciones 609",e->historial(0));var reloj=VaadinIcon.CLOCK.create();reloj.addClassName("cc-action-icon");historial.setIcon(reloj);
  preview=new AppActionButton(ActionType.VIEW,ButtonSize.MAIN,"Vista previa 609",e->preview());preview.setEnabled(false);
  generar=new AppActionButton(ActionType.CREATE_INVOICE,ButtonSize.MAIN,"Generar 609",e->confirmar());generar.setVisible(permiso("generar"));generar.setEnabled(false);
  add(new AppPageHeader("609 — PAGOS POR SERVICIOS AL EXTERIOR","Consulta, valida y genera los pagos por servicios al exterior correspondientes al período seleccionado."));var acciones=new Div(historial,preview,generar);acciones.addClassName("cc-606-header-actions");
  periodo.setValue(YearMonth.now(ZoneId.of("America/Santo_Domingo")).format(MES));periodo.setRequired(true);periodo.setPlaceholder("MM/YYYY");
  pais.setPlaceholder("Todos");pais.setClearButtonVisible(true);pais.setItemLabelGenerator(Opcion::nombre);
  servicio.setPlaceholder("Todos");servicio.setClearButtonVisible(true);servicio.setItemLabelGenerator(t->t.codigo()+" — "+t.nombre());
  buscar.setPlaceholder("Proveedor, ID, documento...");buscar.setClearButtonVisible(true);buscar.setValueChangeMode(ValueChangeMode.LAZY);
  var filtros=new Div(periodo,pais,servicio,buscar);filtros.addClassName("cc-606-filtros");
  periodo.addValueChangeListener(e->{if(e.isFromClient()){catalogos();reset();}});pais.addValueChangeListener(e->{if(e.isFromClient())reset();});servicio.addValueChangeListener(e->{if(e.isFromClient())reset();});buscar.addValueChangeListener(e->{if(e.isFromClient())reset();});
  grid.addColumn(r->texto(r.origen().proveedor())).setHeader("Proveedor").setFlexGrow(2);
  grid.addColumn(r->texto(r.origen().paisNombre())).setHeader("País").setAutoWidth(true);
  grid.addColumn(r->texto(r.origen().servicioNombre())).setHeader("Servicio").setFlexGrow(1);
  grid.addColumn(r->texto(r.origen().numero())).setHeader("Documento").setAutoWidth(true);
  grid.addColumn(r->fecha(r.origen().fecha())).setHeader("Fecha").setAutoWidth(true);
  grid.addColumn(r->money(Fiscal609Formato.fiscal(r.origen().monto(),r.origen()))).setHeader("Monto").setTextAlign(com.vaadin.flow.component.grid.ColumnTextAlign.END).setAutoWidth(true);
  grid.addColumn(r->money(Fiscal609Formato.fiscal(r.origen().isr(),r.origen()))).setHeader("ISR Ret.").setTextAlign(com.vaadin.flow.component.grid.ColumnTextAlign.END).setAutoWidth(true);
  grid.addComponentColumn(r->new AppActionButton(ActionType.VIEW,ButtonSize.GRID_ACTION,"Ver pago al exterior",e->detalle(r.origen().id()))).setHeader("Acc.").setAutoWidth(true).setFlexGrow(0);
  grid.setEmptyStateText("No existen pagos al exterior reportables para el período seleccionado.");resumen.addClassName("cc-606-summary");validacion.addClassName("cc-606-validation");validacion.getElement().setAttribute("role","status");validacion.getElement().setAttribute("aria-live","polite");contexto.addClassName("cc-606-context");
  var operaciones=new Div(new H2("PAGOS AL EXTERIOR"),contexto,grid,paginacion);operaciones.addClassName("cc-606-operations");descarga.setText("Descargar archivo 609");descarga.setVisible(false);
  var nota=new Paragraph("El archivo TXT generado debe ser presentado posteriormente mediante el proceso fiscal correspondiente.");nota.addClassName("cc-606-note");add(filtros,acciones,resumen,operaciones,validacion,descarga,nota);
 }
 @Override public void beforeEnter(BeforeEnterEvent e){if(!modulos.habilitado("FISCAL")||!permiso("ver")){Notification.show("No tienes permiso para acceder a esta opción.");e.rerouteTo(DashboardView.class);return;}catalogos();cargar();}
 private void catalogos(){try{pais.clear();servicio.clear();pais.setItems(exterior.paises());servicio.setItems(exterior.servicios());}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible cargar los catálogos fiscales.");}}
 private YearMonth mes(){try{return YearMonth.parse(periodo.getValue(),MES);}catch(RuntimeException ex){throw new ReglaNegocioException("Indica un período válido en formato MM/YYYY.");}}
 private void reset(){paginacion.reset();descarga.setVisible(false);cargar();}
 void cargar(){getElement().setAttribute("aria-busy","true");try{
  var p=paginacion.currentRequest();var consulta=service.consultar(new Filtro(mes(),pais.getValue()==null?null:pais.getValue().codigo(),servicio.getValue()==null?null:servicio.getValue().codigo(),buscar.getValue(),p.page(),p.size()));var r=consulta.resumen();grid.setItems(consulta.registros());paginacion.setTotal(consulta.total());
  resumen.removeAll();var indicadores=new Div(indicador("Pagos",Long.toString(r.pagos())),indicador("Monto facturado",money(r.monto())),indicador("Renta presunta",money(r.renta())),indicador("ISR retenido",money(r.isr())),indicador("Validación",r.errores()>0?"✕ Con errores":r.advertencias()>0?"⚠ Con advertencias":"✓ Sin errores"));indicadores.addClassName("cc-606-indicators");var proceso=new Div(new Span("Estado 609"),new Span("● "+r.estado()));proceso.addClassName("cc-606-process");indicadores.getChildren().reduce((x,y)->y).ifPresent(v->v.getElement().setAttribute("data-validation",r.errores()>0?"error":r.advertencias()>0?"warning":"valid"));resumen.add(new H2("RESUMEN DEL PERÍODO"),indicadores,proceso);
  contexto.setText(consulta.total()==r.pagos()?"Importes fiscales expresados en DOP.":"Importes fiscales en DOP. La tabla muestra "+consulta.total()+" de "+r.pagos()+" pagos. El resumen y el TXT utilizan el período completo.");
  boolean disponible=r.motivo().isEmpty();generar.setEnabled(disponible&&permiso("generar"));preview.setEnabled(disponible);generar.setTooltipText(disponible?"Generar 609":r.motivo());preview.setTooltipText(disponible?"Vista previa 609":"Vista previa 609: "+r.motivo());
  validacion.removeAll();validacion.removeClassNames("cc-606-validation-error","cc-606-validation-warning");long problemas=r.errores()+r.advertencias();if(problemas==0)validacion.add(new Span("✓ Sin errores ni advertencias para el período seleccionado."));else{validacion.addClassName(r.errores()>0?"cc-606-validation-error":"cc-606-validation-warning");validacion.add(new Span((r.errores()>0?"✕ ":"⚠ ")+"VALIDACIÓN — "+problemas+" pagos requieren revisión."));var ver=new Button("Ver incidencias",e->incidencias(0));ver.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);validacion.add(ver);}
 }catch(RuntimeException ex){generar.setEnabled(false);preview.setEnabled(false);descarga.setVisible(false);validacion.removeAll();validacion.addClassName("cc-606-validation-error");validacion.add(new Span("No fue posible consultar los pagos del período."));UiErrorHandler.show(ex,"No fue posible consultar el 609.");}finally{getElement().setAttribute("aria-busy","false");}}
 private static Div indicador(String nombre,String valor){var l=new Span(nombre);l.addClassName("cc-606-indicator-label");var v=new Span(valor);v.addClassName("cc-606-indicator-value");var d=new Div(l,v);d.addClassName("cc-606-indicator");return d;}
 private void detalle(UUID id){try{var r=service.detalle(mes(),id);var a=r.origen();var d=dialog("PAGO AL EXTERIOR — 609");boolean aplicada=a.retenciones()!=null&&!a.retenciones().isEmpty();
  var proveedor=new AppDetailSection("PROVEEDOR").field("Razón social",texto(a.proveedor())).field("Tipo ID tributaria","1".equals(a.tipoIdentificacion())?"Persona física":"2".equals(a.tipoIdentificacion())?"Persona jurídica":"—").field("ID tributaria",texto(a.identificacion())).field("País destino",texto(a.paisNombre()));
  var servicio=new AppDetailSection("SERVICIO").field("Tipo servicio",texto(a.servicioNombre())).field("Detalle servicio",texto(a.detalleNombre())).field("Parte relacionada",a.relacionada()==null?"—":a.relacionada()?"Sí":"No").field("Documento",texto(a.numero())).field("Fecha documento",fecha(a.documentoFecha())).field("Monto facturado fiscal (DOP)",money(Fiscal609Formato.fiscal(a.monto(),a))).field("Moneda original",texto(a.moneda())).field("Tasa cambio a moneda base",a.tasa()==null?"—":a.tasa().toPlainString());
  var retencion=new AppDetailSection("RETENCIÓN").field("Fecha retención",aplicada?fecha(a.fecha()):"—").field("Renta presunta (DOP)",aplicada?money(Fiscal609Formato.fiscal(a.renta(),a)):"—").field("ISR retenido (DOP)",aplicada?money(Fiscal609Formato.fiscal(a.isr(),a)):"—").field("Estado",r.estado()==Estado.ERROR?"✕ Con errores":r.estado()==Estado.ADVERTENCIA?"⚠ Con advertencias":"✓ Válido");
  var conversion=new AppDetailSection("TRAZABILIDAD MONETARIA").field("Fecha pago",fecha(a.fecha())).field("Monto original",money(a.original())).field("Moneda base",texto(a.monedaBase())).field("Equivalente en moneda base",money(a.monto())).field("Fecha tasa",fecha(a.tasaFecha())).field("Conversión fiscal histórica a DOP",a.tasaFiscal()==null?"—":a.tasaFiscal().toPlainString());
  for(var seccion:List.of(proveedor,servicio,retencion,conversion)){seccion.addClassName("cc-detail-four");d.add(seccion);}if(!r.incidencias().isEmpty()){d.add(new H3("VALIDACIÓN"));r.incidencias().forEach(i->d.add(new Paragraph((i.bloqueante()?"✕ ":"⚠ ")+i.mensaje())));}d.getFooter().add(new AppActionButton(ActionType.CLOSE,ButtonSize.MAIN,"Cerrar",e->d.close()));d.open();}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible consultar el pago al exterior.");}}
 private void preview(){try{var a=service.previsualizar(mes());var d=dialog("VISTA PREVIA 609");var txt=new TextArea("Contenido TXT del período completo");txt.setReadOnly(true);txt.setValue(new String(a.contenido(),java.nio.charset.StandardCharsets.ISO_8859_1));txt.setWidthFull();txt.setHeight("min(55vh,500px)");d.add(txt);d.getFooter().add(new AppActionButton(ActionType.CLOSE,ButtonSize.MAIN,"Cerrar",e->d.close()));d.open();}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible obtener la vista previa del 609.");}}
 private void confirmar(){generar.setEnabled(false);var d=new ConfirmDialog();d.addCancelListener(e->cargar());d.setHeader("GENERAR 609");d.setText("Se validarán todos los pagos anulados del período, independientemente de los filtros y de la página visible. Generar no equivale a presentar el archivo.");d.setCancelable(true);d.setCancelText("Cancelar");d.setConfirmText("Generar");UUID clave=UUID.randomUUID();d.addConfirmListener(e->{generar.setEnabled(false);try{var g=service.generar(new Generar(mes(),clave));cargar();descarga.setHref("api/fiscal/609/history/"+g.id()+"/download");descarga.getElement().setAttribute("download",true);descarga.setVisible(true);}catch(RuntimeException ex){cargar();UiErrorHandler.show(ex,"No fue posible generar el 609.");}});d.open();}
 private void incidencias(int pagina){try{var resultado=service.incidencias(mes(),pagina);var d=dialog("VALIDACIÓN DEL 609");d.add(new Paragraph(resultado.total()+" pagos del período requieren revisión."));for(var r:resultado.registros()){d.add(new H3(texto(r.origen().proveedor())+" / "+texto(r.origen().numero())));r.incidencias().forEach(i->d.add(new Paragraph((i.bloqueante()?"✕ Error — ":"⚠ Advertencia — ")+i.mensaje())));}if(pagina>0)d.getFooter().add(new AppActionButton(ActionType.BACK,ButtonSize.MAIN,"Página anterior",e->{d.close();incidencias(pagina-1);}));if(((long)pagina+1)*10<resultado.total())d.getFooter().add(new AppActionButton(ActionType.VIEW,ButtonSize.MAIN,"Página siguiente",e->{d.close();incidencias(pagina+1);}));d.getFooter().add(new AppActionButton(ActionType.CLOSE,ButtonSize.MAIN,"Cerrar",e->d.close()));d.open();}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible consultar las incidencias.");}}
 private void historial(int pagina){try{var filas=service.historial(mes(),pagina);var d=dialog("HISTORIAL DE GENERACIONES 609");for(var g:filas){d.add(new Paragraph(g.fecha().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))+" — "+g.registros()+" pagos — "+g.versionFormato()+" — SHA-256: "+g.hash()));if(permiso("generar"))d.add(new Anchor("api/fiscal/609/history/"+g.id()+"/download","Descargar generación"));}if(filas.isEmpty())d.add(new Paragraph("No existen generaciones para este período."));if(pagina>0)d.getFooter().add(new AppActionButton(ActionType.BACK,ButtonSize.MAIN,"Página anterior",e->{d.close();historial(pagina-1);}));if(filas.size()==10)d.getFooter().add(new AppActionButton(ActionType.VIEW,ButtonSize.MAIN,"Página siguiente",e->{d.close();historial(pagina+1);}));d.getFooter().add(new AppActionButton(ActionType.CLOSE,ButtonSize.MAIN,"Cerrar",e->d.close()));d.open();}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible consultar el historial.");}}
 private static boolean permiso(String accion){return TenantContext.principalActual().permisos().contains("fiscal_609."+accion);}
 private static Dialog dialog(String titulo){var d=new Dialog();d.setHeaderTitle(titulo);d.setWidth("min(1120px,96vw)");d.setMaxHeight("92vh");return d;}
 private static String money(java.math.BigDecimal n){return n==null?"—":new java.text.DecimalFormat("#,##0.00",java.text.DecimalFormatSymbols.getInstance(java.util.Locale.US)).format(n);}
 private static String texto(String v){return v==null||v.isBlank()?"—":v;}
 private static String fecha(LocalDate f){return f==null?"—":f.format(FECHA);}
}
