package com.citacloud.springboot.contacloud.app.views.components;

import com.citacloud.springboot.contacloud.app.dto.*;
import com.citacloud.springboot.contacloud.app.errors.UiErrorHandler;
import com.citacloud.springboot.contacloud.app.services.DevolucionVentaService;
import com.citacloud.springboot.contacloud.app.security.TenantContext;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.*;
import com.vaadin.flow.component.orderedlayout.*;
import com.vaadin.flow.component.textfield.*;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import com.vaadin.flow.data.value.ValueChangeMode;

import java.math.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Consumer;

/** Flujo independiente de devolución; no comparte ni modifica el carrito activo del POS. */
public class DevolucionesVentasDialog extends Dialog {
    private static final DateTimeFormatter DATE_TIME=DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private final DevolucionVentaService service; private final Consumer<UUID> abrirPdf; private final Runnable alCerrar;
    private final VerticalLayout cuerpo=new VerticalLayout(); private final TextField buscar=new TextField("Buscar factura o cliente");
    private final DatePicker desde=new DatePicker("Desde"),hasta=new DatePicker("Hasta");
    private final ComboBox<EstadoDevolucionFacturaFiltro> estado=new ComboBox<>("Estado");
    private final Grid<FacturaDevolucionResumenDto> facturas=new Grid<>(); private final PosDialogPagination paginacion;
    private DevolucionVentaDetalleDto detalle; private final Map<UUID,BigDecimalField> cantidades=new LinkedHashMap<>();
    private java.util.function.BiFunction<UUID,UUID,Boolean> imprimir;
    private String terminalToken;
    private UUID claveOperacion=UUID.randomUUID(); private Button confirmar;
    private final Span resumen=new Span();

    public DevolucionesVentasDialog(DevolucionVentaService service,Consumer<UUID> abrirPdf,Runnable alCerrar){
        this.service=service;this.abrirPdf=abrirPdf;this.alCerrar=alCerrar;setHeaderTitle("DEVOLUCIONES DE VENTAS");
        addClassName("cc-sales-return-dialog");setWidth("min(1180px, 96vw)");setMaxHeight("94vh");setModal(true);setDraggable(false);
        cuerpo.setPadding(false);cuerpo.setSpacing(true);cuerpo.setWidthFull();paginacion=new PosDialogPagination(req->cargarFacturas());
        configurarBusqueda();mostrarBusqueda();add(cuerpo);addDialogCloseActionListener(e->cerrar());
    }

    public DevolucionesVentasDialog(DevolucionVentaService service,Consumer<UUID> abrirPdf,Runnable alCerrar,
            java.util.function.BiFunction<UUID,UUID,Boolean> imprimir,String terminalToken){
        this(service,abrirPdf,alCerrar);this.imprimir=imprimir;this.terminalToken=terminalToken;
    }

    private void configurarBusqueda(){
        buscar.setPlaceholder("Número, nombre o RNC/Cédula");buscar.setClearButtonVisible(true);buscar.setValueChangeMode(ValueChangeMode.LAZY);
        buscar.setValueChangeTimeout(350);buscar.addValueChangeListener(e->{paginacion.reset();cargarFacturas();});
        desde.setClearButtonVisible(true);hasta.setClearButtonVisible(true);desde.addValueChangeListener(e->{paginacion.reset();cargarFacturas();});hasta.addValueChangeListener(e->{paginacion.reset();cargarFacturas();});
        estado.setItems(EstadoDevolucionFacturaFiltro.values());estado.setItemLabelGenerator(this::estadoLabel);estado.setValue(EstadoDevolucionFacturaFiltro.TODAS);
        estado.addValueChangeListener(e->{paginacion.reset();cargarFacturas();});
        facturas.setWidthFull();facturas.setAllRowsVisible(true);facturas.addClassName("cc-sales-return-grid");facturas.addColumn(FacturaDevolucionResumenDto::numero).setHeader("Factura").setAutoWidth(true);
        facturas.addColumn(f->DATE_TIME.format(f.fechaHora())).setHeader("Fecha/Hora").setAutoWidth(true);
        facturas.addColumn(FacturaDevolucionResumenDto::cliente).setHeader("Cliente").setFlexGrow(1);
        facturas.addColumn(f->f.moneda()+" "+money(f.total())).setHeader("Total").setAutoWidth(true);
        facturas.addColumn(FacturaDevolucionResumenDto::estado).setHeader("Estado").setAutoWidth(true);
        facturas.addColumn(new ComponentRenderer<>(f->{
            AppActionButton accion=new AppActionButton(ActionType.RETURN,ButtonSize.GRID_ACTION,
                    "Iniciar devolución",e->seleccionar(f.id()));
            accion.addClassName("cc-sales-return-start-action");
            accion.setVisible(TenantContext.principalActual().permisos().contains("devoluciones_venta.crear"));
            boolean crear=TenantContext.principalActual().permisos().contains("devoluciones_venta.crear");
            if(puedeImprimir()&&(!crear||"DEVUELTA".equals(f.estado())))return new AppActionButton(ActionType.VIEW,ButtonSize.GRID_ACTION,"Ver devoluciones confirmadas",e->mostrarHistorial(f.id()));
            return accion;
        })).setHeader("Acc.").setWidth("48px").setFlexGrow(0);
    }

