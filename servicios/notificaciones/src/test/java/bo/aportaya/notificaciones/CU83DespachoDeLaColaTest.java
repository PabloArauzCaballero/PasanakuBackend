package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.trabajos.DespachoDeLaCola;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * B-25 · CU-83 tiene quien lo llame: {@link DespachoDeLaCola}, un trabajo programado con ShedLock, apagado por
 * omision. Se ejercita contra la base real y sin transaccion de afuera, que es como corre en produccion.
 */
class CU83DespachoDeLaColaTest extends BaseDeNotificaciones {

    @BeforeEach
    void reiniciar() {
        adaptador.reiniciar();
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private UUID enCola(UUID proveedor, String particion) {
        UUID evento = fixtura.evento(
                "aporte.recordatorio." + UUID.randomUUID().toString().substring(0, 8), "COBRANZA", true, "ALTA");
        UUID version = fixtura.plantilla("PL-" + UUID.randomUUID().toString().substring(0, 6), evento, "IN_APP", "hola");
        UUID notificacion = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO notificaciones.notificacion
                    (id, usuario_id, evento_id, prioridad, contexto, clave_deduplicacion, estado,
                     programada_para, creada_en, correlation_id)
                VALUES (?, ?, ?, 'ALTA', '{}'::jsonb, ?, 'EN_COLA', now(), now(), gen_random_uuid())
                """,
                notificacion,
                fixtura.usuario(),
                evento,
                "dedupe-" + notificacion);
        UUID envio = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO notificaciones.envio_notificacion
                    (id, notificacion_id, proveedor_id, version_plantilla_id, canal, destinatario,
                     clave_idempotencia, encolado_en, contenido_enviado, estado, orden, intentos,
                     max_intentos, costo, moneda)
                VALUES (?, ?, ?, ?, 'IN_APP', 'app:destino', ?, now(), 'hola', 'PENDIENTE', 1, 0, 3, 0.00, 'BOB')
                """,
                envio,
                notificacion,
                proveedor,
                version,
                "idem-" + envio);
        dslFixtura.execute(
                """
                INSERT INTO notificaciones.cola_envio (id, envio_id, particion, disponible_en, intentos)
                VALUES (gen_random_uuid(), ?, ?, now() - interval '1 minute', 0)
                """,
                envio,
                particion);
        return envio;
    }

    @Test
    @DisplayName(
            "Dados envíos en la partición obligatoria y en la masiva · Cuando corre el trabajo de despacho · Entonces"
                    + " salen los dos, una vez cada uno, y la cola queda vacía")
    void elTrabajoDespachaTodasLasParticiones() {
        UUID proveedor = fixtura.proveedor("SANO", "IN_APP", 1, new BigDecimal("0.00"), 99, true);
        UUID urgente = enCola(proveedor, "OBLIGATORIO");
        UUID masivo = enCola(proveedor, "MASIVO");

        new DespachoDeLaCola(loteCU, 10).despachar();

        assertThat(adaptador.enviados).containsExactlyInAnyOrder("SANO:" + urgente, "SANO:" + masivo);
        assertThat(contar("SELECT count(*)::int FROM notificaciones.cola_envio")).isZero();
    }

    @Test
    @DisplayName("El trabajo es programado, con un solo dueño entre réplicas (ShedLock) y apagado salvo que se encienda")
    void esUnTrabajoProgramadoConCandado() throws NoSuchMethodException {
        Method despachar = DespachoDeLaCola.class.getMethod("despachar");

        assertThat(despachar.getAnnotation(Scheduled.class).fixedDelayString())
                .isEqualTo("${aportaya.envios.despacho.intervalo}");
        assertThat(despachar.getAnnotation(SchedulerLock.class).name())
                .isEqualTo("notificaciones.cola-envio.despacho");
        ConditionalOnProperty encendido = DespachoDeLaCola.class.getAnnotation(ConditionalOnProperty.class);
        assertThat(encendido.name()).containsExactly("aportaya.envios.despacho.habilitado");
        assertThat(encendido.havingValue()).isEqualTo("true");
    }
}
