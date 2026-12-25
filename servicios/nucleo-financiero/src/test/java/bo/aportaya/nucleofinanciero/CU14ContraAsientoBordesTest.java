package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.CU24RegistrarAsiento.EntradaAsiento;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAportes.Resultado;
import bo.aportaya.nucleofinanciero.dominio.OrigenAsiento;
import bo.aportaya.nucleofinanciero.dominio.Partida;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Pata;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Vinculos;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Record;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * B-47 · contra-asiento del reverso en los bordes: dolares, restitucion y reverso de un reverso. Ayudantes en {@link BaseDeContraAsiento}.
 */
class CU14ContraAsientoBordesTest extends BaseDeContraAsiento {

    @Test
    @DisplayName(
            "Dado un aporte en dólares con su asiento · Cuando se reversa · Entonces el contra-asiento y el evento van en USD")
    void reversaEnDolares() throws Exception {
        String sufijo = UUID.randomUUID().toString().substring(0, 6);
        contable.cuentaDeMovimiento("SU.USD." + sufijo, "PASIVO", "ACREEDORA", "USD");
        contable.cuentaDeMovimiento("SG.USD." + sufijo, "PASIVO", "ACREEDORA", "USD");
        var consumoUsd = armar(
                libroReal,
                java.util.Map.of("SALDO_USUARIOS.USD", "SU.USD." + sufijo, "SALDO_GRUPOS.USD", "SG.USD." + sufijo));
        UUID usuario = fixtura.usuario();
        UUID billeteraUsd =
                new FixturaDeSistema(dslFixtura, fixtura).billeteraEn(usuario, "USD", new BigDecimal("90.00"));
        UUID obligacion = obligaciones.obligacionDeAporte(usuario);
        UUID grupo = (UUID) dsl.fetchOne("SELECT grupo_id FROM aportes.obligacion_aporte WHERE id = ?", obligacion)
                .get(0);
        Aporte a = new Aporte(usuario, obligacion, grupo, billeteraUsd, billeteraDelGrupo(grupo, "USD", false));
        var aplicado = transaccion.execute(t -> consumoUsd.procesar(cobrado(a, "40.00", "USD", "BILLETERA_MOVIL")));
        assertThat(aplicado.resultado()).isEqualTo(Resultado.APLICADO);
        UUID asiento = aplicado.asientoId().orElseThrow();

        var salida = autorizar(
                solicitar(
                        aplicado.transaccionId().orElseThrow(),
                        "b47-usd-" + UUID.randomUUID(),
                        operador(fixtura.usuario())),
                fixtura.usuario());

        UUID contra = contraAsientosDe(asiento).get(0);
        assertThat(lineasDe(contra)).allSatisfy(l -> assertThat(l).endsWith("|USD"));
        assertThat(lineasDe(contra))
                .containsExactlyInAnyOrder(
                        "SG.USD." + sufijo + "|40.00|0.00|USD", "SU.USD." + sufijo + "|0.00|40.00|USD");
        var evento = new com.fasterxml.jackson.databind.ObjectMapper().readTree((String) dsl.fetchOne(
                        """
                                SELECT payload::text FROM nucleo_financiero.evento_dominio
                                 WHERE tipo = 'nucleo_financiero.transaccion_reversada' AND payload->>'transaccionReversoId' = ?
                                """,
                        salida.transaccionReversoId().toString())
                .get(0));
        assertThat(evento.path("moneda").asText()).isEqualTo("USD");
        assertThat(evento.path("monto").asText()).isEqualTo("40.00");
        Record c = cuadre(aplicado.transaccionId().orElseThrow(), salida.transaccionReversoId());
        assertThat(c.get("cuentas_del_mayor_sin_volver_a_cero", Long.class)).isZero();
        assertThat(c.get("billeteras_sin_volver_a_cero", Long.class)).isZero();
    }

