package bo.aportaya.grupos.aplicacion;

import bo.aportaya.grupos.dominio.InicioDelGrupo;
import bo.aportaya.grupos.dominio.OrdenPorCalificacion;
import bo.aportaya.grupos.dominio.puertos.CalificacionesParaOrden;
import bo.aportaya.grupos.infraestructura.AdmisionRepositorio;
import bo.aportaya.grupos.infraestructura.CalendarioDelGrupoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-69 · El organizador inicia el grupo al 75 % (decision del dueño 2026-10-30). Es la transicion
 * {@code ABIERTO_A_INSCRIPCION → CONFORMADO} pedida por quien organiza, con su renglon en el historial de estados. Es
 * el UNICO paso a CONFORMADO (ADR-059): la ultima firma con todos los cupos ocupados ya no conforma el grupo
 * ({@link CU69FirmarReglamento}), lo deja listo para iniciar.
 *
 * <p>Al iniciar el grupo SE ACHICA: {@code cupos_totales} y {@code num_periodos} pasan a ser los cupos OCUPADO, y
 * desde ese momento nadie mas entra por ningun camino ({@link GrupoAbierto}, AP-CU69-17). Los cupos LIBRE dejan de
 * ser del ciclo: se renumeran por ENCIMA de los ocupados ({@code numero > cupos_totales}), porque {@code svc_grupos}
 * no puede borrar filas de {@code cupo} y el modelo no tiene un estado de cupo para «descartado». Los ocupados quedan
 * numerados de 1 a N en su orden de antes (el organizador sigue siendo el 1).
 *
 * <p>La fila del grupo se toma primero ({@code FOR UPDATE}), la misma que toman los ingresos que reservan cupo: un
 * ingreso y un inicio no pasan los dos. Ademas, la precondicion va EN la escritura (regla 96.3.2): el {@code UPDATE}
 * exige el estado, el conteo de OCUPADO y que no haya RESERVADO. Idempotente por clave: el renglon del historial lleva
 * un id derivado de grupo y clave; la misma clave devuelve el resultado original y otra clave responde AP-CU69-17.
 *
 * <p>Y en la misma transaccion publica la version nueva del reglamento con los numeros del grupo achicado, que nadie
 * tiene aceptada al nacer ({@link ReglamentoAlIniciar}).
 *
 * <p><b>El orden de cobro (CU-137, ADR-059).</b> En la misma transaccion se asignan los turnos por la calificacion
 * interna de cada ocupante, con su foto inmutable ({@link CU137AsignarOrdenPorCalificacion}): el sorteo ya no existe.
 * Las calificaciones se le piden a {@code transparencia} ANTES de abrir la transaccion del inicio (ninguna llamada
 * remota con la conexion tomada), en tres pasos: una lectura corta dice si hace falta preguntar (no hace falta en un
 * reintento con la misma clave ni en un grupo que no se puede iniciar), la consulta remota con tiempo maximo y circuito,
 * y recien despues la transaccion. Si transparencia no contesta, el inicio falla limpio ({@code AP-CU137-01}) y el grupo
 * sigue ABIERTO_A_INSCRIPCION sin ningun cambio; la misma clave se puede reintentar cuando vuelva.
 */
@Service
public class CU69IniciarGrupo {

    private final Datos datos;
    private final AdmisionRepositorio admision;
    private final CalendarioDelGrupoRepositorio calendario;
    private final Reloj reloj;
    private final Outbox outbox;
    private final int porcentaje;
    private final TransactionTemplate transaccion;
    private final CalificacionesParaOrden calificaciones;
    private final CU137AsignarOrdenPorCalificacion orden;
    private final int maximoDeGruposDelPiloto;

