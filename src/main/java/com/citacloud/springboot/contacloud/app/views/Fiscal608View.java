package com.citacloud.springboot.contacloud.app.views;
import com.citacloud.springboot.contacloud.app.dto.Fiscal608Dto.*;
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

@Route(value="fiscal/608",layout=MainLayout.class) @PageTitle("608 | ContaCloud") @PermitAll
public class Fiscal608View extends VerticalLayout implements BeforeEnterObserver {
 private final Fiscal608Service service;private final EmpresaModuloService modulos;
 private final TextField periodo=new TextField("Período"),buscar=new TextField("Buscar");
 private final ComboBox<Motivo> motivo=new ComboBox<>("Tipo de anulación");private final ComboBox<TipoComprobante> tipo=new ComboBox<>("Tipo comprobante");
 private final AppGrid<Registro> grid=new AppGrid<>(Registro.class);private final AppPagination paginacion=new AppPagination(r->cargar());
 private final Div resumen=new Div(),validacion=new Div();private final Span contexto=new Span();private final Anchor descarga=new Anchor();
 private final AppActionButton generar,preview;private static final DateTimeFormatter MES=DateTimeFormatter.ofPattern("MM/yyyy"),FECHA=DateTimeFormatter.ofPattern("dd/MM/yyyy");
 public Fiscal608View(Fiscal608Service service,EmpresaModuloService modulos){
  this.service=service;this.modulos=modulos;addClassNames("cc-page","cc-fiscal-606","cc-fiscal-608");setWidthFull();setPadding(false);
  var historial=new AppActionButton(ActionType.VIEW,ButtonSize.MAIN,"Historial de generaciones 608",e->historial(0));var reloj=VaadinIcon.CLOCK.create();reloj.addClassName("cc-action-icon");historial.setIcon(reloj);
  preview=new AppActionButton(ActionType.VIEW,ButtonSize.MAIN,"Vista previa 608",e->preview());preview.setEnabled(false);
  generar=new AppActionButton(ActionType.CREATE_INVOICE,ButtonSize.MAIN,"Generar 608",e->confirmar());generar.setVisible(permiso("generar"));generar.setEnabled(false);
  add(new AppPageHeader("608 — COMPROBANTES FISCALES ANULADOS","Consulta, valida y genera los comprobantes fiscales anulados del período seleccionado."));var acciones=new Div(historial,preview,generar);acciones.addClassName("cc-606-header-actions");
  periodo.setValue(YearMonth.now(ZoneId.of("America/Santo_Domingo")).format(MES));periodo.setRequired(true);periodo.setPlaceholder("MM/YYYY");
  motivo.setPlaceholder("Todos");motivo.setClearButtonVisible(true);motivo.setItemLabelGenerator(m->m.codigo()+" — "+m.nombre());
  tipo.setPlaceholder("Todos");tipo.setClearButtonVisible(true);tipo.setItemLabelGenerator(t->t.nombre()+" ("+t.prefijo()+")");
  buscar.setPlaceholder("NCF...");buscar.setClearButtonVisible(true);buscar.setValueChangeMode(ValueChangeMode.LAZY);
  var filtros=new Div(periodo,motivo,tipo,buscar);filtros.addClassName("cc-606-filtros");
  periodo.addValueChangeListener(e->{if(e.isFromClient()){catalogos();reset();}});motivo.addValueChangeListener(e->{if(e.isFromClient())reset();});tipo.addValueChangeListener(e->{if(e.isFromClient())reset();});buscar.addValueChangeListener(e->{if(e.isFromClient())reset();});
  grid.addColumn(r->texto(r.origen().ncf())).setHeader("NCF").setAutoWidth(true);grid.addColumn(r->fecha(r.origen().fecha())).setHeader("Fecha anulación").setAutoWidth(true);
  grid.addColumn(r->texto(r.origen().motivoNombre())).setHeader("Tipo de anulación").setFlexGrow(1);grid.addColumn(r->texto(r.origen().modulo())).setHeader("Origen").setAutoWidth(true);
  grid.addComponentColumn(r->new AppActionButton(ActionType.VIEW,ButtonSize.GRID_ACTION,"Ver comprobante anulado",e->detalle(r.origen().id()))).setHeader("Acc.").setAutoWidth(true).setFlexGrow(0);
  grid.setEmptyStateText("No existen comprobantes fiscales anulados para el período seleccionado.");resumen.addClassName("cc-606-summary");validacion.addClassName("cc-606-validation");validacion.getElement().setAttribute("role","status");validacion.getElement().setAttribute("aria-live","polite");contexto.addClassName("cc-606-context");
  var operaciones=new Div(new H2("COMPROBANTES ANULADOS"),contexto,grid,paginacion);operaciones.addClassName("cc-606-operations");descarga.setText("Descargar archivo 608");descarga.setVisible(false);
  var nota=new Paragraph("El archivo TXT generado debe ser presentado posteriormente mediante el proceso fiscal correspondiente.");nota.addClassName("cc-606-note");add(filtros,acciones,resumen,operaciones,validacion,descarga,nota);
 }
 @Override public void beforeEnter(BeforeEnterEvent e){if(!modulos.habilitado("FISCAL")||!permiso("ver")){Notification.show("No tienes permiso para acceder a esta opción.");e.rerouteTo(DashboardView.class);return;}catalogos();cargar();}
 private void catalogos(){try{motivo.clear();tipo.clear();motivo.setItems(service.motivos(mes()));tipo.setItems(service.tipos());}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible cargar el catálogo fiscal del período.");}}
 private YearMonth mes(){try{return YearMonth.parse(periodo.getValue(),MES);}catch(RuntimeException ex){throw new ReglaNegocioException("Indica un período válido en formato MM/YYYY.");}}
 private void reset(){paginacion.reset();descarga.setVisible(false);cargar();}
 void cargar(){getElement().setAttribute("aria-busy","true");try{
  var p=paginacion.currentRequest();var consulta=service.consultar(new Filtro(mes(),motivo.getValue()==null?null:motivo.getValue().codigo(),tipo.getValue()==null?null:tipo.getValue().id(),buscar.getValue(),p.page(),p.size()));var r=consulta.resumen();grid.setItems(consulta.registros());paginacion.setTotal(consulta.total());
  resumen.removeAll();var indicadores=new Div(indicador("Comprobantes anulados",Long.toString(r.comprobantes())),indicador("Con errores",Long.toString(r.errores())),indicador("Con advertencias",Long.toString(r.advertencias())),indicador("Validación",r.errores()>0?"✕ Con errores":r.advertencias()>0?"⚠ Con advertencias":"✓ Sin errores"));indicadores.addClassName("cc-606-indicators");var proceso=new Div(new Span("Estado 608"),new Span("● "+r.estado()));proceso.addClassName("cc-606-process");resumen.add(new H2("RESUMEN DEL PERÍODO"),indicadores,proceso);
  contexto.setText(consulta.total()==r.comprobantes()?"":"La tabla muestra "+consulta.total()+" de "+r.comprobantes()+" comprobantes. El resumen y el TXT utilizan el período completo.");
  boolean disponible=r.motivo().isEmpty();generar.setEnabled(disponible&&permiso("generar"));preview.setEnabled(disponible);generar.setTooltipText(disponible?"Generar 608":r.motivo());preview.setTooltipText(disponible?"Vista previa 608":"Vista previa 608: "+r.motivo());
  validacion.removeAll();validacion.removeClassNames("cc-606-validation-error","cc-606-validation-warning");long problemas=r.errores()+r.advertencias();if(problemas==0)validacion.add(new Span("✓ Sin errores ni advertencias para el período seleccionado."));else{validacion.addClassName(r.errores()>0?"cc-606-validation-error":"cc-606-validation-warning");validacion.add(new Span((r.errores()>0?"✕ ":"⚠ ")+"VALIDACIÓN — "+problemas+" comprobantes requieren revisión."));var ver=new Button("Ver incidencias",e->incidencias(0));ver.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);validacion.add(ver);}
 }catch(RuntimeException ex){generar.setEnabled(false);preview.setEnabled(false);descarga.setVisible(false);validacion.removeAll();validacion.addClassName("cc-606-validation-error");validacion.add(new Span("No fue posible consultar las anulaciones del período."));UiErrorHandler.show(ex,"No fue posible consultar el 608.");}finally{getElement().setAttribute("aria-busy","false");}}
 private static Div indicador(String nombre,String valor){var l=new Span(nombre);l.addClassName("cc-606-indicator-label");var v=new Span(valor);v.addClassName("cc-606-indicator-value");var d=new Div(l,v);d.addClassName("cc-606-indicator");return d;}
 private void detalle(UUID id){try{var r=service.detalle(mes(),id);var a=r.origen();var d=dialog("COMPROBANTE FISCAL ANULADO");var info=new AppDetailSection("INFORMACIÓN GENERAL").field("NCF",texto(a.ncf())).field("Fecha emisión",fecha(a.emision())).field("Fecha anulación",fecha(a.fecha())).field("Tipo comprobante",texto(a.tipoNombre())).field("Tipo de anulación",a.motivoCodigo()+" — "+texto(a.motivoNombre())).field("Documento origen",texto(a.modulo())).field("Número documento",texto(a.numero())).field("Estado","ANULADO");info.addClassName("cc-detail-four");d.add(info,new AppDetailSection("OBSERVACIÓN").field("Observación",texto(a.observacion())));if(!r.incidencias().isEmpty()){d.add(new H3("VALIDACIÓN"));r.incidencias().forEach(i->d.add(new Paragraph((i.bloqueante()?"✕ ":"⚠ ")+i.mensaje())));}d.getFooter().add(new AppActionButton(ActionType.CLOSE,ButtonSize.MAIN,"Cerrar",e->d.close()));d.open();}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible consultar el comprobante anulado.");}}
 private void preview(){try{var a=service.previsualizar(mes());var d=dialog("VISTA PREVIA 608");var txt=new TextArea("Contenido TXT del período completo");txt.setReadOnly(true);txt.setValue(new String(a.contenido(),java.nio.charset.StandardCharsets.US_ASCII));txt.setWidthFull();txt.setHeight("min(55vh,500px)");d.add(txt);d.getFooter().add(new AppActionButton(ActionType.CLOSE,ButtonSize.MAIN,"Cerrar",e->d.close()));d.open();}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible obtener la vista previa del 608.");}}
 private void confirmar(){var d=new ConfirmDialog();d.setHeader("GENERAR 608");d.setText("Se validarán todos los comprobantes anulados del período, independientemente de los filtros y de la página visible. Generar no equivale a presentar el archivo.");d.setCancelable(true);d.setCancelText("Cancelar");d.setConfirmText("Generar");UUID clave=UUID.randomUUID();d.addConfirmListener(e->{generar.setEnabled(false);try{var g=service.generar(new Generar(mes(),clave));cargar();descarga.setHref("api/fiscal/608/history/"+g.id()+"/download");descarga.getElement().setAttribute("download",true);descarga.setVisible(true);}catch(RuntimeException ex){cargar();UiErrorHandler.show(ex,"No fue posible generar el 608.");}});d.open();}
 private void incidencias(int pagina){try{var resultado=service.incidencias(mes(),pagina);var d=dialog("VALIDACIÓN DEL 608");d.add(new Paragraph(resultado.total()+" comprobantes del período requieren revisión."));for(var r:resultado.registros()){d.add(new H3(texto(r.origen().ncf())+" / "+texto(r.origen().numero())));r.incidencias().forEach(i->d.add(new Paragraph((i.bloqueante()?"✕ Error — ":"⚠ Advertencia — ")+i.mensaje())));}if(pagina>0)d.getFooter().add(new AppActionButton(ActionType.BACK,ButtonSize.MAIN,"Página anterior",e->{d.close();incidencias(pagina-1);}));if(((long)pagina+1)*10<resultado.total())d.getFooter().add(new AppActionButton(ActionType.VIEW,ButtonSize.MAIN,"Página siguiente",e->{d.close();incidencias(pagina+1);}));d.getFooter().add(new AppActionButton(ActionType.CLOSE,ButtonSize.MAIN,"Cerrar",e->d.close()));d.open();}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible consultar las incidencias.");}}
 private void historial(int pagina){try{var filas=service.historial(mes(),pagina);var d=dialog("HISTORIAL DE GENERACIONES 608");for(var g:filas){d.add(new Paragraph(g.fecha().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))+" — "+g.registros()+" comprobantes — "+g.versionFormato()+" — SHA-256: "+g.hash()));if(permiso("generar"))d.add(new Anchor("api/fiscal/608/history/"+g.id()+"/download","Descargar generación"));}if(filas.isEmpty())d.add(new Paragraph("No existen generaciones para este período."));if(pagina>0)d.getFooter().add(new AppActionButton(ActionType.BACK,ButtonSize.MAIN,"Página anterior",e->{d.close();historial(pagina-1);}));if(filas.size()==10)d.getFooter().add(new AppActionButton(ActionType.VIEW,ButtonSize.MAIN,"Página siguiente",e->{d.close();historial(pagina+1);}));d.getFooter().add(new AppActionButton(ActionType.CLOSE,ButtonSize.MAIN,"Cerrar",e->d.close()));d.open();}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible consultar el historial.");}}
 private static boolean permiso(String accion){return TenantContext.principalActual().permisos().contains("fiscal_608."+accion);}
 private static Dialog dialog(String titulo){var d=new Dialog();d.setHeaderTitle(titulo);d.setWidth("min(1120px,96vw)");d.setMaxHeight("92vh");return d;}
 private static String texto(String v){return v==null||v.isBlank()?"—":v;}
 private static String fecha(LocalDate f){return f==null?"—":f.format(FECHA);}
}
