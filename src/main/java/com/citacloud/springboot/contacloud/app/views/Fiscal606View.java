package com.citacloud.springboot.contacloud.app.views;

import com.citacloud.springboot.contacloud.app.dto.Fiscal606Dto.*;
import com.citacloud.springboot.contacloud.app.services.*;
import com.citacloud.springboot.contacloud.app.security.TenantContext;
import com.citacloud.springboot.contacloud.app.errors.UiErrorHandler;
import com.citacloud.springboot.contacloud.app.views.components.*;
import com.vaadin.flow.component.*;import com.vaadin.flow.component.html.*;import com.vaadin.flow.component.orderedlayout.*;
import com.vaadin.flow.component.combobox.ComboBox;import com.vaadin.flow.component.textfield.TextField;import com.vaadin.flow.component.textfield.TextArea;import com.vaadin.flow.component.button.Button;import com.vaadin.flow.component.button.ButtonVariant;import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.dialog.Dialog;import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.data.value.ValueChangeMode;import com.vaadin.flow.router.*;
import jakarta.annotation.security.PermitAll;
import java.util.*;import java.math.BigDecimal;import java.time.*;import java.time.format.DateTimeFormatter;

@Route(value="fiscal/606",layout=MainLayout.class) @PageTitle("606 | ContaCloud") @PermitAll
public class Fiscal606View extends VerticalLayout implements BeforeEnterObserver {
 private final Fiscal606Service service;private final EmpresaModuloService modulos;
 private final TextField periodo=new TextField("Período"),buscar=new TextField("Buscar");
 private final ComboBox<Estado> estado=new ComboBox<>("Estado");private final ComboBox<Proveedor> proveedor=new ComboBox<>("Proveedor");
 private final AppGrid<Registro> grid=new AppGrid<>(Registro.class);private final AppPagination paginacion=new AppPagination(r->cargar());
 private final Div resumen=new Div(),incidencias=new Div();private final Span contexto=new Span();
 private final AppActionButton generar,vistaPrevia;private final Anchor descarga=new Anchor();
 private static final DateTimeFormatter MES=DateTimeFormatter.ofPattern("MM/yyyy"),FECHA=DateTimeFormatter.ofPattern("dd/MM/yyyy");
 public Fiscal606View(Fiscal606Service service,EmpresaModuloService modulos){this.service=service;this.modulos=modulos;addClassNames("cc-page","cc-fiscal-606");setPadding(false);setWidthFull();
  generar=new AppActionButton(ActionType.CREATE_INVOICE,ButtonSize.MAIN,"Generar 606",e->confirmar());generar.setEnabled(false);generar.setVisible(permiso("generar"));
  var historial=new AppActionButton(ActionType.VIEW,ButtonSize.MAIN,"Historial de generaciones",e->historial(0));var reloj=VaadinIcon.CLOCK.create();reloj.addClassName("cc-action-icon");historial.setIcon(reloj);
  vistaPrevia=new AppActionButton(ActionType.VIEW,ButtonSize.MAIN,"Vista previa 606",e->vistaPrevia());vistaPrevia.setEnabled(false);
  add(new AppPageHeader("606 — COMPRAS DE BIENES Y SERVICIOS","Consulta, valida y genera la información fiscal de compras del período seleccionado."));var acciones=new Div(historial,vistaPrevia,generar);acciones.addClassName("cc-606-header-actions");
  periodo.setValue(YearMonth.now().format(MES));periodo.setRequired(true);periodo.setPlaceholder("MM/YYYY");estado.setItems(Estado.values());estado.setItemLabelGenerator(Fiscal606View::estado);estado.setClearButtonVisible(true);estado.setPlaceholder("Todos");
  proveedor.setPageSize(25);proveedor.setItems(q->service.proveedores(q.getFilter().orElse(""),q.getPage()).stream());proveedor.setClearButtonVisible(true);proveedor.setPlaceholder("Todos");
  buscar.setPlaceholder("RNC, NCF, proveedor...");buscar.setMaxLength(200);buscar.setValueChangeMode(ValueChangeMode.LAZY);buscar.setClearButtonVisible(true);
  var filtros=new Div(periodo,estado,proveedor,buscar);filtros.addClassName("cc-606-filtros");
  grid.addColumn(r->texto(r.origen().identificacion())).setHeader("RNC/Cédula").setAutoWidth(true);
  grid.addColumn(r->texto(r.origen().proveedor())).setHeader("Proveedor").setFlexGrow(1).setAutoWidth(true);
  grid.addColumn(r->texto(r.origen().ncf())).setHeader("NCF").setAutoWidth(true);grid.addColumn(r->fecha(r.origen().fecha())).setHeader("Fecha").setAutoWidth(true);
  importe(r->r.origen().bienes(),"Bienes");importe(r->r.origen().servicios(),"Servicios");importe(Registro::itbis,"ITBIS");importe(r->r.origen().retenidoItbis().add(r.origen().retenidoIsr()),"Ret.");
  grid.addComponentColumn(r->new AppActionButton(ActionType.VIEW,ButtonSize.GRID_ACTION,"Ver registro 606",e->detalle(r.origen().id()))).setHeader("Acc.").setAutoWidth(true).setFlexGrow(0);
  resumen.addClassName("cc-606-summary");resumen.setWidthFull();incidencias.addClassName("cc-606-validation");incidencias.getElement().setAttribute("role","status");incidencias.getElement().setAttribute("aria-live","polite");
  descarga.setText("Descargar archivo 606");descarga.setVisible(false);contexto.addClassName("cc-606-context");
  var operaciones=new Div(new H2("OPERACIONES REPORTABLES"),contexto,grid,paginacion);operaciones.addClassName("cc-606-operations");
  var nota=new Paragraph("El archivo TXT generado debe ser validado y presentado posteriormente según el proceso fiscal aplicable.");nota.addClassName("cc-606-note");
  add(filtros,acciones,resumen,operaciones,incidencias,descarga,nota);
  for(Component campo:List.of(periodo,estado,proveedor,buscar))campo.getElement().executeJs("this.addEventListener('change', () => this.closest('.cc-fiscal-606')?.setAttribute('aria-busy','true'))");
  periodo.addValueChangeListener(e->reset());estado.addValueChangeListener(e->reset());proveedor.addValueChangeListener(e->reset());buscar.addValueChangeListener(e->reset());
 }
 @Override public void beforeEnter(BeforeEnterEvent e){if(!permiso("ver")||!modulos.habilitado("FISCAL")){e.rerouteTo(DashboardView.class);return;}cargar();}
 private void importe(java.util.function.Function<Registro,BigDecimal> valor,String titulo){grid.addColumn(r->dinero(valor.apply(r))).setHeader(titulo).setAutoWidth(true).setTextAlign(com.vaadin.flow.component.grid.ColumnTextAlign.END);}
 private YearMonth mes(){try{return YearMonth.parse(periodo.getValue(),MES);}catch(RuntimeException ex){throw new ReglaNegocioException("Indica un período válido en formato MM/YYYY.");}}
 private void reset(){paginacion.reset();descarga.setVisible(false);cargar();}
 void cargar(){getElement().setAttribute("aria-busy","true");try{
   var p=paginacion.currentRequest();var consulta=service.consultar(new Filtro(mes(),estado.getValue(),proveedor.getValue()==null?null:proveedor.getValue().id(),buscar.getValue(),p.page(),p.size()));
   grid.setItems(consulta.registros());paginacion.setTotal(consulta.total());var r=consulta.resumen();
   grid.setEmptyStateText(r.registros()==0?"No existen operaciones reportables para el período seleccionado.":"No se encontraron operaciones con los filtros seleccionados.");
   contexto.setText(consulta.total()==r.registros()?"":"Mostrando "+consulta.total()+" de "+r.registros()+" operaciones del período");
   resumen.removeAll();var indicadores=new Div(indicador("Registros",Long.toString(r.registros())),indicador("Bienes",dinero(r.bienes())),indicador("Servicios",dinero(r.servicios())),indicador("ITBIS facturado",dinero(r.itbis())),indicador("Retenciones",dinero(r.retenciones())),indicador("Validación",validacion(r)));
   indicadores.addClassName("cc-606-indicators");var proceso=new Div(new Span("Estado 606"),new AppStatusBadge("● "+r.estado().replace('_',' '),r.estado().equals("GENERADO")?AppStatusBadge.Variant.SUCCESS:r.estado().equals("VALIDADO")?AppStatusBadge.Variant.PRIMARY:AppStatusBadge.Variant.NEUTRAL));proceso.addClassName("cc-606-process");
   resumen.add(new H2("RESUMEN DEL PERÍODO"),indicadores,proceso);
   boolean disponible=r.motivo().isEmpty();generar.setEnabled(permiso("generar")&&disponible);vistaPrevia.setEnabled(disponible);
   String razon=r.errores()>0?"No se puede generar el 606 porque existen registros con errores.":r.registros()==0?"No existen operaciones reportables para generar el 606.":r.motivo();
   generar.setTooltipText(disponible?"Generar 606":razon);vistaPrevia.setTooltipText(disponible?"Vista previa 606":"Vista previa 606: "+razon);
   incidencias.removeAll();incidencias.removeClassNames("cc-606-validation-error","cc-606-validation-warning");
   long revision=r.errores()+r.advertencias();if(revision==0){incidencias.add(new Span("✓ Sin errores ni advertencias para el período seleccionado."));}
   else {incidencias.addClassName(r.errores()>0?"cc-606-validation-error":"cc-606-validation-warning");incidencias.add(new Span((r.errores()>0?"✕ ":"⚠ ")+"VALIDACIÓN — "+revision+" registros requieren revisión."));var ver=new Button("Ver incidencias",e->incidencias(0));ver.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE);ver.getElement().setAttribute("aria-label","Ver incidencias");incidencias.add(ver);}
   if(permiso("generar")&&r.registros()>0&&r.errores()==0&&!r.motivo().isEmpty())incidencias.add(new Span(r.motivo()));
  }catch(RuntimeException ex){generar.setEnabled(false);vistaPrevia.setEnabled(false);descarga.setVisible(false);incidencias.removeAll();incidencias.addClassName("cc-606-validation-error");incidencias.add(new Span("No fue posible cargar la información del 606."));UiErrorHandler.show(ex,"No fue posible cargar la información del 606.");}
  finally{getElement().setAttribute("aria-busy","false");}
 }
 private static Div indicador(String etiqueta,String valor){return indicador(etiqueta,new Span(valor));}
 private static Div indicador(String etiqueta,Component valor){var label=new Span(etiqueta);label.addClassName("cc-606-indicator-label");valor.addClassName("cc-606-indicator-value");var d=new Div(label,valor);d.addClassName("cc-606-indicator");return d;}
 private static AppStatusBadge validacion(Resumen r){return new AppStatusBadge(r.errores()>0?"✕ Con errores":r.advertencias()>0?"⚠ Con advertencias":"✓ Sin errores",r.errores()>0?AppStatusBadge.Variant.DANGER:r.advertencias()>0?AppStatusBadge.Variant.WARNING:AppStatusBadge.Variant.SUCCESS);}
 private void vistaPrevia(){try{var archivo=service.previsualizar(mes());var d=new Dialog();d.setHeaderTitle("VISTA PREVIA 606 — "+mes().format(MES));d.setWidth("min(1200px,96vw)");var contenido=new TextArea("Contenido del archivo TXT del período completo");contenido.setReadOnly(true);contenido.setWidthFull();contenido.setHeight("min(55vh,500px)");contenido.setValue(new String(archivo.contenido(),java.nio.charset.StandardCharsets.US_ASCII));d.add(contenido);d.getFooter().add(new AppActionButton(ActionType.CLOSE,ButtonSize.MAIN,"Cerrar",e->d.close()));d.open();}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible obtener la vista previa del 606.");}}
 private void incidencias(int pagina){try{var resultado=service.incidencias(mes(),pagina);var d=new Dialog();d.setHeaderTitle("VALIDACIÓN DEL 606");d.setWidth("min(1000px,96vw)");d.add(new Paragraph(resultado.total()+" registros del período requieren revisión."));for(var r:resultado.registros()){var bloque=new Div();bloque.add(new H3(texto(r.origen().numero())+" / "+texto(r.origen().ncf())),new Paragraph(texto(r.origen().proveedor())));for(var i:r.incidencias())bloque.add(new Paragraph((i.bloqueante()?"✕ Error — ":"⚠ Advertencia — ")+i.codigo()+": "+i.mensaje()));d.add(bloque);}if(pagina>0)d.getFooter().add(new AppActionButton(ActionType.BACK,ButtonSize.MAIN,"Página anterior",e->{d.close();incidencias(pagina-1);}));if(((long)pagina+1)*10<resultado.total())d.getFooter().add(new AppActionButton(ActionType.VIEW,ButtonSize.MAIN,"Página siguiente",e->{d.close();incidencias(pagina+1);}));d.getFooter().add(new AppActionButton(ActionType.CLOSE,ButtonSize.MAIN,"Cerrar",e->d.close()));d.open();}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible consultar las incidencias del período.");}}
 private void confirmar(){var d=new ConfirmDialog();d.setHeader("GENERAR 606");d.setText("Se validarán todas las operaciones del período, sin limitarse a los filtros ni a la página visible. Cada confirmación crea una generación auditable.");d.setCancelable(true);d.setCancelText("Cancelar");d.setConfirmText("Generar");UUID solicitud=UUID.randomUUID();d.addConfirmListener(e->{generar.setEnabled(false);try{var g=service.generar(new Generar(mes(),solicitud));cargar();descarga.setHref("api/fiscal/606/history/"+g.id()+"/download");descarga.getElement().setAttribute("download",true);descarga.setVisible(true);}catch(RuntimeException ex){cargar();UiErrorHandler.show(ex,"No fue posible generar el 606.");}});d.open();}
 private void detalle(UUID id){try{var r=service.detalle(mes(),id);var o=r.origen();var d=new Dialog();d.setHeaderTitle("VER REGISTRO 606");d.setWidth("min(1200px,96vw)");
  d.add(seccion(new AppDetailSection("PROVEEDOR Y COMPROBANTE").field("RNC/Cédula",o.identificacion()).field("Proveedor",o.proveedor()).field("Tipo ID",r.tipoId()).field("Tipo compra",o.tipoCompra()).field("NCF",o.ncf()).field("NCF modificado",o.ncfModificado()).field("Fecha comprobante",fecha(o.fecha())).field("Fecha pago",fecha(o.pago()))),
   seccion(new AppDetailSection("IMPORTES").field("Bienes",dinero(o.bienes())).field("Servicios",dinero(o.servicios())).field("ITBIS facturado",dinero(r.itbis())).field("ITBIS retenido",dinero(o.retenidoItbis())).field("ITBIS costo",dinero(r.itbisCosto())).field("ITBIS adelantar",dinero(r.itbisAdelantar())).field("Retención ISR",dinero(o.retenidoIsr())).field("ISC",dinero(r.isc()))),
   seccion(new AppDetailSection("OTROS DATOS").field("Otros impuestos",dinero(r.otros())).field("Propina legal","0.00").field("Forma de pago",o.formaPago()).field("Validación",estado(r.estado())).field("Documento origen",o.documento()+" — "+o.numero()).field("Módulo origen",o.modulo())));
  for(var i:r.incidencias())d.add(new Paragraph(i.mensaje()));d.getFooter().add(new AppActionButton(ActionType.CLOSE,ButtonSize.MAIN,"Cerrar",e->d.close()));d.open();
 }catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible consultar el registro.");}}
 private static AppDetailSection seccion(AppDetailSection s){s.addClassName("cc-detail-four");return s;}
 private void historial(int pagina){try{var filas=service.historial(mes(),pagina);var d=new Dialog();d.setHeaderTitle("HISTORIAL DE GENERACIONES 606");d.setWidth("min(1000px,96vw)");for(var g:filas){var texto=new Paragraph(g.fecha().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))+" — "+g.registros()+" registros — "+g.versionFormato()+" — SHA-256: "+g.hash());d.add(texto);if(permiso("generar"))d.add(new Anchor("api/fiscal/606/history/"+g.id()+"/download","Descargar generación"));}if(filas.isEmpty())d.add(new Paragraph("No existen generaciones para este período."));if(pagina>0)d.getFooter().add(new AppActionButton(ActionType.BACK,ButtonSize.MAIN,"Página anterior",e->{d.close();historial(pagina-1);}));if(filas.size()==10)d.getFooter().add(new AppActionButton(ActionType.VIEW,ButtonSize.MAIN,"Página siguiente",e->{d.close();historial(pagina+1);}));d.getFooter().add(new AppActionButton(ActionType.CLOSE,ButtonSize.MAIN,"Cerrar",e->d.close()));d.open();}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible consultar el historial.");}}
 private static boolean permiso(String p){return TenantContext.principalActual().permisos().contains("fiscal_606."+p);}
 private static String texto(String s){return s==null?"—":s;}
 private static String fecha(LocalDate d){return d==null?"—":d.format(FECHA);}
 private static String dinero(BigDecimal v){return v==null?"Pendiente":String.format(Locale.US,"%,.2f",v);}
 private static String estado(Estado e){return switch(e){case VALIDO->"Válido";case ADVERTENCIA->"Con advertencias";case ERROR->"Con errores";};}
}
