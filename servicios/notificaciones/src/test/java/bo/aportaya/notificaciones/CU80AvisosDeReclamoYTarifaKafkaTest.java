package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.dominio.puertos.DeQuienEsElReclamo;
import bo.aportaya.notificaciones.dominio.puertos.DuenoNoDisponible;
import bo.aportaya.notificaciones.dominio.puertos.PersonasALasQueLesRige;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.TestPropertySource;

/**
 * De punta a punta con Kafka real y el rol {@code svc_notificaciones}: los tres hechos de un reclamo y un precio nuevo,
 * publicados con el servicio apagado. Las lecturas a {@code cumplimiento} y a {@code nucleo-financiero} son DOBLES declarados
 * (regla 65) que fallan una vez: el reclamo se reintenta y la lista de personas se corta entre la primera y la segunda pagina.
 */
@TestPropertySource(
        properties = {
            "spring.application.name=notificaciones-reclamo-y-tarifa",
            "aportaya.notificaciones.consultas.habilitado=true",
            "aportaya.notificaciones.consultas.cuenta-servicio.telefono=+59100000000",
            "aportaya.notificaciones.consultas.cuenta-servicio.clave=clave-sintetica-de-prueba",
            "aportaya.notificaciones.consultas.cuenta-servicio.factor-totp-semilla=JBSWY3DPEHPK3PXP",
            "aportaya.notificaciones.aviso-de-tarifario.habilitado=true"
        })
@Import(CU80AvisosDeReclamoYTarifaKafkaTest.Dobles.class)
class CU80AvisosDeReclamoYTarifaKafkaTest extends BaseDeAvisosPorKafka {

    private static final UUID TARIFARIO = UUID.randomUUID();
    private static final UUID RESPONDIDO = UUID.randomUUID();
    private static final UUID PRORROGADO = UUID.randomUUID();
    private static final UUID INSTANCIA = UUID.randomUUID();
    private static final AtomicInteger PREGUNTAS = new AtomicInteger();
    private static final AtomicInteger SEGUNDAS_PAGINAS = new AtomicInteger();

    private static UUID reclamante;
    private static UUID primera;
    private static UUID segunda;

    @TestConfiguration
    static class Dobles {
        @Bean
        @Primary
        DeQuienEsElReclamo reclamoDeEnsayo() {
            return (agregado, esInstancia, correlacion) -> {
                if (PREGUNTAS.getAndIncrement() == 0) {
                    throw new DuenoNoDisponible("cumplimiento", "caido a proposito");
                }
                return new DeQuienEsElReclamo.Reclamante(reclamante, "REC-SINTETICO-1");
            };
        }

        @Bean
        @Primary
        PersonasALasQueLesRige personasDeEnsayo() {
            return (tarifario, desde, limite, correlacion) -> {
                if (desde == null) {
                    return new PersonasALasQueLesRige.Pagina(List.of(primera), "sigue");
                }
                if (SEGUNDAS_PAGINAS.getAndIncrement() == 0) {
                    throw new DuenoNoDisponible("nucleo-financiero", "caido a proposito");
                }
                return new PersonasALasQueLesRige.Pagina(List.of(segunda), null);
            };
        }
    }

    @BeforeAll
    static void publicadosConElServicioApagado() throws Exception {
        reclamante = usuario();
        primera = usuario();
        segunda = usuario();
        publicar("cumplimiento.reclamo_respondido", RESPONDIDO, "{\"resultado\":\"PARCIAL\"}");
        publicar("cumplimiento.reclamo_prorrogado", PRORROGADO, "{\"prorrogaHasta\":\"2027-01-20T23:59:59-04:00\"}");
        publicar("cumplimiento.instancia_resuelta", INSTANCIA, "{\"montoResarcido\":\"0\"}");
        // El mismo hecho otra vez: un solo aviso.
        publicar("cumplimiento.reclamo_respondido", RESPONDIDO, "{\"resultado\":\"PARCIAL\"}");
        publicar(
                "tarifas.tarifario_en_preaviso",
                UUID.randomUUID(),
                "{\"tarifarioId\":\"%s\",\"entraEnVigencia\":\"2027-01-29T14:00:00Z\",\"diasPreaviso\":\"30\"}"
                        .formatted(TARIFARIO));
    }

    private static int enBandeja(UUID persona) {
        return contar("SELECT count(*)::int FROM notificaciones.bandeja_entrada WHERE usuario_id = ?", persona);
    }

    private static int constancias() {
        return contar(
                """
                SELECT count(*)::int FROM notificaciones.evento_dominio
                 WHERE agregado_id = ? AND tipo = 'notificaciones.aviso_de_tarifario_guardado'
                """,
                TARIFARIO);
    }

    @Test
    @DisplayName(
            "rls: Dados los hechos publicados con el servicio apagado · Cuando se enciende y los dueños fallan una vez ·"
                    + " Entonces cada persona tiene cada aviso una sola vez y la constancia del preaviso sale una vez")
    void avisaUnaVezAunqueSeCorte() {
        esperarHasta("los tres avisos del reclamo", () -> enBandeja(reclamante), 3);
        esperarHasta("la constancia del preaviso", CU80AvisosDeReclamoYTarifaKafkaTest::constancias, 1);
        esperarHasta(
                "el repetido consumido",
                () -> contar(
                        "SELECT count(*)::int FROM notificaciones.evento_consumido WHERE id_evento = ?", RESPONDIDO),
                1);

        assertThat(enBandeja(primera)).isEqualTo(1);
        assertThat(enBandeja(segunda)).isEqualTo(1);
        assertThat(enBandeja(reclamante)).isEqualTo(3);
        assertThat(SEGUNDAS_PAGINAS.get()).isGreaterThan(1);
    }

    private static void publicar(String tipo, UUID evento, String cuerpo) throws Exception {
        var registro = new ProducerRecord<>("aportaya." + tipo, evento.toString(), cuerpo);
        for (var cabecera : Map.of(
                        "event_id", evento.toString(),
                        "correlation_id", UUID.randomUUID().toString(),
                        "trace_id", UUID.randomUUID().toString(),
                        "occurred_at", Instant.now().toString())
                .entrySet()) {
            registro.headers().add(cabecera.getKey(), cabecera.getValue().getBytes(StandardCharsets.UTF_8));
        }
        try (var productor = new KafkaProducer<String, String>(
                Map.of("bootstrap.servers", BaseDePrueba.kafka().getBootstrapServers()),
                new StringSerializer(),
                new StringSerializer())) {
            productor.send(registro).get(30, TimeUnit.SECONDS);
        }
    }
}
