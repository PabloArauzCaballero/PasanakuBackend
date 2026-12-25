package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.infraestructura.AvisoInternoRepositorio;
import bo.aportaya.notificaciones.infraestructura.SenalDeVidaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Condición 173 · Un proceso caído no puede avisar que se cayó: el evaluador de alarmas deja una señal cada vez que completa
 * una vuelta, y este servicio, que es otro proceso, avisa a Sistemas si pasa el silencio máximo sin recibirla.
 *
 * <p>No guarda a quién avisó: la clave de cada aviso sale de la última señal, así que dos réplicas o dos vueltas dan el mismo.
 */
@Service
public class VigilarAlarmas {

    static final String EMISOR = "ALARMAS";
    private static final List<String> A_QUIENES = List.of("SYSTEMS_ADMIN", "ADMIN_PLATAFORMA");
    private static final Duration RECORDATORIO = Duration.ofHours(4);
    private static final int RECORDATORIOS_MAXIMO = 6;

    private final Datos datos;
    private final SenalDeVidaRepositorio senales;
    private final AvisoInternoRepositorio avisos;
    private final Reloj reloj;
    private final Duration silencioMaximo;

    public VigilarAlarmas(
            Datos datos,
            SenalDeVidaRepositorio senales,
            AvisoInternoRepositorio avisos,
            Reloj reloj,
            @Value("${aportaya.alarmas.silencio-maximo:PT10M}") Duration silencioMaximo) {
        this.datos = datos;
        this.senales = senales;
        this.avisos = avisos;
        this.reloj = reloj;
        this.silencioMaximo = silencioMaximo;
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
                    .filter(ultima -> avisos.existe(dsl, clave(ultima, "callado 0", A_QUIENES.getFirst())))
                    .ifPresent(ultima -> avisar(
                            dsl,
                            ultima,
                            "volvio",
                            "Las alarmas volvieron a revisarse",
                            "El evaluador de alarmas volvió a completar sus vueltas. Revisá si en el rato que estuvo callado pasó algo.",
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
                avisar(
                        dsl,
                        ultima.get(),
                        "callado " + vez,
                        vez == 0 ? "Las alarmas dejaron de revisarse" : "Las alarmas siguen sin revisarse",
                        "Hace más de " + silencioMaximo.toMinutes()
                                + " minutos que el evaluador de alarmas no termina bien una vuelta: puede pasar algo sin que avise."
                                + " Severidad: critica. Procedimiento: ALR-42.",
                        ahora);
            }
            return null;
        });
    }

    private boolean callado(OffsetDateTime ultima, OffsetDateTime ahora) {
        return Duration.between(ultima, ahora).compareTo(silencioMaximo) >= 0;
    }

    private void avisar(
            DSLContext dsl, OffsetDateTime ultima, String que, String titulo, String mensaje, OffsetDateTime ahora) {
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
