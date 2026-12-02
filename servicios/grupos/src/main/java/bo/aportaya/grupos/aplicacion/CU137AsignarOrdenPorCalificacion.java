package bo.aportaya.grupos.aplicacion;

import bo.aportaya.grupos.dominio.DesempateSorteado;
import bo.aportaya.grupos.dominio.OrdenPorCalificacion;
import bo.aportaya.grupos.dominio.SnapshotDeSorteo;
import bo.aportaya.grupos.infraestructura.SorteoRepositorio;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Ids;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * CU-137 · ADR-059 · Asignar el orden de cobro por la calificacion, al iniciar el grupo (decision del usuario
 * 2026-12-01/02). Reemplaza al sorteo (CU-60, retirado).
 *
 * <p>Corre DENTRO de la transaccion del inicio ({@link CU69IniciarGrupo}), con el grupo ya achicado, su calendario
 * armado y la fila del grupo tomada: o el grupo queda iniciado con todos sus turnos y su foto, o no queda nada. Las
 * calificaciones llegan resueltas de afuera ({@code transparencia}, antes de abrir la transaccion: ninguna llamada
 * remota con la conexion tomada).
 *
 * <ol>
 *   <li>Lee el plantel: los cupos OCUPADO ya renumerados, con su titular y su fecha de ingreso.
 *   <li>Sin respuesta de transparencia: {@code AP-CU137-01}; un ocupante sin calificacion (entro alguien entre la
 *       consulta y la transaccion): {@code AP-CU137-02}. Ninguno de los dos ordena con un hueco.
 *   <li>Sortea el plantel con el protocolo verificable de CU-60 ({@link DesempateSorteado}, decision P-19): semilla de
 *       azar criptografico, compromiso atado al snapshot del plantel, calendario y reglas, y Fisher-Yates. Queda en
 *       {@code grupos.sorteo_turnos} (REVELADO, con la semilla publica) y {@code grupos.snapshot_sorteo}, asi que se
 *       verifica con el mismo paquete de CU-61.
 *   <li>Ordena ({@link OrdenPorCalificacion}): mejor puntaje primero; sin historial al final y, entre ellos, en el
 *       orden del sorteo; empate con historial por fecha de ingreso y despues por numero de cupo.
 *   <li>Crea un turno por periodo con {@code criterio_asignacion = 'REPUTACION'} y la FOTO de la calificacion usada por
 *       cada cupo ({@code grupos.calificacion_turno}, append-only, R-GRP-21): el puntaje de transparencia se reescribe
 *       al recalcular, la foto no.
 *   <li>Publica {@code grupos.turnos_asignados} por outbox ({@link PublicacionDeTurnos}), sin puntajes.
 * </ol>
 *
 * <p>Ningun puntaje viaja en eventos ni en la bitacora (regla 90.2.1): solo identificadores y conteos.
 */
@Component
public class CU137AsignarOrdenPorCalificacion {

    /** El valor que guarda {@code turno.criterio_asignacion} (la ficha de turno ya lo contemplaba como «reputacion»). */
    public static final String CRITERIO = "REPUTACION";

    private final Outbox outbox;
    private final SorteoRepositorio sorteos;
    private final Ids ids;

    public CU137AsignarOrdenPorCalificacion(Outbox outbox, SorteoRepositorio sorteos, Ids ids) {
        this.outbox = outbox;
        this.sorteos = sorteos;
        this.ids = ids;
    }

    /** Los titulares de los cupos OCUPADO del grupo: a quienes hay que pedirles la calificacion. */
    public static List<UUID> titulares(DSLContext dsl, UUID grupoId) {
        return plantel(dsl, grupoId).stream()
                .map(OrdenPorCalificacion.Ocupante::usuarioId)
                .distinct()
                .toList();
    }

