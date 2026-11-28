package com.citacloud.springboot.contacloud.app.views;

import com.citacloud.springboot.contacloud.app.dto.*;
import com.citacloud.springboot.contacloud.app.services.*;
import com.citacloud.springboot.contacloud.app.security.TenantContext;
import com.citacloud.springboot.contacloud.app.errors.UiErrorHandler;
import com.citacloud.springboot.contacloud.app.views.components.*;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.*;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.*;
import com.vaadin.flow.component.textfield.*;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.*;
import jakarta.annotation.security.PermitAll;
import java.math.RoundingMode;

/** Única administración visual del catálogo existente. Servicios e identificadores se conservan. */
@Route(value="fiscal/impuestos",layout=MainLayout.class)
@PageTitle("Impuestos | ContaCloud") @PermitAll
public class ImpuestosView extends VerticalLayout implements BeforeEnterObserver {
    private final ImpuestoFiscalService impuestos;
    private final EmpresaModuloService modulos;
    private final TextField buscar=new TextField("Buscar");
    private final ComboBox<String> estado=new ComboBox<>("Estado");
    private final AppGrid<ImpuestoFiscalDto> grid=new AppGrid<>(ImpuestoFiscalDto.class);
    private final AppPagination paginacion=new AppPagination(r->cargar());