    @Test
    @DisplayName(
            "Dado un aporte cuyo grupo ya gastó el dinero · Cuando se reversa · Entonces se genera la restitución y ni la billetera ni el mayor se mueven")
    void restitucionConAsientoNoMueveNada() {
        Aplicado ap = aporteAplicado("400.00");
        // El grupo gasta lo cobrado: el espejo lo dejaria en negativo (AP-CU14-03).
        sacarDelGrupo(ap.aporte().billeteraDelGrupo(), new BigDecimal("400.00"));
        long asientos = contar("SELECT count(*) FROM nucleo_financiero.asiento_contable");

        var salida = autorizar(
                solicitar(ap.transaccion(), "b47-restit-" + UUID.randomUUID(), operador(fixtura.usuario())),
                fixtura.usuario());

        assertThat(salida.generaObligacionDeRestitucion()).isTrue();
        assertThat(salida.transaccionReversoId()).isNull();
        // Ni espejo ni contra-asiento: billetera y mayor siguen diciendo lo mismo, y la deuda va por el evento.
        assertThat(contraAsientosDe(ap.asiento())).isEmpty();
        assertThat((long) contar("SELECT count(*) FROM nucleo_financiero.asiento_contable"))
                .isEqualTo(asientos);
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.transaccion_billetera WHERE tipo = 'REVERSO' AND origen_id = ?",
                        ap.transaccion()))
                .isZero();
        assertThat(saldoDelLibro(ap.aporte().billeteraDelGrupo())).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName(
            "Dado un reverso ya ejecutado que no es de una cuota · Cuando se reversa el reverso · Entonces el mayor y la billetera vuelven al efecto de la operación original")
    void reversoDeUnReverso() {
        Aplicado ap = ajusteAplicado("150.00");
        var primero = autorizar(
                solicitar(ap.transaccion(), "b47-rr1-" + UUID.randomUUID(), operador(fixtura.usuario())),
                fixtura.usuario());
        UUID contra1 = contraAsientosDe(ap.asiento()).get(0);

        var segundo = autorizar(
                solicitar(primero.transaccionReversoId(), "b47-rr2-" + UUID.randomUUID(), operador(fixtura.usuario())),
                fixtura.usuario());

        // El reverso del reverso tiene su propio contra-asiento: el inverso del primer contra-asiento.
        List<UUID> contra2 = contraAsientosDe(contra1);
        assertThat(contra2).hasSize(1);
        assertThat(lineasDe(contra2.get(0))).containsExactlyElementsOf(lineasDe(ap.asiento()));
        assertThat((UUID) dsl.fetchOne(
                                "SELECT asiento_contable_id FROM nucleo_financiero.transaccion_billetera WHERE id = ?",
                                segundo.transaccionReversoId())
                        .get(0))
                .isEqualTo(contra2.get(0));
        // Neto de las tres: el efecto del aporte original, en billetera y en el mayor.
        assertThat(saldoDelLibro(ap.aporte().billetera())).isEqualByComparingTo("850.00");
        assertThat(saldoDelLibro(ap.aporte().billeteraDelGrupo())).isEqualByComparingTo("150.00");
        Record c = cuadre(ap.transaccion(), primero.transaccionReversoId(), segundo.transaccionReversoId());
        assertThat(c.get("mayor_debe", BigDecimal.class))
                .isEqualByComparingTo(c.get("billetera_movida", BigDecimal.class));
    }

    /** Un ajuste entre las dos billeteras de {@code aporteAplicado}, con su asiento: un movimiento sin cuota detras. */
    private Aplicado ajusteAplicado(String monto) {
        Aplicado cuota = aporteAplicado("1.00");
        autorizar(
                solicitar(cuota.transaccion(), "b47-rr0-" + UUID.randomUUID(), operador(fixtura.usuario())),
                fixtura.usuario());
        var codigos = lineasDe(cuota.asiento()).stream()
                .collect(java.util.stream.Collectors.toMap(
                        l -> l.split("\\|")[1].equals("0.00") ? "haber" : "debe", l -> l.split("\\|")[0]));
        var bob = bo.aportaya.plataforma.dominio.Moneda.BOB;
        var importe = bo.aportaya.plataforma.dominio.Dinero.de(monto, bob);
        UUID id = UUID.randomUUID();
        var ctx = operador(fixtura.usuario());
        return transaccion.execute(t -> new bo.aportaya.plataforma.datos.Datos(dsl).conContexto(ctx, d -> {
            var asiento = mayorCU()
                    .ejecutar(
                            d,
                            new EntradaAsiento(
                                    OrigenAsiento.AJUSTE,
                                    id,
                                    List.of(
                                            new Partida(codigos.get("debe"), importe.monto(), BigDecimal.ZERO, bob),
                                            new Partida(codigos.get("haber"), BigDecimal.ZERO, importe.monto(), bob)),
                                    "Ajuste sintetico",
                                    Optional.empty()),
                            ctx)
                    .asientoId();
            libroReal.registrarVinculada(
                    d,
                    id,
                    "AJUSTE_OPERATIVO",
                    "AJUSTE",
                    UUID.randomUUID(),
                    "API",
                    importe,
                    "ajuste:" + id,
                    Optional.empty(),
                    List.of(
                            Pata.debito(cuota.aporte().billetera(), importe, "Ajuste"),
                            Pata.credito(cuota.aporte().billeteraDelGrupo(), importe, "Ajuste")),
                    new Vinculos(Optional.empty(), Optional.of(asiento)),
                    java.time.OffsetDateTime.now());
            return new Aplicado(cuota.aporte(), id, asiento);
        }));
    }
}