    private void mostrarBusqueda(){
        detalle=null;cantidades.clear();cuerpo.removeAll();HorizontalLayout filtros=new HorizontalLayout(buscar,desde,hasta,estado);filtros.addClassName("cc-sales-return-filters");filtros.setWidthFull();filtros.setAlignItems(FlexComponent.Alignment.END);
        Button cerrar=new AppActionButton(ActionType.CANCEL,ButtonSize.MAIN,"Cerrar",e->cerrar());HorizontalLayout pie=new HorizontalLayout(cerrar);pie.setWidthFull();pie.setJustifyContentMode(FlexComponent.JustifyContentMode.END);
        cuerpo.add(new Paragraph("Busque una factura confirmada y seleccione los productos que desea devolver."),filtros,facturas,paginacion,pie);cargarFacturas();
    }

    private void cargarFacturas(){
        try{var pagina=service.buscar(buscar.getValue(),desde.getValue(),hasta.getValue(),estado.getValue(),paginacion.currentRequest().page());facturas.setItems(pagina.getContent());paginacion.setTotal(pagina.getTotalElements());}
        catch(Exception ex){facturas.setItems(List.of());paginacion.setTotal(0);UiErrorHandler.show(ex,"No fue posible cargar las facturas disponibles para devolución.");}
    }

    private void seleccionar(UUID id){try{detalle=service.preparar(id);claveOperacion=UUID.randomUUID();mostrarDetalle();}catch(Exception ex){UiErrorHandler.show(ex,"No fue posible preparar la devolución.");}}

