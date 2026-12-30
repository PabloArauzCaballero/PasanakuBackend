package bo.aportaya.cumplimiento.cribados.infraestructura;

import bo.aportaya.cumplimiento.cribados.dominio.FichaDeCribado;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

/**
 * {@code cumplimiento.cribado_contraparte}. Sin nombres ni NIT: solo resultado, cantidad, versiones y quien lo pidio.
 * La idempotencia es del indice unico {@code uq_cribado_contraparte_clave_idempotencia}, no de un SELECT previo:
 * entre dos pedidos con la misma clave gana uno y el otro lee lo que el primero escribio (regla 91.2.4).
 */
@Repository
public class CribadosRepositorio {

    public record Nuevo(
            String tipo,
            UUID referenciaId,
            UUID usuarioId,
            String resultado,
            int coincidencias,
            String fuerza,
            Boolean documentoComparado,
            String versionesListas,
            boolean listasSimuladas,
            String solicitadoPor,
            String clave,
            OffsetDateTime ahora,
            Optional<String> huella,
            Optional<UUID> decisionPrevia) {

        public Nuevo(
                String tipo,
                UUID referenciaId,
                UUID usuarioId,
                String resultado,
                int coincidencias,
                String fuerza,
                Boolean documentoComparado,
                String versionesListas,
                boolean listasSimuladas,
                String solicitadoPor,
                String clave,
                OffsetDateTime ahora) {
            this(
                    tipo,
                    referenciaId,
                    usuarioId,
                    resultado,
                    coincidencias,
                    fuerza,
                    documentoComparado,
                    versionesListas,
                    listasSimuladas,
                    solicitadoPor,
                    clave,
                    ahora,
                    Optional.empty(),
                    Optional.empty());
        }

        /** El mismo cribado, resuelto por un descarte anterior que todavia rige. */
        public Nuevo conDescarte(UUID decision) {
            return new Nuevo(
                    tipo,
                    referenciaId,
                    usuarioId,
                    "DESCARTE_VIGENTE",
                    coincidencias,
                    fuerza,
                    documentoComparado,
                    versionesListas,
                    listasSimuladas,
                    solicitadoPor,
                    clave,
                    ahora,
                    huella,
                    Optional.of(decision));
        }
    }

    /** R-UIF-27 · el descarte anterior que rige para esas mismas coincidencias; lo decide la base. */
    /**
     * Los dias de vigencia son de la configuracion reservada y valen para esta transaccion: la base los vuelve a leer al
     * guardar. Sin ellos no hay descarte vigente.
     */
    public Optional<UUID> descarteVigente(
            DSLContext dsl, UUID usuarioId, String huella, OffsetDateTime ahora, int diasDeVigencia) {
        dsl.fetch("SELECT set_config('app.uif_vigencia_descarte_dias', ?, true)", String.valueOf(diasDeVigencia));
        return Optional.ofNullable(dsl.fetchOne(
                        "SELECT cumplimiento.fn_uif_descarte_vigente(?, ?, ?::timestamptz)", usuarioId, huella, ahora)
                .get(0, UUID.class));
    }

    public Optional<FichaDeCribado> porClave(DSLContext dsl, String clave) {
        return dsl.fetchOptional(
                        """
                        SELECT id, tipo_contraparte, referencia_id, resultado, coincidencias, versiones_listas,
                               listas_simuladas, resuelto_en, creado_en, liberado_en
                          FROM cumplimiento.cribado_contraparte
                         WHERE clave_idempotencia = ?
                        """,
                        clave)
                .map(CribadosRepositorio::ficha);
    }

    public Optional<FichaDeCribado> porId(DSLContext dsl, UUID id) {
        return dsl.fetchOptional(
                        """
                        SELECT id, tipo_contraparte, referencia_id, resultado, coincidencias, versiones_listas,
                               listas_simuladas, resuelto_en, creado_en, liberado_en
                          FROM cumplimiento.cribado_contraparte
                         WHERE id = ?
                        """,
                        id)
                .map(CribadosRepositorio::ficha);
    }

    /** Con la fila bloqueada: nadie la resuelve mientras se le piden datos. */
    public Optional<FichaDeCribado> porIdParaDecidir(DSLContext dsl, UUID id) {
        return dsl.fetchOptional(
                        """
                        SELECT id, tipo_contraparte, referencia_id, resultado, coincidencias, versiones_listas,
                               listas_simuladas, resuelto_en, creado_en, liberado_en
                          FROM cumplimiento.cribado_contraparte
                         WHERE id = ? FOR UPDATE
                        """,
                        id)
                .map(CribadosRepositorio::ficha);
    }

