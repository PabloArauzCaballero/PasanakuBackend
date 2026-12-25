package bo.aportaya.notificaciones.campanas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.AvisosDelCiclo.AporteAplicado;
import bo.aportaya.notificaciones.aplicacion.AvisosDelCiclo.AvisoTodaviaSinPreparar;
import bo.aportaya.notificaciones.aplicacion.CampanaNoEncontrada;
import bo.aportaya.notificaciones.aplicacion.ContarConversiones;
import bo.aportaya.notificaciones.dominio.campanas.Contenido;
import bo.aportaya.notificaciones.dominio.campanas.TextoDeCampana;
import bo.aportaya.notificaciones.infraestructura.CampanaPushRepositorio;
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
import org.springframework.transaction.support.TransactionTemplate;

/** CU-182 · medir sin inventar, con el rol {@code svc_notificaciones} y PostgreSQL real. */
class CU182MedirCampanaPushTest extends BaseDeCampanas {

    private static ContextoSesion sistema() {
        return ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
    }

    private <T> T enTransaccion(Supplier<T> paso) {
        return new TransactionTemplate(transacciones).execute(t -> paso.get());
    }

    private static Contenido buscaElPago() {
        return new Contenido(
                "Aportes",
                new TextoDeCampana("Ponete al dia", "Mira tu estado.", "/pasanaku/mi-estado"),
                "TODOS",
                "PAGAR_APORTE",
                null);
    }

    private int convertir(UUID persona, OffsetDateTime cuando) {
        return this.<Integer>en(dsl -> medicion.convertir(dsl, persona, "PAGAR_APORTE", cuando));
    }

    /** Sale la campana y devuelve el envio que recibio el telefono. */
    private UUID enviada() {
        envio.prepararLasQueTocan();
        envio.enviarLote(10);
        return UUID.fromString(proveedor.avisos.get(0).datos().get("envioId"));
    }

    @Test
    @DisplayName("Dado un aviso enviado · Cuando se piden sus resultados · Entonces RECIBIDOS no trae valor")
    void loQueNadieInforma() {
        alcanzable();
        var c = aprobada(buscaElPago());
        assertThat(medida(c.id(), "ENVIADOS")).isEmpty();
        enviada();

        assertThat(medida(c.id(), "ACEPTADOS")).contains(1);
        assertThat(medida(c.id(), "RECIBIDOS")).isEmpty();
        assertThat(medida(c.id(), "TOCADOS")).contains(0);
    }

    @Test
    @DisplayName(
            "Dado un aviso que recibió otra persona · Cuando alguien informa que lo tocó · Entonces responde 404 AVISO_INEXISTENTE y no cuenta")
    void toqueAjeno() {
        UUID p = alcanzable();
        var c = aprobada(buscaElPago());
        UUID envioId = enviada();

        assertThatThrownBy(() -> medicion.tocar(envioId, sesionDe(persona()))).isInstanceOf(CampanaNoEncontrada.class);
        assertThat(medida(c.id(), "TOCADOS")).contains(0);
        medicion.tocar(envioId, sesionDe(p));
        medicion.tocar(envioId, sesionDe(p));
        assertThat(medida(c.id(), "TOCADOS")).contains(1);
    }

    @Test
    @DisplayName(
            "Dado una persona que tocó un aviso que busca el pago del aporte · Cuando su pago se aplica después de las 72 horas · Entonces no cuenta como conversión")
    void fueraDeLaVentana() {
        UUID p = alcanzable();
        var c = aprobada(buscaElPago());
        medicion.tocar(enviada(), sesionDe(p));

        reloj.adelantar(Duration.ofHours(72));
        var justo = reloj.ahora().atOffset(ZoneOffset.UTC);
        assertThat(convertir(p, justo.plusSeconds(1))).isZero();
        assertThat(medida(c.id(), "CONVERSIONES")).contains(0);
        assertThat(convertir(p, justo)).isEqualTo(1);
        assertThat(convertir(p, justo)).isZero();
        assertThat(medida(c.id(), "CONVERSIONES")).contains(1);
    }

    @Test
    @DisplayName(
            "Dado un aviso que solo informa · Cuando se piden sus resultados · Entonces CONVERSIONES no trae valor en vez de decir cero")
    void sinObjetivo() {
        alcanzable();
        var c = aprobada(contenido("TODOS", null));
        envio.prepararLasQueTocan();
        assertThat(medida(c.id(), "CONVERSIONES")).isEmpty();
    }

    @Test
    @DisplayName(
            "Dado una persona que tocó un aviso que busca el pago del aporte · Cuando su pago se aplica en el mayor dentro de las 72 horas · Entonces CONVERSIONES suma uno, aunque el evento se repita")
    void conversionAlAplicar() {
        UUID p = alcanzable();
        var c = aprobada(buscaElPago());
        envio.prepararLasQueTocan();
        envio.enviarLote(10);
        medicion.tocar(UUID.fromString(proveedor.avisos.get(0).datos().get("envioId")), sesionDe(p));
        reloj.adelantar(Duration.ofHours(1));

        UUID pago = UUID.randomUUID();
        preparado(p, pago);
        fixtura.execute(
                "INSERT INTO notificaciones.evento_consumido (id_evento, consumidor) VALUES (?, 'notificaciones.pago_cobrado_visto')",
                pago);
        var conversiones = new ContarConversiones(
                datos, new NotificacionRepositorio(), new CampanaPushRepositorio(), medicion, "notificaciones");
        assertThat(medida(c.id(), "CONVERSIONES")).contains(0);

        for (int i = 0; i < 2; i++) {
            enTransaccion(() -> conversiones.alAplicarAporte(new AporteAplicado(UUID.randomUUID(), pago), sistema()));
        }
        assertThat(medida(c.id(), "CONVERSIONES")).contains(1);
    }

    @Test
    @DisplayName("fuera de orden: si el cobro todavia no llego, la conversion se reintenta y no se pierde")
    void antesDelCobro() {
        var conversiones = new ContarConversiones(
                datos, new NotificacionRepositorio(), new CampanaPushRepositorio(), medicion, "notificaciones");
        assertThatThrownBy(() -> enTransaccion(() -> conversiones.alAplicarAporte(
                        new AporteAplicado(UUID.randomUUID(), UUID.randomUUID()), sistema())))
                .isInstanceOf(AvisoTodaviaSinPreparar.class);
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
