package bo.aportaya.notificaciones.campanas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.aplicacion.AplicarPermisoDeMarketing;
import bo.aportaya.notificaciones.aplicacion.AplicarPermisoDeMarketing.PermisoCambiado;
import bo.aportaya.notificaciones.aplicacion.AvisosDelCiclo;
import bo.aportaya.notificaciones.aplicacion.AvisosDelCiclo.AporteAplicado;
import bo.aportaya.notificaciones.dominio.campanas.Contenido;
import bo.aportaya.notificaciones.dominio.campanas.TextoDeCampana;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.transaction.support.TransactionTemplate;

/** CU-181 y CU-182 · lo que llega de otros servicios, con el rol {@code svc_notificaciones} y PostgreSQL real. */
class CU181PermisoYConversionTest extends BaseDeCampanas {

    private static ContextoSesion sistema() {
        return ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
    }

    private <T> T enTransaccion(Supplier<T> paso) {
        return new TransactionTemplate(transacciones).execute(t -> paso.get());
    }

    private boolean aplicar(UUID evento, UUID persona, boolean otorgado, OffsetDateTime cuando) {
        var permisos = new AplicarPermisoDeMarketing(datos, destinatarios, "notificaciones");
        return enTransaccion(() ->
                permisos.aplicar(new PermisoCambiado(evento, persona, "PUSH", otorgado, "v1", cuando), sistema()));
    }

    @Test
    @DisplayName("Permiso: acepta y es alcanzable; retira y deja de serlo; repetido o viejo no cambia nada")
    void permiso() {
        UUID p = persona();
        telefono(p, "ANDROID");
        var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        assertThat(gestion.alcance("TODOS", autora)).isZero();

        UUID evento = UUID.randomUUID();
        assertThat(aplicar(evento, p, true, ahora)).isTrue();
        assertThat(aplicar(evento, p, true, ahora)).isFalse();
        assertThat(gestion.alcance("TODOS", autora)).isEqualTo(1);

        assertThat(aplicar(UUID.randomUUID(), p, false, ahora)).isTrue();
        assertThat(gestion.alcance("TODOS", autora)).isZero();
        // Un «si» anterior que llega tarde no revive el permiso retirado.
        assertThat(aplicar(UUID.randomUUID(), p, true, ahora.minusSeconds(1))).isFalse();
        assertThat(gestion.alcance("TODOS", autora)).isZero();
    }

    @Test
    @DisplayName("Conversion: se cuenta con el pago aplicado en el mayor, y una vez aunque se re-emita con otro id")
    void conversionAlAplicar() {
        UUID p = alcanzable();
        var c = aprobada(new Contenido(
                "Aportes",
                new TextoDeCampana("Ponete al dia", "Mira tu estado.", "/pasanaku/mi-estado"),
                "TODOS",
                "PAGAR_APORTE",
                null));
        envio.prepararLasQueTocan();
        envio.enviarLote(10);
        medicion.tocar(UUID.fromString(proveedor.avisos.get(0).datos().get("envioId")), sesionDe(p));
        reloj.adelantar(Duration.ofHours(1));

        UUID pago = UUID.randomUUID();
        preparado(p, pago);
        fixtura.execute(
                "INSERT INTO notificaciones.evento_consumido (id_evento, consumidor) VALUES (?, 'notificaciones.pago_cobrado_visto')",
                pago);
        var ciclo = new AvisosDelCiclo(
                datos,
                new NotificacionRepositorio(),
                Mockito.mock(bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion.class),
                medicion,
                "notificaciones");
        assertThat(medida(c.id(), "CONVERSIONES")).contains(0);

        for (int i = 0; i < 2; i++) {
            enTransaccion(() -> ciclo.alAplicarAporte(new AporteAplicado(UUID.randomUUID(), pago), sistema()));
        }
        assertThat(medida(c.id(), "CONVERSIONES")).contains(1);
    }

    /** Lo que deja el cobro de ese pago: el aviso preparado, que dice de quien es. */
    private void preparado(UUID persona, UUID pago) {
        fixtura.execute(
                """
                INSERT INTO notificaciones.evento_notificable
                    (id, tipo, descripcion, categoria, es_obligatorio, prioridad, es_transaccional, permite_agrupacion,
                     ventana_deduplicacion_min, canales_permitidos, cadena_respaldo, activo)
                VALUES (gen_random_uuid(), 'APORTE_ACREDITADO', 'Sintetico', 'TRANSACCIONAL', true, 'ALTA', true, false, 0,
                        'PUSH', 'PUSH', true)
                ON CONFLICT (tipo) DO NOTHING
                """);
        fixtura.execute(
                """
                INSERT INTO notificaciones.notificacion
                    (id, usuario_id, evento_id, prioridad, contexto, clave_deduplicacion, estado, programada_para, creada_en,
                     correlation_id)
                VALUES (gen_random_uuid(), ?, (SELECT id FROM notificaciones.evento_notificable WHERE tipo = 'APORTE_ACREDITADO'),
                        'ALTA', '{}'::jsonb, ?, 'CREADA', now(), now(), gen_random_uuid())
                """,
                persona,
                "APORTE_ACREDITADO:" + pago + ":IN_APP");
    }
}
