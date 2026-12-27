package bo.aportaya.grupos;

import static bo.aportaya.plataforma.dominio.Moneda.BOB;
import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.grupos.aplicacion.AvisarRepartoDelCierre;
import bo.aportaya.grupos.aplicacion.CU65Retirarse.EntradaRetiro;
import bo.aportaya.grupos.aplicacion.CU65Retirarse.SalidaRetiro;
import bo.aportaya.grupos.aplicacion.DevolverTurnoCobrado;
import bo.aportaya.grupos.aplicacion.DevolverTurnoCobrado.TurnoDevuelto;
import bo.aportaya.grupos.infraestructura.RepartoDelGrupoRepositorio;
import bo.aportaya.grupos.infraestructura.TurnoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * CU-65 y CU-215 · el banco devuelve el pago de alguien que se retiro. De quien es esa bolsa lo dice si ya habia cobrado al irse, no
 * como le quedo la cuenta. {@code entregas} es un doble de contrato (sus dos avisos); la base y el rol, reales.
 */
class CU65DeQuienEsElTurnoDevueltoTest extends BaseDeCicloCompleto {

    private final AvisarRepartoDelCierre aviso =
            new AvisarRepartoDelCierre(new Datos(dsl), new RepartoDelGrupoRepositorio(), new Outbox("grupos"));

    /** {@code guardado} falso: un retiro de antes de guardar el dato. {@code posicion}: como quedo esa fila. */
    @ParameterizedTest(name = "aportó {0}, debe {1}, {2}, dato guardado {3}")
    @CsvSource({
        "0.00, 0.00, NEUTRA, true",
        "500.00, 500.00, NEUTRA, true",
        "100.00, 0.00, ACREEDORA, true",
        "100.00, 100.00, DEUDORA, true",
        "0.00, 0.00, NEUTRA, false",
        "500.00, 500.00, NEUTRA, false",
        "100.00, 0.00, ACREEDORA, false",
        "100.00, 100.00, DEUDORA, false",
    })
    @DisplayName(
            "Dado quien se fue sin haber cobrado, le haya quedado algo a favor, nada o una deuda · Cuando el banco devuelve lo que igual se le pagó · Entonces el turno no es suyo, el grupo termina y su plata entra al reparto")
    void seFueSinCobrar(String aportado, String debe, String posicion, boolean guardado) {
        UUID grupo = iniciado();
        List<Turno> turnos = turnos(grupo);
        Turno ultimo = turnos.get(2);
        retirar(ultimo, aportado, debe, posicion, guardado);
        cobranTodos(grupo, turnos, OffsetDateTime.now());

        devolver(grupo, ultimo);

        assertThat(titular(ultimo)).isEmpty();
        pasoLaFechaDe(ultimo);
        assertThat(cerrar()).contains(grupo);
        avisar(AvisarRepartoDelCierre.NADA);
        assertThat(sinNuevaEntrega(grupo)).containsExactly(entregaDe(ultimo).toString());
        assertThat(yaHabiaCobrado(ultimo)).isEqualTo("false");
    }

    @ParameterizedTest(name = "{0}, dato guardado {1}")
    @CsvSource({"NEUTRA, true", "DEUDORA, true", "NEUTRA, false", "DEUDORA, false"})
    @DisplayName(
            "Dado quien cobró y después se fue, sin deuda o con ella · Cuando el banco devuelve su pago una vez y otra · Entonces el turno sigue siendo suyo y el grupo lo espera")
    void seFueDespuesDeCobrar(String posicion, boolean guardado) {
        UUID grupo = iniciado();
        List<Turno> turnos = turnos(grupo);
        Turno primero = turnos.get(0);
        cobranTodos(grupo, turnos, OffsetDateTime.now().minusMinutes(1));
        retirar(primero, "300.00", "0.00", posicion, guardado);

        for (int vez = 0; vez < 2; vez++) {
            devolver(grupo, primero);
            assertThat(titular(primero)).contains(primero.participanteId());
            pasoLaFechaDe(primero);
            assertThat(cerrar()).doesNotContain(grupo);
            assertThat(estado(primero)).isEqualTo("PROGRAMADO");
            if (vez == 0) {
                entregar(grupo, primero, UUID.randomUUID(), OffsetDateTime.now().plusSeconds(20));
                devueltoEn = OffsetDateTime.now().plusSeconds(40);
            }
        }
        assertThat(yaHabiaCobrado(primero)).isEqualTo("true");
        entregar(grupo, primero, UUID.randomUUID(), OffsetDateTime.now().plusSeconds(60));
        assertThat(cerrar()).contains(grupo);
        avisar(AvisarRepartoDelCierre.NADA);
        assertThat(sinNuevaEntrega(grupo)).isEmpty();
    }

