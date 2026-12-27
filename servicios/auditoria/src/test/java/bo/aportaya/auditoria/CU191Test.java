package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import bo.aportaya.auditoria.aplicacion.CU191AtenderColasMuertas;
import bo.aportaya.auditoria.infraestructura.BitacoraRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.LectorDeColasMuertas;
import bo.aportaya.plataforma.mensajeria.ReprocesoDeColaMuerta;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;

/** CU-191 con Kafka y Postgres reales, con el rol {@code svc_auditoria}. Datos sinteticos. */
@Timeout(value = 180, unit = TimeUnit.SECONDS)
class CU191Test extends BaseDeAuditoria {

    private static <T> ObjectProvider<T> con(T bean) {
        @SuppressWarnings("unchecked")
        ObjectProvider<T> p = mock(ObjectProvider.class);
        when(p.getIfAvailable()).thenReturn(bean);
        return p;
    }

    private static <T> T comoServicio(Supplier<T> hacer) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_auditoria");
            return hacer.get();
        });
    }

    @Test
    @DisplayName(
            "Dado un mensaje pendiente · Cuando se pide dos veces su reproceso · Entonces sale una vez, el segundo pedido responde 409 NADA_QUE_REPROCESAR · Y la bitácora dice quién lo pidió y por qué")
    void reprocesaUnaVezYDejaRastro() throws Exception {
        var broker = BaseDePrueba.kafka().getBootstrapServers();
        var plantilla = new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(
                Map.<String, Object>of("bootstrap.servers", broker), new StringSerializer(), new StringSerializer()));
        var consumidores = new DefaultKafkaConsumerFactory<>(
                Map.<String, Object>of("bootstrap.servers", broker, "auto.offset.reset", "earliest"),
                new StringDeserializer(),
                new StringDeserializer());
        var cu191 = new CU191AtenderColasMuertas(
                con(new LectorDeColasMuertas(consumidores, 3, 100)),
                con(new ReprocesoDeColaMuerta(plantilla, consumidores, 3, null)),
                new Datos(dsl),
                new BitacoraRepositorio(),
                transaccion,
                Reloj.delSistema());
        String topico = "aportaya.prueba.cu_" + UUID.randomUUID().toString().replaceAll("[^a-f]", "");
        var muerto = new ProducerRecord<>(topico + ".DLT", "k", "{}");
        muerto.headers().add("event_id", "e1".getBytes(StandardCharsets.UTF_8));
        plantilla.send(muerto).get(30, TimeUnit.SECONDS);

        assertThat(cu191.listar().mensajes())
                .filteredOn(m -> m.topico().equals(topico))
                .hasSize(1);
        var hecho = comoServicio(() -> cu191.reprocesar(topico, "se corrigio el permiso", contexto()));
        assertThat(hecho).isEqualTo(new CU191AtenderColasMuertas.Reprocesado(1, 0));
        assertThatThrownBy(() -> comoServicio(() -> cu191.reprocesar(topico, "otra vez lo mismo", contexto())))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU191-01"));

        var rastro = dslFixtura.fetch(
                "select motivo, valor_nuevo::text as nuevo from comun.bitacora_evento"
                        + " where entidad = 'cola_muerta' and valor_anterior->>'topico' = ? order by secuencia",
                topico);
        assertThat(rastro.getValues("motivo", String.class))
                .containsExactly("se corrigio el permiso", "se corrigio el permiso");
        assertThat(rastro.getValues("nuevo", String.class).get(1)).contains("\"republicados\": 1");
    }

    @Test
    @DisplayName("rechaza · un nombre que no es un tópico de la casa no toca nada")
    void rechazaOtroTopico() {
        var cu191 = new CU191AtenderColasMuertas(
                con(mock(LectorDeColasMuertas.class)),
                con(mock(ReprocesoDeColaMuerta.class)),
                new Datos(dsl),
                new BitacoraRepositorio(),
                transaccion,
                Reloj.delSistema());
        assertThatThrownBy(() -> cu191.reprocesar("__consumer_offsets", "motivo suficiente", contexto()))
                .isInstanceOf(ErrorDeNegocio.class);
    }
}
