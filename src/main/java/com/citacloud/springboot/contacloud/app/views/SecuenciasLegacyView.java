package com.citacloud.springboot.contacloud.app.views;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.*;
import jakarta.annotation.security.PermitAll;

/** Compatibilidad de enlaces guardados; no contiene una segunda administración. */
@Route(value="secuencias",layout=MainLayout.class)
@RouteAlias(value="configuracion/fiscal/secuencias",layout=MainLayout.class)
@PermitAll
public class SecuenciasLegacyView extends VerticalLayout implements BeforeEnterObserver {
    @Override public void beforeEnter(BeforeEnterEvent event){event.forwardTo(NcfView.class);}
}