    @Test
    @DisplayName(
            "Dado un retiro de antes del que no se puede saber si ya había cobrado · Cuando el banco devuelve su pago · Entonces no se paga, no se anula ni se reparte, queda contado y sigue cuando una persona lo aclara")
    void noSeSabe() {
        UUID grupo = iniciado();
        List<Turno> turnos = turnos(grupo);
        Turno ultimo = turnos.get(2);
        int antes = sinSaber();
        retirar(ultimo, "0.00", "0.00", "NEUTRA", false);
        // Se entrego antes del retiro y se anoto aca despues: los dos hechos no coinciden.
        cobranTodos(grupo, turnos, OffsetDateTime.now().minusHours(3));

        devolver(grupo, ultimo);

        assertThat(yaHabiaCobrado(ultimo)).isEqualTo("null");
        assertThat(titular(ultimo)).isEmpty();
        pasoLaFechaDe(ultimo);
        assertThat(cerrar()).doesNotContain(grupo);
        assertThat(estado(ultimo)).isEqualTo("PROGRAMADO");
        assertThat(sinSaber()).isEqualTo(antes + 1);

        dslFixtura.execute(
                "UPDATE grupos.solicitud_retiro SET ya_habia_cobrado = false WHERE participante_id = ?",
                ultimo.participanteId());
        assertThat(cerrar()).contains(grupo);
        avisar(AvisarRepartoDelCierre.NADA);
        assertThat(sinNuevaEntrega(grupo)).hasSize(1);
        assertThat(sinSaber()).isEqualTo(antes);
    }

    @Test
    @DisplayName(
            "Dado un aviso de cierre que recibió una versión anterior · Cuando se pide volver a mandar los de antes de un momento · Entonces sale uno más con lo mismo, una sola vez, y uno futuro espera")
    void volverAMandar() {
        UUID grupo = iniciado();
        List<Turno> turnos = turnos(grupo);
        Turno ultimo = turnos.get(2);
        OffsetDateTime antesDeTodo = OffsetDateTime.now();
        retirar(ultimo, "100.00", "0.00", "ACREEDORA", true);
        cobranTodos(grupo, turnos, OffsetDateTime.now());
        devolver(grupo, ultimo);
        pasoLaFechaDe(ultimo);
        assertThat(cerrar()).contains(grupo);
        UUID sinDevuelta = terminadoSinDevuelta();
        avisar(AvisarRepartoDelCierre.NADA);

        avisar(antesDeTodo);
        avisar(OffsetDateTime.now().plusHours(1));
        assertThat(cargas(grupo)).hasSize(1);

        OffsetDateTime desde = OffsetDateTime.now();
        for (int vez = 0; vez < 3; vez++) {
            avisar(desde);
        }
        assertThat(cargas(grupo)).hasSize(2);
        assertThat(cargas(grupo).get(1)).isEqualTo(cargas(grupo).get(0));
        assertThat(cargas(sinDevuelta)).as("solo los que lo necesitan").hasSize(1);
    }

    // --- armado -------------------------------------------------------------------------------------------------

    private OffsetDateTime devueltoEn = OffsetDateTime.now().plusSeconds(10);

    private UUID terminadoSinDevuelta() {
        UUID grupo = iniciado();
        cobranTodos(grupo, turnos(grupo), OffsetDateTime.now());
        assertThat(cerrar()).contains(grupo);
        return grupo;
    }