    @SuppressWarnings("checkstyle:ParameterNumber")
    public CU69IniciarGrupo(
            Datos datos,
            AdmisionRepositorio admision,
            CalendarioDelGrupoRepositorio calendario,
            Reloj reloj,
            Outbox outbox,
            @Value("${aportaya.grupos.inicio.porcentaje}") int porcentaje,
            TransactionTemplate transaccion,
            CalificacionesParaOrden calificaciones,
            CU137AsignarOrdenPorCalificacion orden,
            @Value("${aportaya.piloto.max-grupos-vivos}") int maximoDeGruposDelPiloto) {
        this.datos = datos;
        this.admision = admision;
        this.calendario = calendario;
        this.reloj = reloj;
        this.outbox = outbox;
        this.porcentaje = porcentaje;
        this.transaccion = transaccion;
        this.calificaciones = calificaciones;
        this.orden = orden;
        this.maximoDeGruposDelPiloto = maximoDeGruposDelPiloto;
    }

    /**
     * Sin {@code @Transactional} a proposito: abre dos transacciones cortas con la consulta remota en el medio (ver la
     * clase). Si quien llama ya tiene una abierta, las dos se suman a ella.
     */
    public Iniciado iniciar(UUID grupoId, UUID clave, ContextoSesion ctx) {
        // `cupo` y `participante` son del proceso interno (politica de fila); quien pide se comprueba abajo.
        ContextoSesion interno =
                ContextoSesion.deSistema(ctx.usuarioId(), new Traza(ctx.traza().id()));
        List<UUID> aCalificar = transaccion.execute(
                s -> datos.conContexto(interno, dsl -> aCalificar(dsl, grupoId, clave, ctx.usuarioId())));
        Optional<Map<UUID, OrdenPorCalificacion.Calificacion>> calificadas =
                aCalificar.isEmpty() ? Optional.of(Map.of()) : calificaciones.de(aCalificar);
        return transaccion.execute(s -> iniciarEnTransaccion(grupoId, clave, ctx, interno, calificadas));
    }

    /**
     * Los titulares a calificar si este pedido va a iniciar el grupo; vacio si no (reintento con la misma clave, grupo
     * que no esta ABIERTO_A_INSCRIPCION, con RESERVADO o por debajo del minimo): ahi no se le pregunta nada a nadie, y
     * la transaccion del inicio responde lo mismo que respondia. Es solo para no preguntar de mas: la decision la toma
     * la transaccion, con la fila tomada.
     */
    private List<UUID> aCalificar(DSLContext dsl, UUID grupoId, UUID clave, UUID quienPide) {
        // Primero la autorizacion: quien no organiza el grupo no hace que se le pregunte a transparencia el puntaje de
        // nadie (REV-11 R11-02). La transaccion vuelve a decidir con la fila tomada y responde AP-CU69-07.
        if (!admision.esAdministrador(dsl, grupoId, quienPide)) return List.of();
        if (dsl.fetchOne("SELECT 1 FROM grupos.historial_estado_grupo WHERE id = ?", renglonDelInicio(grupoId, clave))
                != null) {
            return List.of();
        }
        Record g = dsl.fetchOne("SELECT estado, cupos_totales FROM grupos.grupo WHERE id = ?", grupoId);
        if (g == null || !InicioDelGrupo.ABIERTO.equals(g.get("estado", String.class))) return List.of();
        int minimo = InicioDelGrupo.minimoParaIniciar(g.get("cupos_totales", Integer.class), porcentaje);
        if (contar(dsl, grupoId, "RESERVADO") > 0 || contar(dsl, grupoId, "OCUPADO") < minimo) return List.of();
        return CU137AsignarOrdenPorCalificacion.titulares(dsl, grupoId);
    }

