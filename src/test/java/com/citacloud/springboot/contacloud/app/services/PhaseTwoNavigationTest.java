package com.citacloud.springboot.contacloud.app.services;

import com.citacloud.springboot.contacloud.app.views.PhaseTwoPlaceholderView;
import com.citacloud.springboot.contacloud.app.views.NotasCreditoVentaView;
import com.citacloud.springboot.contacloud.app.views.NotasDebitoVentaView;
import com.citacloud.springboot.contacloud.app.views.CajasView;
import com.citacloud.springboot.contacloud.app.views.CuentasBancariasView;
import com.citacloud.springboot.contacloud.app.views.IngresosView;
import com.citacloud.springboot.contacloud.app.views.EgresosView;
import com.citacloud.springboot.contacloud.app.views.TransferenciasView;
import com.citacloud.springboot.contacloud.app.views.ConciliacionBancariaView;
import com.citacloud.springboot.contacloud.app.views.OperacionesCajaView;
import com.citacloud.springboot.contacloud.app.views.SaldosCuentasView;
import com.citacloud.springboot.contacloud.app.views.CuentasPagarView;
import com.citacloud.springboot.contacloud.app.views.ProveedoresView;
import com.citacloud.springboot.contacloud.app.views.OrdenesCompraView;
import com.citacloud.springboot.contacloud.app.views.RecepcionesView;
import com.citacloud.springboot.contacloud.app.views.FacturasProveedoresView;
import com.citacloud.springboot.contacloud.app.views.NotasCreditoProveedoresView;
import com.citacloud.springboot.contacloud.app.views.PagosProveedoresView;
import com.citacloud.springboot.contacloud.app.views.ProductosView;
import com.citacloud.springboot.contacloud.app.views.CategoriasView;
import com.citacloud.springboot.contacloud.app.views.UnidadesMedidaView;
import com.citacloud.springboot.contacloud.app.views.ClientesView;
import com.citacloud.springboot.contacloud.app.views.CotizacionesView;
import com.citacloud.springboot.contacloud.app.views.FacturacionPosView;
import com.citacloud.springboot.contacloud.app.views.AlmacenesView;
import com.citacloud.springboot.contacloud.app.views.MovimientosInventarioView;
import com.citacloud.springboot.contacloud.app.views.InventarioTransferenciasView;
import com.citacloud.springboot.contacloud.app.views.InventarioAjustesView;
import com.citacloud.springboot.contacloud.app.views.InventarioExistenciasView;
import com.citacloud.springboot.contacloud.app.views.InventarioConteoFisicoView;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouteAlias;
import com.vaadin.flow.component.icon.VaadinIcon;
import org.junit.jupiter.api.Test;

