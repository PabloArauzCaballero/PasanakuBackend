package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * B-47 · adopcion del contra-asiento previo (R7-18, R7-27): solo se adopta el inverso exacto; un casi inverso, uno
 * parcial o uno con una linea de menos se rechaza con AP-CU14-06 sin escribir nada. Ayudantes en
 * {@link BaseDeContraAsiento}.
 */
class CU14ContraAsientoAdopcionTest extends BaseDeContraAsiento {

    @Test
    @DisplayName(
            "Dado un asiento con un contra-asiento escrito por fuera que no es su inverso · Cuando se autoriza el reverso · Entonces se rechaza con AP-CU14-06 y no se escribe nada")
    void noAdoptaUnContraAsientoQueNoEsElInverso() {
        // R7-18 (caso de REV-7): un "contra-asiento" de 1.00 sobre un original de 300.00, cuadrado y enlazado, escrito
        // por
        // fuera de CU-14. La base lo acepta (cuadra y apunta al original). Adoptarlo dejaria el mayor revertido en 1.00
        // y la
        // billetera en 300.00: dos libros que mienten distinto.
        Aplicado ap = aporteAplicado("300.00");
        UUID falso = UUID.randomUUID();
        var lineas = dsl.fetch(
                "SELECT cuenta_id, debe, haber, moneda FROM nucleo_financiero.movimiento_contable WHERE asiento_id = ?",
                ap.asiento());
        dslFixtura.transaction(config -> {
            var tx = org.jooq.impl.DSL.using(config);
            tx.execute(
                    """
                    INSERT INTO nucleo_financiero.asiento_contable
                        (id, fecha, glosa, origen_tipo, origen_id, estado, asiento_reversa_id)
                    VALUES (?, now(), 'inverso parcial escrito por fuera', 'PAGO', ?, 'REVERSADO', ?)
                    """,
                    falso,
                    ap.transaccion(),
                    ap.asiento());
            for (var l : lineas) {
                // Cada linea invertida, pero por 1.00 en vez de su importe.
                boolean eraDebe = l.get("debe", BigDecimal.class).signum() > 0;
                tx.execute(
                        """
                        INSERT INTO nucleo_financiero.movimiento_contable
                            (id, asiento_id, cuenta_id, debe, haber, moneda, descripcion)
                        VALUES (gen_random_uuid(), ?, ?, ?, ?, ?, 'inverso parcial')
                        """,
                        falso,
                        l.get("cuenta_id", UUID.class),
                        eraDebe ? BigDecimal.ZERO : BigDecimal.ONE,
                        eraDebe ? BigDecimal.ONE : BigDecimal.ZERO,
                        l.get("moneda", String.class));
            }
        });
        UUID solicitud = solicitar(ap.transaccion(), "r7-18-" + UUID.randomUUID(), operador(fixtura.usuario()));

        assertThatThrownBy(() -> autorizar(solicitud, fixtura.usuario()))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU14-06"));
        // Nada se escribio: sin espejo, el contra-asiento falso sigue siendo el unico, y la solicitud sigue pendiente.
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.transaccion_billetera WHERE tipo = 'REVERSO' AND origen_id = ?",
                        ap.transaccion()))
                .isZero();
        assertThat(contraAsientosDe(ap.asiento())).containsExactly(falso);
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.solicitud_reverso WHERE id = ? AND estado = 'SOLICITADA'",
                        solicitud))
                .isEqualTo(1);
    }

    /** Una linea de un asiento: cuenta, debe, haber, moneda (la de la cuenta: R-CTB-10). */
    private record Linea(UUID cuenta, BigDecimal debe, BigDecimal haber, String moneda) {}

    /** El inverso exacto del asiento: cada linea en su cuenta y moneda, con debe y haber intercambiados. */
    private List<Linea> inversoDe(UUID asiento) {
        return dsl.fetch(
                        "SELECT cuenta_id, debe, haber, moneda FROM nucleo_financiero.movimiento_contable WHERE asiento_id = ? ORDER BY debe DESC",
                        asiento)
                .map(r -> new Linea(
                        r.get("cuenta_id", UUID.class),
                        r.get("haber", BigDecimal.class),
                        r.get("debe", BigDecimal.class),
                        r.get("moneda", String.class).trim()));
    }

    /**
     * Un contra-asiento escrito POR FUERA de CU-14 (como el caso de REV-7): enlazado al original y en estado REVERSADO,
     * con las lineas dadas. Si no cuadra, la base lo rechaza al confirmar (R-AUD-05, disparador diferido).
     */
    private UUID contraAsientoPorFuera(Aplicado ap, List<Linea> lineas) {
        UUID falso = UUID.randomUUID();
        dslFixtura.transaction(config -> {
            var tx = org.jooq.impl.DSL.using(config);
            tx.execute(
                    """
                    INSERT INTO nucleo_financiero.asiento_contable
                        (id, fecha, glosa, origen_tipo, origen_id, estado, asiento_reversa_id)
                    VALUES (?, now(), 'contra-asiento escrito por fuera', 'PAGO', ?, 'REVERSADO', ?)
                    """,
                    falso,
                    ap.transaccion(),
                    ap.asiento());
            for (Linea l : lineas) {
                tx.execute(
                        """
                        INSERT INTO nucleo_financiero.movimiento_contable
                            (id, asiento_id, cuenta_id, debe, haber, moneda, descripcion)
                        VALUES (gen_random_uuid(), ?, ?, ?, ?, ?, 'por fuera')
                        """,
                        falso,
                        l.cuenta(),
                        l.debe(),
                        l.haber(),
                        l.moneda());
            }
        });
        return falso;
    }

    /** R7-27: las formas de «casi inverso» que CU-14 no puede adoptar. Todas cuadran: la base las acepta. */
    enum CasiInverso {
        MONEDA_DISTINTA,
        CUENTA_DISTINTA,
        LINEA_DE_MAS
    }

    private List<Linea> casiInverso(CasiInverso caso, List<Linea> inverso) {
        String sufijo = UUID.randomUUID().toString().substring(0, 6);
        var lineas = new java.util.ArrayList<>(inverso);
        switch (caso) {
            case MONEDA_DISTINTA -> {
                // Mismos importes y lados, pero en cuentas USD: la base no deja una linea BOB en cuenta USD (R-CTB-10),
                // asi que «otra moneda» siempre es «otras cuentas, en USD». Cuadra en USD; no es el inverso.
                lineas.clear();
                int i = 0;
                for (Linea l : inverso) {
                    UUID usd = contable.cuentaDeMovimiento("R27.USD." + i++ + sufijo, "PASIVO", "ACREEDORA", "USD");
                    lineas.add(new Linea(usd, l.debe(), l.haber(), "USD"));
                }
            }
            case CUENTA_DISTINTA -> {
                // La segunda linea va a otra cuenta de la misma moneda: mismos importes, la cuenta equivocada.
                Linea l = lineas.get(1);
                UUID otra = contable.cuentaDeMovimiento("R27.OTRA." + sufijo, "PASIVO", "ACREEDORA", l.moneda());
                lineas.set(1, new Linea(otra, l.debe(), l.haber(), l.moneda()));
            }
            case LINEA_DE_MAS -> {
                // El inverso exacto mas un par que se anula (5.00 al debe y al haber de la primera cuenta).
                Linea l = lineas.get(0);
                lineas.add(new Linea(l.cuenta(), new BigDecimal("5.00"), BigDecimal.ZERO, l.moneda()));
                lineas.add(new Linea(l.cuenta(), BigDecimal.ZERO, new BigDecimal("5.00"), l.moneda()));
            }
        }
        return lineas;
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(CasiInverso.class)
    @DisplayName(
            "Dado un asiento con un contra-asiento escrito por fuera que cuadra pero difiere del inverso en la moneda, en una cuenta o en una línea de más · Cuando se autoriza el reverso · Entonces se rechaza con AP-CU14-06, no se escribe nada y la solicitud sigue pendiente")
    void noAdoptaUnCasiInverso(CasiInverso caso) {
        Aplicado ap = aporteAplicado("300.00");
        List<Linea> inverso = inversoDe(ap.asiento());
        assertThat(inverso).as("el original de un aporte tiene dos lineas").hasSize(2);
        UUID falso = contraAsientoPorFuera(ap, casiInverso(caso, inverso));
        UUID solicitud = solicitar(ap.transaccion(), "r7-27-" + caso + "-" + UUID.randomUUID(), operador(fixtura.usuario()));

        assertThatThrownBy(() -> autorizar(solicitud, fixtura.usuario()))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU14-06"));
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.transaccion_billetera WHERE tipo = 'REVERSO' AND origen_id = ?",
                        ap.transaccion()))
                .isZero();
        assertThat(contraAsientosDe(ap.asiento())).containsExactly(falso);
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.solicitud_reverso WHERE id = ? AND estado = 'SOLICITADA'",
                        solicitud))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un asiento de dos líneas · Cuando por fuera se escribe un contra-asiento con una línea de menos · Entonces la base lo rechaza por descuadrado y el reverso autorizado escribe su propio inverso exacto")
    void unaLineaDeMenosNoLlegaAlMayor() {
        // Con un original de dos lineas, un contra-asiento con una sola no puede cuadrar (y una linea no puede tener
        // debe y haber a la vez: ck_movimiento_contable_un_lado): la base lo rechaza al confirmar (R-AUD-05) y CU-14
        // nunca ve algo que adoptar. El reverso sigue su camino normal con el inverso exacto.
        Aplicado ap = aporteAplicado("300.00");
        List<Linea> inverso = inversoDe(ap.asiento());

        assertThatThrownBy(() -> contraAsientoPorFuera(ap, List.of(inverso.get(0))))
                .hasStackTraceContaining("R-AUD-05");
        assertThat(contraAsientosDe(ap.asiento())).isEmpty();

        var salida = autorizar(
                solicitar(ap.transaccion(), "r7-27-menos-" + UUID.randomUUID(), operador(fixtura.usuario())),
                fixtura.usuario());
        assertThat(salida.transaccionReversoId()).isNotNull();
        UUID contra = contraAsientosDe(ap.asiento()).get(0);
        assertThat(contraAsientosDe(ap.asiento())).hasSize(1);
        assertThat(lineasDe(contra))
                .containsExactlyElementsOf(lineasDe(ap.asiento()).stream()
                        .map(l -> {
                            String[] p = l.split("\\|");
                            return p[0] + "|" + p[2] + "|" + p[1] + "|" + p[3];
                        })
                        .sorted()
                        .toList());
    }
}
