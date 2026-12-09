package com.citacloud.springboot.contacloud.app.views.components;
import com.citacloud.springboot.contacloud.app.dto.Fiscal608Dto.Comprobante;
import com.citacloud.springboot.contacloud.app.services.*;
import com.citacloud.springboot.contacloud.app.errors.UiErrorHandler;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.*;
import java.util.UUID;
public class ComprobantesAsignadosDialog extends Dialog {
 private final UUID secuencia;private final ComprobanteFiscalRegistroService registro;private final AnulacionFiscalService anulaciones;
 private final AppGrid<Comprobante> grid=new AppGrid<>(Comprobante.class);private int pagina;private final Div controles=new Div();
 public ComprobantesAsignadosDialog(UUID secuencia,ComprobanteFiscalRegistroService registro,AnulacionFiscalService anulaciones){this.secuencia=secuencia;this.registro=registro;this.anulaciones=anulaciones;setHeaderTitle("COMPROBANTES NCF ASIGNADOS");setWidth("min(1100px,96vw)");grid.addColumn(Comprobante::ncf).setHeader("NCF");grid.addColumn(c->c.emision().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))).setHeader("Emisión / asignación");grid.addColumn(Comprobante::numero).setHeader("Documento");grid.addColumn(Comprobante::estado).setHeader("Estado");grid.addComponentColumn(c->new AppActionButton(ActionType.VIEW,ButtonSize.GRID_ACTION,"Ver comprobante fiscal",e->new ComprobanteFiscalDetalleDialog(c,anulaciones::motivos,anulaciones::anular,this::cargar,anulaciones::evaluar).open())).setHeader("Acc.");grid.setEmptyStateText("Esta secuencia no conserva comprobantes individuales asignados. Los contadores históricos no se reconstruyen como documentos.");add(grid,controles);getFooter().add(new AppActionButton(ActionType.CLOSE,ButtonSize.MAIN,"Cerrar",e->close()));cargar();}
 private void cargar(){try{var filas=registro.asignados(secuencia,pagina);grid.setItems(filas);controles.removeAll();if(pagina>0)controles.add(new AppActionButton(ActionType.BACK,ButtonSize.MAIN,"Página anterior",e->{pagina--;cargar();}));controles.add(new Span("Página "+(pagina+1)+" · 10 registros por página"));if(filas.size()==10)controles.add(new AppActionButton(ActionType.VIEW,ButtonSize.MAIN,"Página siguiente",e->{pagina++;cargar();}));}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible consultar los comprobantes asignados.");}}
}
