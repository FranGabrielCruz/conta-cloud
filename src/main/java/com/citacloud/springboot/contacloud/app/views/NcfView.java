package com.citacloud.springboot.contacloud.app.views;

import com.citacloud.springboot.contacloud.app.dto.*;
import com.citacloud.springboot.contacloud.app.security.TenantContext;
import com.citacloud.springboot.contacloud.app.services.*;
import com.citacloud.springboot.contacloud.app.views.components.*;
import com.citacloud.springboot.contacloud.app.errors.UiErrorHandler;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.*;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.*;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.*;
import jakarta.annotation.security.PermitAll;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Administración única de los rangos fiscales existentes. La numeración pertenece al backend. */
@Route(value="fiscal/ncf",layout=MainLayout.class)
@PageTitle("NCF | ContaCloud") @PermitAll
public class NcfView extends VerticalLayout implements BeforeEnterObserver {
    @org.springframework.beans.factory.annotation.Autowired private ComprobanteFiscalRegistroService registro;
    @org.springframework.beans.factory.annotation.Autowired private AnulacionFiscalService anulaciones;
    private final SecuenciaFiscalAdminService secuencias;
    private final ComprobanteFiscalService comprobantes;
    private final EmpresaModuloService modulos;
    private final TextField buscar=new TextField("Buscar");
    private final ComboBox<String> estado=new ComboBox<>("Estado");
    private final AppGrid<SecuenciaFiscalDto> grid=new AppGrid<>(SecuenciaFiscalDto.class);
    private final AppPagination pagination=new AppPagination(r->cargar());

