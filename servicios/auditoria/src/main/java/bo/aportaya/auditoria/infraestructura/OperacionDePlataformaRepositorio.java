package bo.aportaya.auditoria.infraestructura;

import bo.aportaya.auditoria.dominio.EventoDeDespliegue;
import bo.aportaya.auditoria.dominio.EventoDeRespaldo;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/**
 * Writes and reads {@code auditoria.despliegue_registrado} and {@code auditoria.respaldo_registrado}. Both tables are
 * append-only, so a write is an INSERT and nothing else.
 *
 * <p>Idempotency lives in the database: {@code uq_*_clave_evento} plus {@code ON CONFLICT DO NOTHING}. A SELECT before
 * the INSERT would let a concurrent retry slip in between (rule 91.2.4); here the second insert simply returns
 * nothing and the existing row is read back.
 */
@Component
public class OperacionDePlataformaRepositorio {

    /** The row a write ended up pointing to, and whether it was already there. */
    public record Registro(UUID id, boolean duplicado) {}

    public record FilaDeDespliegue(
            UUID id,
            String servicio,
            Optional<String> sha,
            String entorno,
            Optional<OffsetDateTime> iniciadoEn,
            OffsetDateTime terminadoEn,
            String resultado,
            String desplegadoPor,
            String origen) {}

    public record FilaDeRespaldo(
            UUID id,
            String origen,
            String archivo,
            long tamanoBytes,
            String sha256,
            String resultado,
            OffsetDateTime tomadoEn,
            Optional<OffsetDateTime> ultimaRestauracionProbadaEn) {}

    public Registro registrarDespliegue(DSLContext dsl, EventoDeDespliegue e) {
        Record nuevo = dsl.fetchOptional(
                        """
                        insert into auditoria.despliegue_registrado
                               (clave_evento, servicio, sha, entorno, iniciado_en, terminado_en, resultado,
                                desplegado_por, origen)
                        values (?, ?, ?, ?, ?, ?, ?, ?, ?)
                        on conflict (clave_evento) do nothing
                        returning id
                        """,
                        e.claveEvento(),
                        e.servicio(),
                        e.sha().orElse(null),
                        e.entorno(),
                        e.iniciadoEn().map(i -> i.atOffset(ZoneOffset.UTC)).orElse(null),
                        e.terminadoEn().atOffset(ZoneOffset.UTC),
                        e.resultado(),
                        e.desplegadoPor(),
                        e.origen())
                .orElse(null);
        return nuevo != null
                ? new Registro(nuevo.get("id", UUID.class), false)
                : new Registro(
                        dsl.fetchOne(
                                        "select id from auditoria.despliegue_registrado where clave_evento = ?",
                                        e.claveEvento())
                                .get("id", UUID.class),
                        true);
    }

    public Registro registrarRespaldo(DSLContext dsl, EventoDeRespaldo e) {
        Record nuevo = dsl.fetchOptional(
                        """
                        insert into auditoria.respaldo_registrado
                               (clave_evento, tipo, origen, archivo, tamano_bytes, sha256, resultado, ocurrido_en,
                                registrado_por)
                        values (?, ?, ?, ?, ?, ?, ?, ?, ?)
                        on conflict (clave_evento) do nothing
                        returning id
                        """,
                        e.claveEvento(),
                        e.tipo(),
                        e.origen(),
                        e.archivo(),
                        e.tamanoBytes(),
                        e.sha256(),
                        e.resultado(),
                        e.ocurridoEn().atOffset(ZoneOffset.UTC),
                        e.registradoPor())
                .orElse(null);
        return nuevo != null
                ? new Registro(nuevo.get("id", UUID.class), false)
                : new Registro(
                        dsl.fetchOne(
                                        "select id from auditoria.respaldo_registrado where clave_evento = ?",
                                        e.claveEvento())
                                .get("id", UUID.class),
                        true);
    }

    /** Deployments finished since {@code desde}, newest first; {@code id} breaks ties (rule 96.6.2). */
    public List<FilaDeDespliegue> despliegues(
            DSLContext dsl, OffsetDateTime desde, Optional<String> servicio, int tope) {
        List<FilaDeDespliegue> filas = new ArrayList<>();
        dsl.fetch(
                        """
                        select id, servicio, sha, entorno, iniciado_en, terminado_en, resultado, desplegado_por, origen
                          from auditoria.despliegue_registrado
                         where terminado_en >= ?
                           and (?::text is null or servicio = ?::text)
                         order by terminado_en desc, id
                         limit ?
                        """,
                        desde,
                        servicio.orElse(null),
                        servicio.orElse(null),
                        tope)
                .forEach(r -> filas.add(new FilaDeDespliegue(
                        r.get("id", UUID.class),
                        r.get("servicio", String.class),
                        Optional.ofNullable(r.get("sha", String.class)),
                        r.get("entorno", String.class),
                        Optional.ofNullable(r.get("iniciado_en", OffsetDateTime.class)),
                        r.get("terminado_en", OffsetDateTime.class),
                        r.get("resultado", String.class),
                        r.get("desplegado_por", String.class),
                        r.get("origen", String.class))));
        return filas;
    }

    /**
     * Backups newest first, each with the latest SUCCESSFUL restore test of the same file (same sha256). Derived, not
     * stored: the backup row is never touched again.
     */
    public List<FilaDeRespaldo> respaldos(DSLContext dsl, int limite) {
        List<FilaDeRespaldo> filas = new ArrayList<>();
        dsl.fetch(
                        """
                        select r.id, r.origen, r.archivo, r.tamano_bytes, r.sha256, r.resultado, r.ocurrido_en,
                               (select max(p.ocurrido_en)
                                  from auditoria.respaldo_registrado p
                                 where p.tipo = 'RESTAURACION_PROBADA'
                                   and p.resultado = 'EXITOSO'
                                   and p.sha256 = r.sha256) as ultima_restauracion
                          from auditoria.respaldo_registrado r
                         where r.tipo = 'RESPALDO'
                         order by r.ocurrido_en desc, r.id
                         limit ?
                        """,
                        limite)
                .forEach(r -> filas.add(new FilaDeRespaldo(
                        r.get("id", UUID.class),
                        r.get("origen", String.class),
                        r.get("archivo", String.class),
                        r.get("tamano_bytes", Long.class),
                        r.get("sha256", String.class).trim(),
                        r.get("resultado", String.class),
                        r.get("ocurrido_en", OffsetDateTime.class),
                        Optional.ofNullable(r.get("ultima_restauracion", OffsetDateTime.class)))));
        return filas;
    }
}
