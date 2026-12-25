package bo.aportaya.nucleofinanciero.infraestructura;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/** CU-230 · la constancia de cada comparacion del libro con las billeteras y con el banco (R-CTB-25). */
@Component
public class ControlContableRepositorio {

    /**
     * Compara y deja la constancia en UNA sentencia: una sola foto de la base. Una diferencia queda confirmada si la corrida
     * anterior, ni pegada a esta ni de hace mas de un dia, dio la misma.
     */
    public Control correr(DSLContext dsl, OffsetDateTime ahora, Duration espera, Duration vigencia) {
        return dsl.fetchOne(
                        """
                        WITH comparado AS MATERIALIZED (
                          SELECT f.*, CASE WHEN f.segun_origen IS NULL THEN 'SIN_DATO'
                                           WHEN f.segun_origen = f.segun_libro THEN 'IGUAL' ELSE 'DISTINTO' END AS resultado
                            FROM aportes.fn_ctb_comparar_con_el_origen() f
                        ), anterior AS (
                          SELECT id FROM nucleo_financiero.control_contable
                           WHERE corrido_en <= CAST(? AS timestamptz) AND corrido_en >= CAST(? AS timestamptz)
                           ORDER BY corrido_en DESC, id DESC LIMIT 1
                        ), control AS (
                          INSERT INTO nucleo_financiero.control_contable (id, corrido_en, comparaciones, distintas, sin_dato)
                          SELECT gen_random_uuid(), CAST(? AS timestamptz), count(*),
                                 count(*) FILTER (WHERE resultado = 'DISTINTO'), count(*) FILTER (WHERE resultado = 'SIN_DATO')
                            FROM comparado
                          RETURNING id, corrido_en, comparaciones, distintas, sin_dato
                        ), detalle AS (
                          INSERT INTO nucleo_financiero.resultado_control_contable
                                 (id, control_contable_id, comparacion, clave, moneda, segun_libro, segun_origen, fecha_origen,
                                  resultado, confirmada)
                          SELECT gen_random_uuid(), k.id, c.comparacion, c.clave, c.moneda, c.segun_libro, c.segun_origen,
                                 c.fecha_origen, c.resultado,
                                 c.resultado = 'DISTINTO' AND EXISTS (
                                   SELECT 1 FROM nucleo_financiero.resultado_control_contable r JOIN anterior a
                                     ON a.id = r.control_contable_id
                                    WHERE r.comparacion = c.comparacion AND r.clave = c.clave AND r.moneda = c.moneda
                                      AND r.resultado = 'DISTINTO')
                            FROM comparado c CROSS JOIN control k
                        )
                        SELECT id, corrido_en, comparaciones, distintas, sin_dato FROM control
                        """,
                        ahora.minus(espera),
                        ahora.minus(vigencia),
                        ahora)
                .map(ControlContableRepositorio::control);
    }

    /** Un caso por diferencia confirmada que no tenga ya uno sin cerrar. Dos replicas a la vez no abren dos: lo impide el indice. */
    public int abrirCasos(DSLContext dsl, UUID controlId, OffsetDateTime ahora) {
        return dsl.execute(
                """
                INSERT INTO nucleo_financiero.caso_contable
                       (id, control_contable_id, comparacion, clave, moneda, diferencia_al_abrir, estado, abierto_en)
                SELECT gen_random_uuid(), r.control_contable_id, r.comparacion, r.clave, r.moneda, r.segun_libro - r.segun_origen,
                       'ABIERTO', CAST(? AS timestamptz)
                  FROM nucleo_financiero.resultado_control_contable r
                 WHERE r.control_contable_id = CAST(? AS uuid) AND r.confirmada
                 ORDER BY r.comparacion, r.clave, r.moneda
                ON CONFLICT (comparacion, clave, moneda) WHERE estado <> 'CERRADO' DO NOTHING
                """,
                ahora,
                controlId);
    }

    public Optional<Control> ultimo(DSLContext dsl) {
        return dsl
                .fetch(
                        """
                        SELECT id, corrido_en, comparaciones, distintas, sin_dato FROM nucleo_financiero.control_contable
                         ORDER BY corrido_en DESC, id DESC LIMIT 1
                        """)
                .stream()
                .findFirst()
                .map(ControlContableRepositorio::control);
    }

    /** Lo distinto primero, para que un limite nunca esconda una diferencia detras de lo que coincide. */
    public List<Comparado> resultados(DSLContext dsl, UUID controlId, int limite) {
        return dsl.fetch(
                        """
                        SELECT comparacion, clave, moneda, segun_libro, segun_origen, fecha_origen, resultado, confirmada
                          FROM nucleo_financiero.resultado_control_contable
                         WHERE control_contable_id = CAST(? AS uuid)
                         ORDER BY CASE resultado WHEN 'DISTINTO' THEN 0 WHEN 'SIN_DATO' THEN 1 ELSE 2 END, comparacion DESC, clave, moneda
                         LIMIT ?
                        """,
                        controlId,
                        limite)
                .map(f -> new Comparado(
                        f.get("comparacion", String.class),
                        f.get("clave", String.class),
                        f.get("moneda", String.class),
                        f.get("segun_libro", BigDecimal.class),
                        Optional.ofNullable(f.get("segun_origen", BigDecimal.class)),
                        Optional.ofNullable(f.get("fecha_origen", LocalDate.class)),
                        f.get("resultado", String.class),
                        f.get("confirmada", Boolean.class)));
    }

    private static Control control(Record f) {
        return new Control(
                f.get("id", UUID.class),
                f.get("corrido_en", OffsetDateTime.class),
                f.get("comparaciones", Integer.class),
                f.get("distintas", Integer.class),
                f.get("sin_dato", Integer.class));
    }

    public record Control(UUID id, OffsetDateTime corridoEn, int comparaciones, int distintas, int sinDato) {}

    public record Comparado(
            String comparacion,
            String clave,
            String moneda,
            BigDecimal segunLibro,
            Optional<BigDecimal> segunOrigen,
            Optional<LocalDate> fechaDelOrigen,
            String resultado,
            boolean confirmada) {}
}
