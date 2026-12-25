package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import bo.aportaya.nucleofinanciero.aplicacion.CU13PagarAlAliado.SalidaPago;
import bo.aportaya.nucleofinanciero.dominio.puertos.CotizadorDeComision;
import bo.aportaya.nucleofinanciero.infraestructura.CotizadorPorHttp;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * CU-13 · el pago de una compra entregada contra la {@code tarifas} REAL ({@link TarifasReal}). Con dobles esto estaba en
 * verde y ninguna compra se pagaba: la clave no era un UUID y el token de servicio no tenia permiso.
 */
class CU13ContraTarifasRealTest extends BaseDePagoAlAliado {

    private static final UUID CUENTA_DE_SERVICIO = UUID.randomUUID();

    private CotizadorDeComision cotizador;

    @BeforeAll
    static void levantar() throws Exception {
        TarifasReal.levantar();
    }

    @AfterAll
    static void apagar() throws Exception {
        TarifasReal.apagar();
    }

    @BeforeEach
    void conTarifaDelCinco() {
        cotizador = conRespaldo(new CotizadorPorHttp(
                clienteEstricto(),
                TarifasReal.url(),
                TarifasReal.tarifario(dslFixtura, "COMPRA_A_ALIADO", "0.05"),
                Duration.ofSeconds(5)));
        pagoCU = pagoCon(Reloj.delSistema(), cotizador);
        comoPublicidad();
    }

    /** Asi emite identidad el token de una cuenta de servicio: rol de piso y el rol de servicio como permiso. */
    private static void comoPublicidad() {
        TarifasReal.enSesion(CUENTA_DE_SERVICIO, "BACKOFFICE", "SERVICIO_PUBLICIDAD");
    }

    @Test
    @DisplayName("cuadre · tarifas real cotiza el 5 %, el aliado recibe precio menos comision y debe = haber")
    void pagaConComision() {
        var pago = pagar("pago-" + compra, retencion, publicidad);

        assertThat(pago.montoAlAliado().monto()).isEqualByComparingTo("114.00");
        assertThat(pago.comision().monto()).isEqualByComparingTo("6.00");
        var sumas = sistemaFx.sumas(pago.transaccionId());
        System.out.println("CUADRE | tarifas real · debe=" + sumas[0] + " haber=" + sumas[1]);
        assertThat(sumas[0]).isEqualByComparingTo(sumas[1]).isEqualByComparingTo("120.00");
        assertThat(TarifasReal.cotizacionesDe(dslFixtura, retencion)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "reintento · una compra trabada por tarifas se completa sola al repetir, una vez, aunque repitan ocho juntos")
    void laTrabadaSeCompletaUnaVez() throws Exception {
        transaccion.execute(t -> {
            pagoCU.marcarEjecucionPendiente(retencion, publicidad);
            return null;
        });
        TarifasReal.enSesion(CUENTA_DE_SERVICIO, "BACKOFFICE", "SERVICIO_GARANTIA"); // tarifas responde 403
        assertThat(codigo(catchThrowable(() -> pagar("pago-" + compra, retencion, publicidad))))
                .isEqualTo("AP-CU13-11");
        assertThat(estadoDe(retencion)).isEqualTo("VIGENTE");
        assertThat(asientosDe(retencion)).isZero();

        var tareas = new ArrayList<Callable<SalidaPago>>();
        for (int i = 0; i < 8; i++) {
            String clave = i % 2 == 0 ? "pago-" + compra : "otra-" + i + compra;
            tareas.add(() -> {
                comoPublicidad();
                try {
                    return pagar(clave, retencion, publicidad);
                } finally {
                    SecurityContextHolder.clearContext();
                }
            });
        }
        var transacciones = new ArrayList<UUID>();
        try (var hilos = Executors.newFixedThreadPool(8)) {
            for (var f : hilos.invokeAll(tareas)) {
                transacciones.add(f.get().transaccionId());
            }
        }

        assertThat(transacciones).hasSize(8).containsOnly(transacciones.get(0));
        assertThat(asientosDe(retencion)).isEqualTo(1);
        assertThat(estadoDe(retencion)).isEqualTo("EJECUTADA");
        assertThat(TarifasReal.cotizacionesDe(dslFixtura, retencion)).isEqualTo(1);
        System.out.println("IDEMPOTENCIA | trabada, 8 reintentos juntos con claves distintas -> 1 asiento");
    }

    @Test
    @DisplayName(
            "rechaza · otra cuenta cotizo antes por Bs 1 con la misma referencia y la misma clave: la compra de 120 cobra 6, no 0,05")
    void cotizacionAjena() {
        TarifasReal.enSesion(UUID.randomUUID(), "PARTICIPANTE", "BILLETERA_OPERAR");
        var plantada = cotizador.costoDe(
                "COMPRA_A_ALIADO",
                retencion,
                Dinero.de("1.00", Moneda.BOB),
                UUID.nameUUIDFromBytes(("comision:" + retencion).getBytes(StandardCharsets.UTF_8))
                        .toString());
        assertThat(plantada).isPresent();
        dslFixtura.execute(
                "UPDATE tarifas.cotizacion_comision SET valida_hasta = now() - interval '1 hour' WHERE referencia_id = ?",
                retencion);

        comoPublicidad();
        var pago = pagar("pago-" + compra, retencion, publicidad);

        System.out.println("R-TAR-23 | plantada por Bs 1,00; compra de 120,00 paga comision=" + pago.comision()
                + " aliado=" + pago.montoAlAliado());
        assertThat(pago.comision().monto()).isEqualByComparingTo("6.00");
        assertThat(pago.montoAlAliado().monto()).isEqualByComparingTo("114.00");
    }

    @Test
    @DisplayName("reintento · cinco arranques distintos del servicio reciben la misma cotizacion para la misma clave")
    void despuesDeUnReinicio() throws Exception {
        String clave = UUID.randomUUID().toString();
        String tarifario = TarifasReal.tarifario(dslFixtura, "COMPRA_A_ALIADO", "0.05");
        var contestaron = new ArrayList<String>();
        for (int i = 0; i < 5; i++) {
            contestaron.add(OtroArranque.cotizar(tarifario, retencion, clave));
        }

        System.out.println("REINICIO | cinco arranques, misma clave -> "
                + contestaron.stream().distinct().count() + " cotizacion");
        assertThat(contestaron).doesNotContain("SIN_PRECIO").containsOnly(contestaron.get(0));
        assertThat(TarifasReal.cotizacionesDe(dslFixtura, retencion)).isEqualTo(1);
    }
}
