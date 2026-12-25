package bo.aportaya.notificaciones.infraestructura;

import bo.aportaya.notificaciones.dominio.campanas.PoliticaDeMarketing;
import bo.aportaya.notificaciones.dominio.campanas.TextoDeCampana;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/** {@code campana_push} y {@code politica_marketing}. Toda transicion lleva su precondicion en la escritura. */
@Component
public class CampanaPushRepositorio {

    private static final String COLUMNAS =
            """
            SELECT id, nombre, titulo, cuerpo, ruta, publico, objetivo, estado, programada_para, creada_por, creada_en,
                   edicion, revisada_por, revisada_en, motivo_rechazo, preparada_en, finalizada_en
              FROM notificaciones.campana_push
            """;

    public record Campana(
            UUID id,
            String nombre,
            TextoDeCampana texto,
            String publico,
            String objetivo,
            String estado,
            Optional<OffsetDateTime> programadaPara,
            UUID creadaPor,
            OffsetDateTime creadaEn,
            int edicion,
            Optional<UUID> revisadaPor,
            Optional<OffsetDateTime> revisadaEn,
            Optional<String> motivoRechazo,
            Optional<OffsetDateTime> preparadaEn,
            Optional<OffsetDateTime> finalizadaEn) {}

    /** Lo que escribe quien arma la campana. */
    public record Contenido(
            String nombre, TextoDeCampana texto, String publico, String objetivo, OffsetDateTime programadaPara) {}

    /** Vacio si esa clave ya creo una campana: el reintento la lee, no crea otra. */
    public Optional<UUID> crear(DSLContext dsl, Contenido c, UUID autor, UUID clave, OffsetDateTime ahora) {
        UUID id = UUID.randomUUID();
        int filas = dsl.execute(
                """
                INSERT INTO notificaciones.campana_push
                    (id, nombre, titulo, cuerpo, ruta, publico, objetivo, estado, programada_para, creada_por, creada_en,
                     edicion, clave_idempotencia)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'BORRADOR', ?::timestamptz, ?, ?::timestamptz, 1, ?)
                ON CONFLICT (clave_idempotencia) DO NOTHING
                """,
                id,
                c.nombre(),
                c.texto().titulo(),
                c.texto().cuerpo(),
                c.texto().ruta(),
                c.publico(),
                c.objetivo(),
                c.programadaPara(),
                autor,
                ahora,
                clave);
        return filas == 1 ? Optional.of(id) : Optional.empty();
    }

    public Optional<Campana> porClave(DSLContext dsl, UUID clave) {
        return dsl.resultQuery(COLUMNAS + " WHERE clave_idempotencia = ?", clave)
                .fetchOptional(CampanaPushRepositorio::leer);
    }

    public Optional<Campana> porId(DSLContext dsl, UUID id) {
        return dsl.resultQuery(COLUMNAS + " WHERE id = ?", id).fetchOptional(CampanaPushRepositorio::leer);
    }

    /** Las mas nuevas primero; el cursor es (creada_en, id), con desempate estable. */
    public List<Campana> pagina(DSLContext dsl, int limite, OffsetDateTime antesDe, UUID antesDeId) {
        return antesDe == null || antesDeId == null
                ? dsl.resultQuery(COLUMNAS + " ORDER BY creada_en DESC, id DESC LIMIT ?", limite)
                        .fetch(CampanaPushRepositorio::leer)
                : dsl.resultQuery(
                                COLUMNAS + " WHERE (creada_en, id) < (?::timestamptz, ?::uuid)"
                                        + " ORDER BY creada_en DESC, id DESC LIMIT ?",
                                antesDe,
                                antesDeId,
                                limite)
                        .fetch(CampanaPushRepositorio::leer);
    }

    /** Editar deja la campana en borrador y sube la edicion: lo aprobado siempre es lo que se leyo. */
    public boolean editar(DSLContext dsl, UUID id, int edicion, Contenido c) {
        return dsl.execute(
                        """
                        UPDATE notificaciones.campana_push
                           SET nombre = ?, titulo = ?, cuerpo = ?, ruta = ?, publico = ?, objetivo = ?,
                               programada_para = ?::timestamptz, estado = 'BORRADOR', edicion = edicion + 1,
                               revisada_por = NULL, revisada_en = NULL, motivo_rechazo = NULL
                         WHERE id = ? AND edicion = ? AND estado IN ('BORRADOR', 'EN_REVISION', 'RECHAZADA')
                        """,
                        c.nombre(),
                        c.texto().titulo(),
                        c.texto().cuerpo(),
                        c.texto().ruta(),
                        c.publico(),
                        c.objetivo(),
                        c.programadaPara(),
                        id,
                        edicion)
                == 1;
    }

