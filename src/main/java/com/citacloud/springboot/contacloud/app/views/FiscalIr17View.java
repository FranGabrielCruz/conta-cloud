package com.citacloud.springboot.contacloud.app.views;

import com.citacloud.springboot.contacloud.app.dto.FiscalIr17Dto.*;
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
import java.text.*;
import java.util.*;

@Route(value="fiscal/ir-17",layout=MainLayout.class)
@PageTitle("IR-17 | ContaCloud") @PermitAll
public class FiscalIr17View extends VerticalLayout implements BeforeEnterObserver {
    private final FiscalIr17Service service;
    private final EmpresaModuloService modules;
    private final TextField period=new TextField("Período");
    private final Div summary=new Div(),status=new Div(),groups=new Div();
    private final AppGrid<Hecho> facts=new AppGrid<>(Hecho.class);
    private final AppPagination pagination;
    private final AppActionButton preview,prepare;
    private Consulta current;
    private boolean restoring;
    private static final DateTimeFormatter MONTH=DateTimeFormatter.ofPattern("MM/yyyy"),DATE=DateTimeFormatter.ofPattern("dd/MM/yyyy"),STAMP=DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    public FiscalIr17View(FiscalIr17Service service,EmpresaModuloService modules) {
        this.service=service;this.modules=modules;
        // Shared fiscal consultation layout and existing responsive tokens.
        addClassNames("cc-page","cc-fiscal-it1","cc-fiscal-ir17");setWidthFull();setPadding(false);setSpacing(false);setAlignItems(Alignment.STRETCH);
        var history=new AppActionButton(ActionType.VIEW,ButtonSize.MAIN,"Historial IR-17",e->history(0));
        var clock=VaadinIcon.TIME_BACKWARD.create();clock.addClassName("cc-action-icon");history.setIcon(clock);
        preview=new AppActionButton(ActionType.VIEW,ButtonSize.MAIN,"Vista previa IR-17",e->preview());
        preview.setVisible(has("preview"));preview.setEnabled(false);
        prepare=new AppActionButton(ActionType.CREATE_INVOICE,ButtonSize.MAIN,"Preparar IR-17",e->{});prepare.setEnabled(false);
        add(new AppPageHeader("IR-17 — OTRAS RETENCIONES Y RETRIBUCIONES COMPLEMENTARIAS","Consulta, valida y prepara la declaración correspondiente al período seleccionado.",history,preview,prepare));
        period.setRequired(true);period.setValue(YearMonth.now(ZoneId.of("America/Santo_Domingo")).format(MONTH));period.setPlaceholder("MM/YYYY");
        period.addValueChangeListener(e->{if(!restoring)refresh();});
        var refresh=new AppActionButton(ActionType.REFRESH,ButtonSize.MAIN,"Actualizar consulta",e->refresh());
        var filters=new Div(period,refresh);filters.addClassName("cc-it1-filters");
        summary.addClassName("cc-it1-card");status.addClassName("cc-it1-status");status.getElement().setAttribute("role","status");status.getElement().setAttribute("aria-live","polite");groups.addClassName("cc-it1-card");
        facts.addColumn(h->label(h.origen())).setHeader("Universo de origen").setAutoWidth(true).setFlexGrow(2);
        facts.addColumn(Hecho::numero).setHeader("Documento / pago").setAutoWidth(true);
        facts.addColumn(h->h.fecha()==null?"Pendiente":h.fecha().format(DATE)).setHeader("Fecha de origen").setAutoWidth(true);
        facts.addColumn(Hecho::moneda).setHeader("Moneda").setAutoWidth(true);
        facts.addColumn(h->money(h.importe())).setHeader("Importe observado").setTextAlign(com.vaadin.flow.component.grid.ColumnTextAlign.END).setAutoWidth(true);
        facts.addComponentColumn(h->new AppActionButton(ActionType.VIEW,ButtonSize.GRID_ACTION,"Ver hecho fiscal",e->detail(current.snapshot().id(),h))).setHeader("Acc.").setAutoWidth(true).setFlexGrow(0);
        facts.setEmptyStateText("No se observaron eventos locales. La cobertura incompleta no permite concluir que no existe obligación.");
        pagination=new AppPagination(r->load());
        var records=new Div(new H2("HECHOS Y OPERACIONES A REVISAR"),new Paragraph("Retenciones, reversos, documentos y asignaciones conservan identidades distintas. Las referencias de exterior no son otra retención ni se suman a estas."),facts,pagination);records.addClassName("cc-it1-card");
        add(filters,summary,groups,records);
    }
    @Override public void beforeEnter(BeforeEnterEvent event) {
        if(!modules.habilitado("FISCAL")||!has("ver")){event.rerouteTo(DashboardView.class);return;}
        FiscalConfigurationNavigation.period(event.getLocation().getQueryParameters()).ifPresent(p->{restoring=true;period.setValue(p.format(MONTH));restoring=false;});refresh();
    }
    private YearMonth month(){try{return YearMonth.parse(period.getValue(),MONTH);}catch(RuntimeException ex){throw new ReglaNegocioException("Indica un período válido en formato MM/YYYY.");}}
    void refresh(){
        getElement().setAttribute("aria-busy","true");clear();
        try{service.actualizar(month());pagination.reset();load();}
        catch(RuntimeException ex){clear();summary.add(new Paragraph("No fue posible consultar el período. No se muestran importes calculados."));UiErrorHandler.show(ex,"No fue posible actualizar la consulta IR-17.");}
        finally{getElement().setAttribute("aria-busy","false");}
    }
    private void clear(){current=null;summary.removeAll();groups.removeAll();facts.setItems(List.of());pagination.reset();pagination.setTotal(0);preview.setEnabled(false);prepare.setEnabled(false);}
    void load(){
        try{current=service.consultar(month(),pagination.currentRequest().page(),pagination.currentRequest().size());facts.setItems(current.hechos().registros());pagination.setTotal(current.hechos().total());preview.setEnabled(current.capacidades().puedeVistaPrevia());prepare.setEnabled(false);render();}
        catch(RuntimeException ex){clear();UiErrorHandler.show(ex,"No fue posible consultar los hechos IR-17.");}
    }
    private void render(){
        var c=current.snapshot().contexto();summary.removeAll();summary.add(new H2("RESUMEN FISCAL — PERÍODO COMPLETO"),concepts(c));
        status.removeAll();status.add(new Span(current.obsoleto()?"La información fiscal cambió desde la última consulta. Actualiza para observar la revisión vigente.":c.mensaje()));
        boolean configure=!current.obsoleto()&&c.incidencias().stream().anyMatch(i->"CONFIGURACION_FISCAL".equals(i.accion())&&FiscalConfigurationNavigation.configurable(i.codigo()))&&FiscalConfigurationNavigation.canEdit()&&modules.habilitado("CONFIGURACION");
        status.add(new FiscalIssueActions(current.obsoleto()||!c.incidencias().isEmpty(),configure,"ir-17",month(),this::incidents));
        summary.add(status,new Paragraph(c.alcance()),new Paragraph("Obligación: "+state(c.obligacion())+" · Escenario: "+state(c.soporteEscenario())+" · R9C: "+state(c.estadoR9c())+" · Validación: "+state(c.validacion())+"."));
        groups.removeAll();groups.add(new H2("COBERTURA DE FUENTES"));
        for(var item:c.cobertura())groups.add(new Paragraph(item.fuente()+": incompleta. "+item.causa()));
        groups.add(new H2("SUBTOTALES OBSERVADOS — NO SON CASILLAS IR-17"),new Paragraph("Agrupados por impuesto, dirección, concepto, evento, estado y moneda. No compensar reversos ni sumar referencias, monedas o universos distintos."));
        var grid=new AppGrid<Grupo>(Grupo.class);
        grid.addColumn(g->label(g.origen())).setHeader("Universo").setAutoWidth(true).setFlexGrow(2);
        grid.addColumn(g->g.concepto()==null?"Pendiente":g.concepto()).setHeader("Concepto histórico").setAutoWidth(true);
        grid.addColumn(g->label(g.evento())).setHeader("Evento").setAutoWidth(true);
        grid.addColumn(Grupo::moneda).setHeader("Moneda").setAutoWidth(true);
        grid.addColumn(g->label(g.estado())).setHeader("Estado").setAutoWidth(true);
        grid.addColumn(Grupo::hechos).setHeader("Hechos observados").setAutoWidth(true);
        grid.addColumn(g->money(g.base())).setHeader("Base histórica").setAutoWidth(true).setTextAlign(com.vaadin.flow.component.grid.ColumnTextAlign.END);
        grid.addColumn(g->money(g.impuestos())).setHeader("Retención observada").setAutoWidth(true).setTextAlign(com.vaadin.flow.component.grid.ColumnTextAlign.END);
        var rows=current.observados();var pager=new AppPagination(r->grid.setItems(rows.stream().skip((long)r.page()*r.size()).limit(r.size()).toList()));pager.setTotal(rows.size());grid.setItems(rows.stream().limit(10).toList());groups.add(grid,pager);
        groups.add(new H2("RETRIBUCIONES COMPLEMENTARIAS"),new Paragraph("Cobertura pendiente de una fuente operacional aprobada de beneficios y valoración. Base e impuesto: —. No se infiere cero a partir de gastos, activos o una lista vacía."));
    }
    private static Div concepts(Contexto c){var row=new Div();row.addClassName("cc-it1-concepts");var items=new ArrayList<Concepto>(c.retenciones());items.addAll(c.retribuciones());for(var item:items){var d=new Div(new Span(item.etiqueta()),new Span(money(item.valor())));d.addClassName("cc-it1-indicator");row.add(d);}return row;}
    private void incidents(){
        if(current==null)return;var d=dialog("INCIDENCIAS — PERÍODO COMPLETO");var list=current.snapshot().contexto().incidencias();d.add(new Paragraph((current.obsoleto()?1:list.size())+" incidencias del período."));
        if(current.obsoleto())d.add(new Paragraph("La consulta quedó desactualizada. Usa Actualizar consulta para observar los hechos actuales."));
        else for(var i:list){d.add(new AppDetailSection("INCIDENCIA").field("Descripción",i.mensaje()).field("Severidad","ERROR".equals(i.severidad())?"Error":"Advertencia").field("Bloquea preparación",i.bloqueaPreparacion()?"Sí":"No"));if("CONFIGURACION_FISCAL".equals(i.accion())&&FiscalConfigurationNavigation.configurable(i.codigo())&&FiscalConfigurationNavigation.canEdit()&&modules.habilitado("CONFIGURACION"))d.add(FiscalIssueActions.configurationButton("ir-17",month()));}
        close(d);d.open();
    }
    private void detail(UUID snapshot,Hecho row){
        try{var h=service.detalle(snapshot,row.id());var d=dialog("HECHO FISCAL OBSERVADO");var j=tools.jackson.databind.json.JsonMapper.builder().build().readTree(h.evidencia());
            var section=new AppDetailSection("ORIGEN Y TRAZABILIDAD").field("Universo",label(h.origen())).field("Documento / pago",h.numero()).field("Evento",label(h.evento())).field("Estado de origen",label(h.estado())).field("Fecha de origen",h.fecha()==null?"Pendiente":h.fecha().format(DATE)).field("Moneda",h.moneda()).field("Importe observado",money(h.importe())).field("Base histórica",money(h.base())).field("Retención observada",money(h.impuestos())).field("Regla histórica",j.path("nombreHistorico").asText("Pendiente")).field("Tasa histórica",j.path("tasa").asText("—")).field("Concepto histórico",j.path("concepto").asText("Pendiente"));section.addClassName("cc-it1-detail");d.add(section);
            var dates=new AppDetailSection("FECHAS Y RELACIONES DE ORIGEN");
            for(var key:List.of("fechaFiscal","fechaFiscalOriginal","fechaFactura","fechaPago","fechaReversion","fechaRegistro","fechaRegistroReversion","fechaAsignacion","fechaAnulacion"))if(j.hasNonNull(key))dates.field(dateLabel(key),dateValue(j.path(key).asText()));
            d.add(dates,new Paragraph("El evento conserva referencias al origen. La fecha de registro no sustituye la fecha fiscal. La elegibilidad, el esperado y la constancia aún requieren verificación."));
            if(j.path("sinIsrVinculado").asBoolean())d.add(new Paragraph("No se encontró ISR practicado vinculado. Revisar la operación y su exigibilidad en el origen; IR-17 no crea retenciones."));
            if(h.origen().equals("EXTERIOR_REFERENCIA"))d.add(new Paragraph("Referencia de pago al exterior. Su residencia, convenio y tratamiento R9C están pendientes; no constituye una segunda retención."));
            close(d);d.open();
        }catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible consultar el hecho fiscal.");}
    }
    private void preview(){
        if(current==null)return;try{var snapshot=service.vistaPrevia(current.snapshot().id());var d=dialog("VISTA PREVIA IR-17 — CONSULTA PARCIAL");d.add(new Paragraph(snapshot.periodo().format(MONTH)+" · "+snapshot.corte().atZoneSameInstant(ZoneId.of("America/Santo_Domingo")).format(STAMP)),new Paragraph(snapshot.contexto().alcance()));
            var ir17=new Tab("IR-17");var r9c=new Tab("R9C — pendiente");var supports=new Tab("Soportes informativos");var tabs=new Tabs(ir17,r9c,supports);var content=new Div();Runnable render=()->{content.removeAll();if(tabs.getSelectedTab()==ir17)content.add(concepts(snapshot.contexto()),new Paragraph("Casillas oficiales pendientes de contrato aprobado por versión y perfil. Los subtotales observados no se trasladan como liquidación."));else if(tabs.getSelectedTab()==r9c)content.add(new Paragraph("Tratamiento R9C pendiente de verificación. No se presume no requerido ni requerido en cero. Se necesita evidencia del flujo OFV para el período y perfil."));else content.add(new Paragraph("IR-6, IR-9, IR-9A e IR-9B: soportes informativos pendientes de reglas y fuentes verificadas. No se presentan como anexos remitidos."));};tabs.addSelectedChangeListener(e->render.run());d.add(tabs,content,new Paragraph("Preparación interna no habilitada. No existe declaración presentada ni aceptación DGII."));render.run();close(d);d.open();
        }catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible abrir la vista previa IR-17.");}
    }
    private void history(int page){
        try{var data=service.historial(month(),page);var d=dialog("HISTORIAL IR-17");d.add(new Paragraph("Consultas conservadas. No son declaraciones preparadas, presentadas ni aceptadas."));var grid=new AppGrid<Snapshot>(Snapshot.class);grid.addColumn(s->s.corte().atZoneSameInstant(ZoneId.of("America/Santo_Domingo")).format(STAMP)).setHeader("Fecha").setAutoWidth(true);grid.addColumn(Snapshot::nombreAutor).setHeader("Usuario").setAutoWidth(true);grid.addColumn(s->"Consulta incompleta").setHeader("Estado interno").setAutoWidth(true);grid.addComponentColumn(s->new AppActionButton(ActionType.VIEW,ButtonSize.GRID_ACTION,"Ver consulta histórica",e->{d.close();historical(s.id());})).setHeader("Acc.").setAutoWidth(true).setFlexGrow(0);grid.setItems(data.registros());d.add(grid);
            if(page>0)d.getFooter().add(new AppActionButton(ActionType.BACK,ButtonSize.MAIN,"Página anterior",e->{d.close();history(page-1);}));if((long)(page+1)*10<data.total())d.getFooter().add(new AppActionButton(ActionType.VIEW,ButtonSize.MAIN,"Página siguiente",e->{d.close();history(page+1);}));close(d);d.open();
        }catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible consultar el historial IR-17.");}
    }
    private void historical(UUID id){
        try{var s=service.historico(id);var d=dialog("CONSULTA HISTÓRICA IR-17");d.add(new AppDetailSection("CONSULTA CONSERVADA").field("Período",s.periodo().format(MONTH)).field("Usuario",s.nombreAutor()).field("Estado","Consulta incompleta"),new Paragraph(s.contexto().alcance()),concepts(s.contexto()));for(var c:s.contexto().cobertura())d.add(new Paragraph(c.fuente()+": "+c.causa()));var grid=new AppGrid<Hecho>(Hecho.class);grid.addColumn(h->label(h.origen())).setHeader("Universo").setAutoWidth(true);grid.addColumn(Hecho::numero).setHeader("Documento").setAutoWidth(true);grid.addColumn(Hecho::moneda).setHeader("Moneda").setAutoWidth(true);grid.addColumn(h->money(h.importe())).setHeader("Importe observado").setAutoWidth(true);grid.addComponentColumn(h->new AppActionButton(ActionType.VIEW,ButtonSize.GRID_ACTION,"Ver hecho fiscal",e->detail(id,h))).setHeader("Acc.").setAutoWidth(true);var pager=new AppPagination(r->grid.setItems(service.hechosHistoricos(id,r.page(),r.size()).registros()));var rows=service.hechosHistoricos(id,0);pager.setTotal(rows.total());grid.setItems(rows.registros());d.add(grid,pager);close(d);d.open();
        }catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible abrir la consulta histórica.");}
    }
    private static String dateLabel(String key){return switch(key){case "fechaFiscal"->"Fecha fiscal";case "fechaFiscalOriginal"->"Fecha fiscal original";case "fechaFactura"->"Fecha de factura";case "fechaPago"->"Fecha de pago";case "fechaReversion"->"Fecha de reverso";case "fechaRegistroReversion"->"Registro de reverso";case "fechaAsignacion"->"Registro de asignación";case "fechaAnulacion"->"Fecha de anulación";default->"Fecha de registro";};}
    private static String state(String value){return switch(value){case "PENDIENTE"->"pendiente";case "NO_LIBERADO"->"sin liberar";case "PENDIENTE_VERIFICACION"->"pendiente de verificación";case "NO_VALIDADA"->"no validada";default->"requiere revisión";};}
    private static String dateValue(String value){try{return value.length()==10?LocalDate.parse(value).format(DATE):OffsetDateTime.parse(value).atZoneSameInstant(ZoneId.of("America/Santo_Domingo")).format(STAMP);}catch(RuntimeException ex){return "Pendiente de verificar";}}
    private static String label(String value){if(value==null)return "—";return switch(value){
        case "RETENCION_PRACTICADA_ISR"->"ISR practicado — elegibilidad pendiente";case "RETENCION_SUFRIDA_ISR"->"ISR sufrido — referencia";case "RETENCION_PRACTICADA_ITBIS"->"ITBIS practicado — referencia";case "RETENCION_SUFRIDA_ITBIS"->"ITBIS sufrido — referencia";
        case "REVERSO_PRACTICADA_ISR"->"Reverso de ISR practicado";case "REVERSO_SUFRIDA_ISR"->"Reverso de ISR sufrido";case "REVERSO_PRACTICADA_ITBIS"->"Reverso de ITBIS practicado";case "REVERSO_SUFRIDA_ITBIS"->"Reverso de ITBIS sufrido";
        case "COMPRA_CANDIDATA"->"Compra a revisar";case "PAGO_CANDIDATO"->"Asignación de pago a revisar";case "PAGO_SIN_ASIGNAR"->"Pago sin asignar a revisar";case "EXTERIOR_REFERENCIA"->"Pago exterior — referencia";
        case "RETENCION"->"Retención";case "REVERSO"->"Reverso";case "DOCUMENTO"->"Documento";case "ASIGNACION_PAGO"->"Asignación de pago";case "PAGO_EXTERIOR"->"Pago exterior";
        case "REGISTERED"->"Registrado";case "VOIDED"->"Anulado";case "APPLIED","APLICADA"->"Aplicado";case "REVERTIDA"->"Revertido";case "PARTIALLY_APPLIED"->"Aplicado parcialmente";default->"Pendiente de clasificación";};}
    private static String money(BigDecimal value){return value==null?"—":new DecimalFormat("#,##0.00",DecimalFormatSymbols.getInstance(Locale.US)).format(value);}
    private static Dialog dialog(String title){var d=new Dialog();d.setHeaderTitle(title);d.setWidth("min(1120px,96vw)");return d;}
    private static void close(Dialog d){var b=new AppActionButton(ActionType.CLOSE,ButtonSize.MAIN,"Cerrar",e->d.close());b.getStyle().set("margin-left","auto");d.getFooter().add(b);}
    private static boolean has(String permission){return TenantContext.principalActual().permisos().contains("fiscal_ir17."+permission);}
}
