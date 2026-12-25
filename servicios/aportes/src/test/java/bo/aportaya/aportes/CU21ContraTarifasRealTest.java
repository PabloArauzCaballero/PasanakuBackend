package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import bo.aportaya.aportes.aplicacion.CU21EmitirOrdenDeCobro;
import bo.aportaya.aportes.aplicacion.CU21EmitirOrdenDeCobro.Entrada;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.OrdenCobroRepositorio.Orden;
import bo.aportaya.aportes.infraestructura.clientes.ComisionDePasanakuPorHttp;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.client.RestClient;

/**
 * CU-21 · emitir la orden de cobro de una cuota contra la {@code tarifas} REAL ({@link TarifasReal}). Con el doble esto
 * estaba en verde y ninguna orden se podia emitir: la clave de la cotizacion no era un UUID (AP-CU21-12).
 */
class CU21ContraTarifasRealTest extends BaseDeComisionEnLaOrden {

    private CU21EmitirOrdenDeCobro cu;
    private UUID pagador;
    private UUID obligacion;
    private UUID periodo;
    private UUID proveedor;

    @BeforeAll
    static void levantar() throws Exception {
        TarifasReal.levantar();
    }

    @AfterAll
    static void apagar() throws Exception {
        TarifasReal.apagar();
    }

    @BeforeEach
    void preparar() {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(1000);
        fabrica.setReadTimeout(5000);
        cu = new CU21EmitirOrdenDeCobro(
                new Datos(dsl),
                ordenes,
                Reloj.delSistema(),
                new ObligacionRepositorio(),
                new ComisionDePasanakuPorHttp(
                        RestClient.builder().requestFactory(fabrica),
                        TarifasReal.url(),
                        TarifasReal.tarifario(dslFixtura, "APORTE_ACREDITADO", "0.025"),
                        ConfiguracionDeCircuito.porOmision()));
        pagador = fixtura.usuario();
        var ob = fixtura.obligacion(pagador, "500.00", 10);
        obligacion = ob.id();
        periodo = dsl.fetchOne("SELECT periodo_id FROM aportes.obligacion_aporte WHERE id = ?", obligacion)
                .get(0, UUID.class);
        proveedor = fixtura.proveedor("QR_TEST", false, 1);
        TarifasReal.enSesion(pagador, "PARTICIPANTE", "BILLETERA_OPERAR");
    }

    private Orden emitir(Entrada e) {
        return transaccion.execute(t -> cu.emitir(e, contextoDe(pagador)));
    }

    @Test
    @DisplayName("reintento · la orden se emite con la comision de tarifas real, y repetirla no vuelve a cotizar")
    void emite() {
        var pedido = entrada(obligacion, proveedor, pagador, "500.00", "ref-real-1", "k-real-1");

        Orden orden = emitir(pedido);
        Orden repetida = emitir(pedido);

        System.out.println("EVIDENCIA tarifas real · cuota=500.00 comision=" + orden.montoComision() + " QR="
                + orden.monto() + " · repetida=" + repetida.id().equals(orden.id()));
        assertThat(orden.montoComision()).isEqualByComparingTo("12.50");
        assertThat(orden.monto()).isEqualByComparingTo("512.50");
        assertThat(repetida.id()).isEqualTo(orden.id());
        assertThat(TarifasReal.cotizacionesDe(dslFixtura, periodo)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza · si tarifas no autoriza no se emite nada (AP-CU21-12), y el mismo pedido sale cuando autoriza")
    void sinPermisoNoEmite() {
        var pedido = entrada(obligacion, proveedor, pagador, "500.00", "ref-real-2", "k-real-2");
        TarifasReal.enSesion(pagador, "PARTICIPANTE");

        var falla = catchThrowable(() -> emitir(pedido));

        assertThat(((ErrorDeNegocio) falla).codigo().valor()).isEqualTo("AP-CU21-12");
        assertThat(contar("SELECT count(*)::int FROM aportes.orden_cobro WHERE obligacion_id = ?", obligacion))
                .isZero();
        TarifasReal.enSesion(pagador, "PARTICIPANTE", "BILLETERA_OPERAR");
        assertThat(emitir(pedido).montoComision()).isEqualByComparingTo("12.50");
        assertThat(TarifasReal.cotizacionesDe(dslFixtura, periodo)).isEqualTo(1);
    }

    @Test
    @DisplayName("concurrencia · seis toques simultaneos: todos reciben la misma orden y se cotiza una sola vez")
    void seisALaVez() throws Exception {
        var pedido = entrada(obligacion, proveedor, pagador, "500.00", "ref-real-3", "k-real-3");
        var tareas = new ArrayList<Callable<Orden>>();
        for (int i = 0; i < 6; i++) {
            tareas.add(() -> {
                TarifasReal.enSesion(pagador, "PARTICIPANTE", "BILLETERA_OPERAR");
                try {
                    return emitir(pedido);
                } finally {
                    SecurityContextHolder.clearContext();
                }
            });
        }
        var ordenesEmitidas = new ArrayList<UUID>();
        try (var hilos = Executors.newFixedThreadPool(6)) {
            for (var f : hilos.invokeAll(tareas)) {
                ordenesEmitidas.add(f.get().id());
            }
        }

        assertThat(ordenesEmitidas).hasSize(6).containsOnly(ordenesEmitidas.get(0));
        assertThat(TarifasReal.cotizacionesDe(dslFixtura, periodo)).isEqualTo(1);
    }
}
