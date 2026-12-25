package bo.aportaya.grupos.infraestructura;

import static bo.aportaya.grupos.generado.Tables.GRUPO;
import static bo.aportaya.grupos.generado.Tables.PARTICIPANTE;

import bo.aportaya.grupos.aplicacion.Consultas;
import bo.aportaya.grupos.dominio.EstadoDeGrupo;
import bo.aportaya.grupos.dominio.EstadoDeParticipante;
import bo.aportaya.grupos.dominio.PaqueteDeSorteo;
import bo.aportaya.grupos.dominio.PoliticaDelGrupo;
import bo.aportaya.grupos.dominio.TitularDelCupo;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.JSONB;
import org.springframework.stereotype.Component;

/**
 * Lo que este servicio le contesta a los otros.
 *
 * <p>Tres preguntas que no puede responder nadie mas: a que cuenta apunta un alias, si
 * alguien participa de un grupo activo y como fue un sorteo. Las tres viven en este
 * esquema, y publicarlas es lo que evita que {@code nucleo-financiero} y
 * {@code transparencia} tengan que leerlo (invariante 11).
 */
@Component
public class ConsultasRepositorio {

    private static final java.util.Set<String> VIGENTES = java.util.Set.of("ACTIVO", "ACEPTADO_PENDIENTE_FIRMA");

    /**
     * La cuenta de billetera detras de un alias.
     *
     * <p>Devuelve la cuenta y **nada mas**: ni el nombre ni el telefono de nadie. Quien
     * transfiere ya sabe a quien le manda; esta consulta no es un directorio.
     */
    public Optional<UUID> usuarioDelAlias(DSLContext dsl, String alias) {
        var usuarios = usuariosDelAlias(dsl, alias);
        return usuarios.size() == 1 ? Optional.of(usuarios.get(0)) : Optional.empty();
    }

    /**
     * Hasta DOS usuarios distintos que la sesion ve con ese alias (0, 1 o "mas de uno").
     *
     * <p>D1 (Pablo, 2026-12-08): ya NO se lee con rol de sistema. La politica de fila `pol_participante_companero`
     * deja ver el participante ACTIVO de un grupo al que la sesion tambien pertenece (ACTIVA), y a nadie mas.
     * La consulta devuelve unicamente ids de usuario, no la fila. El alias es visible y no es unico: con mas de
     * uno no hay destino y quien llama debe distinguirlo de "no existe" (tanda2-l3l5 H1.S1.M5, DINERO-002).
     */
    public java.util.List<UUID> usuariosDelAlias(DSLContext dsl, String alias) {
        return dsl.fetch(
                        """
                SELECT DISTINCT p.usuario_id AS usuario
                  FROM grupos.participante p
                 WHERE p.alias = ? AND p.estado = 'ACTIVO'
                 ORDER BY p.usuario_id
                 LIMIT 2
                """,
                        alias)
                .map(fila -> fila.get("usuario", UUID.class));
    }

    /**
     * En cuantos grupos vivos participa hoy. Cero significa que se puede ir.
     *
     * <p>Los estados salen del dominio ({@link EstadoDeGrupo#TERMINALES}, {@link EstadoDeParticipante#VINCULADOS}),
     * no de una lista escrita en el SQL: esa lista divergio del {@code CHECK} de la base (F1.L3.M06).
     */
    public int gruposActivosDe(DSLContext dsl, UUID usuarioId) {
        return dsl.fetchCount(dsl.select(PARTICIPANTE.GRUPO_ID)
                .from(PARTICIPANTE)
                .join(GRUPO)
                .on(GRUPO.ID.eq(PARTICIPANTE.GRUPO_ID))
                .where(PARTICIPANTE.USUARIO_ID.eq(usuarioId))
                .and(PARTICIPANTE.ESTADO.in(nombres(EstadoDeParticipante.VINCULADOS)))
                .and(GRUPO.ESTADO.notIn(nombres(EstadoDeGrupo.TERMINALES))));
    }

    /** De quien y de que grupo es un participante, sea cual sea su estado, y si hoy lo integra al dia. Solo ids. */
    public Optional<TitularDelCupo> titularDelParticipante(DSLContext dsl, UUID participanteId) {
        return dsl.select(PARTICIPANTE.USUARIO_ID, PARTICIPANTE.GRUPO_ID, PARTICIPANTE.ESTADO)
                .from(PARTICIPANTE)
                .where(PARTICIPANTE.ID.eq(participanteId))
                .fetchOptional(f -> new TitularDelCupo(f.value1(), f.value2(), VIGENTES.contains(f.value3())));
    }

    private static List<String> nombres(java.util.Set<? extends Enum<?>> estados) {
        return estados.stream().map(Enum::name).sorted().toList();
    }

    /** Si la persona creo algun grupo (queda en `alta_grupo`, que es append-only). */
    public boolean creoUnGrupo(DSLContext dsl, UUID usuarioId) {
        return dsl.fetchExists(dsl.selectOne().from("grupos.alta_grupo").where("creador_id = ?", usuarioId));
    }

