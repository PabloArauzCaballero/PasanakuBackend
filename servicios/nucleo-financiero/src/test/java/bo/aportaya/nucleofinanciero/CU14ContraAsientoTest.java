package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.SalidaReverso;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.jooq.Record;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * B-47 (EJEC-5, fallo B7) · el reverso de una transaccion que tiene asiento en el mayor deja su CONTRA-ASIENTO, en la
 * misma transaccion de base que el espejo en billetera (reglas 91.1.3 y 91.1.5).
 *
 * <p>Cada acto de CU-14 corre con el rol REAL de la aplicacion ({@code SET LOCAL ROLE svc_nucleo_financiero}), no con el
 * dueño de la base del contenedor: los permisos y las politicas de fila que valen en produccion valen aca.
 *
 * <p>La transaccion original es un aporte cobrado aplicado por {@code ConsumoDeAportes}, que es el camino real que
 * escribe asiento {@code PAGO} + transaccion {@code APORTE_A_GRUPO} enlazados (el mismo del recorrido de EJEC-5).
 *
 * <p>Los demas casos viven en {@code CU14ContraAsientoCasosTest} y {@code CU14ContraAsientoDuplicadosTest}; el armado
 * comun, en {@link BaseDeContraAsiento}.
 */
class CU14ContraAsientoTest extends BaseDeContraAsiento {

    @Test
    @DisplayName(
            "Dado un aporte con su asiento en el mayor · Cuando otra persona autoriza su reverso · Entonces el espejo en billetera y el contra-asiento en el mayor se escriben juntos y los dos libros cuadran")
    void reversaSimpleDejaContraAsiento() {
        Aplicado ap = aporteAplicado("500.00");
        UUID solicita = fixtura.usuario();
        UUID solicitud = solicitar(ap.transaccion(), "b47-simple-" + UUID.randomUUID(), operador(solicita));

        SalidaReverso salida = autorizar(solicitud, fixtura.usuario());

        assertThat(salida.generaObligacionDeRestitucion()).isFalse();
        UUID espejo = salida.transaccionReversoId();
        // Un contra-asiento, y solo uno.
        List<UUID> contra = contraAsientosDe(ap.asiento());
        assertThat(contra).hasSize(1);
        UUID contraAsiento = contra.get(0);
        // El espejo nace apuntando a su contra-asiento: billetera y mayor quedan enlazados como en el original.
        assertThat((UUID) dsl.fetchOne(
                                "SELECT asiento_contable_id FROM nucleo_financiero.transaccion_billetera WHERE id = ?",
                                espejo)
                        .get(0))
                .isEqualTo(contraAsiento);
        // El contra-asiento es REVERSADO y es el inverso exacto: cada linea cambia debe por haber, misma moneda.
        assertThat((String) dsl.fetchOne(
                                "SELECT estado FROM nucleo_financiero.asiento_contable WHERE id = ?", contraAsiento)
                        .get(0))
                .isEqualTo("REVERSADO");
        List<String> inversoEsperado = lineasDe(ap.asiento()).stream()
                .map(l -> {
                    String[] p = l.split("\\|");
                    return p[0] + "|" + p[2] + "|" + p[1] + "|" + p[3];
                })
                .toList();
        assertThat(lineasDe(contraAsiento)).containsExactlyElementsOf(inversoEsperado);
        // Cuadre: cada transaccion asento lo que movio, y original + espejo dejan billeteras y mayor en cero.
        Record c = cuadre(ap.transaccion(), espejo);
        assertThat(c.get("billetera_movida", BigDecimal.class)).isEqualByComparingTo("1000.00");
        assertThat(c.get("mayor_debe", BigDecimal.class)).isEqualByComparingTo("1000.00");
        assertThat(c.get("mayor_haber", BigDecimal.class)).isEqualByComparingTo("1000.00");
        assertThat(c.get("billeteras_sin_volver_a_cero", Long.class)).isZero();
        assertThat(c.get("cuentas_del_mayor_sin_volver_a_cero", Long.class)).isZero();
        assertThat(saldoDelLibro(ap.aporte().billetera())).isEqualByComparingTo("1000.00");
        assertThat(saldoDelLibro(ap.aporte().billeteraDelGrupo())).isEqualByComparingTo("0.00");

        // Evidencia 91.6: los dos asientos con sus lineas y sumas, y la salida de CUADRE (ids sinteticos, sin
        // personas).
        for (UUID asiento : List.of(ap.asiento(), contraAsiento)) {
            System.out.println("ASIENTO " + asiento + " | "
                    + dsl.fetchOne(
                                    """
                            SELECT a.estado || ' | reversa_de=' || COALESCE(a.asiento_reversa_id::text, '-')
                                   || ' | debe=' || SUM(m.debe) || ' | haber=' || SUM(m.haber)
                              FROM nucleo_financiero.asiento_contable a
                              JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id = a.id
                             WHERE a.id = ? GROUP BY a.estado, a.asiento_reversa_id
                            """,
                                    asiento)
                            .get(0)
                    + " | lineas=" + lineasDe(asiento));
        }
        System.out.println("CUADRE " + c.formatCSV(false).trim()
                + "  (billetera_movida, mayor_debe, mayor_haber, billeteras_sin_volver_a_cero,"
                + " cuentas_del_mayor_sin_volver_a_cero)");
    }

