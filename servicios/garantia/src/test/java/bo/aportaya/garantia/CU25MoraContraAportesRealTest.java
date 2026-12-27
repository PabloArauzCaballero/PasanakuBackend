package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente;
import bo.aportaya.garantia.aplicacion.ExpedientePorCuotaEnMora;
import bo.aportaya.garantia.consumo.ConsumidorDeCuotasEnMoraKafka;
import bo.aportaya.garantia.dominio.puertos.ObligacionesEnMora;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * CU-25 (regla 98.8) · la apertura automatica con {@code aportes} REAL al lado: su jar pasa la cuota a mora con su propio
 * trabajo y deja el aviso en su outbox; esta prueba le entrega esa fila al consumidor de {@code garantia}, que le pregunta a
 * aportes por HTTP con el adaptador de siempre. Lo que se cambia entre el aviso y la pregunta se cambia en la fila de la cuota.
 *
 * <p>Dobles: la identidad (el token lo firma la prueba) y el titular, que ya se prueba en {@link CU25TitularContraGruposRealTest}.
 * No cubre Kafka: el transporte lo hace la prueba.
 */
class CU25MoraContraAportesRealTest extends BaseDeGarantia {

    private record Caso(UUID usuario, FixturaDeGarantia.Escenario escenario) {
        UUID cuota() {
            return escenario.obligacionId();
        }
    }

    @BeforeAll
    static void levantar() throws Exception {
        AportesReal.levantar();
    }

    @AfterAll
    static void apagarTodo() throws Exception {
        AportesReal.apagarTodo();
    }

    @AfterEach
    void limpiar() throws Exception {
        if (!AportesReal.vivo()) {
            AportesReal.arrancar();
        }
        fixtura.limpiar();
    }

    /** Una cuota pendiente cuya gracia termino hace {@code dias}; negativo o cero si todavia corre. */
    private Caso cuotaCuyaGraciaTerminoHace(int dias) {
        UUID usuario = fixtura.usuario();
        var c = new Caso(usuario, fixtura.escenario(usuario));
        dslFixtura.execute(
                """
                UPDATE aportes.obligacion_aporte
                   SET estado = 'PENDIENTE', dias_mora = 0, fecha_vencimiento = ?, fecha_fin_gracia = ?
                 WHERE id = ?
                """,
                Reloj.delSistema().hoy().minusDays(dias + 3L),
                Reloj.delSistema().hoy().minusDays(dias),
                c.cuota());
        return c;
    }

    private static Optional<ConsumerRecord<String, String>> aviso(UUID cuota) {
        return dslFixtura
                .fetchOptional(
                        """
                        SELECT id, payload::text AS cuerpo, correlation_id, ocurrido_en FROM aportes.evento_dominio
                         WHERE tipo = 'aportes.cuota_en_mora' AND agregado_id = ?
                        """,
                        cuota)
                .map(f -> {
                    var r = new ConsumerRecord<>(
                            "aportaya.aportes.cuota_en_mora", 0, 0L, cuota.toString(), f.get("cuerpo", String.class));
                    cabecera(r, "event_id", f.get("id", UUID.class).toString());
                    cabecera(
                            r,
                            "correlation_id",
                            f.get("correlation_id", UUID.class).toString());
                    cabecera(
                            r,
                            "occurred_at",
                            f.get("ocurrido_en", OffsetDateTime.class).toString());
                    return r;
                });
    }

    private static void cabecera(ConsumerRecord<String, String> r, String nombre, String valor) {
        r.headers().add(nombre, valor.getBytes(StandardCharsets.UTF_8));
    }

    private static ConsumerRecord<String, String> esperarAviso(UUID cuota) throws InterruptedException {
        long limite = System.nanoTime() + Duration.ofSeconds(90).toNanos();
        while (System.nanoTime() < limite) {
            var a = aviso(cuota);
            if (a.isPresent()) {
                return a.get();
            }
            TimeUnit.MILLISECONDS.sleep(250);
        }
        throw new AssertionError("aportes no aviso la mora de la cuota " + cuota);
    }

    private void llega(ConsumerRecord<String, String> aviso, Caso c, ObligacionesEnMora aportes) {
        var apertura = new AperturaAutomaticaDelExpediente(
                new Datos(dsl),
                expedienteCU,
                new ExpedienteRepositorio(),
                new bo.aportaya.garantia.infraestructura.AvisosDeMoraRepositorio(),
                Reloj.delSistema());
        var proceso =
                new ExpedientePorCuotaEnMora(p -> Optional.of(c.usuario()), aportes, apertura, Reloj.delSistema());
        transaccion.executeWithoutResult(t -> {
            dsl.execute("SET LOCAL ROLE svc_garantia");
            new ConsumidorDeCuotasEnMoraKafka(proceso).alRecibir(aviso);
        });
    }

    private static String espera(UUID cuota) {
        return (String)
                dslFixtura.fetchValue("SELECT espera FROM garantia.aviso_de_mora WHERE obligacion_id = ?", cuota);
    }

    private int expedientes(UUID cuota) {
        return contar("SELECT count(*)::int FROM garantia.registro_incumplimiento WHERE obligacion_id = ?", cuota);
    }

