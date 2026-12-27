package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.grupos.aplicacion.CU65Retirarse.SalidaRetiro;
import bo.aportaya.grupos.aplicacion.DevolverTurnoCobrado;
import bo.aportaya.grupos.aplicacion.DevolverTurnoCobrado.TurnoDevuelto;
import bo.aportaya.grupos.aplicacion.MarcarTurnoCobrado;
import bo.aportaya.grupos.infraestructura.TurnoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El banco devuelve un pago ya confirmado. {@code entregas} es un doble de contrato (sus dos avisos); la base y el rol, reales. */
class CU65TurnoDevueltoTest extends BaseDeCicloCompleto {

    private final OffsetDateTime pago = OffsetDateTime.now().minusHours(3);
    private final OffsetDateTime devolucion = pago.plusHours(1);
    private final OffsetDateTime pagoNuevo = pago.plusHours(2);

    @Test
    @DisplayName(
            "Dado un turno pagado que el banco devolvió · Cuando llega el aviso · Entonces vuelve a estar pendiente y el grupo no termina hasta que se paga de nuevo")
    void vuelveAEstarPendiente() {
        UUID grupo = iniciado();
        List<Turno> turnos = turnos(grupo);
        turnos.forEach(t -> {
            abrir(t);
            entregar(grupo, t, UUID.randomUUID(), pago);
        });
        Turno ultimo = turnos.get(2);

        assertThat(devolver(grupo, ultimo, UUID.randomUUID(), devolucion))
                .isEqualTo(DevolverTurnoCobrado.Resultado.APLICADO);
        assertThat(estados(ultimo)).isEqualTo("PROGRAMADO/ABIERTO");
        assertThat(cerrar()).doesNotContain(grupo);

        assertThat(entregar(grupo, ultimo, UUID.randomUUID(), pagoNuevo))
                .isEqualTo(MarcarTurnoCobrado.Resultado.APLICADO);
        assertThat(estados(ultimo)).isEqualTo("COBRADO/LIQUIDADO");
        assertThat(cerrar()).contains(grupo);
    }

    @Test
    @DisplayName("fuera de orden: el pago nuevo llega antes que la devolución del viejo, y la devolución no lo deshace")
    void elPagoNuevoPrimero() {
        UUID grupo = iniciado();
        Turno primero = turnos(grupo).get(0);
        entregar(grupo, primero, UUID.randomUUID(), pago);
        entregar(grupo, primero, UUID.randomUUID(), pagoNuevo);

        assertThat(devolver(grupo, primero, UUID.randomUUID(), devolucion))
                .isEqualTo(DevolverTurnoCobrado.Resultado.SOLO_ANOTADO);
        assertThat(estados(primero)).isEqualTo("COBRADO/LIQUIDADO");
    }

    @Test
    @DisplayName(
            "fuera de orden: la devolución llega antes que la entrega que deshace, y esa entrega no marca el turno")
    void laDevolucionPrimero() {
        UUID grupo = iniciado();
        Turno primero = turnos(grupo).get(0);

        assertThat(devolver(grupo, primero, UUID.randomUUID(), devolucion))
                .isEqualTo(DevolverTurnoCobrado.Resultado.SOLO_ANOTADO);
        assertThat(entregar(grupo, primero, UUID.randomUUID(), pago))
                .isEqualTo(MarcarTurnoCobrado.Resultado.YA_DEVUELTO);
        assertThat(estados(primero)).isEqualTo("PROGRAMADO/ABIERTO");

        entregar(grupo, primero, UUID.randomUUID(), pagoNuevo);
        assertThat(estados(primero)).isEqualTo("COBRADO/LIQUIDADO");
    }

    @Test
    @DisplayName("evento duplicado: la misma devolución dos veces, y después del pago nuevo, no cambia nada")
    void repetida() {
        UUID grupo = iniciado();
        Turno primero = turnos(grupo).get(0);
        UUID evento = UUID.randomUUID();
        entregar(grupo, primero, UUID.randomUUID(), pago);
        devolver(grupo, primero, evento, devolucion);
        entregar(grupo, primero, UUID.randomUUID(), pagoNuevo);

        assertThat(devolver(grupo, primero, evento, devolucion)).isEqualTo(DevolverTurnoCobrado.Resultado.DUPLICADO);
        assertThat(devolver(grupo, primero, UUID.randomUUID(), devolucion))
                .isEqualTo(DevolverTurnoCobrado.Resultado.SOLO_ANOTADO);
        assertThat(estados(primero)).isEqualTo("COBRADO/LIQUIDADO");
    }

    @Test
    @DisplayName("rechaza: un turno que no es de ese grupo no se devuelve ni se marca consumido")
    void deOtroGrupo() {
        UUID grupo = iniciado();
        Turno ajeno = turnos(iniciado()).get(0);
        UUID evento = UUID.randomUUID();

        assertThatThrownBy(() -> devolver(grupo, ajeno, evento, devolucion)).isInstanceOf(IllegalStateException.class);
        assertThat(contar("SELECT count(*)::int FROM grupos.evento_consumido WHERE id_evento = ?", evento))
                .isZero();
    }