    private Iniciado iniciarEnTransaccion(
            UUID grupoId,
            UUID clave,
            ContextoSesion ctx,
            ContextoSesion interno,
            Optional<Map<UUID, OrdenPorCalificacion.Calificacion>> calificadas) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(interno, dsl -> {
            Record g = dsl.fetchOne(
                    """
                    SELECT estado, cupos_totales, num_periodos, fecha_inicio, nombre, monto_aporte, moneda,
                           periodicidad, dia_cobro, tope_recargo_mora
                      FROM grupos.grupo WHERE id = ? FOR UPDATE
                    """,
                    grupoId);
            // Un grupo ajeno y uno que no existe responden lo mismo: no se confirma la existencia de nada.
            if (g == null || !admision.esAdministrador(dsl, grupoId, ctx.usuarioId())) {
                throw new ErrorDeNegocio(CodigoError.de(69, 7), "Solo quien organiza el grupo puede iniciarlo.");
            }
            UUID renglon = renglonDelInicio(grupoId, clave);
            if (dsl.fetchOne("SELECT 1 FROM grupos.historial_estado_grupo WHERE id = ?", renglon) != null) {
                return iniciado(grupoId, g);
            }
            String estado = g.get("estado", String.class);
            if ("BORRADOR".equals(estado)) {
                throw new ErrorDeNegocio(
                        CodigoError.de(69, 12), "Tu grupo todavia se esta abriendo para inscripciones.");
            }
            if (!InicioDelGrupo.ABIERTO.equals(estado)) throw GrupoAbierto.yaIniciado();
            // H16.S1.M2 (supuesto A3 del plan dec6, a confirmar con Pablo): pausar el piloto (maximo 0) tambien frena
            // la ACTIVACION. Iniciar un grupo es lo que genera sus cuotas y obligaciones: el alta ya esta cerrada
            // (CU-20),
            // asi que sin esto la pausa dejaria que siguieran naciendo obligaciones. Va despues del reintento por
            // clave:
            // quien ya inicio su grupo sigue viendo lo que paso. El grupo conserva su lugar y se inicia al reanudar.
            LimiteDelPilotoDeGrupos.exigirNoPausado(maximoDeGruposDelPiloto);

            int cuposTotales = g.get("cupos_totales", Integer.class);
            int ocupados = contar(dsl, grupoId, "OCUPADO");
            int reservados = contar(dsl, grupoId, "RESERVADO");
            if (reservados > 0) {
                throw new ErrorDeNegocio(
                        CodigoError.de(69, 19),
                        "Hay integrantes aceptados que todavia no firmaron el reglamento.",
                        Map.of("reservados", reservados));
            }
            int minimo = InicioDelGrupo.minimoParaIniciar(cuposTotales, porcentaje);
            if (ocupados < minimo) {
                throw new ErrorDeNegocio(
                        CodigoError.de(69, 16),
                        "Todavia no se llego al minimo de cupos ocupados para iniciar.",
                        Map.of("ocupados", ocupados, "minimoRequerido", minimo, "cuposTotales", cuposTotales));
            }
            achicar(dsl, grupoId, ocupados, minimo, g.get("fecha_inicio", LocalDate.class));
            dsl.execute(
                    """
                    INSERT INTO grupos.historial_estado_grupo
                      (id, grupo_id, estado_anterior, estado_nuevo, motivo, ejecutado_por, fecha_hora)
                    VALUES (?, ?, 'ABIERTO_A_INSCRIPCION', 'CONFORMADO', ?, ?, CAST(? AS timestamptz))
                    """,
                    renglon,
                    grupoId,
                    "Iniciado por el organizador con %d de %d cupos ocupados.".formatted(ocupados, cuposTotales),
                    ctx.usuarioId(),
                    ahora);
            ReglamentoAlIniciar.publicar(dsl, grupoId, g, ocupados, ctx.usuarioId(), ahora);
            // R8-06: el calendario se arma con la fecha de Bolivia, la misma contra la que AperturaDePeriodos compara.
            calendario.generar(dsl, grupoId, reloj.hoy());
            // B-15: la cuota 1 nace al iniciar (R-GRP-20) y CU-21 genera las obligaciones al abrir el periodo, asi que
            // el periodo 1 se abre aca, en la misma transaccion, con su grupos.periodo_abierto (R8-01). Los siguientes
            // los abre AperturaDePeriodos en su fecha.
            calendario
                    .abrirElPrimero(dsl, grupoId)
                    .ifPresent(periodo -> PublicacionDePeriodoAbierto.emitir(
                            dsl,
                            outbox,
                            periodo,
                            ahora,
                            UUID.fromString(ctx.traza().id())));
            EventoDeInicio.emitir(dsl, outbox, grupoId, g, ocupados, ahora, ctx);
            // CU-137 (ADR-059): el orden de cobro por la calificacion, con su foto. Si no se puede, nada de lo anterior
            // queda: la excepcion revierte la transaccion entera.
            orden.asignar(
                    dsl,
                    grupoId,
                    calificadas,
                    ahora,
                    UUID.fromString(ctx.traza().id()),
                    ctx.usuarioId());
            return new Iniciado(grupoId, "CONFORMADO", ocupados, ocupados);
        });
    }

    /**
     * La transicion con la precondicion en la escritura, y despues la renumeracion: primero todo el grupo se corre por
     * encima de cualquier numero en uso (la unicidad {@code (grupo_id, numero)} se mira fila a fila), y despues los
     * OCUPADO toman 1..N en su orden y los LIBRE N+1 en adelante.
     */
    private static void achicar(DSLContext dsl, UUID grupoId, int ocupados, int minimo, LocalDate fechaInicio) {
        int cambio = dsl.execute(
                """
                UPDATE grupos.grupo
                   SET estado = 'CONFORMADO', cupos_totales = ?, num_periodos = ?, cupos_ocupados = ?,
                       fecha_fin_estimada = ?, modalidad_turnos = 'POR_REPUTACION'
                 WHERE id = ? AND estado = 'ABIERTO_A_INSCRIPCION'
                   AND (SELECT count(*) FROM grupos.cupo WHERE grupo_id = ? AND estado = 'OCUPADO') = ?
                   AND (SELECT count(*) FROM grupos.cupo WHERE grupo_id = ? AND estado = 'OCUPADO') >= ?
                   AND NOT EXISTS (SELECT 1 FROM grupos.cupo WHERE grupo_id = ? AND estado = 'RESERVADO')
                """,
                (short) ocupados,
                (short) ocupados,
                (short) ocupados,
                // Igual que al crear: tantos meses como periodos (CreacionRepositorio).
                fechaInicio.plusMonths(ocupados),
                grupoId,
                grupoId,
                ocupados,
                grupoId,
                minimo,
                grupoId);
        if (cambio == 0) throw GrupoAbierto.yaIniciado();
        int desplazamiento = dsl.fetchOne(
                        "SELECT coalesce(max(numero), 0)::int FROM grupos.cupo WHERE grupo_id = ?", grupoId)
                .get(0, Integer.class);
        dsl.execute("UPDATE grupos.cupo SET numero = numero + ? WHERE grupo_id = ?", desplazamiento, grupoId);
        dsl.execute(
                """
                UPDATE grupos.cupo c SET numero = r.nuevo
                  FROM (SELECT id, row_number() OVER (ORDER BY estado <> 'OCUPADO', numero) AS nuevo
                          FROM grupos.cupo WHERE grupo_id = ?) r
                 WHERE c.id = r.id
                """,
                grupoId);
    }

    private static int contar(DSLContext dsl, UUID grupoId, String estado) {
        return dsl.fetchOne("SELECT count(*)::int FROM grupos.cupo WHERE grupo_id = ? AND estado = ?", grupoId, estado)
                .get(0, Integer.class);
    }

    private static Iniciado iniciado(UUID grupoId, Record g) {
        return new Iniciado(
                grupoId, "CONFORMADO", g.get("cupos_totales", Integer.class), g.get("num_periodos", Integer.class));
    }

    /** El id del renglon del historial: el mismo para el mismo grupo y la misma clave, distinto entre grupos. */
    static UUID renglonDelInicio(UUID grupoId, UUID clave) {
        return UUID.nameUUIDFromBytes(("grupos.inicio:" + grupoId + ":" + clave).getBytes(StandardCharsets.UTF_8));
    }

    public record Iniciado(UUID grupoId, String estado, int cuposTotales, int numPeriodos) {}
}
