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
 * <p>El codigo se exige por todos los fallos de la persona, pero lo que se MUESTRA depende de los que se escribieron con ese
 * mismo telefono o correo: si no, probar con uno y preguntar con el otro diria que son de la misma cuenta. Los codigos malos
 * tienen su propio tope por persona y por dia, sumando todos los lugares.
 *
 * <p>Un mismo origen que prueba una clave en muchas cuentas no suma en ninguna: por eso cada red tiene ademas su tope, sumando
 * todas las cuentas. Pasado, desde un telefono no conocido no se mira la clave hasta que sus fallos salen de la ventana.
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
    private final int codigosMalos;
    private final int topePorRed;
    private final Duration ventanaDeRed;

    @Autowired
    public FrenoDeIngreso(
            IntentosDeIngresoRepositorio intentos,
            AccesoRepositorio accesos,
            Outbox outbox,
            @Value("${aportaya.acceso.intentos-maximos:5}") int fallosSinEspera,
            @Value("${aportaya.acceso.ingreso.primera-espera:PT1M}") Duration primera,
            @Value("${aportaya.acceso.ingreso.espera-maxima:PT1H}") Duration maxima,
            @Value("${aportaya.acceso.ingreso.techo-de-ajenos:20}") int techo,
            @Value("${aportaya.acceso.ingreso.ventana:PT24H}") Duration ventana,
            @Value("${aportaya.acceso.ingreso.codigos-malos:10}") int codigosMalos,
            @Value("${aportaya.acceso.ingreso.tope-por-red:100}") int topePorRed,
            @Value("${aportaya.acceso.ingreso.ventana-de-red:PT1H}") Duration ventanaDeRed) {
        if (topePorRed < fallosSinEspera || ventanaDeRed.isNegative() || ventanaDeRed.isZero()) {
            throw new IllegalStateException(
                    "aportaya.acceso.ingreso.tope-por-red no puede ser menor que el tope de intentos, y su ventana es positiva");
        }
        if (codigosMalos < 3) {
            throw new IllegalStateException("aportaya.acceso.ingreso.codigos-malos no puede ser menor que 3");
        }
        if (techo < fallosSinEspera || techo > 100) {
            throw new IllegalStateException("aportaya.acceso.ingreso.techo-de-ajenos va del tope de intentos a 100");
        }
        this.intentos = intentos;
        this.accesos = accesos;
        this.outbox = outbox;
        this.espera = new EsperaCreciente(fallosSinEspera, primera, maxima);
        this.techo = techo;
        this.ventana = ventana;
        this.codigosMalos = codigosMalos;
        this.topePorRed = topePorRed;
        this.ventanaDeRed = ventanaDeRed;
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
                Duration.ofHours(24),
                10,
                100,
                Duration.ofHours(1));
    }

    /**
     * Lo que se sabe del intento antes de mirar la clave.
     *
     * @param callado con este mismo dato ya se paso el techo: se responde siempre lo mismo
     * @param sinMasCodigos ya hubo demasiados codigos malos hoy: ninguno se evalua, y se responde como a uno malo
     */
    record Estado(Fallos fallos, boolean enEspera, boolean pideCodigo, boolean callado, boolean sinMasCodigos) {}

    Estado mirar(DSLContext dsl, Optional<UUID> usuario, EntradaAutenticacion entrada, OffsetDateTime ahora) {
        OffsetDateTime inicio = ahora.minus(ventana);
        // Recuperar la clave prueba quien es: los fallos de antes dejan de contar.
        OffsetDateTime desde = usuario.flatMap(u -> accesos.ultimaRecuperacionDeClaveDesde(dsl, u, inicio))
                .orElse(inicio);
        Fallos f =
                intentos.contar(dsl, usuario, entrada.identificadorQueCuenta(), entrada.huella(), entrada.ip(), desde);
        Duration plazo = espera.tras(f.propios());
        // Sin plazo no hay espera, aunque este pedido haya empezado antes que el ultimo fallo (esperaba su turno en el
        // candado).
        boolean enEspera = !plazo.isZero()
                && f.ultimo().map(u -> ahora.isBefore(u.plus(plazo))).orElse(false);
        boolean redAgotada =
                !f.conocido() && intentos.fallosDeLaRed(dsl, entrada.ip(), ahora.minus(ventanaDeRed)) >= topePorRed;
        return new Estado(
                f,
                enEspera || redAgotada,
                !f.conocido() && f.ajenos() >= techo,
                !f.conocido() && f.conEsteDato() >= techo,
                !f.conocido() && f.codigosMalos() >= codigosMalos);
    }

    /** Lo mismo para clave mala, cuenta que no existe y lugar en espera. */
    ResultadoDeAutenticacion rechazo(Estado estado, EntradaAutenticacion entrada) {
        if (!estado.callado()) {
            return noCoinciden();
        }
        return entrada.factorPresentado().isEmpty() ? pideCodigo() : codigoQueNoSirve();
    }

    static ResultadoDeAutenticacion noCoinciden() {
        return ResultadoDeAutenticacion.rechazado(CodigoError.de(4, 1), NO_COINCIDEN);
    }

    static ResultadoDeAutenticacion pideCodigo() {
        return ResultadoDeAutenticacion.hacenFaltaClaveYCodigo();
    }

    /** Las dos respuestas de pasado el techo: el codigo que falta y el codigo que no sirve. */
    public static boolean ocultaSiLaClaveEstaba(ResultadoDeAutenticacion resultado) {
        return resultado.equals(pideCodigo()) || resultado.equals(codigoQueNoSirve());
    }

    static ResultadoDeAutenticacion codigoQueNoSirve() {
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
