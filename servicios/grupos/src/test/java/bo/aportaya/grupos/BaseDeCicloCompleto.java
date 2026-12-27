package bo.aportaya.grupos;

import static bo.aportaya.plataforma.dominio.Moneda.BOB;

import bo.aportaya.grupos.aplicacion.CU65Retirarse;
import bo.aportaya.grupos.aplicacion.CU65Retirarse.EntradaRetiro;
import bo.aportaya.grupos.aplicacion.CU65Retirarse.SalidaRetiro;
import bo.aportaya.grupos.aplicacion.CierreDelCicloDelGrupo;
import bo.aportaya.grupos.aplicacion.MarcarTurnoCobrado;
import bo.aportaya.grupos.aplicacion.MarcarTurnoCobrado.Resultado;
import bo.aportaya.grupos.aplicacion.MarcarTurnoCobrado.TurnoEntregado;
import bo.aportaya.grupos.infraestructura.CalendarioDelGrupoRepositorio;
import bo.aportaya.grupos.infraestructura.RetiroRepositorio;
import bo.aportaya.grupos.infraestructura.TurnoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;

/** El armado de {@link CU65CicloCompletoTest} y {@link CU65RetiroContraElCicloTest}: un grupo de tres iniciado de verdad. */
abstract class BaseDeCicloCompleto extends BaseDeInicio {

    protected record Turno(UUID id, UUID periodoId, UUID participanteId) {}

    protected MarcarTurnoCobrado marcar;
    protected CierreDelCicloDelGrupo cierre;
    protected CU65Retirarse retirarse;

    @BeforeEach
    void preparar() {
        var datos = new Datos(dsl);
        marcar = new MarcarTurnoCobrado(datos, new TurnoRepositorio());
        cierre = new CierreDelCicloDelGrupo(
                datos,
                new CalendarioDelGrupoRepositorio(),
                new TurnoRepositorio(),
                Reloj.delSistema(),
                new Outbox("grupos"));
        retirarse = new CU65Retirarse(datos, new RetiroRepositorio(), new Outbox("grupos"), Reloj.delSistema());
    }

    // --- armado -------------------------------------------------------------------------------------------------

    protected UUID iniciado() {
        UUID grupo = grupoAbierto(4, Set.of(1, 2, 3), Set.of());
        dslFixtura.execute(
                "UPDATE grupos.grupo SET fecha_inicio = ? WHERE id = ?",
                LocalDate.now().plusDays(7),
                grupo);
        // El alta que deja CU-20: el historial del cierre se atribuye a quien creo el grupo.
        dslFixtura.execute(
                """
                INSERT INTO grupos.alta_grupo (grupo_id, creador_id, clave_idempotencia, huella_solicitud, fondo_por_periodo)
                VALUES (?, ?, gen_random_uuid(), repeat('a', 64), '0.00')
                """,
                grupo,
                organizador);
        comoServicio(() -> inicio.iniciar(grupo, UUID.randomUUID(), de(organizador)));
        return grupo;
    }

    protected List<Turno> turnos(UUID grupo) {
        return dslFixtura
                .fetch(
                        """
                        SELECT t.id, t.periodo_id, c.participante_id FROM grupos.turno t JOIN grupos.cupo c ON c.id = t.cupo_id
                         WHERE t.grupo_id = ? ORDER BY t.orden_asignado
                        """,
                        grupo)
                .map(f -> new Turno(f.get(0, UUID.class), f.get(1, UUID.class), f.get(2, UUID.class)));
    }

    protected void abrir(Turno t) {
        dslFixtura.execute("UPDATE grupos.periodo SET estado = 'ABIERTO' WHERE id = ?", t.periodoId());
    }

    /** La entrega de un turno: siempre la misma, como en {@code entregas}. */
    protected static UUID entregaDe(Turno t) {
        return UUID.nameUUIDFromBytes(("entrega" + t.id()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    protected Resultado entregar(UUID grupo, Turno t, UUID evento) {
        return entregar(grupo, t, evento, OffsetDateTime.now());
    }

    protected Resultado entregar(UUID grupo, Turno t, UUID evento, OffsetDateTime cuando) {
        return comoServicio(() -> marcar.procesar(new TurnoEntregado(
                evento, UUID.randomUUID(), grupo, t.periodoId(), t.id(), t.participanteId(), entregaDe(t), cuando)));
    }

    protected List<UUID> cerrar() {
        return comoServicio(
                () -> cierre.cerrarLosTerminados(new Traza(UUID.randomUUID().toString())));
    }

    /** Lo que hace la reconciliacion de cada hora cuando aportes ya tiene las cuotas de los periodos abiertos. */
    protected void confirmarCuotas(Turno t, OffsetDateTime cuando) {
        dslFixtura.execute(
                """
                UPDATE grupos.periodo SET cuotas_confirmadas = 3, cuotas_confirmadas_en = ?::timestamptz
                 WHERE estado = 'ABIERTO' AND grupo_id = (SELECT grupo_id FROM grupos.turno WHERE id = ?)
                """,
                cuando,
                t.id());
    }

    protected SalidaRetiro pedirRetiro(Turno t, String aportado) {
        confirmarCuotas(t, OffsetDateTime.now().minusMinutes(1));
        return pedirRetiroSinConfirmar(t, aportado);
    }

    protected SalidaRetiro pedirRetiroSinConfirmar(Turno t, String aportado) {
        return pedirRetiroDebiendo(t, aportado, "0.00");
    }

    /** {@code vencido}: lo que aportes dice que ya paso su fecha. */
    protected SalidaRetiro pedirRetiroDebiendo(Turno t, String aportado, String vencido) {
        return pedirRetiroHabiendoVisto(t, aportado, vencido, java.util.Optional.empty());
    }

    /** {@code vio}: lo que la persona vio antes de confirmar. */
    protected SalidaRetiro pedirRetiroHabiendoVisto(
            Turno t, String aportado, String vencido, java.util.Optional<String> vio) {
        UUID titular = (UUID)
                dslFixtura.fetchValue("SELECT usuario_id FROM grupos.participante WHERE id = ?", t.participanteId());
        return comoServicio(() -> retirarse.solicitar(
                new EntradaRetiro(
                        t.participanteId(),
                        "me mudo de ciudad",
                        OffsetDateTime.now(),
                        Dinero.de(aportado, BOB),
                        Dinero.cero(BOB),
                        Dinero.de(vencido, BOB),
                        Dinero.cero(BOB),
                        false,
                        vio.map(m -> Dinero.de(m, BOB))),
                ContextoSesion.de(
                        titular, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()))));
    }

    protected int liquidados(SalidaRetiro s) {
        return contar(
                "SELECT count(*)::int FROM grupos.evento_dominio WHERE tipo = 'grupos.retiro_liquidado' AND agregado_id = ?",
                s.solicitudId());
    }

    protected static ContextoSesion sistema() {
        return ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
    }

    protected static String uno(String consulta, UUID id) {
        return String.valueOf(dslFixtura.fetchValue(consulta, id));
    }

    protected static <T> T comoServicio(Supplier<T> acto) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_grupos");
            return acto.get();
        });
    }
}