import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class PhaseTwoNavigationTest {
    @Test
    void defineTodasLasRutasSinDuplicados() {
        var items = PhaseTwoNavigation.SECTIONS.stream().flatMap(section -> section.items().stream()).toList();

        assertThat(items).hasSize(63);
        assertThat(items).extracting(PhaseTwoNavigation.Item::route).doesNotHaveDuplicates()
            .contains("clientes", "ordenes-compra", "transferencias", "productos", "inventario/existencias",
                "inventario/transferencias", "catalogo-cuentas", "fiscal/606", "activos-fijos",
                "presupuestos", "reportes/financieros", "saldos-cuentas");
        assertThat(PhaseTwoNavigation.SECTIONS).extracting(PhaseTwoNavigation.Section::title)
            .containsExactly("VENTAS", "COMPRAS", "CAJA Y BANCOS", "INVENTARIO", "CONTABILIDAD",
                "FISCAL", "ACTIVOS FIJOS", "FINANZAS", "REPORTES");
    }

    @Test
    void resuelveRutaPrincipalYSecundariaConLaMismaDefinicion() {
        assertThat(PhaseTwoNavigation.byRoute("/facturas")).get()
            .extracting(PhaseTwoNavigation.Item::permission).isEqualTo("facturas.ver");
        assertThat(PhaseTwoNavigation.byRoute("facturas/123/editar")).get()
            .extracting(PhaseTwoNavigation.Item::module).isEqualTo("VENTAS");
        assertThat(PhaseTwoNavigation.byRoute("inventario/transferencias")).get()
            .extracting(PhaseTwoNavigation.Item::permission).isEqualTo("inventario_transferencias.ver");
        assertThat(PhaseTwoNavigation.byRoute("fiscal/606/detalle")).get()
            .extracting(PhaseTwoNavigation.Item::module).isEqualTo("FISCAL");
        assertThat(PhaseTwoNavigation.byRoute("reportes/inventario")).get()
            .extracting(PhaseTwoNavigation.Item::permission).isEqualTo("reportes_inventario.ver");
    }

    @Test
    void conservaElOrdenSolicitadoDentroDeCadaNuevaSeccion() {
        assertThat(section("INVENTARIO").items()).extracting(PhaseTwoNavigation.Item::title)
            .containsExactly("Productos", "Categorías", "Unidades de medida", "Almacenes", "Existencias", "Movimientos", "Transferencias",
                "Ajustes", "Conteo físico");
        assertThat(section("CONTABILIDAD").items()).extracting(PhaseTwoNavigation.Item::title)
            .containsExactly("Catálogo de cuentas", "Asientos contables", "Libro diario", "Libro mayor", "Balanza de Comprobación",
                "Centros de costos", "Cierre contable");
        assertThat(section("FISCAL").items()).extracting(PhaseTwoNavigation.Item::title)
            .containsExactly("NCF", "e-CF", "Impuestos", "Retenciones", "606", "607", "608", "609", "IT-1", "IR-17");
        assertThat(section("ACTIVOS FIJOS").items()).extracting(PhaseTwoNavigation.Item::title)
            .containsExactly("Activos", "Depreciación", "Mantenimiento", "Bajas");
        assertThat(section("FINANZAS").items()).extracting(PhaseTwoNavigation.Item::title)
            .containsExactly("Presupuestos", "Flujo de efectivo", "Proyecciones", "Rentabilidad");
        assertThat(section("REPORTES").items()).extracting(PhaseTwoNavigation.Item::title)
            .containsExactly("Financieros", "Ventas", "Compras", "Inventario", "Fiscal",
                "Cuentas por cobrar", "Cuentas por pagar");
    }

    @Test
    void utilizaIconosDeLaBibliotecaActual() {
        assertThat(PhaseTwoNavigation.SECTIONS.stream().flatMap(section -> section.items().stream()))
            .allSatisfy(item -> assertThat(VaadinIcon.valueOf(item.icon())).isNotNull());
    }

    @Test
    void todasLasDefinicionesTienenUnaRutaVaadinRegistrada() {
        String principal = PhaseTwoPlaceholderView.class.getAnnotation(Route.class).value();
        var aliases = Stream.of(PhaseTwoPlaceholderView.class.getAnnotationsByType(RouteAlias.class))
            .map(RouteAlias::value);
        var registered = Stream.concat(
            Stream.concat(Stream.of(principal), aliases),
            Stream.of(com.citacloud.springboot.contacloud.app.views.FiscalIr17View.class.getAnnotation(Route.class).value(),com.citacloud.springboot.contacloud.app.views.Fiscal607View.class.getAnnotation(Route.class).value(),com.citacloud.springboot.contacloud.app.views.FiscalIt1View.class.getAnnotation(Route.class).value(),com.citacloud.springboot.contacloud.app.views.Fiscal608View.class.getAnnotation(Route.class).value(),com.citacloud.springboot.contacloud.app.views.Fiscal609View.class.getAnnotation(Route.class).value(),com.citacloud.springboot.contacloud.app.views.Fiscal606View.class.getAnnotation(Route.class).value(),com.citacloud.springboot.contacloud.app.views.RetencionesView.class.getAnnotation(Route.class).value(),com.citacloud.springboot.contacloud.app.views.ImpuestosView.class.getAnnotation(Route.class).value(),com.citacloud.springboot.contacloud.app.views.EcfView.class.getAnnotation(Route.class).value(),com.citacloud.springboot.contacloud.app.views.NcfView.class.getAnnotation(Route.class).value(),com.citacloud.springboot.contacloud.app.views.MantenimientoActivosView.class.getAnnotation(Route.class).value(),
                com.citacloud.springboot.contacloud.app.views.AsientosContablesView.class.getAnnotation(Route.class).value(),
                com.citacloud.springboot.contacloud.app.views.LibroDiarioView.class.getAnnotation(Route.class).value(),
                com.citacloud.springboot.contacloud.app.views.LibroMayorView.class.getAnnotation(Route.class).value(),
                com.citacloud.springboot.contacloud.app.views.BalanzaView.class.getAnnotation(Route.class).value(),
                com.citacloud.springboot.contacloud.app.views.CentrosCostosView.class.getAnnotation(Route.class).value(),
                com.citacloud.springboot.contacloud.app.views.CierreContableView.class.getAnnotation(Route.class).value(),
                com.citacloud.springboot.contacloud.app.views.CatalogoCuentasView.class.getAnnotation(Route.class).value(),
                com.citacloud.springboot.contacloud.app.views.BajasActivosView.class.getAnnotation(Route.class).value(),
                com.citacloud.springboot.contacloud.app.views.DepreciacionesActivosView.class.getAnnotation(Route.class).value(),
                com.citacloud.springboot.contacloud.app.views.ActivosFijosView.class.getAnnotation(Route.class).value(),
                com.citacloud.springboot.contacloud.app.views.CuentasCobrarView.class.getAnnotation(Route.class).value(),
                com.citacloud.springboot.contacloud.app.views.RecibosVentaView.class.getAnnotation(Route.class).value(),
                NotasDebitoVentaView.class.getAnnotation(Route.class).value(),
                NotasCreditoVentaView.class.getAnnotation(Route.class).value(),
                ClientesView.class.getAnnotation(Route.class).value(),
                CotizacionesView.class.getAnnotation(Route.class).value(),
                FacturacionPosView.class.getAnnotation(Route.class).value(),
                CajasView.class.getAnnotation(Route.class).value(),
                ProveedoresView.class.getAnnotation(Route.class).value(),
                ProductosView.class.getAnnotation(Route.class).value(),
                CategoriasView.class.getAnnotation(Route.class).value(),
                UnidadesMedidaView.class.getAnnotation(Route.class).value(),
                AlmacenesView.class.getAnnotation(Route.class).value(),
                MovimientosInventarioView.class.getAnnotation(Route.class).value(),
                InventarioTransferenciasView.class.getAnnotation(Route.class).value(),
                InventarioAjustesView.class.getAnnotation(Route.class).value(),
                InventarioExistenciasView.class.getAnnotation(Route.class).value(),
                InventarioConteoFisicoView.class.getAnnotation(Route.class).value(),
                OrdenesCompraView.class.getAnnotation(Route.class).value(),
                RecepcionesView.class.getAnnotation(Route.class).value(),
                FacturasProveedoresView.class.getAnnotation(Route.class).value(),
                NotasCreditoProveedoresView.class.getAnnotation(Route.class).value(),
                PagosProveedoresView.class.getAnnotation(Route.class).value(),
                CuentasPagarView.class.getAnnotation(Route.class).value(),
                OperacionesCajaView.class.getAnnotation(Route.class).value(),
                CuentasBancariasView.class.getAnnotation(Route.class).value(),
                IngresosView.class.getAnnotation(Route.class).value(),
                EgresosView.class.getAnnotation(Route.class).value(),
                TransferenciasView.class.getAnnotation(Route.class).value(),
                SaldosCuentasView.class.getAnnotation(Route.class).value(),
                ConciliacionBancariaView.class.getAnnotation(Route.class).value())).toList();

        assertThat(registered).doesNotHaveDuplicates();
        assertThat(registered).containsExactlyInAnyOrderElementsOf(
            PhaseTwoNavigation.SECTIONS.stream().flatMap(section -> section.items().stream())
                .map(PhaseTwoNavigation.Item::route).toList());
    }

    private static PhaseTwoNavigation.Section section(String title) {
        return PhaseTwoNavigation.SECTIONS.stream().filter(section -> section.title().equals(title)).findFirst().orElseThrow();
    }
}
