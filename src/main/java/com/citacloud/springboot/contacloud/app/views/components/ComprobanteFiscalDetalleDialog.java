package com.citacloud.springboot.contacloud.app.views.components;
import com.citacloud.springboot.contacloud.app.dto.Fiscal608Dto.*;
import com.citacloud.springboot.contacloud.app.security.TenantContext;
import com.citacloud.springboot.contacloud.app.errors.UiErrorHandler;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.textfield.*;
import com.vaadin.flow.component.html.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.*;

/** Acciones del comprobante origen; no se utiliza para capturar filas del 608. */
public class ComprobanteFiscalDetalleDialog extends Dialog {
 public ComprobanteFiscalDetalleDialog(Comprobante c,BiFunction<UUID,LocalDate,List<Motivo>> motivos,BiFunction<UUID,Anular,UUID> anular,Runnable despues){this(c,motivos,anular,despues,null);}
 public ComprobanteFiscalDetalleDialog(Comprobante c,BiFunction<UUID,LocalDate,List<Motivo>> motivos,BiFunction<UUID,Anular,UUID> anular,Runnable despues,Function<UUID,com.citacloud.springboot.contacloud.app.dto.Fiscal608ContextoDto.Plan> evaluator){
  setHeaderTitle("COMPROBANTE FISCAL");setWidth("min(900px,96vw)");var info=new AppDetailSection("INFORMACIÓN GENERAL").field("NCF",c.ncf()).field("NCF".equals(c.origenTipo())?"Fecha de asignación":"Fecha emisión",c.emision().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))).field("Tipo comprobante",c.tipoNombre()).field("Estado",c.estado()).field("Origen",c.modulo()).field("Documento",c.numero());info.addClassName("cc-detail-four");add(info);
  String permiso="FACTURA".equals(c.origenTipo())?"facturas.anular":"secuencias.anular_comprobante";
  var eligibility=evaluator==null?null:evaluator.apply(c.id());
  if(eligibility!=null&&!eligibility.allowed())add(new Paragraph(eligibility.mensaje()));
  if(eligibility!=null&&eligibility.allowed()&&"EMITIDO".equals(c.estado())&&TenantContext.principalActual().permisos().contains(permiso))getFooter().add(new AppActionButton(ActionType.VOID,ButtonSize.MAIN,"Anular comprobante",e->modal(c,motivos,anular,despues)));
  getFooter().add(new AppActionButton(ActionType.CLOSE,ButtonSize.MAIN,"Cerrar",e->close()));
 }
 private void modal(Comprobante c,BiFunction<UUID,LocalDate,List<Motivo>> catalogo,BiFunction<UUID,Anular,UUID> anular,Runnable despues){
  var d=new Dialog();d.setHeaderTitle("ANULAR COMPROBANTE FISCAL");d.setWidth("min(760px,96vw)");var ncf=new TextField("NCF");ncf.setReadOnly(true);ncf.setValue(c.ncf());ncf.setWidthFull();
  var fecha=new DatePicker("Fecha de anulación",LocalDate.now(ZoneId.of("America/Santo_Domingo")));fecha.setRequired(true);fecha.setLocale(Locale.forLanguageTag("es-DO"));fecha.setI18n(new DatePicker.DatePickerI18n().setDateFormat("dd/MM/yyyy"));
  var tipo=new ComboBox<Motivo>("Tipo de anulación");tipo.setItemLabelGenerator(m->m.codigo()+" — "+m.nombre());tipo.setRequired(true);tipo.setWidthFull();var observacion=new TextArea("Observación");observacion.setMaxLength(1000);observacion.setWidthFull();
  Runnable cargar=()->{tipo.clear();if(fecha.getValue()!=null)try{tipo.setItems(catalogo.apply(c.id(),fecha.getValue()));}catch(RuntimeException ex){UiErrorHandler.show(ex,"No fue posible cargar los tipos de anulación.");}};cargar.run();fecha.addValueChangeListener(e->cargar.run());
  var campos=new Div(fecha,tipo);campos.addClassName("cc-fiscal-cancel-fields");d.add(ncf,campos,observacion);UUID clave=UUID.randomUUID();var aceptar=new AppActionButton(ActionType.VOID,ButtonSize.MAIN,"Anular comprobante",null);
  aceptar.addClickListener(e->{if(fecha.getValue()==null||tipo.getValue()==null){fecha.setInvalid(fecha.getValue()==null);tipo.setInvalid(tipo.getValue()==null);return;}var confirmacion=new ConfirmDialog();confirmacion.setHeader("ANULAR COMPROBANTE");confirmacion.setText("¿Deseas anular el comprobante "+c.ncf()+"? Esta acción afectará su estado fiscal y será considerada para el Formato 608 cuando corresponda.");confirmacion.setCancelable(true);confirmacion.setCancelText("Cancelar");confirmacion.setConfirmText("Anular");confirmacion.setConfirmButtonTheme("error primary");confirmacion.addConfirmListener(ev->{aceptar.setEnabled(false);try{anular.apply(c.id(),new Anular(fecha.getValue(),tipo.getValue().codigo(),observacion.getValue(),c.version(),clave));d.close();close();despues.run();com.vaadin.flow.component.notification.Notification.show("Comprobante fiscal anulado.");}catch(RuntimeException ex){aceptar.setEnabled(true);UiErrorHandler.show(ex,"No fue posible anular el comprobante.");}});confirmacion.open();});
  d.getFooter().add(aceptar,new AppActionButton(ActionType.CANCEL,ButtonSize.MAIN,"Cancelar",e->d.close()));d.open();
 }
}
