package com.citacloud.springboot.contacloud.app.views;
import com.citacloud.springboot.contacloud.app.dto.Fiscal607Dto.DocumentKind;
import com.citacloud.springboot.contacloud.app.services.*;
import com.citacloud.springboot.contacloud.app.errors.UiErrorHandler;
import com.citacloud.springboot.contacloud.app.views.components.*;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;import com.vaadin.flow.component.html.*;
import com.vaadin.flow.component.combobox.ComboBox;import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.router.*;import jakarta.annotation.security.PermitAll;import java.util.UUID;
@Route(value="ventas/clasificacion-fiscal/:kind/:id",layout=MainLayout.class) @PageTitle("Clasificación fiscal de venta | ContaCloud") @PermitAll
public class ClasificacionFiscalVentaView extends VerticalLayout implements BeforeEnterObserver {
 private final Fiscal607OrigenService service;private Fiscal607OrigenService.Classification current;
 private final ComboBox<String> income=new ComboBox<>("Tipo de ingreso fiscal");private final TextArea reason=new TextArea("Motivo de la clasificación");private final Span number=new Span();
 public ClasificacionFiscalVentaView(Fiscal607OrigenService s){service=s;addClassName("cc-page");income.setItems("1","2","3","4","5","6");income.setItemLabelGenerator(v->switch(v){case "1"->"Ingresos por operaciones";case "2"->"Ingresos financieros";case "3"->"Ingresos extraordinarios";case "4"->"Ingresos por arrendamientos";case "5"->"Venta de activo depreciable";default->"Otros ingresos";});income.setPlaceholder("Clasificación operativa general, cuando corresponda");reason.setMaxLength(500);reason.setWidthFull();add(new AppPageHeader("CLASIFICACIÓN FISCAL DEL DOCUMENTO","Clasifica el ingreso en su operación de origen. Se conserva el historial y se exige revalidar los reportes afectados."),number,income,reason,new AppActionButton(ActionType.SAVE,ButtonSize.MAIN,"Guardar clasificación fiscal",e->save()));}
 @Override public void beforeEnter(BeforeEnterEvent event){try{current=service.obtener(DocumentKind.valueOf(event.getRouteParameters().get("kind").orElseThrow()),UUID.fromString(event.getRouteParameters().get("id").orElseThrow()));number.setText(current.sourceNumber());if(current.incomeType()!=null)income.setValue(current.incomeType());}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible consultar la clasificación del documento.");event.rerouteTo(DashboardView.class);}}
 private void save(){try{current=service.actualizar(current.kind(),current.id(),new Fiscal607OrigenService.Change(income.getValue(),current.revision(),reason.getValue()));reason.clear();}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible guardar la clasificación fiscal.");}}
}
