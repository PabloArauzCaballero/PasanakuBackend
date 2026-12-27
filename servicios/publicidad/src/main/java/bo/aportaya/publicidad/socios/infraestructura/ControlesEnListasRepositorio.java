package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.publicidad.socios.dominio.ControlEnListas;
import bo.aportaya.publicidad.socios.dominio.ControlEnListas.Estado;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Los controles en listas de cada negocio (R-PUB-35). El expediente y los beneficiarios guardan solo el vigente; aca estan
 * todos, y uno sin resolver o confirmado sin liberar frena al negocio aunque despues cambien las personas.
 */
@Component
public class ControlesEnListasRepositorio {

    private final CoincidenciasPorAclarar porAclarar = new CoincidenciasPorAclarar();

    /** Idempotente: el mismo cribado se anota una vez y su resultado solo cambia al resolverse. */
    public void anotar(DSLContext dsl, ControlEnListas.Nuevo c, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO publicidad.cribado_de_socio
                    (socio_comercial_id, cribado_id, sobre, nombre, documento, representante_id, resultado,
                     listas_simuladas, creado_en)
                VALUES (?::uuid, ?::uuid, ?, ?, ?, ?::uuid, ?, ?, ?::timestamptz)
                ON CONFLICT DO NOTHING
                """,
                c.socioId(),
                c.cribadoId(),
                c.delNegocio() ? "NEGOCIO" : "BENEFICIARIO",
                c.nombre(),
                c.documento(),
                c.representanteId(),
                c.resultado(),
                c.listasSimuladas(),
                ahora);
    }

    /**
     * Anota el control y, si cumplimiento ya habia confirmado ese cribado, aclara la marca que lo esperaba. Va dentro de
     * {@link FrenoDelNegocio#avisando}: puede levantar o conservar el freno.
     *
     * @param pedidoEn cuando se le pregunto a cumplimiento, antes de la llamada
     */
    public int anotarYAclarar(DSLContext dsl, ControlEnListas.Nuevo c, OffsetDateTime pedidoEn, OffsetDateTime ahora) {
        anotar(dsl, c, ahora);
        if (porAclarar.existe(dsl, c.cribadoId())) {
            switch (c.resultado()) {
                case "CONFIRMADA" -> porAclarar.trasladar(dsl, c.cribadoId(), ahora);
                case "DESCARTADA", "SIN_COINCIDENCIA" -> porAclarar.descartar(dsl, c.cribadoId(), pedidoEn, ahora);
                default -> {
                    // sin resolver: la confirmacion que falta aplicar sigue frenando
                }
            }
        }
        return 1;
    }

    /** Confirmada y sin un control que la respalde: frena igual (condicion 168). */
    public int marcarPorAclarar(DSLContext dsl, UUID socioId, UUID cribadoId, UUID quien, OffsetDateTime ahora) {
        int n = porAclarar.marcar(dsl, socioId, cribadoId, quien, ahora);
        if (n > 0) {
            observarSiEstaFrenado(dsl, socioId, ahora);
        }
        return n;
    }

    /** El aviso de cumplimiento llego antes que el control: se reintenta, y si nunca aparece queda en la cola de fallos. */
    public static final class TodaviaSinAnotar extends RuntimeException {
        private static final long serialVersionUID = 1L;

        TodaviaSinAnotar(UUID cribadoId) {
            super("el control en listas " + cribadoId + " todavia no esta anotado: se reintenta");
        }
    }

    /**
     * El control se anota junto con el expediente cuando cumplimiento contesta. Un aviso sobre uno que no esta no se puede dar
     * por atendido: lo que se guarde despues quedaria pendiente para siempre. Uno que ya no es el vigente si esta.
     *
     * <p>Devuelve falso si el negocio no es de esta base: no hay nada que anotar ni que frenar, y reintentar no lo va a traer. El
     * negocio se crea al abrir el expediente, antes de pedir su primer control.
     */
    public boolean exigirAnotado(DSLContext dsl, UUID socioId, UUID cribadoId) {
        if (!dsl.fetchExists(
                dsl.selectOne().from("publicidad.socio_comercial").where("id = ?::uuid", socioId))) {
            return false;
        }
        if (!dsl.fetchExists(
                dsl.selectOne().from("publicidad.cribado_de_socio").where("cribado_id = ?::uuid", cribadoId))) {
            throw new TodaviaSinAnotar(cribadoId);
        }
        return true;
    }

    /**
     * El oficial resolvio: cambia el control y, si es el vigente, tambien el expediente o el beneficiario.
     *
     * @param quien nulo solo en un aviso emitido antes de que dijera quien resolvio
     * @return 0 si ya estaba resuelto
     */
    public int resolver(
            DSLContext dsl, UUID socioId, UUID cribadoId, String resultado, UUID quien, OffsetDateTime ahora) {
        if (!exigirAnotado(dsl, socioId, cribadoId)) {
            return 0;
        }
        int n = dsl.execute(
                """
                UPDATE publicidad.cribado_de_socio
                   SET resultado = ?, resuelto_por = ?::uuid, resuelto_en = ?::timestamptz
                 WHERE cribado_id = ?::uuid AND socio_comercial_id = ?::uuid AND resultado = 'COINCIDENCIA_POTENCIAL'
                """,
                resultado,
                quien,
                ahora,
                cribadoId,
                socioId);
        if (n > 0) {
            enElVigente(dsl, socioId, cribadoId, resultado, ahora);
        }
        if ("CONFIRMADA".equals(resultado)) {
            porAclarar.trasladar(dsl, cribadoId, ahora);
            if (n == 0 && dice(dsl, cribadoId, "DESCARTADA", "SIN_COINCIDENCIA")) {
                return marcarPorAclarar(dsl, socioId, cribadoId, quien, ahora); // aca dice que no y cumplimiento que si
            }
        }
        return n;
    }

    private static boolean dice(DSLContext dsl, UUID cribadoId, String... resultados) {
        return dsl.fetchExists(dsl.selectOne()
                .from("publicidad.cribado_de_socio")
                .where(
                        "cribado_id = ?::uuid AND resultado = ANY (string_to_array(?, ','))",
                        cribadoId,
                        String.join(",", resultados)));
    }

    /** El oficial levanto el freno: el control sigue confirmado y liberado; el vigente deja de impedir el alta. */
    public int liberar(DSLContext dsl, UUID socioId, UUID cribadoId, UUID quien, OffsetDateTime ahora) {
        int n = dsl.execute(
                """
                UPDATE publicidad.cribado_de_socio SET liberado_por = ?::uuid, liberado_en = ?::timestamptz
                 WHERE cribado_id = ?::uuid AND socio_comercial_id = ?::uuid AND resultado = 'CONFIRMADA'
                   AND liberado_en IS NULL
                """,
                quien,
                ahora,
                cribadoId,
                socioId);
        if (n > 0) {
            enElVigente(dsl, socioId, cribadoId, "DESCARTADA", ahora);
        }
        // Sin control confirmado, lo que frena es la marca: la levanta la misma decision.
        return n + porAclarar.liberar(dsl, socioId, cribadoId, quien, ahora);
    }

    private void enElVigente(DSLContext dsl, UUID socioId, UUID cribadoId, String resultado, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE publicidad.beneficiario_final_socio b SET resultado_cribado = ?
                  FROM publicidad.expediente_kyb_socio e
                 WHERE b.cribado_id = ?::uuid AND b.sustituido_en IS NULL AND e.socio_comercial_id = b.socio_comercial_id
                   AND e.estado NOT IN ('APROBADO', 'RECHAZADO')
                """,
                resultado,
                cribadoId);
        dsl.execute(
                """
                UPDATE publicidad.expediente_kyb_socio
                   SET resultado_cribado = ?,
                       estado = CASE WHEN estado = 'OBSERVADO' AND motivo_decision IS NOT NULL THEN estado
                                     WHEN ? = 'DESCARTADA' THEN 'EN_REVISION' ELSE 'OBSERVADO' END,
                       actualizado_en = ?::timestamptz
                 WHERE cribado_id = ?::uuid AND estado NOT IN ('APROBADO', 'RECHAZADO')
                """,
                resultado,
                resultado,
                ahora,
                cribadoId);
        observarSiEstaFrenado(dsl, socioId, ahora);
    }

    /** Un negocio frenado no figura EN_REVISION: nadie lo puede aprobar hasta que cumplimiento lo libere. */
    public void observarSiEstaFrenado(DSLContext dsl, UUID socioId, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE publicidad.expediente_kyb_socio SET estado = 'OBSERVADO', actualizado_en = ?::timestamptz
                 WHERE socio_comercial_id = ?::uuid AND estado = 'EN_REVISION' AND publicidad.negocio_frenado(?::uuid)
                """,
                ahora,
                socioId,
                socioId);
    }

    /** Los que encontraron algo, del mas nuevo al mas viejo. Uno limpio no agrega nada a la decision. */
    public List<ControlEnListas> conHallazgo(DSLContext dsl, UUID socioId) {
        return dsl.fetch(
                        """
                        SELECT c.cribado_id, c.sobre, c.nombre, c.creado_en, c.resuelto_en, c.liberado_en,
                               CASE WHEN c.resultado = 'COINCIDENCIA_POTENCIAL' THEN 'SIN_RESOLVER'
                                    WHEN c.liberado_en IS NOT NULL THEN 'LIBERADA' ELSE c.resultado END AS estado,
                               EXISTS (SELECT 1 FROM publicidad.expediente_kyb_socio e WHERE e.cribado_id = c.cribado_id)
                               OR EXISTS (SELECT 1 FROM publicidad.beneficiario_final_socio b
                                           WHERE b.cribado_id = c.cribado_id AND b.sustituido_en IS NULL) AS vigente
                          FROM publicidad.cribado_de_socio c
                         WHERE c.socio_comercial_id = ?::uuid AND c.resultado <> 'SIN_COINCIDENCIA'
                         ORDER BY c.creado_en DESC, c.cribado_id
                        """,
                        socioId)
                .map(f -> new ControlEnListas(
                        f.get("cribado_id", UUID.class),
                        "NEGOCIO".equals(f.get("sobre", String.class)),
                        f.get("nombre", String.class),
                        Estado.valueOf(f.get("estado", String.class)),
                        f.get("vigente", Boolean.class),
                        f.get("creado_en", OffsetDateTime.class),
                        f.get("resuelto_en", OffsetDateTime.class),
                        f.get("liberado_en", OffsetDateTime.class)));
    }

    public boolean frenado(DSLContext dsl, UUID socioId) {
        return Boolean.TRUE.equals(dsl.fetchValue("SELECT publicidad.negocio_frenado(?::uuid)", socioId));
    }

    /** Si esa persona resolvio o libero una coincidencia del negocio: entonces no lo aprueba. */
    public boolean resolvio(DSLContext dsl, UUID socioId, UUID usuarioId) {
        return dsl.fetchExists(dsl.selectOne()
                .from("publicidad.cribado_de_socio")
                .where("socio_comercial_id = ?::uuid AND ?::uuid IN (resuelto_por, liberado_por)", socioId, usuarioId)
                .unionAll(dsl.selectOne()
                        .from("publicidad.coincidencia_por_aclarar")
                        .where(
                                "socio_comercial_id = ?::uuid AND ?::uuid IN (confirmada_por, aclarada_por)",
                                socioId,
                                usuarioId)));
    }
}
