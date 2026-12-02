package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.CU21AbrirCuotaDelPeriodo;
import bo.aportaya.aportes.consumo.RelecturaDePeriodosAbiertosKafka;
import bo.aportaya.aportes.trabajos.ReconciliacionDePeriodosAbiertos;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R8-13 · la reconciliacion de periodos abiertos contra PostgreSQL real, con el rol de produccion
 * ({@code SET LOCAL ROLE svc_aportes}) y el MISMO caso de uso del listener. La relectura del topico es un DOBLE declarado
 * que devuelve los mensajes tal cual los dejaria Kafka (cuerpo JSON del pacto y cabeceras); el broker real se ejercita en
 * el stack. Datos sinteticos.
 */
class CU21ReconciliacionDePeriodosTest extends BaseDeCalendario {

    private static final LocalDate LIMITE = LocalDate.of(2026, 7, 13);
    private static final LocalDate GRACIA = LocalDate.of(2026, 7, 16);

    /** El caso de uso real, cada evento en su transaccion y con el rol del servicio, como lo corre Spring. */
    private CU21AbrirCuotaDelPeriodo abridor() {
        return new CU21AbrirCuotaDelPeriodo(new Datos(dsl), consumidos, generador()) {
            @Override
            public Salida procesar(PeriodoAbierto e) {
                return transaccion.execute(t -> {
                    dsl.execute("SET LOCAL ROLE svc_aportes");
                    return super.procesar(e);
                });
            }
        };
    }

    /** El doble de la relectura: devuelve exactamente estos mensajes. */
    private static RelecturaDePeriodosAbiertosKafka topico(List<ConsumerRecord<String, String>> mensajes) {
        return new RelecturaDePeriodosAbiertosKafka(() -> null) {
            @Override
            public List<ConsumerRecord<String, String>> desdeElPrincipio(Duration plazo) {
                return mensajes;
            }
        };
    }

    private ReconciliacionDePeriodosAbiertos reconciliacion(List<ConsumerRecord<String, String>> mensajes) {
        return new ReconciliacionDePeriodosAbiertos(
                topico(mensajes), abridor(), Reloj.delSistema(), new SimpleMeterRegistry(), Duration.ofSeconds(30));
    }

    /** Un grupos.periodo_abierto como lo publica grupos (pacto v1), para el periodo 2 de la fixtura. */
    private static ConsumerRecord<String, String> mensaje(
            UUID eventoId, FixturaDeAportes.PeriodoDePrueba p, String estado, long offset) {
        StringBuilder cupos = new StringBuilder();
        for (var c : p.cupos()) {
            if (!cupos.isEmpty()) cupos.append(',');
            cupos.append(
                    "{\"cupoId\":\"%s\",\"participanteId\":\"%s\",\"montoEsperado\":{\"monto\":\"500.00\",\"moneda\":\"BOB\"}}"
                            .formatted(c.cupoId(), c.participanteId()));
        }
        String cuerpo =
                ("{\"periodoId\":\"%s\",\"grupoId\":\"%s\",\"numero\":2,\"estado\":\"%s\",\"fechaLimitePago\":\"%s\","
                                + "\"fechaFinGracia\":\"%s\",\"fechaEntregaPrevista\":\"%s\",\"abiertoEn\":\"2026-07-01T04:05:00Z\",\"cupos\":[%s]}")
                        .formatted(p.periodoId(), p.grupoId(), estado, LIMITE, GRACIA, GRACIA.plusDays(1), cupos);
        var r = new ConsumerRecord<>(
                "aportaya.grupos.periodo_abierto", 0, offset, p.periodoId().toString(), cuerpo);
        r.headers().add("event_id", eventoId.toString().getBytes(StandardCharsets.UTF_8));
        r.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        return r;
    }

    private int cuotas(UUID periodoId) {
        return contar(
                "SELECT count(*)::int FROM aportes.obligacion_aporte WHERE periodo_id = ? AND tipo = 'APORTE_PERIODICO'",
                periodoId);
    }

    @Test
    @DisplayName("Dado un período abierto cuyo aviso de apertura aportes no llegó a procesar · Cuando corre la "
            + "reconciliación de períodos abiertos · Entonces nacen las obligaciones del período, una por cupo · Y "
            + "una nueva vuelta no crea ninguna más")
    void recuperaElPeriodoSinCuotas() {
        fixtura.feriado(LocalDate.of(2026, 7, 4), "Feriado sintetico de prueba");
        var p = fixtura.periodoAbierto(3, LIMITE, GRACIA);
        var mensajes = List.of(mensaje(UUID.randomUUID(), p, "ABIERTO", 0));

        var primera = reconciliacion(mensajes).reconciliar();
        var segunda = reconciliacion(mensajes).reconciliar();

        assertThat(primera).isEqualTo(new ReconciliacionDePeriodosAbiertos.Vuelta(1, 1, 3, 0));
        assertThat(segunda).isEqualTo(new ReconciliacionDePeriodosAbiertos.Vuelta(1, 0, 0, 0));
        assertThat(cuotas(p.periodoId())).isEqualTo(3);
        assertThat(eventosDeGeneracion(p.periodoId())).isEqualTo(1);
    }

    @Test
    @DisplayName("Dado un aviso de apertura que aportes ya procesó · Cuando corre la reconciliación de períodos "
            + "abiertos · Entonces no se crea ninguna obligación ni se repite el aviso de generación")
    void noTocaLoYaProcesado() {
        fixtura.feriado(LocalDate.of(2026, 7, 4), "Feriado sintetico de prueba");
        var p = fixtura.periodoAbierto(2, LIMITE, GRACIA);
        UUID evento = UUID.randomUUID();
        var mensajes = List.of(mensaje(evento, p, "ABIERTO", 0));
        abridor().procesar(bo.aportaya.aportes.consumo.ConsumidorDePeriodoAbiertoKafka.leer(mensajes.getFirst()));

        var vuelta = reconciliacion(mensajes).reconciliar();

        assertThat(vuelta).isEqualTo(new ReconciliacionDePeriodosAbiertos.Vuelta(1, 0, 0, 0));
        assertThat(cuotas(p.periodoId())).isEqualTo(2);
        assertThat(eventosDeGeneracion(p.periodoId())).isEqualTo(1);
    }

    @Test
    @DisplayName("Dado un aviso de apertura que no cierra junto a otro válido sin procesar · Cuando corre la "
            + "reconciliación de períodos abiertos · Entonces el que no cierra no crea obligaciones y queda para "
            + "la próxima vuelta · Y el válido igual genera las suyas")
    void unAvisoQueNoCierraNoFrenaALosDemas() {
        fixtura.feriado(LocalDate.of(2026, 7, 4), "Feriado sintetico de prueba");
        var malo = fixtura.periodoAbierto(2, LIMITE, GRACIA);
        var bueno = fixtura.periodoAbierto(2, LIMITE, GRACIA);
        List<ConsumerRecord<String, String>> mensajes = new ArrayList<>();
        mensajes.add(mensaje(UUID.randomUUID(), malo, "PROGRAMADO", 0));
        mensajes.add(mensaje(UUID.randomUUID(), bueno, "ABIERTO", 1));

        var vuelta = reconciliacion(mensajes).reconciliar();

        assertThat(vuelta).isEqualTo(new ReconciliacionDePeriodosAbiertos.Vuelta(2, 1, 2, 1));
        assertThat(cuotas(malo.periodoId())).isZero();
        assertThat(cuotas(bueno.periodoId())).isEqualTo(2);
    }
}