    private void mostrarDetalle(){
        cuerpo.removeAll();cantidades.clear();
        Div cabecera=new Div();cabecera.addClassName("cc-sales-return-invoice");
        Div datos=new Div();datos.addClassName("cc-sales-return-invoice-data");
        datos.add(datoFactura("Factura",detalle.facturaNumero()),datoFactura("Fecha",DATE_TIME.format(detalle.fechaFactura())),
                datoFactura("Cliente",detalle.cliente()),datoFactura("Estado",detalle.estado()),
                datoFactura("Total",detalle.moneda()+" "+money(detalle.totalFactura())));
        cabecera.add(datos);
        Grid<DevolucionVentaDetalleDto.Linea> grid=new Grid<>();grid.addClassName("cc-sales-return-detail-grid");grid.setWidthFull();grid.setAllRowsVisible(true);
        grid.addColumn(l->l.codigo()+" · "+l.producto()).setHeader("Producto").setFlexGrow(1);grid.addColumn(DevolucionVentaDetalleDto.Linea::unidad).setHeader("Unidad").setAutoWidth(true);
        grid.addColumn(l->qty(l.facturado())).setHeader("Facturado").setAutoWidth(true);grid.addColumn(l->qty(l.devuelto())).setHeader("Devuelto").setAutoWidth(true);grid.addColumn(l->qty(l.disponible())).setHeader("Disponible").setAutoWidth(true);
        grid.addColumn(new ComponentRenderer<>(l->cantidades.computeIfAbsent(l.lineaFacturaId(),id->{BigDecimalField c=new BigDecimalField();c.setWidthFull();c.getStyle().set("min-width","0");c.setValue(BigDecimal.ZERO);c.setAriaLabel("Cantidad a devolver de "+l.producto());c.setEnabled(l.disponible().signum()>0);c.setHelperText("Máx. "+qty(l.disponible()));c.addValueChangeListener(e->actualizarResumen());c.addBlurListener(e->{BigDecimal actual=c.getValue();if(actual!=null){BigDecimal normalizado=PosNumberFormatter.quantityInput(actual);if(!actual.equals(normalizado))c.setValue(normalizado);}});return c;}))).setHeader("Devolver").setWidth("150px").setFlexGrow(0);
        PosDialogPagination paginacionDetalle=PosDialogPagination.fixed(request->{int inicio=Math.min(request.page()*request.size(),detalle.lineas().size());int fin=Math.min(inicio+request.size(),detalle.lineas().size());grid.setItems(detalle.lineas().subList(inicio,fin));});
        paginacionDetalle.setTotal(detalle.lineas().size());int finInicial=Math.min(PosDialogPagination.DEFAULT_PAGE_SIZE,detalle.lineas().size());grid.setItems(detalle.lineas().subList(0,finInicial));
        ComboBox<DevolucionVentaDetalleDto.Motivo> motivo=new ComboBox<>("Motivo");motivo.setItems(detalle.motivos());motivo.setItemLabelGenerator(DevolucionVentaDetalleDto.Motivo::nombre);motivo.setRequiredIndicatorVisible(true);
        TextArea observacion=new TextArea("Observación");observacion.setMaxLength(1000);observacion.setWidthFull();
        Checkbox inventario=new Checkbox("Los productos físicos retornan al inventario");ComboBox<DevolucionVentaDetalleDto.Almacen> almacen=new ComboBox<>("Almacén destino");almacen.setItems(detalle.almacenes());almacen.setItemLabelGenerator(DevolucionVentaDetalleDto.Almacen::nombre);almacen.setVisible(false);
        inventario.addValueChangeListener(e->{almacen.setVisible(e.getValue());if(!e.getValue())almacen.clear();});
        resumen.setId("cc-sales-return-summary");resumen.addClassName("cc-sales-return-summary");
        confirmar=new AppActionButton(ActionType.ACCEPT,ButtonSize.MAIN,"Confirmar devolución",e->confirmar(motivo.getValue(),observacion.getValue(),inventario.getValue(),almacen.getValue()));
        confirmar.setVisible(TenantContext.principalActual().permisos().contains("devoluciones_venta.confirmar"));
        Button volver=new AppActionButton(ActionType.BACK,ButtonSize.MAIN,"Volver a facturas",e->mostrarBusqueda());Button cancelar=new AppActionButton(ActionType.CANCEL,ButtonSize.MAIN,"Cerrar",e->cerrar());
        Div retorno=new Div(inventario,almacen);retorno.addClassName("cc-sales-return-inventory");
        motivo.setWidthFull();almacen.setWidthFull();
        Div formulario=new Div(motivo,retorno);formulario.addClassName("cc-sales-return-invoice-controls");cabecera.add(formulario);
        paginacionDetalle.addClassName("cc-sales-return-pagination");
        UUID facturaId=detalle.facturaId();Button historial=new AppActionButton(ActionType.VIEW,ButtonSize.MAIN,"Ver devoluciones confirmadas",e->mostrarHistorial(facturaId));historial.setVisible(puedeImprimir());
        HorizontalLayout acciones=new HorizontalLayout(confirmar,historial,volver,cancelar);acciones.getStyle().set("flex-wrap","wrap");acciones.setWidthFull();acciones.setJustifyContentMode(FlexComponent.JustifyContentMode.END);
        cuerpo.add(cabecera,grid,paginacionDetalle,observacion,resumen,acciones);actualizarResumen();
    }