    private void cobranTodos(UUID grupo, List<Turno> turnos, OffsetDateTime cuando) {
        turnos.forEach(t -> {
            abrir(t);
            entregar(grupo, t, UUID.randomUUID(), cuando);
        });
    }

    /** El retiro real. Una deudora ya no se aprueba (AP-CU65-02): su fila, de antes, se arma sobre un retiro aprobado. */
    private void retirar(Turno t, String aportado, String debe, String posicion, boolean guardado) {
        confirmarCuotas(t, OffsetDateTime.now().minusMinutes(1));
        UUID titular = (UUID)
                dslFixtura.fetchValue("SELECT usuario_id FROM grupos.participante WHERE id = ?", t.participanteId());
        SalidaRetiro salida = comoServicio(() -> retirarse.solicitar(
                new EntradaRetiro(
                        t.participanteId(),
                        "me mudo de ciudad",
                        OffsetDateTime.now(),
                        Dinero.de(aportado, BOB),
                        Dinero.de(debe, BOB),
                        Dinero.cero(BOB),
                        Dinero.cero(BOB),
                        false,
                        Optional.empty()),
                ContextoSesion.de(
                        titular, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()))));
        if ("DEUDORA".equals(posicion)) {
            dslFixtura.execute(
                    "UPDATE grupos.solicitud_retiro SET posicion = 'DEUDORA' WHERE id = ?", salida.solicitudId());
        } else {
            assertThat(salida.posicion().tipo().name()).isEqualTo(posicion);
        }
        if (!guardado) {
            dslFixtura.execute(
                    "UPDATE grupos.solicitud_retiro SET ya_habia_cobrado = NULL WHERE id = ?", salida.solicitudId());
        }
    }

    private void devolver(UUID grupo, Turno t) {
        var caso = new DevolverTurnoCobrado(new Datos(dsl), new TurnoRepositorio());
        comoServicio(() -> caso.procesar(new TurnoDevuelto(
                UUID.randomUUID(),
                UUID.randomUUID(),
                grupo,
                t.periodoId(),
                t.id(),
                UUID.randomUUID(),
                entregaDe(t),
                devueltoEn)));
    }

    private void avisar(OffsetDateTime reemitirDesde) {
        comoServicio(() ->
                aviso.avisar(500, reemitirDesde, new Traza(UUID.randomUUID().toString())));
    }

    private int sinSaber() {
        return comoServicio(
                () -> aviso.sinSaberDeQuien(new Traza(UUID.randomUUID().toString())));
    }

    /** Lo pregunta el sistema, como hace {@code entregas}: con la identidad puesta, tambien vale con politica de fila. */
    private static Optional<UUID> titular(Turno t) {
        return comoServicio(() ->
                        new Datos(dsl).conContexto(sistema(), d -> new TurnoRepositorio().titularDelTurno(d, t.id())))
                .orElseThrow();
    }

    private static String estado(Turno t) {
        return uno("SELECT estado FROM grupos.turno WHERE id = ?", t.id());
    }

    private static String yaHabiaCobrado(Turno t) {
        return uno(
                "SELECT ya_habia_cobrado::text FROM grupos.solicitud_retiro WHERE participante_id = ?",
                t.participanteId());
    }

    private static List<String> cargas(UUID grupo) {
        return dslFixtura
                .fetch(
                        "SELECT payload::text FROM grupos.evento_dominio WHERE tipo = 'grupos.reparto_del_cierre' AND agregado_id = ? ORDER BY ocurrido_en",
                        grupo)
                .map(f -> f.get(0, String.class));
    }

    private static List<String> sinNuevaEntrega(UUID grupo) {
        return dslFixtura
                .fetch(
                        """
                        SELECT jsonb_array_elements_text(payload -> 'sinNuevaEntrega') FROM grupos.evento_dominio
                         WHERE tipo = 'grupos.reparto_del_cierre' AND agregado_id = ?
                        """,
                        grupo)
                .map(f -> f.get(0, String.class));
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
