package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.infraestructura.AvisoInternoRepositorio;
import bo.aportaya.notificaciones.infraestructura.SenalDeVidaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Condición 173 · Un proceso caído no puede avisar que se cayó: el evaluador de alarmas deja una señal cada vez que completa
 * una vuelta, y este servicio, que es otro proceso, avisa a Sistemas si pasa el silencio máximo sin recibirla.
 *
 * <p>No guarda a quién avisó: la clave de cada aviso sale de la última señal, así que dos réplicas o dos vueltas dan el mismo.
 *
 * <p>Además publica {@code notificaciones.alarmas_sin_revisar}, con el que {@code identidad} les manda un correo a los
 * superusuarios: al callarse, a las 24 horas si sigue y al volver. Los recordatorios de en medio quedan en la campana.
 */
@Service
public class VigilarAlarmas {

    public static final String TIPO_DEL_EVENTO = "notificaciones.alarmas_sin_revisar";
    static final String EMISOR = "ALARMAS";
    private static final List<String> A_QUIENES = List.of("SYSTEMS_ADMIN", "ADMIN_PLATAFORMA");
    private static final Duration RECORDATORIO = Duration.ofHours(4);
    private static final int RECORDATORIOS_MAXIMO = 6;

    private final Datos datos;
    private final SenalDeVidaRepositorio senales;
    private final AvisoInternoRepositorio avisos;
    private final Outbox outbox;
    private final Reloj reloj;
    private final Duration silencioMaximo;
    private final OffsetDateTime arranque;

    public VigilarAlarmas(
            Datos datos,
            SenalDeVidaRepositorio senales,
            AvisoInternoRepositorio avisos,
            Outbox outbox,
            Reloj reloj,
            @Value("${aportaya.alarmas.silencio-maximo:PT10M}") Duration silencioMaximo) {
        this.datos = datos;
        this.senales = senales;
        this.avisos = avisos;
        this.outbox = outbox;
        this.reloj = reloj;
        this.silencioMaximo = silencioMaximo;
        this.arranque = ahora();
    }

    /**
     * El evaluador completó una vuelta. Si venía callado y ya se había avisado, avisa que volvió. Corre como sistema: el permiso
     * ya se exigió en la entrada, y la seguridad por fila no le deja ver a esa cuenta los avisos de un rol que no es el suyo.
     */
    @Transactional
    public void recibirSenal(ContextoSesion quien) {
        datos.conContexto(ContextoSesion.deSistema(quien.usuarioId(), quien.traza()), dsl -> {
            OffsetDateTime ahora = ahora();
            senales.ultima(dsl, EMISOR)
                    .filter(ultima -> yaSeAviso(dsl, ultima))
                    .ifPresent(ultima -> avisar(
                            dsl,
                            ultima,
                            "volvio",
                            "Las alarmas volvieron a revisarse",
                            "El evaluador de alarmas volvió a completar sus vueltas. Revisá si en el rato que estuvo callado pasó algo.",
                            "RESUELTA",
                            ahora));
            senales.guardar(dsl, EMISOR, ahora);
            return null;
        });
    }

    /** Una vuelta del vigía. La primera vez arranca la cuenta: si nunca llega una señal, también se avisa. */
    @Transactional
    public void vigilar(ContextoSesion sistema) {
        datos.conContexto(sistema, dsl -> {
            OffsetDateTime ahora = ahora();
            var ultima = senales.ultima(dsl, EMISOR);
            if (ultima.isEmpty()) {
                senales.guardar(dsl, EMISOR, ahora);
            } else if (callado(ultima.get(), ahora)) {
                Duration silencio = Duration.between(ultima.get(), ahora).minus(silencioMaximo);
                long vez = Math.min(silencio.dividedBy(RECORDATORIO), RECORDATORIOS_MAXIMO);
                // Este servicio también pudo estar caído: el primer aviso del episodio puede salir en cualquier vez.
                boolean primero = !yaSeAviso(dsl, ultima.get());
                avisar(
                        dsl,
                        ultima.get(),
                        "callado " + vez,
                        primero ? "Las alarmas dejaron de revisarse" : "Las alarmas siguen sin revisarse",
                        "Hace más de " + silencioMaximo.toMinutes()
                                + " minutos que el evaluador de alarmas no termina bien una vuelta: puede pasar algo sin que avise."
                                + " Severidad: critica. Procedimiento: ALR-44.",
                        primero ? "DISPARADA" : vez == RECORDATORIOS_MAXIMO ? "SIGUE" : null,
                        ahora);
            }
            return null;
        });
    }

    /** Si en este silencio ya salió algún aviso, sea cual sea la vez. */
    private boolean yaSeAviso(DSLContext dsl, OffsetDateTime ultima) {
        return IntStream.rangeClosed(0, RECORDATORIOS_MAXIMO)
                .anyMatch(vez -> avisos.existe(dsl, clave(ultima, "callado " + vez, A_QUIENES.getFirst())));
    }

    /** Mientras este servicio estuvo apagado nadie podía dejarle la señal: el silencio se cuenta recién desde que arrancó. */
    private boolean callado(OffsetDateTime ultima, OffsetDateTime ahora) {
        OffsetDateTime desde = ultima.isAfter(arranque) ? ultima : arranque;
        return Duration.between(desde, ahora).compareTo(silencioMaximo) >= 0;
    }

    /** Una sola vez por {@code que}: la fila de la señal está bloqueada, así que nadie más está preguntando lo mismo. */
    private void avisar(
            DSLContext dsl,
            OffsetDateTime ultima,
            String que,
            String titulo,
            String mensaje,
            String situacionQueSePublica,
            OffsetDateTime ahora) {
        String primera = clave(ultima, que, A_QUIENES.getFirst());
        if (avisos.existe(dsl, primera)) {
            return;
        }
        if (situacionQueSePublica != null) {
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            TIPO_DEL_EVENTO,
                            "senal_de_vida",
                            UUID.fromString(primera),
                            Map.of(
                                    "codigo",
                                    "ALR-44",
                                    "situacion",
                                    situacionQueSePublica,
                                    "ultimaSenalEn",
                                    ultima.toInstant().toString()),
                            UUID.randomUUID()));
        }
        for (String rol : A_QUIENES) {
            avisos.crearUnaVez(
                    dsl, clave(ultima, que, rol), null, rol, titulo, mensaje, "ALERTA", "/sistemas/servicios", ahora);
        }
    }

    private static String clave(OffsetDateTime ultima, String que, String rol) {
        String de = String.join("|", EMISOR, String.valueOf(ultima.toInstant()), que, rol);
        return UUID.nameUUIDFromBytes(de.getBytes(StandardCharsets.UTF_8)).toString();
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atZone(Reloj.ZONA).toOffsetDateTime();
    }
}
