package com.citacloud.springboot.contacloud.app.views.components;

import com.vaadin.flow.component.html.Div;
import java.time.YearMonth;

/** Shared, ordered actions for the compact fiscal status in 607 and 608. */
public final class FiscalIssueActions extends Div {
    public FiscalIssueActions(boolean incidents, boolean configure, String report,
                              YearMonth period, Runnable showIncidents) {
        addClassName("cc-fiscal-issue-actions");
        if (incidents) add(new AppActionButton(ActionType.VIEW, ButtonSize.MAIN,
                "Ver incidencias", e -> showIncidents.run()));
        if (configure) add(configurationButton(report, period));
    }

    public static AppActionButton configurationButton(String report, YearMonth period) {
        var parameters = FiscalConfigurationNavigation.parameters(report, period);
        var button = new AppActionButton(ActionType.CONFIGURE, ButtonSize.MAIN,
                "Configurar datos fiscales", null);
        button.addClickListener(e -> button.getUI().ifPresent(ui ->
                ui.navigate(FiscalConfigurationNavigation.ROUTE, parameters)));
        return button;
    }
}
