package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Pata;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * B-47 · contra-asiento del reverso ante duplicados: reintento, doble autorizacion concurrente, R-AUD-15 y sin asiento original. Ayudantes en {@link BaseDeContraAsiento}.
 */
class CU14ContraAsientoDuplicadoTest extends BaseDeContraAsiento {

    @Test
    @DisplayName(
            "Dado un reverso ya ejecutado · Cuando se autoriza otra vez o se pide de nuevo · Entonces se rechaza y el mayor sigue con un solo contra-asiento")
    void reversaDuplicadaNoDuplicaElAsiento() {
        Aplicado ap = aporteAplicado("200.00");
        String clave = "b47-dup-" + UUID.randomUUID();
        ContextoSesion solicita = operador(fixtura.usuario());
        UUID solicitud = solicitar(ap.transaccion(), clave, solicita);
        UUID autoriza = fixtura.usuario();
        var primera = autorizar(solicitud, autoriza);

        // La misma clave devuelve la misma solicitud (ya ejecutada), sin efecto nuevo.
        assertThat(solicitar(ap.transaccion(), clave, solicita)).isEqualTo(solicitud);
        // Autorizar otra vez: AP-CU14-05, nada nuevo.
        assertThatThrownBy(() -> autorizar(solicitud, autoriza))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU14-05"));
        // Otra solicitud para la misma transaccion: AP-CU14-01 (R-BIL-15).
        assertThatThrownBy(() -> solicitar(ap.transaccion(), "b47-otra-" + UUID.randomUUID(), solicita))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU14-01"));

        assertThat(contraAsientosDe(ap.asiento())).hasSize(1);
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.transaccion_billetera WHERE tipo = 'REVERSO' AND origen_id = ?",
                        ap.transaccion()))
                .isEqualTo(1);
        assertThat(primera.transaccionReversoId()).isNotNull();
    }

    @Test
    @DisplayName(
            "Dadas dos personas que autorizan el mismo reverso a la vez · Cuando las dos autorizaciones llegan juntas · Entonces una lo ejecuta, la otra se rechaza y queda un solo contra-asiento")
    void dobleAutorizacionConcurrente() throws Exception {
        Aplicado ap = aporteAplicado("300.00");
        UUID solicitud = solicitar(ap.transaccion(), "b47-conc-" + UUID.randomUUID(), operador(fixtura.usuario()));
        UUID a = fixtura.usuario();
        UUID b = fixtura.usuario();
        CountDownLatch largada = new CountDownLatch(1);
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        try {
            List<Future<String>> resultados = new ArrayList<>();
            for (UUID quien : List.of(a, b)) {
                resultados.add(hilos.submit(() -> {
                    largada.await();
                    try {
                        autorizar(solicitud, quien);
                        return "OK";
                    } catch (ErrorDeNegocio e) {
                        return e.codigo().valor();
                    }
                }));
            }
            largada.countDown();
            List<String> salidas = new ArrayList<>();
            for (Future<String> f : resultados) {
                salidas.add(f.get());
            }
            assertThat(salidas).containsExactlyInAnyOrder("OK", "AP-CU14-05");
        } finally {
            hilos.shutdownNow();
        }
        assertThat(contraAsientosDe(ap.asiento())).hasSize(1);
    }

    @Test
    @DisplayName(
            "rechaza por R-AUD-15: un segundo contra-asiento del mismo asiento lo rechaza la base, aunque no pase por CU-14")
    void rechazaRAUD15() {
        Aplicado ap = aporteAplicado("100.00");
        autorizar(
                solicitar(ap.transaccion(), "b47-raud15-" + UUID.randomUUID(), operador(fixtura.usuario())),
                fixtura.usuario());
        // Un INSERT directo de otro inverso del mismo original: la unicidad vive en la base (regla 91.2.4), no en un
        // if.
        assertThat(rechazaLaBase(
                        """
                        INSERT INTO nucleo_financiero.asiento_contable
                            (id, fecha, glosa, origen_tipo, origen_id, estado, asiento_reversa_id)
                        VALUES (gen_random_uuid(), now(), 'segundo inverso', 'PAGO', '%s', 'REVERSADO', '%s')
                        """
                                .formatted(ap.transaccion(), ap.asiento())))
                .contains("uq_asiento_contable_reversa_unica");
        assertThat(contraAsientosDe(ap.asiento())).hasSize(1);
    }

    @Test
    @DisplayName(
            "Dada una transferencia entre billeteras sin asiento en el mayor · Cuando se reversa · Entonces el espejo se escribe y no se inventa ningún asiento")
    void sinAsientoOriginalNoInventaUno() {
        fixtura.tipoDeCambioDeHoy();
        fixtura.limite("TRANSFERENCIA", "ESTANDAR", "MES", new BigDecimal("100000.00"), null);
        UUID paga = fixtura.usuario();
        UUID origen = fixtura.billetera(paga, "ESTANDAR", new BigDecimal("500.00"));
        UUID destino = fixtura.billetera(fixtura.usuario(), "ESTANDAR", BigDecimal.ZERO);
        var monto = Dinero.de("80.00", Moneda.BOB);
        // Es de antes de que la transferencia tuviera asiento (R-CTB-12).
        UUID original = AntesDeLaRegla.hacer(
                dslFixtura,
                () -> transaccion.execute(x -> new LibroDeBilletera()
                        .registrar(
                                dsl,
                                "TRANSFERENCIA_P2P",
                                "TRANSFERENCIA_P2P",
                                UUID.randomUUID(),
                                "APP",
                                monto,
                                "b47-p2p-" + UUID.randomUUID(),
                                Optional.of(paga),
                                List.of(Pata.debito(origen, monto, "cobro"), Pata.credito(destino, monto, "cobro")),
                                OffsetDateTime.now(ZoneOffset.UTC))));
        long asientosAntes = contar("SELECT count(*) FROM nucleo_financiero.asiento_contable");

        var salida = autorizar(
                solicitar(original, "b47-p2p-rev-" + UUID.randomUUID(), operador(fixtura.usuario())),
                fixtura.usuario());

        assertThat(salida.transaccionReversoId()).isNotNull();
        assertThat(dsl.fetchOne(
                                "SELECT asiento_contable_id FROM nucleo_financiero.transaccion_billetera WHERE id = ?",
                                salida.transaccionReversoId())
                        .get(0))
                .isNull();
        assertThat((long) contar("SELECT count(*) FROM nucleo_financiero.asiento_contable"))
                .isEqualTo(asientosAntes);
        assertThat(saldoDelLibro(origen)).isEqualByComparingTo("500.00");
    }
}