    /** El id del cribado, o vacio si la clave ya estaba (otro pedido gano la carrera). */
    public Optional<UUID> insertar(DSLContext dsl, Nuevo nuevo) {
        UUID id = UUID.randomUUID();
        int escritas = dsl.execute(
                """
                        INSERT INTO cumplimiento.cribado_contraparte
                            (id, tipo_contraparte, referencia_id, usuario_id, resultado, coincidencias, fuerza,
                             documento_comparado, versiones_listas, listas_simuladas, solicitado_por, clave_idempotencia,
                             creado_en, huella_coincidencias, decision_previa_id)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?::boolean, ?, ?, ?, ?, ?::timestamptz, ?, ?::uuid)
                        ON CONFLICT (clave_idempotencia) DO NOTHING
                        """,
                id,
                nuevo.tipo(),
                nuevo.referenciaId(),
                nuevo.usuarioId(),
                nuevo.resultado(),
                (short) nuevo.coincidencias(),
                nuevo.fuerza(),
                nuevo.documentoComparado(),
                nuevo.versionesListas(),
                nuevo.listasSimuladas(),
                nuevo.solicitadoPor(),
                nuevo.clave(),
                nuevo.ahora(),
                nuevo.huella().orElse(null),
                nuevo.decisionPrevia().orElse(null));
        return escritas == 1 ? Optional.of(id) : Optional.empty();
    }

    /**
     * Resuelve una coincidencia potencial. La precondicion va en la escritura (regla 96.3.2): solo cambia si sigue en
     * {@code COINCIDENCIA_POTENCIAL}; dos oficiales a la vez → uno gana y el otro ve 0 filas.
     */
    public boolean resolver(
            DSLContext dsl, UUID id, String decision, String fundamento, UUID oficial, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE cumplimiento.cribado_contraparte
                           SET resultado = ?, fundamento = ?, resuelto_por = ?, resuelto_en = ?::timestamptz
                         WHERE id = ? AND resultado = 'COINCIDENCIA_POTENCIAL'
                        """,
                        decision,
                        fundamento,
                        oficial,
                        ahora,
                        id)
                == 1;
    }

    /** Quien resolvio el cribado (vacio si nadie): para reconocer el reintento del mismo oficial (R0-H8). */
    public Optional<UUID> resueltoPor(DSLContext dsl, UUID id) {
        return dsl.fetchOptional(
                        "SELECT resuelto_por FROM cumplimiento.cribado_contraparte WHERE id = ? AND resuelto_por IS NOT NULL",
                        id)
                .map(f -> f.get("resuelto_por", UUID.class));
    }

    /** Levanta el freno de una confirmada, una sola vez: la precondicion va en la escritura (y en R-UIF-14). */
    public boolean liberar(DSLContext dsl, UUID id, String motivo, UUID oficial, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE cumplimiento.cribado_contraparte
                           SET liberado_por = ?, liberado_en = ?::timestamptz, motivo_liberacion = ?
                         WHERE id = ? AND tipo_contraparte = 'PERSONA_JURIDICA' AND resultado = 'CONFIRMADA' AND liberado_en IS NULL
                        """,
                        oficial,
                        ahora,
                        motivo,
                        id)
                == 1;
    }

    /** Si alguna coincidencia confirmada de esa contraparte sigue sin liberar. */
    public boolean frenada(DSLContext dsl, UUID referenciaId) {
        return dsl.fetchExists(dsl.selectOne()
                .from("cumplimiento.cribado_contraparte")
                .where("referencia_id = ? AND resultado = 'CONFIRMADA' AND liberado_en IS NULL", referenciaId));
    }

    public Optional<UUID> liberadoPor(DSLContext dsl, UUID id) {
        return dsl.fetchOptional(
                        "SELECT liberado_por FROM cumplimiento.cribado_contraparte WHERE id = ? AND liberado_por IS NOT NULL",
                        id)
                .map(f -> f.get("liberado_por", UUID.class));
    }

    /** Los beneficiarios finales declarados y vigentes que todavia no se cribaron contra esas versiones. */
    public List<Beneficiario> beneficiariosSinCribar(DSLContext dsl, String versiones, int limite) {
        return dsl.fetch(
                        """
                        SELECT b.id, b.usuario_id, b.nombre, b.documento
                          FROM cumplimiento.beneficiario_final b
                         WHERE b.sustituido_en IS NULL
                           AND NOT EXISTS (SELECT 1 FROM cumplimiento.cribado_contraparte c
                                            WHERE c.referencia_id = b.id AND c.versiones_listas = ?)
                         ORDER BY b.registrado_en, b.id LIMIT ?
                        """,
                        versiones,
                        limite)
                .map(f -> new Beneficiario(
                        f.get("id", UUID.class),
                        f.get("usuario_id", UUID.class),
                        f.get("nombre", String.class),
                        f.get("documento", String.class)));
    }

    public record Beneficiario(UUID id, UUID declaradoPor, String nombre, String documento) {
        @Override
        public String toString() {
            return "Beneficiario[" + id + "]";
        }
    }

    private static FichaDeCribado ficha(Record f) {
        return new FichaDeCribado(
                f.get("id", UUID.class),
                f.get("tipo_contraparte", String.class),
                f.get("referencia_id", UUID.class),
                f.get("resultado", String.class),
                f.get("coincidencias", Short.class),
                f.get("versiones_listas", String.class),
                // NULL = de antes de la marca: nunca hubo una fuente real, asi que se lee como simulado.
                !Boolean.FALSE.equals(f.get("listas_simuladas", Boolean.class)),
                f.get("resuelto_en", OffsetDateTime.class),
                f.get("creado_en", OffsetDateTime.class),
                f.get("liberado_en", OffsetDateTime.class));
    }
}
