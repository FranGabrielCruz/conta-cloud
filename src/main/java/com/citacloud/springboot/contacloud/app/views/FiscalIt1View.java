package com.citacloud.springboot.contacloud.app.views;

import com.citacloud.springboot.contacloud.app.dto.FiscalIt1Dto.*;
import com.citacloud.springboot.contacloud.app.services.*;
import com.citacloud.springboot.contacloud.app.security.TenantContext;
import com.citacloud.springboot.contacloud.app.errors.UiErrorHandler;
import com.citacloud.springboot.contacloud.app.views.components.*;
import com.vaadin.flow.component.*;
import com.vaadin.flow.component.html.*;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.tabs.*;
import com.vaadin.flow.router.*;
import jakarta.annotation.security.PermitAll;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.*;

@Route(value="fiscal/it-1",layout=MainLayout.class)
@PageTitle("IT-1 | ContaCloud") @PermitAll
public class FiscalIt1View extends VerticalLayout implements BeforeEnterObserver {
    private final FiscalIt1Service service;
    private final EmpresaModuloService modules;
    private final TextField period=new TextField("Período");
    private final Div summary=new Div(),status=new Div(),groups=new Div();
    private final AppGrid<Hecho> facts=new AppGrid<>(Hecho.class);
    private final AppPagination pagination;
    private final AppActionButton preview,prepare;
    private Consulta current;
    private boolean restoring;
    private static final DateTimeFormatter MONTH=DateTimeFormatter.ofPattern("MM/yyyy"),DATE=DateTimeFormatter.ofPattern("dd/MM/yyyy"),STAMP=DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    public FiscalIt1View(FiscalIt1Service service,EmpresaModuloService modules) {
        this.service=service;this.modules=modules;
        addClassNames("cc-page","cc-fiscal-it1");setWidthFull();setPadding(false);setSpacing(false);setAlignItems(Alignment.STRETCH);
        var history=new AppActionButton(ActionType.VIEW,ButtonSize.MAIN,"Historial IT-1",e->history(0));
        var clock=VaadinIcon.TIME_BACKWARD.create();clock.addClassName("cc-action-icon");history.setIcon(clock);
        preview=new AppActionButton(ActionType.VIEW,ButtonSize.MAIN,"Vista previa IT-1",e->preview());
        preview.setVisible(has("preview"));preview.setEnabled(false);
        prepare=new AppActionButton(ActionType.CREATE_INVOICE,ButtonSize.MAIN,"Preparar IT-1",e->{});prepare.setEnabled(false);
        add(new AppPageHeader("IT-1 — DECLARACIÓN JURADA DE ITBIS","Consulta, valida y prepara la declaración mensual de ITBIS del período seleccionado.",history,preview,prepare));
        period.setRequired(true);period.setValue(YearMonth.now(ZoneId.of("America/Santo_Domingo")).format(MONTH));period.setPlaceholder("MM/YYYY");
        period.addValueChangeListener(e->{if(!restoring)refresh();});
        var refresh=new AppActionButton(ActionType.REFRESH,ButtonSize.MAIN,"Actualizar consulta",e->refresh());
        var filters=new Div(period,refresh);filters.addClassName("cc-it1-filters");
        summary.addClassName("cc-it1-card");status.addClassName("cc-it1-status");status.getElement().setAttribute("role","status");status.getElement().setAttribute("aria-live","polite");
        groups.addClassName("cc-it1-card");
        facts.addColumn(h->label(h.origen())+" · "+label(h.evento())).setHeader("Origen / evento").setAutoWidth(true).setFlexGrow(2);
        facts.addColumn(Hecho::numero).setHeader("Documento").setAutoWidth(true);
        facts.addColumn(h->h.fecha()==null?"—":h.fecha().format(DATE)).setHeader("Fecha del evento observado").setAutoWidth(true);
        facts.addColumn(Hecho::moneda).setHeader("Moneda").setAutoWidth(true);
        facts.addColumn(h->money(h.importe())).setHeader("Importe de origen").setTextAlign(com.vaadin.flow.component.grid.ColumnTextAlign.END).setAutoWidth(true);
        facts.addComponentColumn(h->new AppActionButton(ActionType.VIEW,ButtonSize.GRID_ACTION,"Ver hecho fiscal",e->detail(h))).setHeader("Acc.").setAutoWidth(true).setFlexGrow(0);
        facts.setEmptyStateText("No se observaron eventos locales. Esto no acredita un período sin operaciones.");
        pagination=new AppPagination(r->load());
        var records=new Div(new H2("HECHOS OBSERVADOS"),new Paragraph("Fechas e importes de origen. Su reconocimiento tributario, deducibilidad y conversión fiscal requieren reglas verificadas."),facts,pagination);records.addClassName("cc-it1-card");
        add(filters,summary,groups,records);
    }
    @Override public void beforeEnter(BeforeEnterEvent event) {
        if(!modules.habilitado("FISCAL")||!has("ver")){event.rerouteTo(DashboardView.class);return;}
        FiscalConfigurationNavigation.period(event.getLocation().getQueryParameters()).ifPresent(p->{restoring=true;period.setValue(p.format(MONTH));restoring=false;});
        refresh();
    }
    private YearMonth month(){try{return YearMonth.parse(period.getValue(),MONTH);}catch(RuntimeException ex){throw new ReglaNegocioException("Indica un período válido en formato MM/YYYY.");}}
    void refresh(){
        getElement().setAttribute("aria-busy","true");current=null;summary.removeAll();groups.removeAll();facts.setItems(List.of());preview.setEnabled(false);prepare.setEnabled(false);
        try{service.actualizar(month());pagination.reset();load();}
        catch(RuntimeException ex){current=null;summary.removeAll();groups.removeAll();facts.setItems(List.of());pagination.setTotal(0);summary.add(new Paragraph("No fue posible consultar el período. No se muestran importes calculados."));UiErrorHandler.show(ex,"No fue posible actualizar la consulta IT-1.");}
        finally{getElement().setAttribute("aria-busy","false");}
    }
    void load(){
        try{
            current=service.consultar(month(),pagination.currentRequest().page());
            facts.setItems(current.hechos().registros());pagination.setTotal(current.hechos().total());
            preview.setEnabled(has("preview"));prepare.setEnabled(false);render();
        }catch(RuntimeException ex){preview.setEnabled(false);UiErrorHandler.show(ex,"No fue posible consultar los hechos IT-1.");}
    }
    private void render(){
        var c=current.snapshot().contexto();summary.removeAll();
        summary.add(new H2("LIQUIDACIÓN PROPIA — PERÍODO COMPLETO"),concepts(c.liquidacionPropia()),new H2("RETENCIONES Y PERCEPCIONES COMO AGENTE"),concepts(c.agente()));
        status.removeAll();String message=current.obsoleto()?"La información fiscal cambió desde la última consulta. Actualiza para observar la revisión vigente.":c.mensaje();
        status.add(new Span(message));boolean configure=!current.obsoleto()&&c.incidencias().stream().anyMatch(i->"CONFIGURACION_FISCAL".equals(i.accion())&&FiscalConfigurationNavigation.configurable(i.codigo()))&&FiscalConfigurationNavigation.canEdit()&&modules.habilitado("CONFIGURACION");
        status.add(new FiscalIssueActions(current.obsoleto()||!c.incidencias().isEmpty(),configure,"it-1",month(),()->incidents()));
        summary.add(status,new Paragraph(c.alcance()));
        groups.removeAll();groups.add(new H2("COBERTURA DE FUENTES"));
        for(var item:c.cobertura())groups.add(new Paragraph(item.fuente()+": incompleta. "+item.causa()));
        groups.add(new H2("RESUMEN DE EVENTOS OBSERVADOS POR MONEDA"),new Paragraph("Los impuestos de origen pueden incluir conceptos distintos de ITBIS. Estos importes no son una liquidación ni se suman entre monedas o eventos."));
        var observed=new AppGrid<Grupo>(Grupo.class);observed.addColumn(g->label(g.origen())).setHeader("Origen").setAutoWidth(true).setFlexGrow(2);observed.addColumn(g->label(g.evento())).setHeader("Evento").setAutoWidth(true);observed.addColumn(Grupo::moneda).setHeader("Moneda").setAutoWidth(true);
        observed.addColumn(g->label(g.estado())).setHeader("Estado de origen").setAutoWidth(true);observed.addColumn(Grupo::hechos).setHeader("Eventos").setAutoWidth(true);observed.addColumn(g->money(g.impuestos())).setHeader("Impuestos de origen").setAutoWidth(true).setTextAlign(com.vaadin.flow.component.grid.ColumnTextAlign.END);observed.addColumn(g->money(g.importe())).setHeader("Importe de origen").setAutoWidth(true).setTextAlign(com.vaadin.flow.component.grid.ColumnTextAlign.END);var summaryRows=current.observados();var summaryPager=new AppPagination(r->observed.setItems(summaryRows.stream().skip((long)r.page()*r.size()).limit(r.size()).toList()));summaryPager.setTotal(summaryRows.size());observed.setItems(summaryRows.stream().limit(10).toList());groups.add(observed,summaryPager);
    }
    private static Div concepts(List<Concepto> data){var row=new Div();row.addClassName("cc-it1-concepts");for(var item:data){var d=new Div(new Span(item.etiqueta()),new Span(money(item.valor())));d.addClassName("cc-it1-indicator");row.add(d);}return row;}
    private void incidents(){if(current==null)return;var d=dialog("INCIDENCIAS — PERÍODO COMPLETO");int count=current.obsoleto()?1:current.snapshot().contexto().incidencias().size();d.add(new Paragraph(count+(count==1?" incidencia del período.":" incidencias del período.")));
        if(current.obsoleto())d.add(new Paragraph("La consulta quedó desactualizada. Usa Actualizar consulta para volver a observar los hechos."));
        for(var i:current.obsoleto()?List.<Incidencia>of():current.snapshot().contexto().incidencias()){d.add(new AppDetailSection("INCIDENCIA").field("Descripción",i.mensaje()).field("Severidad","ERROR".equals(i.severidad())?"Error":"Advertencia").field("Bloquea preparación",i.bloqueaPreparacion()?"Sí":"No"));if("CONFIGURACION_FISCAL".equals(i.accion())&&FiscalConfigurationNavigation.canEdit()&&modules.habilitado("CONFIGURACION"))d.add(FiscalIssueActions.configurationButton("it-1",month()));}
        close(d);d.open();
    }
    private void detail(Hecho row){try{var h=service.detalle(current.snapshot().id(),row.id());var d=dialog("HECHO FISCAL OBSERVADO");var section=new AppDetailSection("ORIGEN Y TRAZABILIDAD").field("Origen",label(h.origen())).field("Documento",h.numero()).field("Evento",label(h.evento())).field("Estado de origen",label(h.estado())).field("Fecha observada",h.fecha()==null?"Pendiente":h.fecha().format(DATE)).field("Moneda",h.moneda()).field("Importe de origen",money(h.importe())).field("Base registrada",money(h.base())).field("Impuestos registrados",money(h.impuestos()));section.addClassName("cc-it1-detail");d.add(section,new Paragraph("La base e impuestos registrados no acreditan deducibilidad ni reconocimiento tributario."));var j=tools.jackson.databind.json.JsonMapper.builder().build().readTree(h.evidencia());if(j.hasNonNull("ncf")||j.hasNonNull("encf"))d.add(new AppDetailSection("COMPROBANTE").field("NCF",j.path("ncf").asText("—")).field("e-NCF",j.path("encf").asText("—")));if(j.has("tipoImpuesto"))d.add(new AppDetailSection("RETENCIÓN").field("Tipo",j.path("tipoImpuesto").asText()).field("Dirección",j.path("direccion").asText()));if(h.relacionado()!=null)d.add(new Paragraph("El evento conserva una relación explícita con su documento o hecho de origen."));var lines=j.path("impuestosHistoricos");if(lines.isArray()&&!lines.isEmpty()){var grid=new AppGrid<tools.jackson.databind.JsonNode>(tools.jackson.databind.JsonNode.class);grid.addColumn(x->x.path("nombreHistorico").asText("Pendiente")).setHeader("Impuesto histórico").setAutoWidth(true);grid.addColumn(x->x.path("tasaHistorica").asText("—")).setHeader("Tasa de origen").setAutoWidth(true);grid.addColumn(x->x.path("importe").asText("—")).setHeader("Importe de origen").setAutoWidth(true);var list=new ArrayList<tools.jackson.databind.JsonNode>();lines.forEach(list::add);var pager=new AppPagination(r->grid.setItems(list.stream().skip((long)r.page()*r.size()).limit(r.size()).toList()));pager.setTotal(list.size());grid.setItems(list.stream().limit(10).toList());d.add(grid,pager);}close(d);d.open();}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible consultar el origen fiscal.");}}
    private void preview(){if(current==null)return;try{var snapshot=service.vistaPrevia(current.snapshot().id());var d=dialog("VISTA PREVIA IT-1 — CONSULTA INCOMPLETA");d.add(new Paragraph(snapshot.contexto().alcance()));var a=new Tab("Anexo A");var it1=new Tab("IT-1");var tabs=new Tabs(a,it1);var content=new Div();Runnable render=()->{content.removeAll();if(tabs.getSelectedTab()==a)content.add(new Paragraph("Anexo A pendiente de contrato de casillas, perfil y reglas verificadas. No se trasladan los totales visuales de 606/607 ni se presume una precarga de OFV."));else content.add(concepts(snapshot.contexto().liquidacionPropia()),concepts(snapshot.contexto().agente()));};tabs.addSelectedChangeListener(e->render.run());d.add(tabs,content,new Paragraph("Actividad, anexos obligatorios y liquidación pendientes de validación fiscal. Preparación interna no habilitada."));render.run();close(d);d.open();}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible abrir la vista previa IT-1.");}}
    private void history(int page){try{var data=service.historial(month(),page);var d=dialog("HISTORIAL IT-1");d.add(new Paragraph("Consultas conservadas. No son declaraciones preparadas, presentadas ni aceptadas."));var grid=new AppGrid<Snapshot>(Snapshot.class);grid.addColumn(s->s.corte().atZoneSameInstant(ZoneId.of("America/Santo_Domingo")).format(STAMP)).setHeader("Fecha").setAutoWidth(true);grid.addColumn(Snapshot::nombreAutor).setHeader("Usuario").setAutoWidth(true);grid.addColumn(s->"Consulta incompleta").setHeader("Estado interno").setAutoWidth(true);grid.addComponentColumn(s->new AppActionButton(ActionType.VIEW,ButtonSize.GRID_ACTION,"Ver consulta histórica",e->{d.close();historical(s.id());})).setHeader("Acc.").setAutoWidth(true).setFlexGrow(0);grid.setItems(data.registros());d.add(grid);if(page>0)d.getFooter().add(new AppActionButton(ActionType.BACK,ButtonSize.MAIN,"Página anterior",e->{d.close();history(page-1);}));if((long)(page+1)*10<data.total())d.getFooter().add(new AppActionButton(ActionType.VIEW,ButtonSize.MAIN,"Página siguiente",e->{d.close();history(page+1);}));close(d);d.open();}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible consultar el historial IT-1.");}}
    private void historical(UUID id){try{var s=service.historico(id);var d=dialog("CONSULTA HISTÓRICA IT-1");d.add(new AppDetailSection("CONSULTA CONSERVADA").field("Período",s.periodo().format(MONTH)).field("Usuario",s.nombreAutor()).field("Estado","Consulta incompleta"),new Paragraph(s.contexto().alcance()),concepts(s.contexto().liquidacionPropia()),concepts(s.contexto().agente()));var grid=new AppGrid<Hecho>(Hecho.class);grid.addColumn(h->label(h.origen())).setHeader("Origen").setAutoWidth(true);grid.addColumn(Hecho::numero).setHeader("Documento").setAutoWidth(true);grid.addColumn(Hecho::moneda).setHeader("Moneda").setAutoWidth(true);grid.addColumn(h->money(h.importe())).setHeader("Importe de origen").setAutoWidth(true);var pager=new AppPagination(r->grid.setItems(service.hechosHistoricos(id,r.page()).registros()));var rows=service.hechosHistoricos(id,0);pager.setTotal(rows.total());grid.setItems(rows.registros());d.add(grid,pager);close(d);d.open();}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible abrir la consulta histórica.");}}
    private static String label(String value){if(value==null)return "—";return switch(value){
 case "VENTA"->"Venta";case "COMPRA"->"Compra";case "NOTA_CREDITO_VENTA"->"Nota de crédito de venta";case "NOTA_CREDITO_COMPRA"->"Nota de crédito de compra";case "NOTA_DEBITO_VENTA"->"Nota de débito de venta";
 case "COBRO"->"Cobro";case "PAGO"->"Pago";case "EMISION"->"Emisión";case "NOTA"->"Nota";case "EMISION_NOTA"->"Emisión de nota";case "CONFIRMACION_NOTA"->"Confirmación de nota";case "RETENCION"->"Retención";case "REVERSO"->"Reverso";
 case "RETENCION_SUFRIDA_ITBIS"->"ITBIS sufrido";case "RETENCION_PRACTICADA_ITBIS"->"ITBIS practicado";case "RETENCION_SUFRIDA_ISR"->"ISR sufrido";case "RETENCION_PRACTICADA_ISR"->"ISR practicado";
 case "REVERSO_RETENCION_SUFRIDA_ITBIS"->"Reverso de ITBIS sufrido";case "REVERSO_RETENCION_PRACTICADA_ITBIS"->"Reverso de ITBIS practicado";case "REVERSO_RETENCION_SUFRIDA_ISR"->"Reverso de ISR sufrido";case "REVERSO_RETENCION_PRACTICADA_ISR"->"Reverso de ISR practicado";
 case "CONFIRMED"->"Confirmado";case "VOIDED"->"Anulado";case "REGISTERED"->"Registrado";case "AVAILABLE"->"Disponible";case "APPLIED","APLICADA"->"Aplicado";case "PARTIALLY_APPLIED"->"Aplicado parcialmente";case "REVERTIDA"->"Revertido";
 default->"Origen pendiente de clasificación";};}
    private static String money(BigDecimal value){return value==null?"—":new DecimalFormat("#,##0.00",DecimalFormatSymbols.getInstance(Locale.US)).format(value);}
    private static Dialog dialog(String title){var d=new Dialog();d.setHeaderTitle(title);d.setWidth("min(1120px,96vw)");return d;}
    private static void close(Dialog d){var b=new AppActionButton(ActionType.CLOSE,ButtonSize.MAIN,"Cerrar",e->d.close());b.getStyle().set("margin-left","auto");d.getFooter().add(b);}
    private static boolean has(String permission){return TenantContext.principalActual().permisos().contains("fiscal_it1."+permission);}
}
