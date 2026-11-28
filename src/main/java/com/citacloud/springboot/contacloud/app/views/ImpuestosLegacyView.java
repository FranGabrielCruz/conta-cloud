package com.citacloud.springboot.contacloud.app.views;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.*;
import jakarta.annotation.security.PermitAll;
@Route(value="impuestos",layout=MainLayout.class)
@RouteAlias(value="configuracion/fiscal/impuestos",layout=MainLayout.class)
@PermitAll
public class ImpuestosLegacyView extends VerticalLayout implements BeforeEnterObserver {
    @Override public void beforeEnter(BeforeEnterEvent event){event.forwardTo(ImpuestosView.class);}
}