    private static Div datoFactura(String etiqueta,String valor){
        Span label=new Span(etiqueta);label.addClassName("cc-detail-label");
        Span contenido=new Span(valor);contenido.addClassName("cc-detail-value");
        Div dato=new Div(label,contenido);dato.addClassName("cc-sales-return-invoice-field");return dato;
    }

    private void actualizarResumen(){
        if(detalle==null)return;BigDecimal total=BigDecimal.ZERO;for(var l:detalle.lineas()){BigDecimal c=Optional.ofNullable(cantidades.get(l.lineaFacturaId())).map(BigDecimalField::getValue).orElse(BigDecimal.ZERO);if(c!=null&&c.signum()>0&&l.facturado().signum()>0)total=total.add(l.total().multiply(c.divide(l.facturado(),12,RoundingMode.HALF_UP)));}
        resumen.setText("Total estimado: "+detalle.moneda()+" "+money(total));
    }

    private void confirmar(DevolucionVentaDetalleDto.Motivo motivo,String observacion,boolean retorna,DevolucionVentaDetalleDto.Almacen almacen){
        List<ConfirmarDevolucionVentaInput.Linea> lineas=cantidades.entrySet().stream().filter(e->e.getValue().getValue()!=null&&e.getValue().getValue().signum()>0).map(e->new ConfirmarDevolucionVentaInput.Linea(e.getKey(),e.getValue().getValue())).toList();
        ConfirmarDevolucionVentaInput input=new ConfirmarDevolucionVentaInput(claveOperacion,detalle.facturaId(),motivo==null?null:motivo.id(),observacion,retorna,almacen==null?null:almacen.id(),lineas);
        Dialog confirmacion=new Dialog();confirmacion.setHeaderTitle("CONFIRMAR DEVOLUCIÓN");confirmacion.add(new Paragraph("La operación generará la devolución, la nota de crédito y los movimientos correspondientes. No podrá duplicarse."));
        AppActionButton[] aceptarRef=new AppActionButton[1];
        AppActionButton aceptar=new AppActionButton(ActionType.ACCEPT,ButtonSize.MAIN,"Confirmar devolución",e->{aceptarRef[0].setEnabled(false);confirmar.setEnabled(false);try{var resultado=service.confirmar(input,terminalToken);confirmacion.close();mostrarConfirmada(resultado);}catch(Exception ex){aceptarRef[0].setEnabled(true);confirmar.setEnabled(true);UiErrorHandler.show(ex,"No fue posible confirmar la devolución.");}});aceptarRef[0]=aceptar;
        AppActionButton cancelar=new AppActionButton(ActionType.CANCEL,ButtonSize.MAIN,"Cancelar",e->confirmacion.close());HorizontalLayout pie=new HorizontalLayout(aceptar,cancelar);pie.setWidthFull();pie.setJustifyContentMode(FlexComponent.JustifyContentMode.END);confirmacion.add(pie);confirmacion.open();
    }