    @Test
    @DisplayName("cuadre: a quien debe y se le pasó la gracia se le abre un expediente, con el saldo y los días reales")
    void quienDebeTieneExpediente() throws Exception {
        var c = cuotaCuyaGraciaTerminoHace(4);
        var aviso = esperarAviso(c.cuota());

        llega(aviso, c, AportesReal.adaptador());
        llega(aviso, c, AportesReal.adaptador());

        assertThat(expedientes(c.cuota())).as("un aviso repetido no abre otro").isEqualTo(1);
        var fila = dslFixtura.fetchOne(
                "SELECT monto_involucrado::text AS monto, dias_mora_al_detectar AS dias FROM garantia.registro_incumplimiento WHERE obligacion_id = ?",
                c.cuota());
        assertThat(fila.get("monto", String.class)).isEqualTo("500.00");
        assertThat(fila.get("dias", Integer.class)).isEqualTo(4);
    }

    @Test
    @DisplayName("rechaza avisar mientras la gracia corre: aportes no publica nada el último día")
    void enGraciaNoHayAviso() throws Exception {
        var enGracia = cuotaCuyaGraciaTerminoHace(0);
        // El trabajo ya paso por las dos: la vencida tiene su aviso y la otra no.
        esperarAviso(cuotaCuyaGraciaTerminoHace(1).cuota());

        assertThat(aviso(enGracia.cuota())).isEmpty();
        assertThat(expedientes(enGracia.cuota())).isZero();
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "pago | PAGADO | 500.00",
                "se retiro del grupo y su cuota quedo anulada | ANULADO | 0.00",
                "la exoneraron | EXONERADO | 0.00"
            })
    @DisplayName("rechaza abrir si entre el aviso y la pregunta la cuota dejó de deberse")
    void yaNoSeDebe(String caso, String estado, java.math.BigDecimal pagado) throws Exception {
        var c = cuotaCuyaGraciaTerminoHace(2);
        var aviso = esperarAviso(c.cuota());
        dslFixtura.execute(
                "UPDATE aportes.obligacion_aporte SET estado = ?, monto_pagado = ? WHERE id = ?",
                estado,
                pagado,
                c.cuota());

        llega(aviso, c, AportesReal.adaptador());

        assertThat(expedientes(c.cuota())).as(caso).isZero();
    }

    @ParameterizedTest(name = "el pago termina {0}: {1} expedientes")
    @CsvSource({"RECHAZADO, 1", "ACREDITADO, 0"})
    @DisplayName("rechaza abrir mientras un pago se está confirmando: se reintenta, y abre solo si el pago falló")
    void unPagoEnProceso(String fin, int abiertos) throws Exception {
        var c = cuotaCuyaGraciaTerminoHace(2);
        var aviso = esperarAviso(c.cuota());
        UUID pago = (UUID) dslFixtura.fetchValue(
                """
                INSERT INTO aportes.pago (obligacion_id, monto, moneda, canal, estado, fecha_hora_pago, referencia_proveedor,
                                          clave_idempotencia)
                VALUES (?, 500.00, 'BOB', 'BILLETERA_MOVIL', 'EN_PROCESO', now(), 'ref-' || gen_random_uuid(),
                        gen_random_uuid()::text)
                RETURNING id
                """,
                c.cuota());
        llega(aviso, c, AportesReal.adaptador());
        assertThat(espera(c.cuota())).isEqualTo("PAGO_EN_CURSO");
        assertThat(expedientes(c.cuota())).isZero();

        dslFixtura.execute(
                """
                INSERT INTO aportes.historial_estado_pago (id, pago_id, estado_anterior, estado_nuevo, motivo, fecha_hora)
                VALUES (gen_random_uuid(), ?, 'EN_PROCESO', ?, 'prueba', now())
                """,
                pago,
                fin);
        if ("ACREDITADO".equals(fin)) {
            dslFixtura.execute(
                    "UPDATE aportes.obligacion_aporte SET estado = 'PAGADO', monto_pagado = 500.00 WHERE id = ?",
                    c.cuota());
        }
        llega(aviso, c, AportesReal.adaptador());
        assertThat(expedientes(c.cuota())).isEqualTo(abiertos);
    }

    @Test
    @DisplayName("rechaza abrir si la cuota se reprogramó y su gracia corre de nuevo")
    void seReprogramo() throws Exception {
        var c = cuotaCuyaGraciaTerminoHace(2);
        var aviso = esperarAviso(c.cuota());
        dslFixtura.execute(
                "UPDATE aportes.obligacion_aporte SET fecha_vencimiento = current_date + 5, fecha_fin_gracia = current_date + 8 WHERE id = ?",
                c.cuota());

        llega(aviso, c, AportesReal.adaptador());
        assertThat(espera(c.cuota())).isEqualTo("GRACIA");
        assertThat(expedientes(c.cuota())).isZero();
    }

    @Test
    @DisplayName("reintento: con aportes caído no se abre nada; cuando vuelve, se abre uno solo")
    void aportesCaido() throws Exception {
        var c = cuotaCuyaGraciaTerminoHace(2);
        var aviso = esperarAviso(c.cuota());

        AportesReal.parar();
        llega(aviso, c, AportesReal.adaptador());
        assertThat(espera(c.cuota())).isEqualTo("SIN_RESPUESTA");
        assertThat(expedientes(c.cuota())).isZero();

        AportesReal.arrancar();
        llega(aviso, c, AportesReal.adaptador());
        assertThat(expedientes(c.cuota())).isEqualTo(1);
    }
}