    public NcfView(SecuenciaFiscalAdminService secuencias,ComprobanteFiscalService comprobantes,EmpresaModuloService modulos){
        this.secuencias=secuencias;this.comprobantes=comprobantes;this.modulos=modulos;
        addClassName("cc-page");setWidthFull();setPadding(false);setSpacing(true);
        var nuevo=new AppActionButton(ActionType.NEW,ButtonSize.MAIN,"Nueva secuencia NCF",e->editar(null));
        nuevo.setVisible(has("secuencias.crear"));
        add(new AppPageHeader("NCF","Administra las secuencias NCF utilizadas por la empresa.",nuevo));
        buscar.setPlaceholder("Buscar por comprobante o prefijo...");buscar.setClearButtonVisible(true);buscar.setValueChangeMode(ValueChangeMode.LAZY);
        buscar.setWidth("min(420px, 100%)");
        estado.setItems("Todos","Activa","Inactiva","Agotada","Vencida");estado.setValue("Todos");
        var filtros=new HorizontalLayout(buscar,estado);filtros.addClassName("cc-filter-bar");filtros.setWidthFull();filtros.setAlignItems(Alignment.END);filtros.getStyle().set("flex-wrap","wrap");
        grid.addColumn(SecuenciaFiscalDto::comprobante).setHeader("Comprobante").setAutoWidth(true).setFlexGrow(1);
        grid.addColumn(SecuenciaFiscalDto::numeroActual).setHeader("Número actual").setAutoWidth(true);
        grid.addColumn(SecuenciaFiscalDto::siguiente).setHeader("Siguiente número").setAutoWidth(true);
        grid.addColumn(x->limite(x.numeroFinal())).setHeader("Número final").setAutoWidth(true);
        grid.addColumn(x->limite(x.disponibles())).setHeader("Disponibles").setAutoWidth(true);
        grid.addComponentColumn(x->{var badge=new Span(x.estado());badge.getElement().getThemeList().add("badge "+("Activa".equals(x.estado())?"success":Set.of("Agotada","Vencida").contains(x.estado())?"error":"contrast"));return badge;}).setHeader("Estado").setAutoWidth(true);
        grid.addComponentColumn(x->new AppActionButton(ActionType.VIEW,ButtonSize.GRID_ACTION,"Ver secuencia",e->ver(x.id()))).setHeader("Acc.").setAutoWidth(true).setFlexGrow(0);
        grid.setEmptyStateText("No hay secuencias NCF con los filtros seleccionados.");
        buscar.addValueChangeListener(e->reset());estado.addValueChangeListener(e->reset());
        add(filtros,grid,pagination);
    }
    @Override public void beforeEnter(BeforeEnterEvent event){
        if(!modulos.habilitado("SECUENCIAS")||!(has("secuencias.ver")||has("SECUENCIA_VER"))){Notification.show("No tienes permiso para acceder a esta opción.");event.rerouteTo(DashboardView.class);return;}
        cargar();
    }
    private void reset(){pagination.reset();cargar();}
    private void cargar(){try{var r=pagination.currentRequest();var p=secuencias.buscarEstado(buscar.getValue(),estado.getValue(),r.page(),r.size());grid.setItems(p.getContent());pagination.setTotal(p.getTotalElements());}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible cargar las secuencias NCF.");}}
    private void ver(UUID id){try{
        var x=secuencias.obtener(id);var d=dialog("NCF — "+x.comprobante());
        d.add(new AppDetailSection("Información").field("Comprobante",x.comprobante()).field("Prefijo",x.prefijo()).field("Número inicial",Long.toString(x.numeroInicial())).field("Número final",limite(x.numeroFinal())).field("Número actual",Long.toString(x.numeroActual())).field("Siguiente número",Long.toString(x.siguiente())).field("Disponibles",limite(x.disponibles())).field("Estado",x.estado()).field("Vencimiento",x.vencimiento()==null?"Sin vencimiento":x.vencimiento().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))));
        d.add(new AppDetailSection("Uso").field("Utilizados",Long.toString(Math.max(0,x.numeroActual()-x.numeroInicial()+1))).field("Disponibles",limite(x.disponibles())));
        d.add(new AppActionButton(ActionType.VIEW,ButtonSize.MAIN,"Ver comprobantes NCF asignados",e->new ComprobantesAsignadosDialog(x.id(),registro,anulaciones).open()));
        if(x.proximaAgotarse())d.add(new Paragraph("Quedan "+x.disponibles()+" NCF disponibles."));
        if("Agotada".equals(x.estado()))d.add(new Paragraph("La secuencia NCF se encuentra agotada. Registra una nueva secuencia para continuar utilizando este tipo de comprobante."));
        if(has("secuencias.editar")||has("secuencias.desactivar"))d.getFooter().add(new AppActionButton(ActionType.EDIT,ButtonSize.MAIN,"Editar",e->{d.close();editar(x);}));
        d.getFooter().add(new AppActionButton(ActionType.CLOSE,ButtonSize.MAIN,"Cerrar",e->d.close()));d.open();
    }catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible consultar la secuencia NCF.");}}
    private void editar(SecuenciaFiscalDto original){try{
        boolean nuevo=original==null;var x=nuevo?null:secuencias.obtener(original.id());
        var d=dialog(nuevo?"Nueva secuencia NCF":"Editar secuencia NCF");
        boolean puedeEditar=nuevo||has("secuencias.editar");
        var comp=new ComboBox<ComprobanteFiscalDto>("Comprobante fiscal");
        var opciones=new ArrayList<>(puedeEditar?comprobantes.activos():List.<ComprobanteFiscalDto>of());
        if(x!=null&&opciones.stream().noneMatch(c->c.id().equals(x.comprobanteId())))opciones.add(new ComprobanteFiscalDto(x.comprobanteId(),"",x.comprobante(),x.prefijo(),null,false));
        comp.setItems(opciones);comp.setItemLabelGenerator(c->c.codigo().isBlank()?c.nombre():c.codigo()+" — "+c.nombre());comp.setRequired(true);
        if(!nuevo)opciones.stream().filter(c->c.id().equals(x.comprobanteId())).findFirst().ifPresent(comp::setValue);
        boolean utilizada=!nuevo&&x.numeroActual()>=x.numeroInicial();comp.setReadOnly(utilizada||!puedeEditar);
        var prefijo=new TextField("Prefijo");prefijo.setReadOnly(true);prefijo.setValue(nuevo?"":x.prefijo());
        comp.addValueChangeListener(e->prefijo.setValue(e.getValue()==null?"":e.getValue().prefijo()));
        var inicial=numero("Número inicial",nuevo?1L:x.numeroInicial());inicial.setRequired(true);inicial.setReadOnly(utilizada||!puedeEditar);
        var fin=numero("Número final",nuevo?null:x.numeroFinal());fin.setReadOnly(!puedeEditar);
        var vencimiento=new DatePicker("Fecha de vencimiento");vencimiento.setLocale(Locale.forLanguageTag("es-DO"));vencimiento.setI18n(new DatePicker.DatePickerI18n().setDateFormat("dd/MM/yyyy"));if(!nuevo)vencimiento.setValue(x.vencimiento());vencimiento.setReadOnly(!puedeEditar);
        var estadoActual=new TextField("Estado");estadoActual.setValue(nuevo?"Activa":x.estado());estadoActual.setReadOnly(true);
        var form=new Div(comp,prefijo,inicial,fin,vencimiento,estadoActual);form.addClassName("cc-dialog-form");d.add(form);
        if(puedeEditar){var guardar=new AppActionButton(ActionType.SAVE,ButtonSize.MAIN,"Guardar",null);guardar.addClickListener(e->{guardar.setEnabled(false);try{
            var input=new SecuenciaFiscalInput(comp.getValue()==null?null:comp.getValue().id(),parse(inicial),fin.isEmpty()?null:parse(fin),vencimiento.getValue());
            if(nuevo)secuencias.crear(input);else secuencias.actualizar(x.id(),input);d.close();cargar();Notification.show(nuevo?"Secuencia NCF creada.":"Secuencia NCF actualizada.");
        }catch(RuntimeException ex){guardar.setEnabled(true);UiErrorHandler.show(ex,"No fue posible guardar la secuencia NCF.");}});d.getFooter().add(guardar);}
        if(!nuevo&&has("secuencias.desactivar")&&(x.activo()||!Set.of("Agotada","Vencida").contains(x.estado()))){
            boolean activa=x.activo();d.getFooter().add(new AppActionButton(activa?ActionType.DEACTIVATE:ActionType.ACTIVATE,ButtonSize.MAIN,activa?"Desactivar":"Reactivar",e->{try{secuencias.cambiarEstado(x.id(),!activa);d.close();cargar();}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible cambiar el estado.");}}));
        }
        d.getFooter().add(new AppActionButton(ActionType.CANCEL,ButtonSize.MAIN,"Cancelar",e->d.close()));d.open();
    }catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible abrir la secuencia NCF.");}}
    private static boolean has(String p){return TenantContext.principalActual().permisos().contains(p);}
    private static String limite(Long n){return n==null?"Sin límite":n.toString();}
    private static TextField numero(String label,Long valor){var f=new TextField(label);f.setAllowedCharPattern("[0-9]");if(valor!=null)f.setValue(valor.toString());return f;}
    private static long parse(TextField f){try{return Long.parseLong(f.getValue());}catch(NumberFormatException ex){throw new ReglaNegocioException(f.getLabel()+" no es válido.");}}
    private static Dialog dialog(String title){var d=new Dialog();d.setHeaderTitle(title);d.setWidth("min(760px, 96vw)");return d;}
}