    public ImpuestosView(ImpuestoFiscalService impuestos,EmpresaModuloService modulos){
        this.impuestos=impuestos;this.modulos=modulos;
        addClassName("cc-page");setWidthFull();setPadding(false);setSpacing(true);
        var nuevo=new AppActionButton(ActionType.NEW,ButtonSize.MAIN,"Nuevo impuesto",e->editar(null));
        nuevo.setVisible(has("impuestos.crear"));
        add(new AppPageHeader("IMPUESTOS","Administra los impuestos utilizados en las operaciones fiscales de la empresa.",nuevo));
        estado.setItems("Todos","Activo","Inactivo");estado.setValue("Todos");
        buscar.setPlaceholder("Nombre o código...");buscar.setClearButtonVisible(true);buscar.setValueChangeMode(ValueChangeMode.LAZY);buscar.setWidth("min(420px, 100%)");
        var filtros=new HorizontalLayout(estado,buscar);filtros.setAlignItems(Alignment.END);filtros.setWidthFull();filtros.addClassName("cc-filter-bar");filtros.getStyle().set("flex-wrap","wrap");
        grid.addColumn(ImpuestoFiscalDto::codigo).setHeader("Código").setAutoWidth(true);
        grid.addColumn(ImpuestoFiscalDto::nombre).setHeader("Impuesto").setAutoWidth(true).setFlexGrow(1);
        grid.addColumn(x->porcentaje(x.tasa())).setHeader("Tasa").setAutoWidth(true);
        grid.addColumn(x->tipo(x.tipo())).setHeader("Tipo").setAutoWidth(true);
        grid.addComponentColumn(x->{var b=new Span(x.activo()?"Activo":"Inactivo");b.getElement().getThemeList().add("badge "+(x.activo()?"success":"contrast"));return b;}).setHeader("Estado").setAutoWidth(true);
        grid.addComponentColumn(this::accion).setHeader("Acc.").setAutoWidth(true).setFlexGrow(0);
        estado.addValueChangeListener(e->reset());buscar.addValueChangeListener(e->reset());
        add(filtros,grid,paginacion);
    }
    @Override public void beforeEnter(BeforeEnterEvent e){
        if(!modulos.habilitado("IMPUESTOS")||!(has("impuestos.ver")||has("IMPUESTO_VER"))){Notification.show("No tienes permiso para acceder a esta opción.");e.rerouteTo(DashboardView.class);return;}
        cargar();
    }
    Component accion(ImpuestoFiscalDto x){return new AppActionButton(ActionType.VIEW,ButtonSize.GRID_ACTION,"Ver impuesto",e->ver(x.id()));}
    private void reset(){paginacion.reset();cargar();}
    private Boolean activo(){return switch(estado.getValue()==null?"Todos":estado.getValue()){case "Activo"->true;case "Inactivo"->false;default->null;};}
    private void cargar(){try{var p=paginacion.currentRequest();var resultado=impuestos.buscar(buscar.getValue(),activo(),p.page(),p.size());grid.setItems(resultado.getContent());paginacion.setTotal(resultado.getTotalElements());grid.setEmptyStateText(buscar.isEmpty()&&activo()==null?"No hay impuestos registrados.":"No se encontraron impuestos con los filtros seleccionados.");}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible cargar los impuestos.");}}
    private void ver(java.util.UUID id){try{
        var x=impuestos.obtener(id);var d=dialog("IMPUESTO — "+x.nombre());
        d.add(new AppDetailSection("Información general").field("Código",x.codigo()).field("Nombre",x.nombre()).field("Tipo",tipo(x.tipo())).field("Tasa",porcentaje(x.tasa())).field("Estado",x.activo()?"Activo":"Inactivo").field("Descripción",x.descripcion()));
        if(has("impuestos.editar"))d.getFooter().add(new AppActionButton(ActionType.EDIT,ButtonSize.MAIN,"Editar",e->{d.close();editar(x);}));
        if(x.activo()&&has("impuestos.desactivar"))d.getFooter().add(new AppActionButton(ActionType.DEACTIVATE,ButtonSize.MAIN,"Desactivar",e->cambiarEstado(x,d)));
        if(!x.activo()&&has("impuestos.reactivar"))d.getFooter().add(new AppActionButton(ActionType.ACTIVATE,ButtonSize.MAIN,"Reactivar",e->cambiarEstado(x,d)));
        d.getFooter().add(new AppActionButton(ActionType.CLOSE,ButtonSize.MAIN,"Cerrar",e->d.close()));d.open();
    }catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible consultar el impuesto.");}}
    private void cambiarEstado(ImpuestoFiscalDto x,Dialog d){try{if(x.activo())impuestos.desactivar(x.id(),x.version());else impuestos.reactivar(x.id(),x.version());d.close();cargar();Notification.show(x.activo()?"Impuesto desactivado.":"Impuesto reactivado.");}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible cambiar el estado del impuesto.");}}
    private void editar(ImpuestoFiscalDto anterior){try{
        boolean nuevo=anterior==null;var x=nuevo?null:impuestos.obtener(anterior.id());var d=dialog(nuevo?"NUEVO IMPUESTO":"EDITAR IMPUESTO");
        var nombre=new TextField("Nombre");nombre.setRequired(true);nombre.setMaxLength(120);if(!nuevo)nombre.setValue(x.nombre());
        var tasa=new BigDecimalField("Tasa");tasa.setRequired(true);tasa.setSuffixComponent(new Span("%"));if(!nuevo)tasa.setValue(x.tasa());tasa.addBlurListener(e->{if(tasa.getValue()!=null)tasa.setValue(tasa.getValue().setScale(2,RoundingMode.HALF_UP));});
        var tipo=new ComboBox<String>("Tipo");tipo.setItems("Porcentaje");tipo.setValue("Porcentaje");tipo.setRequired(true);tipo.setReadOnly(true);
        var descripcion=new TextArea("Descripción");descripcion.setMaxLength(500);descripcion.addClassName("cc-dialog-span-2");if(!nuevo&&x.descripcion()!=null)descripcion.setValue(x.descripcion());
        var activo=new Checkbox("Activo",nuevo||x.activo());activo.setReadOnly(!nuevo);
        var formulario=new Div(nombre,tasa,tipo,activo,descripcion);formulario.addClassName("cc-dialog-form");d.add(formulario);
        var guardar=new AppActionButton(ActionType.SAVE,ButtonSize.MAIN,"Guardar",null);guardar.addClickListener(e->{guardar.setEnabled(false);try{var entrada=new ImpuestoFiscalInput(nombre.getValue(),tasa.getValue(),"PERCENTAGE",descripcion.getValue(),activo.getValue(),nuevo?null:x.version());if(nuevo)impuestos.crear(entrada);else impuestos.actualizar(x.id(),entrada);d.close();cargar();Notification.show(nuevo?"Impuesto creado.":"Impuesto actualizado.");}catch(RuntimeException ex){guardar.setEnabled(true);UiErrorHandler.show(ex,"No fue posible guardar el impuesto.");}});
        d.getFooter().add(guardar,new AppActionButton(ActionType.CANCEL,ButtonSize.MAIN,"Cancelar",e->d.close()));d.open();
    }catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible abrir el impuesto.");}}
    private static boolean has(String p){return TenantContext.principalActual().permisos().contains(p);}
    private static String tipo(String t){return "PERCENTAGE".equals(t)?"Porcentaje":t;}
    private static String porcentaje(java.math.BigDecimal n){return n.setScale(2,RoundingMode.HALF_UP).toPlainString()+" %";}
    private static Dialog dialog(String titulo){var d=new Dialog();d.setHeaderTitle(titulo);d.setWidth("min(760px, 96vw)");return d;}
}
