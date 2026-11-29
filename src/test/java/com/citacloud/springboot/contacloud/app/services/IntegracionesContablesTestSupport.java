package com.citacloud.springboot.contacloud.app.services;
import java.util.*;
final class IntegracionesContablesTestSupport {
 static RegistroIntegracionesContables registro(CuentaFinancieraContableService recursos) {
  var c=new IntegracionesContablesOperativas();var retenciones=new RetencionesContables();
  return new RegistroIntegracionesContables(List.of(retenciones.retencionesCompras(recursos),retenciones.retencionesVentas(recursos),retenciones.retencionesPagos(recursos),retenciones.retencionesCobros(recursos),c.ventasAccountingHandler(),c.activosAccountingHandler(),
   c.finanzasAccountingHandler(recursos),new ComprasAccountingHandler(recursos),new AccountsReceivableAccountingHandler(recursos),new AccountsPayableAccountingHandler(recursos),new InventoryAccountingHandler()));
 }
}