    private boolean puedeImprimir(){return TenantContext.principalActual().permisos().contains("devoluciones_venta.pdf");}
    private Button botonImprimir(UUID id){
        var boton=new BillingPrintActionButton(id,ButtonSize.MAIN,"Imprimir devolución",
                (document,attempt)->imprimir!=null&&puedeImprimir()&&Boolean.TRUE.equals(imprimir.apply(document,attempt)));
        boton.setVisible(imprimir!=null&&puedeImprimir());return boton;
    }
    private Button botonPdf(UUID id){
        AppActionButton boton=AppActionButton.verPdf(event->{if(abrirPdf!=null&&puedeImprimir())abrirPdf.accept(id);});
        boton.setVisible(abrirPdf!=null&&puedeImprimir());return boton;
    }
    private void mostrarConfirmada(DevolucionVentaResultadoDto resultado){
        UUID facturaId=detalle.facturaId();cuerpo.removeAll();
        HorizontalLayout acciones=new HorizontalLayout(botonImprimir(resultado.id()),botonPdf(resultado.id()),
                new AppActionButton(ActionType.BACK,ButtonSize.MAIN,"Ver devoluciones de la factura",e->mostrarHistorial(facturaId)),
                new AppActionButton(ActionType.CANCEL,ButtonSize.MAIN,"Cerrar",e->cerrar()));
        acciones.setWidthFull();acciones.setJustifyContentMode(FlexComponent.JustifyContentMode.END);
        cuerpo.add(new H3("Devolución "+resultado.numero()+" confirmada"),new Paragraph("Puede imprimir el comprobante o consultar su PDF."),acciones);
    }
    private void mostrarHistorial(UUID facturaId){
        if(!puedeImprimir())return;detalle=null;cantidades.clear();cuerpo.removeAll();
        Grid<DevolucionVentaImpresionResumenDto> historial=new Grid<>();historial.setWidthFull();historial.setAllRowsVisible(true);
        historial.addColumn(DevolucionVentaImpresionResumenDto::numero).setHeader("Devolución").setAutoWidth(true);
        historial.addColumn(d->DATE_TIME.format(d.fecha())).setHeader("Fecha/Hora").setAutoWidth(true);
        historial.addColumn(DevolucionVentaImpresionResumenDto::cliente).setHeader("Cliente").setFlexGrow(1);
        historial.addColumn(d->d.moneda()+" "+money(d.total())).setHeader("Total").setAutoWidth(true);
        historial.addComponentColumn(d->new AppActionButton(ActionType.VIEW,ButtonSize.GRID_ACTION,
                "Ver devolución",e->verDevolucion(d))).setHeader("Acciones").setAutoWidth(true);
        PosDialogPagination[] referencia=new PosDialogPagination[1];
        java.util.function.IntConsumer cargar=pagina->{
            try{var resultado=service.historialImpresion(facturaId,pagina);historial.setItems(resultado.getContent());if(referencia[0]!=null)referencia[0].setTotal(resultado.getTotalElements());}
            catch(RuntimeException ex){historial.setItems(List.of());UiErrorHandler.show(ex,"No fue posible cargar las devoluciones confirmadas.");}
        };
        referencia[0]=new PosDialogPagination(request->cargar.accept(request.page()));
        HorizontalLayout acciones=new HorizontalLayout(new AppActionButton(ActionType.BACK,ButtonSize.MAIN,"Volver a facturas",e->mostrarBusqueda()),new AppActionButton(ActionType.CANCEL,ButtonSize.MAIN,"Cerrar",e->cerrar()));
        acciones.setJustifyContentMode(FlexComponent.JustifyContentMode.END);acciones.setWidthFull();
        cuerpo.add(new H3("Devoluciones confirmadas"),historial,referencia[0],acciones);cargar.accept(0);
    }

    private void verDevolucion(DevolucionVentaImpresionResumenDto devolucion){
        var dialogo=new Dialog();
        dialogo.setHeaderTitle("DEVOLUCIÓN " + devolucion.numero());
        if(com.citacloud.springboot.contacloud.app.security.TenantContext.principalActual().permisos().contains("fiscal_607.configurar"))dialogo.add(new com.vaadin.flow.component.html.Anchor("/ventas/clasificacion-fiscal/CREDIT_NOTE/"+devolucion.id(),"Clasificación fiscal del documento"));
        dialogo.setWidth("min(760px,96vw)");
        dialogo.add(new AppDetailSection("Información general")
            .field("Fecha/Hora",DATE_TIME.format(devolucion.fecha()))
            .field("Cliente",devolucion.cliente())
            .field("Total",devolucion.moneda()+" "+money(devolucion.total())));
        dialogo.getFooter().add(botonImprimir(devolucion.id()),botonPdf(devolucion.id()),
            new AppActionButton(ActionType.CLOSE,ButtonSize.MAIN,"Cerrar",e->dialogo.close()));
        dialogo.open();
    }

    private void cerrar(){close();if(alCerrar!=null)alCerrar.run();}
    private String estadoLabel(EstadoDevolucionFacturaFiltro e){return switch(e){case TODAS->"Todas";case PAGADA->"Pagadas";case PARCIALMENTE_DEVUELTA->"Parcialmente devueltas";case DEVUELTA->"Devueltas";};}
    private static String money(BigDecimal v){return PosNumberFormatter.money(v);}
    private static String qty(BigDecimal v){return PosNumberFormatter.quantity(v);}
}