    /** Administrador activo del grupo (el que tiene {@code es_organizador}). */
    public boolean esAdministradorDelGrupo(DSLContext dsl, UUID grupoId, UUID usuarioId) {
        return dsl.fetchExists(dsl.selectOne()
                .from("grupos.participante")
                .where(
                        "grupo_id = ? AND usuario_id = ? AND es_organizador AND estado IN ('ACTIVO','ACEPTADO_PENDIENTE_FIRMA')",
                        grupoId,
                        usuarioId));
    }

    /**
     * El paquete publicado de un sorteo, para que se pueda rehacer desde afuera.
     *
     * <p>Antes del revelado la semilla viaja nula, y ese es el punto: comprometer y
     * revelar existen para que nadie —nosotros incluidos— elija el resultado despues de
     * conocerlo.
     */
    public Optional<PaqueteDeSorteo> paqueteDelSorteo(DSLContext dsl, UUID sorteoId) {
        var fila = dsl.fetchOne(
                """
                SELECT s.hash_semilla_previo, s.semilla_publica, s.algoritmo,
                       s.aportes_entropia, s.resultado
                  FROM grupos.sorteo_turnos s
                 WHERE s.id = ?
                """,
                sorteoId);
        if (fila == null) {
            return Optional.empty();
        }
        List<String> resultado = ListasDeSorteo.leerLista(fila.get("resultado", JSONB.class));
        var numeros = new java.util.HashMap<String, Integer>();
        if (!resultado.isEmpty()) {
            dsl.fetch("SELECT id, numero FROM grupos.cupo WHERE id = ANY(?::uuid[])", (Object)
                            resultado.stream().map(UUID::fromString).toArray(UUID[]::new))
                    .forEach(f -> numeros.put(f.get("id", UUID.class).toString(), f.get("numero", Integer.class)));
        }
        List<String> publicado =
                resultado.stream().map(c -> String.valueOf(numeros.get(c))).toList();
        List<String> original = publicado.stream()
                .map(Integer::valueOf)
                .sorted()
                .map(String::valueOf)
                .toList();
        String semilla = fila.get("semilla_publica", String.class);
        return Optional.of(new PaqueteDeSorteo(
                fila.get("hash_semilla_previo", String.class),
                semilla == null || semilla.isBlank() ? null : semilla,
                fila.get("algoritmo", String.class),
                ListasDeSorteo.leerLista(fila.get("aportes_entropia", JSONB.class)),
                original,
                publicado));
    }

    /** Los periodos del grupo, en orden. El sorteo reparte turnos contra ellos. */
    public List<UUID> periodosDe(DSLContext dsl, UUID grupoId) {
        return dsl.fetch(
                        """
                        SELECT id FROM grupos.periodo WHERE grupo_id = ? ORDER BY numero
                        """,
                        grupoId)
                .map(f -> f.get("id", UUID.class));
    }

    /**
     * Lo que se estima que cobra cada turno: el aporte por la cantidad de cupos.
     *
     * <p>Es una estimacion y se dice: la bolsa real depende de quien pague, y eso recien
     * se sabe al cerrar el periodo.
     */
    public java.math.BigDecimal montoEstimado(DSLContext dsl, UUID grupoId) {
        var fila = dsl.fetchOne(
                """
                SELECT g.monto_aporte * g.cupos_totales AS estimado
                  FROM grupos.grupo g WHERE g.id = ?
                """,
                grupoId);
        return fila == null ? java.math.BigDecimal.ZERO : fila.get("estimado", java.math.BigDecimal.class);
    }

    /** El grupo de un acuerdo. */
    public Optional<UUID> grupoDelAcuerdo(DSLContext dsl, UUID acuerdoId) {
        var fila = dsl.fetchOne("SELECT grupo_id FROM grupos.acuerdo WHERE id = ?", acuerdoId);
        return fila == null ? Optional.empty() : Optional.ofNullable(fila.get("grupo_id", UUID.class));
    }

    /** Lo que el grupo le exige a quien quiere entrar, y el quorum de sus decisiones. */
    public Optional<PoliticaDelGrupo> politicaDelGrupo(DSLContext dsl, UUID grupoId) {
        var fila = dsl.fetchOne(
                """
                SELECT g.requiere_kyc_minimo, g.reputacion_minima, g.quorum_decisiones,
                       g.cupos_totales - g.cupos_ocupados AS cupos_libres
                  FROM grupos.grupo g WHERE g.id = ?
                """,
                grupoId);
        if (fila == null) {
            return Optional.empty();
        }
        return Optional.of(new PoliticaDelGrupo(
                fila.get("requiere_kyc_minimo", String.class),
                fila.get("reputacion_minima", Integer.class),
                fila.get("quorum_decisiones", java.math.BigDecimal.class),
                fila.get("cupos_libres", Integer.class)));
    }