    @Test
    @DisplayName(
            "Dado un aporte reversado · Cuando se publica el reverso · Entonces billetera y mayor cuadran y el evento lleva a aportes la obligación, el importe y el contra-asiento")
    void tresFuentes() throws Exception {
        // R5-17: billetera, mayor y obligacion de aportes. Las dos primeras son de este servicio y se verifican aca; la
        // tercera es de aportes (98.1): nucleo NO la toca, y lo unico que le corresponde es publicarle el hecho, por
        // outbox, en la misma transaccion. Lo que aportes haga con la cuota es una decision de negocio pendiente.
        Aplicado ap = aporteAplicado("400.00");
        String obligacionAntes = (String) dsl.fetchOne(
                        "SELECT estado FROM aportes.obligacion_aporte WHERE id = ?",
                        ap.aporte().obligacion())
                .get(0);

        var salida = autorizar(
                solicitar(ap.transaccion(), "b47-tres-" + UUID.randomUUID(), operador(fixtura.usuario())),
                fixtura.usuario());

        // 1 y 2: billetera y mayor, cuadrados para el par original + espejo.
        Record c = cuadre(ap.transaccion(), salida.transaccionReversoId());
        assertThat(c.get("mayor_debe", BigDecimal.class))
                .isEqualByComparingTo(c.get("billetera_movida", BigDecimal.class));
        assertThat(c.get("billeteras_sin_volver_a_cero", Long.class)).isZero();
        assertThat(c.get("cuentas_del_mayor_sin_volver_a_cero", Long.class)).isZero();
        UUID contra = contraAsientosDe(ap.asiento()).get(0);
        // 3: el hecho hacia aportes, en el outbox, con lo que necesita para converger sin leer esta base.
        var evento = new com.fasterxml.jackson.databind.ObjectMapper().readTree((String) dsl.fetchOne(
                        """
                                SELECT payload::text FROM nucleo_financiero.evento_dominio
                                 WHERE tipo = 'nucleo_financiero.transaccion_reversada'
                                   AND payload->>'transaccionOriginalId' = ?
                                """,
                        ap.transaccion().toString())
                .get(0));
        assertThat(evento.path("transaccionReversoId").asText())
                .isEqualTo(salida.transaccionReversoId().toString());
        assertThat(evento.path("origenTipo").asText()).isEqualTo("OBLIGACION_APORTE");
        assertThat(evento.path("origenId").asText())
                .isEqualTo(ap.aporte().obligacion().toString());
        assertThat(evento.path("monto").asText()).isEqualTo("400.00");
        assertThat(evento.path("moneda").asText()).isEqualTo("BOB");
        assertThat(evento.path("asientoContraId").asText()).isEqualTo(contra.toString());
        // Estado intermedio declarado (98.4): nucleo no escribe la base de aportes; la obligacion queda como estaba
        // hasta
        // que aportes consuma el evento con la regla que decida negocio.
        assertThat((String) dsl.fetchOne(
                                "SELECT estado FROM aportes.obligacion_aporte WHERE id = ?",
                                ap.aporte().obligacion())
                        .get(0))
                .isEqualTo(obligacionAntes);
        System.out.println("TRES_FUENTES billetera_movida=" + c.get("billetera_movida") + " mayor_debe="
                + c.get("mayor_debe") + " mayor_haber=" + c.get("mayor_haber") + " billeteras_sin_cero="
                + c.get("billeteras_sin_volver_a_cero") + " mayor_sin_cero="
                + c.get("cuentas_del_mayor_sin_volver_a_cero")
                + " | evento=" + evento + " | obligacion(aportes, sin tocar)=" + obligacionAntes);
    }
}
