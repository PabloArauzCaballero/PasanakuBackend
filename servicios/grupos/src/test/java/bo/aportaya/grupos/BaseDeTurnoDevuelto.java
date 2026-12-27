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

/** El armado comun de un turno cuyo pago devuelve el banco: retiros con y sin el dato, pagos, devoluciones y el aviso del cierre. */
abstract class BaseDeTurnoDevuelto extends BaseDeCicloCompleto {

    protected final AvisarRepartoDelCierre aviso =
            new AvisarRepartoDelCierre(new Datos(dsl), new RepartoDelGrupoRepositorio(), new Outbox("grupos"));

    protected OffsetDateTime devueltoEn = OffsetDateTime.now().plusSeconds(10);

    protected UUID terminadoSinDevuelta() {
        UUID grupo = iniciado();
        cobranTodos(grupo, turnos(grupo), OffsetDateTime.now());
        assertThat(cerrar()).contains(grupo);
        return grupo;
    }

    protected void cobranTodos(UUID grupo, List<Turno> turnos, OffsetDateTime cuando) {
        turnos.forEach(t -> {
            abrir(t);
            entregar(grupo, t, UUID.randomUUID(), cuando);
        });
    }

    /** El retiro real. Una deudora ya no se aprueba (AP-CU65-02): su fila, de antes, se arma sobre un retiro aprobado. */
    protected void retirar(Turno t, String aportado, String debe, String posicion, boolean guardado) {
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

    protected void devolver(UUID grupo, Turno t) {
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

    protected void avisar(OffsetDateTime reemitirDesde) {
        comoServicio(() ->
                aviso.avisar(500, reemitirDesde, new Traza(UUID.randomUUID().toString())));
    }

    protected int sinSaber() {
        return comoServicio(
                () -> aviso.sinSaberDeQuien(new Traza(UUID.randomUUID().toString())));
    }

    /** Lo pregunta el sistema, como hace {@code entregas}: con la identidad puesta, tambien vale con politica de fila. */
    protected static Optional<UUID> titular(Turno t) {
        return comoServicio(() ->
                        new Datos(dsl).conContexto(sistema(), d -> new TurnoRepositorio().titularDelTurno(d, t.id())))
                .orElseThrow();
    }

    protected static String estado(Turno t) {
        return uno("SELECT estado FROM grupos.turno WHERE id = ?", t.id());
    }

    protected static String yaHabiaCobrado(Turno t) {
        return uno(
                "SELECT ya_habia_cobrado::text FROM grupos.solicitud_retiro WHERE participante_id = ?",
                t.participanteId());
    }

    protected static List<String> cargas(UUID grupo) {
        return dslFixtura
                .fetch(
                        "SELECT payload::text FROM grupos.evento_dominio WHERE tipo = 'grupos.reparto_del_cierre' AND agregado_id = ? ORDER BY ocurrido_en",
                        grupo)
                .map(f -> f.get(0, String.class));
    }

    protected static List<String> sinNuevaEntrega(UUID grupo) {
        return dslFixtura
                .fetch(
                        """
                        SELECT jsonb_array_elements_text(payload -> 'sinNuevaEntrega') FROM grupos.evento_dominio
                         WHERE tipo = 'grupos.reparto_del_cierre' AND agregado_id = ?
                        """,
                        grupo)
                .map(f -> f.get(0, String.class));
    }

    protected static void pasoLaFechaDe(Turno t) {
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