    /** El orden asignado, ya persistido, de 1 a N. */
    public List<OrdenPorCalificacion.Asignado> asignar(
            DSLContext dsl,
            UUID grupoId,
            Optional<Map<UUID, OrdenPorCalificacion.Calificacion>> calificaciones,
            OffsetDateTime ahora,
            UUID correlacion,
            UUID ejecutadoPor) {
        if (dsl.fetchOne("SELECT 1 FROM grupos.turno WHERE grupo_id = ? LIMIT 1", grupoId) != null) {
            // Un grupo que se inicia no tiene turnos: si los tiene, el estado esta roto y no se reordena nada.
            throw new IllegalStateException("El grupo " + grupoId + " ya tenia turnos al iniciarse.");
        }
        if (calificaciones.isEmpty()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(137, 1),
                    "No pudimos consultar las calificaciones para ordenar el cobro. Intenta iniciar el grupo de nuevo"
                            + " en unos minutos.");
        }
        List<OrdenPorCalificacion.Ocupante> plantel = plantel(dsl, grupoId);
        // P-19: el sorteo se hace siempre, sobre el plantel completo (el paquete no dice quien no tiene historial), con
        // el calendario recien generado y las reglas ya achicadas. La semilla, como en CU-60, es azar criptografico.
        var snapshot = new SnapshotDeSorteo(
                sorteos.plantelOcupado(dsl, grupoId),
                sorteos.calendarioDelGrupo(dsl, grupoId),
                sorteos.reglasDelGrupo(dsl, grupoId));
        DesempateSorteado desempate = DesempateSorteado.sortear(ids.nuevo().toString() + ids.nuevo(), snapshot);
        List<OrdenPorCalificacion.Asignado> orden;
        try {
            orden = OrdenPorCalificacion.ordenar(plantel, calificaciones.get(), desempate.cuposEnOrden());
        } catch (IllegalArgumentException hueco) {
            throw new ErrorDeNegocio(
                    CodigoError.de(137, 2), "El grupo cambio mientras se iniciaba. Intenta iniciarlo de nuevo.");
        }
        List<UUID> periodos = dsl.fetch("SELECT id FROM grupos.periodo WHERE grupo_id = ? ORDER BY numero", grupoId)
                .map(r -> r.get(0, UUID.class));
        if (periodos.size() != orden.size()) {
            // El calendario se genero recien, en esta transaccion, con un periodo por cupo ocupado.
            throw new IllegalStateException(
                    "El grupo " + grupoId + " tiene " + periodos.size() + " periodos para " + orden.size() + " cupos.");
        }
        publicarSorteo(dsl, grupoId, snapshot, desempate, ahora, correlacion, ejecutadoPor);
        BigDecimal montoEstimado = montoEstimado(dsl, grupoId, orden.size());
        for (OrdenPorCalificacion.Asignado a : orden) {
            dsl.execute(
                    """
                    INSERT INTO grupos.turno
                      (grupo_id, periodo_id, cupo_id, orden_asignado, estado, criterio_asignacion, monto_estimado_cobro)
                    VALUES (?, ?, ?, ?, 'PROGRAMADO', ?, ?)
                    """,
                    grupoId,
                    periodos.get(a.orden() - 1),
                    a.ocupante().cupoId(),
                    (short) a.orden(),
                    CRITERIO,
                    montoEstimado);
            congelar(dsl, grupoId, a, ahora, correlacion);
        }
        PublicacionDeTurnos.emitir(dsl, outbox, grupoId, correlacion);
        return orden;
    }

    /**
     * El sorteo queda como cualquier sorteo de CU-60 ya revelado: compromiso, snapshot con la semilla sellada y la
     * semilla publica con la permutacion. Compromiso y revelado van en la misma transaccion porque el orden se fija en
     * el inicio: protege contra cambiar el resultado despues (el compromiso es inmutable, R-GRP-05), no contra quien
     * genera la semilla (la plataforma; el organizador no la elige ni la ve antes).
     */
    private void publicarSorteo(
            DSLContext dsl,
            UUID grupoId,
            SnapshotDeSorteo snapshot,
            DesempateSorteado desempate,
            OffsetDateTime ahora,
            UUID correlacion,
            UUID ejecutadoPor) {
        UUID sorteoId = sorteos.comprometer(
                dsl,
                grupoId,
                desempate.hashComprometido(),
                DesempateSorteado.ALGORITMO,
                ejecutadoPor,
                ahora,
                Optional.empty(),
                desempate.entropias());
        sorteos.guardarSnapshot(dsl, sorteoId, grupoId, snapshot, desempate.semilla(), correlacion, ahora);
        sorteos.revelar(dsl, sorteoId, desempate.semilla(), desempate.cuposEnOrden(), ahora);
    }

    private static void congelar(
            DSLContext dsl, UUID grupoId, OrdenPorCalificacion.Asignado a, OffsetDateTime ahora, UUID correlacion) {
        var c = a.calificacion();
        dsl.execute(
                """
                INSERT INTO grupos.calificacion_turno
                  (grupo_id, cupo_id, participante_id, orden_asignado, tiene_historial, puntaje, modelo_version,
                   calculado_en, factores, fecha_ingreso, congelado_en, correlacion_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, CAST(? AS timestamptz), CAST(? AS jsonb), CAST(? AS timestamptz),
                        CAST(? AS timestamptz), ?)
                """,
                grupoId,
                a.ocupante().cupoId(),
                a.ocupante().participanteId(),
                (short) a.orden(),
                c.tieneHistorial(),
                c.puntaje(),
                c.modeloVersion(),
                c.calculadoEn(),
                factoresJson(c.factores()),
                a.ocupante().fechaIngreso(),
                ahora,
                correlacion);
    }

    /**
     * Los factores como arreglo JSON con el importe como cadena de dos decimales (nunca number, regla 91.1.1). Los
     * codigos son del catalogo de factores del modelo (mayusculas y guion bajo); igual se escapan.
     */
    static String factoresJson(List<OrdenPorCalificacion.Factor> factores) {
        return factores.stream()
                .map(f -> "{\"codigo\":\"" + escapar(f.codigo()) + "\",\"contribucion\":\""
                        + f.contribucion().setScale(2, RoundingMode.UNNECESSARY).toPlainString() + "\"}")
                .collect(Collectors.joining(",", "[", "]"));
    }

    private static String escapar(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    /** Igual que el sorteo: el pozo de un periodo es el aporte por cupo por la cantidad de cupos del ciclo. */
    private static BigDecimal montoEstimado(DSLContext dsl, UUID grupoId, int cupos) {
        BigDecimal aporte = dsl.fetchOne("SELECT monto_aporte FROM grupos.grupo WHERE id = ?", grupoId)
                .get(0, BigDecimal.class);
        return aporte.multiply(BigDecimal.valueOf(cupos));
    }

    private static List<OrdenPorCalificacion.Ocupante> plantel(DSLContext dsl, UUID grupoId) {
        return dsl.fetch(
                        """
                        SELECT c.id AS cupo_id, c.numero, p.id AS participante_id, p.usuario_id, p.fecha_ingreso
                          FROM grupos.cupo c JOIN grupos.participante p ON p.id = c.participante_id
                         WHERE c.grupo_id = ? AND c.estado = 'OCUPADO'
                         ORDER BY c.numero
                        """,
                        grupoId)
                .map(r -> new OrdenPorCalificacion.Ocupante(
                        r.get("cupo_id", UUID.class),
                        r.get("numero", Integer.class),
                        r.get("participante_id", UUID.class),
                        r.get("usuario_id", UUID.class),
                        r.get("fecha_ingreso", OffsetDateTime.class)));
    }
}
