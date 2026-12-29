package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.CU19ReembolsarPago.EntradaReembolso;
import bo.aportaya.aportes.aplicacion.CU19SeguirElCierre;
import bo.aportaya.aportes.aplicacion.CU19SeguirElCierre.ReembolsoAplicado;
import bo.aportaya.aportes.aplicacion.CU19SeguirElCierre.ReembolsoRechazado;
import bo.aportaya.aportes.aplicacion.CU21CobrarAporte.EntradaCobro;
import bo.aportaya.aportes.aplicacion.ReembolsosPorDevolver;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.CierreDeAportesRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.aportes.infraestructura.ReembolsosPorDevolverRepositorio;
import bo.aportaya.aportes.infraestructura.ReembolsosPorDevolverRepositorio.PorDevolver;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-19 · un reembolso aprobado esta en camino hasta que el libro avisa que movio la plata. */
class CU19ConfirmacionDelLibroTest extends BaseDeAportes {

    private final CU19SeguirElCierre seguir = new CU19SeguirElCierre(
            new Datos(dsl),
            new PagoRepositorio(),
            new ObligacionRepositorio(),
            new CierreDeAportesRepositorio(),
            new Consumidos("aportes"),
            new AuditoriaRepositorio(),
            Reloj.delSistema());

    private UUID pago;
    private UUID obligacion;
    private UUID reembolso;

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private void aprobado() {
        UUID duena = fixtura.usuario();
        obligacion = fixtura.obligacion(duena, "100.00", 10).id();
        pago = transaccion
                .execute(t -> cobroCU.acreditar(
                        new EntradaCobro(
                                "cob-" + UUID.randomUUID(),
                                obligacion,
                                Dinero.de("100.00", Moneda.BOB),
                                Dinero.de("0.00", Moneda.BOB),
                                "BILLETERA_MOVIL",
                                "ref-" + UUID.randomUUID(),
                                Optional.empty(),
                                true),
                        contextoDe(duena)))
                .pagoId();
        reembolso = transaccion
                .execute(t -> reembolsoCU.solicitar(
                        new EntradaReembolso(
                                pago,
                                Dinero.de("40.00", Moneda.BOB),
                                "DUPLICADO",
                                UUID.randomUUID().toString()),
                        contextoDe(duena)))
                .reembolsoId();
        transaccion.execute(t -> aprobacionCU.aprobar(reembolso, contextoDe(fixtura.usuario())));
    }

    private boolean confirma(UUID evento) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_aportes");
            return seguir.aplicado(new ReembolsoAplicado(evento, UUID.randomUUID(), reembolso, pago));
        });
    }

    private boolean rechaza() {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_aportes");
            return seguir.rechazado(new ReembolsoRechazado(
                    UUID.randomUUID(), UUID.randomUUID(), reembolso, pago, "APORTE_YA_DEVUELTO"));
        });
    }

    private String estado() {
        return new PagoRepositorio().verReembolso(dsl, reembolso).orElseThrow().estado();
    }

    private String enCamino() {
        return new ObligacionRepositorio()
                .vista(dsl, obligacion)
                .orElseThrow()
                .devolucionEnCamino()
                .map(d -> d.monto().toPlainString())
                .orElse("nada");
    }

    private int sinConfirmar(int minutos) {
        return contar("SELECT cuantos::int FROM aportes.fn_ops_reembolsos_sin_confirmar(?)", minutos);
    }

    @Test
    @DisplayName("cuadre: aprobado figura en camino y avisa; con la confirmacion queda EJECUTADO y deja de avisar")
    void enCaminoHastaLaConfirmacion() {
        int antes = sinConfirmar(0);
        aprobado();
        assertThat(estado()).isEqualTo("APROBADO");
        assertThat(enCamino()).isEqualTo("40.00");
        assertThat(sinConfirmar(0)).isEqualTo(antes + 1);
        assertThat(sinConfirmar(60)).isZero(); // recien aprobado: todavia en plazo

        assertThat(confirma(UUID.randomUUID())).isTrue();

        assertThat(estado()).isEqualTo("EJECUTADO");
        assertThat(enCamino()).isEqualTo("nada");
        assertThat(sinConfirmar(0)).isEqualTo(antes);
    }

    @Test
    @DisplayName("reintento: la confirmacion repetida, con el mismo aviso o con otro, no hace nada")
    void repetida() {
        aprobado();
        UUID evento = UUID.randomUUID();
        assertThat(confirma(evento)).isTrue();
        assertThat(confirma(evento)).isFalse();
        assertThat(confirma(UUID.randomUUID())).isFalse();
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.historial_estado_reembolso WHERE reembolso_id = ? AND estado_nuevo = 'EJECUTADO'",
                        reembolso))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("compensa: si el libro lo rechaza, queda RECHAZADO, la cuota recupera lo pagado y nada en camino")
    void rechazadoPorElLibro() {
        aprobado();
        assertThat(rechaza()).isTrue();
        assertThat(estado()).isEqualTo("RECHAZADO");
        assertThat(enCamino()).isEqualTo("nada");
        assertThat(contar("SELECT monto_pagado::int FROM aportes.obligacion_aporte WHERE id = ?", obligacion))
                .isEqualTo(100);
        // Una confirmacion que llega despues no lo revive.
        assertThat(confirma(UUID.randomUUID())).isFalse();
        assertThat(estado()).isEqualTo("RECHAZADO");
    }

    @Test
    @DisplayName("concurrencia: dos confirmaciones a la vez escriben un solo cambio de estado")
    void aLaVez() throws Exception {
        aprobado();
        List<Callable<Boolean>> dos = List.of(() -> confirma(UUID.randomUUID()), () -> confirma(UUID.randomUUID()));
        int hechas = 0;
        try (var hilos = Executors.newFixedThreadPool(2)) {
            for (var f : hilos.invokeAll(dos)) {
                hechas += f.get() ? 1 : 0;
            }
        }
        assertThat(hechas).isEqualTo(1);
    }

    private List<PorDevolver> porDevolverDe(java.time.OffsetDateTime desde, UUID desdeId) {
        var tesorero = ContextoSesion.de(
                fixtura.usuario(), "TESORERIA", new Traza(UUID.randomUUID().toString()));
        var lista = new ReembolsosPorDevolver(new Datos(dsl), new ReembolsosPorDevolverRepositorio());
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_aportes");
            return lista.listar(desde, desdeId, 100, tesorero).items();
        });
    }

    @Test
    @DisplayName(
            "cuadre: la lista por devolver muestra lo aprobado sin confirmar, una sola vez, y lo suelta al confirmarse")
    void porDevolver() {
        aprobado();

        var antes = porDevolverDe(null, null).stream()
                .filter(f -> f.reembolsoId().equals(reembolso))
                .toList();
        assertThat(antes).hasSize(1);
        assertThat(antes.get(0).monto()).isEqualByComparingTo("40.00");
        assertThat(antes.get(0).pagoId()).isEqualTo(pago);
        assertThat(porDevolverDe(antes.get(0).aprobadoEn(), reembolso))
                .as("desde el cursor no se repite")
                .noneMatch(f -> f.reembolsoId().equals(reembolso));

        confirma(UUID.randomUUID());

        assertThat(porDevolverDe(null, null)).noneMatch(f -> f.reembolsoId().equals(reembolso));
    }
}
