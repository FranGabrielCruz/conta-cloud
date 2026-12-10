package com.citacloud.springboot.contacloud.app.views.components;
import java.time.YearMonth;import java.util.*;
import com.vaadin.flow.router.QueryParameters;
import com.citacloud.springboot.contacloud.app.security.TenantContext;
/** Navigation whitelist: business reason codes map to the one configuration screen. Never accept an arbitrary return URL. */
public final class FiscalConfigurationNavigation {
 public static final String ROUTE="configuracion-fiscal";
 private static final Set<String> REASONS=Set.of("COMPANY_FISCAL_ID_MISSING","COMPANY_FISCAL_STATUS_MISSING","ELECTRONIC_ISSUER_STATUS_MISSING","ELECTRONIC_ISSUER_EFFECTIVE_DATE_MISSING");
 private FiscalConfigurationNavigation(){}
 public static boolean canView(){var p=TenantContext.principalActual().permisos();return p.contains("configuracion_fiscal.ver")||p.contains("configuracion_fiscal.editar")||p.contains("EMPRESA_VER")||p.contains("EMPRESA_EDITAR");}
 public static boolean canEdit(){var p=TenantContext.principalActual();return p.accesoTodasSucursales()&&(p.permisos().contains("configuracion_fiscal.editar")||p.permisos().contains("EMPRESA_EDITAR"));}
 public static boolean configurable(String reason){return REASONS.contains(Objects.toString(reason,""));}
 public static QueryParameters parameters(String report,YearMonth period){if(!Set.of("607","608","it-1","ir-17").contains(report))throw new IllegalArgumentException("Reporte de retorno no permitido");return new QueryParameters(Map.of("returnTo",List.of(report),"period",List.of(period.toString())));}
 public static Optional<YearMonth> period(QueryParameters parameters){try{return Optional.of(YearMonth.parse(parameters.getParameters().getOrDefault("period",List.of("")).getFirst()));}catch(RuntimeException ex){return Optional.empty();}}
 public static Optional<String> report(QueryParameters parameters){var values=parameters.getParameters().getOrDefault("returnTo",List.of());return values.size()==1&&Set.of("607","608","it-1","ir-17").contains(values.getFirst())?Optional.of(values.getFirst()):Optional.empty();}
}
