package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote.EntradaLote;
import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote.SalidaLote;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * B-08 · CU-83 con el rol y los privilegios de produccion ({@code svc_notificaciones}).
 *
 * <p>Las demas pruebas de CU-83 corren como el dueño de la base, que puede borrar cualquier cosa. Con el rol
 * real, sacar el envio de {@code cola_envio} exige {@code DELETE}: sin el permiso la transaccion se deshace
 * DESPUES de que el proveedor ya recibio el mensaje, la fila sigue en la cola y el siguiente lote lo vuelve a
 * mandar, sin fin (R2-02).
 */
class CU83RolRealTest extends BaseDeNotificaciones {

    private static final BigDecimal GRATIS = new BigDecimal("0.00");

    @BeforeEach
    void reiniciarAdaptador() {
        adaptador.reiniciar();
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    /** El trabajador que despacha la cola no es una persona: corre con el contexto de sistema. */
    private static ContextoSesion sistema() {
        return ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
    }

    /** Un lote, en una transaccion propia, con el rol del servicio. */
    private SalidaLote despacharComoServicio() {
        return transaccion.execute(e -> {
            dsl.execute("SET LOCAL ROLE svc_notificaciones");
            return loteCU.ejecutar(new EntradaLote("OBLIGATORIO", 10), sistema());
        });
    }

    private UUID envioEnCola(UUID proveedorId, String canal, int maxIntentos) {
        UUID evento = fixtura.evento(
                "aporte.recordatorio." + UUID.randomUUID().toString().substring(0, 8), "COBRANZA", true, "ALTA");
        UUID version = fixtura.plantilla("PL-" + UUID.randomUUID().toString().substring(0, 6), evento, canal, "hola");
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
                VALUES (?, ?, ?, ?, ?, 'app:destino', ?, now(), 'hola', 'PENDIENTE', 1, 0, ?, 0.00, 'BOB')
                """,
                envio,
                notificacion,
                proveedorId,
                version,
                canal,
                "idem-" + envio,
                (short) maxIntentos);
        dslFixtura.execute(
                """
                INSERT INTO notificaciones.cola_envio (id, envio_id, particion, disponible_en, intentos)
                VALUES (gen_random_uuid(), ?, 'OBLIGATORIO', now() - interval '1 minute', 0)
                """,
                envio);
        return envio;
    }

    private int enCola(UUID envio) {
        return contar("SELECT count(*)::int FROM notificaciones.cola_envio WHERE envio_id = ?", envio);
    }

    @Test
    @DisplayName(
            "rls: Dado un envío en cola y el rol real del servicio · Cuando se despachan dos lotes seguidos · Entonces el proveedor recibe el mensaje una sola vez, sale de la cola y queda ENVIADO")
    void unEnvioAceptadoSaleDeLaColaYNoSeReenvia() {
        UUID proveedor = fixtura.proveedor("SANO", "IN_APP", 1, GRATIS, 99, true);
        UUID envio = envioEnCola(proveedor, "IN_APP", 3);

        SalidaLote primero = despacharComoServicio();
        SalidaLote segundo = despacharComoServicio();

        assertThat(primero.tomados()).isEqualTo(1);
        assertThat(segundo.tomados()).isZero();
        assertThat(adaptador.enviados).containsExactly("SANO:" + envio);
        assertThat(enCola(envio)).isZero();
        assertThat(contar(
                        "SELECT count(*)::int FROM notificaciones.envio_notificacion WHERE id = ? AND estado = 'ENVIADO'",
                        envio))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rls: Dado un envío que agota su único intento con el rol real · Cuando se despacha · Entonces sale de la cola viva y queda en cola muerta")
    void agotadoVaAColaMuertaConElRolReal() {
        UUID unico = fixtura.proveedor("UNICO", "IN_APP", 1, GRATIS, 99, true);
        UUID envio = envioEnCola(unico, "IN_APP", 1);
        adaptador.proveedoresQueFallan = Set.of("UNICO");

        SalidaLote salida = despacharComoServicio();

        assertThat(salida.detalle()).singleElement().satisfies(d -> assertThat(d.estado())
                .isEqualTo("COLA_MUERTA"));
        assertThat(enCola(envio)).isZero();
        assertThat(contar("SELECT count(*)::int FROM notificaciones.cola_muerta WHERE envio_id = ?", envio))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rls: Dado un envío sin proveedor para su canal y el rol real · Cuando se despacha · Entonces no se manda nada, sale de la cola y queda en cola muerta")
    void sinProveedorVaAColaMuertaConElRolReal() {
        UUID soloCorreo = fixtura.proveedor("CORREO", "CORREO", 1, GRATIS, 99, true);
        UUID envio = envioEnCola(soloCorreo, "IN_APP", 3);

        despacharComoServicio();

        assertThat(adaptador.enviados).isEmpty();
        assertThat(enCola(envio)).isZero();
        assertThat(contar("SELECT count(*)::int FROM notificaciones.cola_muerta WHERE envio_id = ?", envio))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rls: El rol real sigue sin poder borrar el registro del envío: el permiso es solo sobre la cola")
    void elRolRealNoBorraElRegistroDelEnvio() {
        String error = rechazaLaBase(
                "SET LOCAL ROLE svc_notificaciones; DELETE FROM notificaciones.envio_notificacion WHERE false");

        assertThat(error).contains("permission denied for table envio_notificacion");
    }
}
