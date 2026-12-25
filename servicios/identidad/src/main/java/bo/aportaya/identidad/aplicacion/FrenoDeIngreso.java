package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.EsperaCreciente;
import bo.aportaya.identidad.dominio.ResultadoDeAutenticacion;
import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.IntentosDeIngresoRepositorio;
import bo.aportaya.identidad.infraestructura.IntentosDeIngresoRepositorio.Fallos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * CU-04 §2a · las claves equivocadas de otro no dejan afuera a la duena. No se bloquea la cuenta: espera el LUGAR que falla
 * (el telefono de la persona; o el telefono ajeno y su red), y los telefonos conocidos no pagan por los ajenos.
 *
 * <p>Repartir los intentos entre muchos lugares choca con un techo por persona: pasado, desde un telefono no conocido hace falta
 * ademas un codigo (su autenticador o el correo confirmado) y se lo pide SIEMPRE, sin decir si la clave estaba bien.
 *
 * <p>Ninguna respuesta dice si la cuenta existe ni si esta en espera; quien no tiene cuenta recorre el mismo camino.
 */
@Component
public class FrenoDeIngreso {

    static final String EN_ESPERA = "EN_ESPERA";
    static final String EVENTO_NOTIFICABLE = "INTENTOS_DE_INGRESO";
    /** El mismo texto para todos: el de una persona en espera no puede ser otro. */
    private static final String NO_COINCIDEN =
            "El telefono, el correo o la contrasena no coinciden. Si ya probaste varias veces, espera unos minutos o recupera"
                    + " tu contrasena.";

    private final IntentosDeIngresoRepositorio intentos;
    private final AccesoRepositorio accesos;
    private final Outbox outbox;
    private final EsperaCreciente espera;
    private final int techo;
    private final Duration ventana;

    @Autowired
    public FrenoDeIngreso(
            IntentosDeIngresoRepositorio intentos,
            AccesoRepositorio accesos,
            Outbox outbox,
            @Value("${aportaya.acceso.intentos-maximos:5}") int fallosSinEspera,
            @Value("${aportaya.acceso.ingreso.primera-espera:PT1M}") Duration primera,
            @Value("${aportaya.acceso.ingreso.espera-maxima:PT1H}") Duration maxima,
            @Value("${aportaya.acceso.ingreso.techo-de-ajenos:20}") int techo,
            @Value("${aportaya.acceso.ingreso.ventana:PT24H}") Duration ventana) {
        if (techo < fallosSinEspera || techo > 100) {
            throw new IllegalStateException("aportaya.acceso.ingreso.techo-de-ajenos va del tope de intentos a 100");
        }
        this.intentos = intentos;
        this.accesos = accesos;
        this.outbox = outbox;
        this.espera = new EsperaCreciente(fallosSinEspera, primera, maxima);
        this.techo = techo;
        this.ventana = ventana;
    }

    static FrenoDeIngreso porOmision(AccesoRepositorio accesos, Outbox outbox) {
        return new FrenoDeIngreso(
                new IntentosDeIngresoRepositorio(),
                accesos,
                outbox,
                5,
                Duration.ofMinutes(1),
                Duration.ofHours(1),
                20,
                Duration.ofHours(24));
    }

    /** Lo que se sabe del intento antes de mirar la clave. */
    record Estado(Fallos fallos, boolean enEspera, boolean pideCodigo) {}

    Estado mirar(DSLContext dsl, Optional<UUID> usuario, EntradaAutenticacion entrada, OffsetDateTime ahora) {
        OffsetDateTime inicio = ahora.minus(ventana);
        // Recuperar la clave prueba quien es: los fallos de antes dejan de contar.
        OffsetDateTime desde = usuario.flatMap(u -> accesos.ultimaRecuperacionDeClaveDesde(dsl, u, inicio))
                .orElse(inicio);
        Fallos f = intentos.contar(dsl, usuario, entrada.identificador(), entrada.huella(), entrada.ip(), desde);
        Duration plazo = espera.tras(f.propios());
        // Sin plazo no hay espera, aunque este pedido haya empezado antes que el ultimo fallo (esperaba su turno en el
        // candado).
        boolean enEspera = !plazo.isZero()
                && f.ultimo().map(u -> ahora.isBefore(u.plus(plazo))).orElse(false);
        return new Estado(f, enEspera, !f.conocido() && f.ajenos() >= techo);
    }

    /** Lo mismo para clave mala, cuenta que no existe y lugar en espera. */
    ResultadoDeAutenticacion rechazo(Estado estado, EntradaAutenticacion entrada) {
        if (!estado.pideCodigo()) {
            return noCoinciden();
        }
        return entrada.factorPresentado().isEmpty() ? pideCodigo() : codigoQueNoSirve();
    }

    static ResultadoDeAutenticacion noCoinciden() {
        return ResultadoDeAutenticacion.rechazado(CodigoError.de(4, 1), NO_COINCIDEN);
    }

    private static ResultadoDeAutenticacion pideCodigo() {
        return ResultadoDeAutenticacion.hacenFaltaClaveYCodigo();
    }

    /** Las dos respuestas de pasado el techo: el codigo que falta y el codigo que no sirve. */
    public static boolean ocultaSiLaClaveEstaba(ResultadoDeAutenticacion resultado) {
        return resultado.equals(pideCodigo()) || resultado.equals(codigoQueNoSirve());
    }

    private static ResultadoDeAutenticacion codigoQueNoSirve() {
        return ResultadoDeAutenticacion.rechazado(CodigoError.de(4, 4), "Ese codigo ya no sirve. Pedi uno nuevo.");
    }

    /** Tras un fallo que se evaluo: la duena se entera una vez al empezar la espera y otra al llegar al techo. */
    void avisarSiCorresponde(DSLContext dsl, UUID usuario, Estado estado, EntradaAutenticacion entrada) {
        int propios = estado.fallos().propios() + 1;
        int ajenos = estado.fallos().ajenos() + 1;
        boolean avisar = estado.fallos().conocido()
                ? propios == espera.fallosSinEspera()
                : ajenos == espera.fallosSinEspera() || ajenos == techo;
        if (!avisar) {
            return;
        }
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "identidad.aviso_de_acceso_solicitado",
                        "usuario",
                        usuario,
                        Map.of(
                                "version", "1",
                                "eventoNotificable", EVENTO_NOTIFICABLE,
                                "eventoOrigen", "identidad.intento_autenticacion",
                                "accion", "INGRESO_FALLIDO_REPETIDO",
                                "afectadoId", usuario.toString(),
                                "canal", "IN_APP",
                                "destinatarios", List.of(usuario.toString())),
                        UUID.fromString(entrada.trazaId())));
    }
}