    /** Si ya cobro su turno. Cambia de que lado queda al retirarse. */
    public boolean yaCobroSuTurno(DSLContext dsl, UUID participanteId) {
        var fila = dsl.fetchOne(
                """
                SELECT COUNT(*)::int AS cobrados
                  FROM grupos.turno t
                  JOIN grupos.cupo c ON c.id = t.cupo_id
                 WHERE c.participante_id = ? AND t.estado = 'COBRADO'
                """,
                participanteId);
        return fila != null && fila.get("cobrados", Integer.class) > 0;
    }

    /** Si ese usuario ya esta en el grupo. Invitar a quien ya entro es ruido. */
    public boolean yaEsParticipante(DSLContext dsl, UUID grupoId, UUID usuarioId) {
        return dsl.fetchExists(org.jooq
                .impl
                .DSL
                .selectOne()
                .from(org.jooq.impl.DSL.table(org.jooq.impl.DSL.name("grupos", "participante")))
                .where(org.jooq.impl.DSL.field("grupo_id", UUID.class).eq(grupoId))
                .and(org.jooq.impl.DSL.field("usuario_id", UUID.class).eq(usuarioId))
                .and(org.jooq.impl.DSL.field("estado", String.class).eq("ACTIVO")));
    }

    /** El participante que es este usuario en ese grupo. */
    public Optional<UUID> participanteDe(DSLContext dsl, UUID grupoId, UUID usuarioId) {
        var fila = dsl.fetchOne(
                """
                SELECT id FROM grupos.participante
                 WHERE grupo_id = ? AND usuario_id = ? AND estado = 'ACTIVO'
                """,
                grupoId,
                usuarioId);
        return fila == null ? Optional.empty() : Optional.ofNullable(fila.get("id", UUID.class));
    }

    public List<Consultas.Participacion> participacionesDe(DSLContext dsl, UUID usuarioId) {
        return dsl.fetch(
                        """
                        SELECT p.grupo_id, p.id, p.estado, p.es_organizador,
                               g.nombre, g.monto_aporte::text AS monto_aporte, g.moneda
                          FROM grupos.participante p
                          LEFT JOIN grupos.grupo g ON g.id = p.grupo_id
                         WHERE p.usuario_id = ?
                           AND p.estado NOT IN ('RETIRADO','EXPULSADO','REEMPLAZADO')
                         ORDER BY p.fecha_ingreso DESC, p.id
                         LIMIT 50
                        """,
                        usuarioId)
                .map(r -> new Consultas.Participacion(
                        r.get("grupo_id", UUID.class),
                        r.get("id", UUID.class),
                        r.get("estado", String.class),
                        r.get("nombre", String.class),
                        r.get("monto_aporte", String.class),
                        r.get("moneda", String.class),
                        Boolean.TRUE.equals(r.get("es_organizador", Boolean.class))));
    }

    /** Si ese participante es la persona de la sesion. */
    public boolean esElParticipanteDe(DSLContext dsl, UUID participanteId, UUID usuarioId) {
        return Boolean.TRUE.equals(dsl.fetchOne(
                        "SELECT EXISTS (SELECT 1 FROM grupos.participante WHERE id = ? AND usuario_id = ?) AS si",
                        participanteId,
                        usuarioId)
                .get("si", Boolean.class));
    }

    /** Un periodo admite pago salvo que este CERRADO, LIQUIDADO o CANCELADO (o no exista). */
    public boolean periodoAdmitePago(DSLContext dsl, UUID periodoId) {
        return Boolean.TRUE.equals(dsl.fetchOne(
                        "SELECT EXISTS (SELECT 1 FROM grupos.periodo WHERE id = ? AND estado IN ('PROGRAMADO','ABIERTO','EN_GRACIA')) AS si",
                        periodoId)
                .get("si", Boolean.class));
    }

    /**
     * B-58 · el nombre del grupo y el numero del periodo, SOLO si el periodo es del grupo de ese participante: quien pregunta
     * con su propio participante no se entera del nombre de un grupo ajeno cambiando el periodo.
     */
    public Optional<RotuloDelPeriodo> rotuloDelPeriodo(DSLContext dsl, UUID periodoId, UUID participanteId) {
        return dsl.fetchOptional(
                        """
                        SELECT g.nombre, p.numero FROM grupos.periodo p
                          JOIN grupos.grupo g ON g.id = p.grupo_id
                          JOIN grupos.participante pa ON pa.grupo_id = p.grupo_id
                         WHERE p.id = ? AND pa.id = ?
                        """,
                        periodoId,
                        participanteId)
                .map(f -> new RotuloDelPeriodo(f.get(0, String.class), f.get(1, Integer.class)));
    }

    public record RotuloDelPeriodo(String grupoNombre, int periodoNumero) {}

    public record Politica(String kycMinimo, int reputacionMinima, java.math.BigDecimal quorum, int cuposLibres) {}
}