    @Test
    @DisplayName("rechaza: un grupo que ya terminó no se reabre; el turno queda pendiente y el pago nuevo lo marca")
    void grupoTerminado() {
        UUID grupo = iniciado();
        List<Turno> turnos = turnos(grupo);
        turnos.forEach(t -> {
            abrir(t);
            entregar(grupo, t, UUID.randomUUID(), pago);
        });
        assertThat(cerrar()).contains(grupo);

        assertThat(devolver(grupo, turnos.get(2), UUID.randomUUID(), devolucion))
                .isEqualTo(DevolverTurnoCobrado.Resultado.APLICADO_CON_GRUPO_TERMINADO);
        assertThat(estados(turnos.get(2))).isEqualTo("PROGRAMADO/LIQUIDADO");
        assertThat(uno("SELECT estado FROM grupos.grupo WHERE id = ?", grupo)).isEqualTo("FINALIZADO");

        entregar(grupo, turnos.get(2), UUID.randomUUID(), pagoNuevo);
        assertThat(estados(turnos.get(2))).isEqualTo("COBRADO/LIQUIDADO");
    }

    @Test
    @DisplayName(
            "Dado quien se fue sin haber cobrado y a quien igual se le pagó · Cuando el banco devuelve ese pago · Entonces al cerrar el ciclo se le anuncia lo que aportó, una sola vez")
    void aQuienSeFueLeVuelveACorresponder() {
        UUID grupo = iniciado();
        List<Turno> turnos = turnos(grupo);
        Turno ultimo = turnos.get(2);
        SalidaRetiro salida = pedirRetiro(ultimo, "100.00");
        for (Turno t : turnos) {
            abrir(t);
            entregar(grupo, t, UUID.randomUUID(), pago);
        }
        comoServicio(() -> retirarse.liquidarAlCierre(100, sistema()));
        assertThat(liquidados(salida))
                .as("cobro: no recibe ademas lo que aporto")
                .isZero();

        devolver(grupo, ultimo, UUID.randomUUID(), devolucion);
        assertThat(titular(ultimo)).as("se fue antes de cobrar").isEmpty();
        pasoLaFechaDe(ultimo);
        assertThat(cerrar()).contains(grupo);
        comoServicio(() -> retirarse.liquidarAlCierre(100, sistema()));
        comoServicio(() -> retirarse.liquidarAlCierre(100, sistema()));

        assertThat(liquidados(salida)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado quien cobró, pagó todo y se fue · Cuando el banco devuelve su pago · Entonces el turno sigue siendo suyo y el grupo espera a que se le pague de nuevo")
    void quienCumplioSigueSiendoElDueno() {
        UUID grupo = iniciado();
        List<Turno> turnos = turnos(grupo);
        for (Turno t : turnos) {
            abrir(t);
        }
        Turno primero = turnos.get(0);
        entregar(grupo, primero, UUID.randomUUID(), pago);
        assertThat(pedirRetiro(primero, "300.00").posicion().tipo().name()).isNotEqualTo("ACREEDORA");
        assertThat(titular(primero)).as("ya cobro: nadie mas que pagar").isEmpty();

        devolver(grupo, primero, UUID.randomUUID(), devolucion);

        assertThat(titular(primero)).contains(primero.participanteId());
        pasoLaFechaDe(primero);
        cerrar();
        assertThat(estados(primero)).isEqualTo("PROGRAMADO/ABIERTO");
        entregar(grupo, primero, UUID.randomUUID(), pagoNuevo);
        assertThat(estados(primero)).isEqualTo("COBRADO/LIQUIDADO");
    }

    @Test
    @DisplayName(
            "concurrencia: la devolución y el cierre del ciclo a la vez; nunca queda terminado con el período abierto")
    void conElCierreALaVez() {
        for (int i = 0; i < 15; i++) {
            UUID grupo = iniciado();
            List<Turno> turnos = turnos(grupo);
            turnos.forEach(t -> {
                abrir(t);
                entregar(grupo, t, UUID.randomUUID(), pago);
            });
            var uno = CompletableFuture.runAsync(this::cerrar);
            var otro =
                    CompletableFuture.supplyAsync(() -> devolver(grupo, turnos.get(2), UUID.randomUUID(), devolucion));
            uno.join();
            otro.join();

            assertThat(uno("SELECT estado FROM grupos.grupo WHERE id = ?", grupo) + "/" + estados(turnos.get(2)))
                    .isIn("FINALIZADO/PROGRAMADO/LIQUIDADO", "CONFORMADO/PROGRAMADO/ABIERTO");
        }
    }

    // --- armado -------------------------------------------------------------------------------------------------

    private DevolverTurnoCobrado.Resultado devolver(UUID grupo, Turno t, UUID evento, OffsetDateTime cuando) {
        var caso = new DevolverTurnoCobrado(new Datos(dsl), new TurnoRepositorio());
        return comoServicio(() -> caso.procesar(
                new TurnoDevuelto(
                evento,
                UUID.randomUUID(),
                grupo,
                t.periodoId(),
                t.id(),
                UUID.randomUUID(),
                entregaDe(t),
                cuando)));
    }

    private static java.util.Optional<UUID> titular(Turno t) {
        return comoServicio(() -> new TurnoRepositorio().titularDelTurno(dsl, t.id()))
                .orElseThrow();
    }

    private static String estados(Turno t) {
        return uno(
                "SELECT t.estado || '/' || p.estado FROM grupos.turno t JOIN grupos.periodo p ON p.id = t.periodo_id WHERE t.id = ?",
                t.id());
    }

    private static void pasoLaFechaDe(Turno t) {
        dslFixtura.execute(
                """
                UPDATE grupos.periodo SET fecha_inicio = ?, fecha_limite_pago = ?, fecha_fin_gracia = ?, fecha_entrega_prevista = ?
                 WHERE id = ?
                """,
                LocalDate.now().minusDays(9),
                LocalDate.now().minusDays(7),
                LocalDate.now().minusDays(5),
                LocalDate.now().minusDays(3),
                t.periodoId());
    }
}