    public boolean pasar(DSLContext dsl, UUID id, String hasta, String... desde) {
        return dsl.execute(
                        "UPDATE notificaciones.campana_push SET estado = ? WHERE id = ? AND estado = ANY (?::varchar[])",
                        hasta,
                        id,
                        desde)
                == 1;
    }

    /** Cuatro ojos en la escritura: no la decide quien la creo, y solo sobre la edicion que se leyo. */
    public boolean revisar(
            DSLContext dsl, UUID id, int edicion, UUID revisor, String hasta, String motivo, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE notificaciones.campana_push
                           SET estado = ?, revisada_por = ?, revisada_en = ?::timestamptz, motivo_rechazo = ?
                         WHERE id = ? AND edicion = ? AND estado = 'EN_REVISION' AND creada_por <> ?
                        """,
                        hasta,
                        revisor,
                        ahora,
                        motivo,
                        id,
                        edicion,
                        revisor)
                == 1;
    }

    /** Las aprobadas a las que les llego la hora. {@code SKIP LOCKED}: dos replicas no preparan la misma. */
    public List<Campana> porPreparar(DSLContext dsl, OffsetDateTime ahora) {
        return dsl.resultQuery(
                        COLUMNAS
                                + """
                                 WHERE estado = 'APROBADA' AND (programada_para IS NULL OR programada_para <= ?::timestamptz)
                                 ORDER BY programada_para NULLS FIRST, id FOR UPDATE SKIP LOCKED
                                """,
                        ahora)
                .fetch(CampanaPushRepositorio::leer);
    }

    public void empezar(DSLContext dsl, UUID id, OffsetDateTime ahora) {
        dsl.execute(
                "UPDATE notificaciones.campana_push SET estado = 'ENVIANDO', preparada_en = ?::timestamptz"
                        + " WHERE id = ? AND estado = 'APROBADA'",
                ahora,
                id);
    }

    /** Termina las que ya no tienen a nadie pendiente. */
    public int finalizarCompletas(DSLContext dsl, OffsetDateTime ahora) {
        return dsl.execute(
                """
                UPDATE notificaciones.campana_push c SET estado = 'ENVIADA', finalizada_en = ?::timestamptz
                 WHERE c.estado = 'ENVIANDO'
                   AND NOT EXISTS (SELECT 1 FROM notificaciones.destinatario_campana d
                                    WHERE d.campana_id = c.id AND d.estado IN ('PENDIENTE', 'RECLAMADO'))
                """,
                ahora);
    }

    public PoliticaDeMarketing politica(DSLContext dsl, OffsetDateTime ahora) {
        return dsl.resultQuery(
                        """
                        SELECT descanso_desde, descanso_hasta, maximo_envios, ventana_dias, provisoria
                          FROM notificaciones.politica_marketing WHERE vigente_desde <= ?::timestamptz
                         ORDER BY vigente_desde DESC LIMIT 1
                        """,
                        ahora)
                .fetchOptional(f -> new PoliticaDeMarketing(
                        f.get(0, LocalTime.class),
                        f.get(1, LocalTime.class),
                        f.get(2, Integer.class),
                        f.get(3, Integer.class),
                        f.get(4, Boolean.class)))
                // Sin politica no se manda nada: denegar por omision.
                .orElseThrow(() -> new IllegalStateException("No hay politica de avisos comerciales (semilla 36)"));
    }

    /** Cada cambio es una fila nueva (append-only). */
    public void definirPolitica(DSLContext dsl, PoliticaDeMarketing p, UUID quien, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO notificaciones.politica_marketing
                    (id, descanso_desde, descanso_hasta, maximo_envios, ventana_dias, provisoria, definida_por, vigente_desde)
                VALUES (gen_random_uuid(), ?::time, ?::time, ?, ?, ?, ?, ?::timestamptz)
                """,
                p.descansoDesde(),
                p.descansoHasta(),
                (short) p.maximoEnvios(),
                (short) p.ventanaDias(),
                p.provisoria(),
                quien,
                ahora);
    }

    private static Campana leer(Record f) {
        return new Campana(
                f.get("id", UUID.class),
                f.get("nombre", String.class),
                new TextoDeCampana(
                        f.get("titulo", String.class), f.get("cuerpo", String.class), f.get("ruta", String.class)),
                f.get("publico", String.class),
                f.get("objetivo", String.class),
                f.get("estado", String.class),
                Optional.ofNullable(f.get("programada_para", OffsetDateTime.class)),
                f.get("creada_por", UUID.class),
                f.get("creada_en", OffsetDateTime.class),
                f.get("edicion", Integer.class),
                Optional.ofNullable(f.get("revisada_por", UUID.class)),
                Optional.ofNullable(f.get("revisada_en", OffsetDateTime.class)),
                Optional.ofNullable(f.get("motivo_rechazo", String.class)),
                Optional.ofNullable(f.get("preparada_en", OffsetDateTime.class)),
                Optional.ofNullable(f.get("finalizada_en", OffsetDateTime.class)));
    }
}
