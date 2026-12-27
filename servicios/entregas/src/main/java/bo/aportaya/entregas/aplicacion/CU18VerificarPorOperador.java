package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.dominio.puertos.EnfriamientoDeCuentas;
import bo.aportaya.entregas.infraestructura.VerificacionDeCuentaRepositorio;
import bo.aportaya.entregas.infraestructura.VerificacionDeCuentaRepositorio.Decision;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-18 · P-25 (decision de Pablo del 2026-12-02) · un OPERADOR de backoffice decide la titularidad de una cuenta
 * destino: VERIFICADA (puede recibir un desembolso cuando pase el enfriamiento) o RECHAZADA.
 *
 * <p>Lo que no se negocia: es acto de operador (sesion {@code BACKOFFICE}, permiso {@code VERIFICACION_RESOLVER} en la
 * pagina), el titular no decide sobre su propia cuenta (tambien en la base, R-DES-08), se confirma con el segundo
 * factor v2 atado al acto {@code VERIFICAR_CUENTA_DESTINO} y a ESTA cuenta (sin monto: no se mueve plata), queda una
 * fila append-only de la decision y una en la bitacora, y una VERIFICADA no cobra hasta que pase el enfriamiento
 * (regla 91.3.3: cambio de cuenta + desembolso inmediato es el fraude mas barato).
 *
 * <p>P-25b (decision de Pablo del 2026-12-02, R10-27): una RECHAZADA no queda trabada. Si su titular la re-registra
 * ({@link CU18RegistrarCuentaDestino}) pasa a {@code EN_REVISION}, y un SEGUNDO operador —ni el titular ni quien tomo
 * la decision revisada (403 AP-CU18-15, tambien en la base)— decide de nuevo con el MISMO acto step-up
 * {@code VERIFICAR_CUENTA_DESTINO} sobre la misma cuenta. La revision es OTRA fila append-only con {@code revisa_a_id} =
 * la decision RECHAZADA, que queda intacta; una sola revision por decision (indice unico: dos a la vez, una gana).
 *
 * <p>Idempotente por {@code Idempotency-Key}: el reintento del MISMO operador con la MISMA decision devuelve la
 * decision guardada sin pedir otra evidencia ni escribir, tambien si llega mientras el primero todavia tiene la cuenta
 * bloqueada (R10-29: la clave se vuelve a mirar despues del {@code FOR UPDATE}). La misma clave sobre otra cuenta
 * (AP-CU18-14), o de otro operador o con otra decision (AP-CU18-16, R10-30), se rechaza sin efecto. Una cuenta
 * VERIFICADA, o RECHAZADA sin revision pedida, no se vuelve a decidir (409 AP-CU18-12).
 *
 * <p>Se decide lo que se vio: la huella de {@link RevisarCuentaPorDecidir} se compara con la fila bloqueada (409 AP-CU18-20).
 */
@Service
public class CU18VerificarPorOperador {

    static final Set<String> DECISIONES = Set.of("VERIFICADA", "RECHAZADA");
    static final String EN_REVISION = "EN_REVISION";
    static final int MOTIVO_MINIMO = 10;
    static final int MOTIVO_MAXIMO = 300;

    private static final org.slf4j.Logger BITACORA = org.slf4j.LoggerFactory.getLogger(CU18VerificarPorOperador.class);

    private final Datos datos;
    private final VerificacionDeCuentaRepositorio verificaciones;
    private final ExigenciaDeStepUp stepUp;
    private final Outbox outbox;
    private final Reloj reloj;
    private final EnfriamientoDeCuentas enfriamiento;

    /** Con una ventana fija: la usan las pruebas, con un valor SINTETICO (no positivo: el servicio no se construye). */
    public CU18VerificarPorOperador(
            Datos datos,
            VerificacionDeCuentaRepositorio verificaciones,
            ExigenciaDeStepUp stepUp,
            Outbox outbox,
            Reloj reloj,
            Duration enfriamiento) {
        this(datos, verificaciones, stepUp, outbox, reloj, EnfriamientoDeCuentas.fijo(enfriamiento));
        if (enfriamiento == null || enfriamiento.isNegative() || enfriamiento.isZero()) {
            // Regla 90.3.4: sin enfriamiento, verificar y cobrar en el mismo minuto vuelve a ser posible.
            throw new IllegalStateException("el enfriamiento tiene que ser positivo");
        }
    }

    @org.springframework.beans.factory.annotation.Autowired
    public CU18VerificarPorOperador(
            Datos datos,
            VerificacionDeCuentaRepositorio verificaciones,
            ExigenciaDeStepUp stepUp,
            Outbox outbox,
            Reloj reloj,
            EnfriamientoDeCuentas enfriamiento) {
        this.datos = datos;
        this.verificaciones = verificaciones;
        this.stepUp = stepUp;
        this.outbox = outbox;
        this.reloj = reloj;
        this.enfriamiento = enfriamiento;
    }

    @Transactional
    public Salida decidir(UUID cuentaId, Entrada entrada, String clave, ContextoSesion ctx) {
        ActoDeOperador.exigir(ctx, CodigoError.de(18, 11)); // antes de la base
        if (clave == null || clave.isBlank() || clave.length() > 80) {
            throw new ErrorDeNegocio(CodigoError.de(18, 13), "Falta la Idempotency-Key (hasta 80 caracteres).");
        }
        if (entrada.decision() == null || !DECISIONES.contains(entrada.decision())) {
            throw new ErrorDeNegocio(CodigoError.de(18, 13), "La decision es VERIFICADA o RECHAZADA.");
        }
        String motivo = entrada.motivo() == null ? "" : entrada.motivo().strip();
        if (motivo.length() < MOTIVO_MINIMO || motivo.length() > MOTIVO_MAXIMO) {
            throw new ErrorDeNegocio(
                    CodigoError.de(18, 13),
                    "Explica que revisaste para decidir (entre " + MOTIVO_MINIMO + " y " + MOTIVO_MAXIMO
                            + " caracteres), sin el numero de la cuenta.");
        }
        RevisarCuentaPorDecidir.exigirRevisada(entrada.huellaRevisada());
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            var previa = verificaciones.porClave(dsl, clave);
            if (previa.isPresent()) {
                return reintento(previa.get(), cuentaId, entrada, ctx);
            }
            var cuenta = verificaciones.bloquear(dsl, cuentaId).orElseThrow(() -> new CuentaNoEncontrada(cuentaId));
            // R10-29: el mismo pedido duplicado espero el lock del primero; ahora su decision ya esta escrita.
            var ganadoraDelLock = verificaciones.porClave(dsl, clave);
            if (ganadoraDelLock.isPresent()) {
                return reintento(ganadoraDelLock.get(), cuentaId, entrada, ctx);
            }
            if (cuenta.titularId().equals(ctx.usuarioId())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(18, 10), "No decidis sobre tu propia cuenta: la decide otro operador.");
            }
            UUID revisaA = null;
            if (EN_REVISION.equals(cuenta.estado())) {
                // P-25b: la decision revisada es la que la cuenta tiene como referencia (la ultima RECHAZADA).
                var revisada = cuenta.verificacionRef() == null
                        ? java.util.Optional.<Decision>empty()
                        : verificaciones.porId(dsl, UUID.fromString(cuenta.verificacionRef()));
                if (revisada.isEmpty() || !"RECHAZADA".equals(revisada.get().decision())) {
                    throw new YaDecidida(cuentaId, cuenta.estado());
                }
                if (revisada.get().verificadaPor().equals(ctx.usuarioId())) {
                    throw new MismoOperadorQueRechazo();
                }
                revisaA = revisada.get().id();
            } else if (!"PENDIENTE".equals(cuenta.estado())) {
                throw new YaDecidida(cuentaId, cuenta.estado());
            }
            RevisarCuentaPorDecidir.exigirLaMisma(cuenta, entrada.huellaRevisada());
            var valida = stepUp.exigirSinMonto(
                    ctx, cuentaId, entrada.evidenciaMfa(), ExigenciaDeStepUp.Acto.VERIFICAR_CUENTA_DESTINO);
            if (verificaciones.jtiUsado(dsl, valida.jti())) {
                throw ExigenciaDeStepUp.yaUsada(ExigenciaDeStepUp.Acto.VERIFICAR_CUENTA_DESTINO);
            }
            boolean verificada = "VERIFICADA".equals(entrada.decision());
            var decision = new Decision(
                    UUID.randomUUID(),
                    cuentaId,
                    ctx.usuarioId(),
                    entrada.decision(),
                    motivo,
                    valida.jti(),
                    clave,
                    ahora,
                    verificada ? ahora.plus(enfriamiento.vigente()) : null,
                    revisaA);
            if (!verificaciones.guardar(dsl, decision)) {
                // Otro pedido gano la carrera entre la lectura y la escritura: la clave, la cuenta, la revision o el
                // jti.
                var ganadora = verificaciones.porClave(dsl, clave);
                if (ganadora.isPresent()) {
                    return reintento(ganadora.get(), cuentaId, entrada, ctx);
                }
                var otra = revisaA == null
                        ? verificaciones.deLaCuenta(dsl, cuentaId)
                        : verificaciones.revisionDe(dsl, revisaA);
                if (otra.isPresent()) {
                    throw new YaDecidida(cuentaId, "decidida");
                }
                throw ExigenciaDeStepUp.yaUsada(ExigenciaDeStepUp.Acto.VERIFICAR_CUENTA_DESTINO);
            }
            if (!verificaciones.aplicar(dsl, decision, cuenta.estado())) {
                throw new YaDecidida(cuentaId, "decidida");
            }
            verificaciones.bitacora(
                    dsl,
                    decision,
                    cuenta.estado(),
                    ctx.rol(),
                    UUID.fromString(ctx.traza().id()));
            var carga = new java.util.LinkedHashMap<String, String>();
            // Solo identificadores y fechas: ni numero, ni titular, ni motivo (regla 90.2.1).
            carga.put("verificacionId", decision.id().toString());
            carga.put("titularId", cuenta.titularId().toString());
            carga.put("verificadaPor", ctx.usuarioId().toString());
            if (verificada) {
                carga.put("disponibleDesde", decision.bloqueadaHasta().toString());
            }
            if (revisaA != null) {
                carga.put("revisaA", revisaA.toString());
            }
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            verificada ? "entregas.cuenta_destino_verificada" : "entregas.cuenta_destino_rechazada",
                            "cuenta_bancaria_beneficiario",
                            cuentaId,
                            Map.copyOf(carga),
                            UUID.fromString(ctx.traza().id())));
            BITACORA.info(
                    "CU-18 · P-25 cuenta destino decidida por operador: cuenta={}, decision={}, verificacion={},"
                            + " revisaA={}",
                    cuentaId,
                    entrada.decision(),
                    decision.id(),
                    revisaA);
            return Salida.de(decision, true);
        });
    }

    /**
     * El reintento de un pedido ya decidido. R10-30: la clave se ata a la cuenta, al operador y a la decision; con
     * cualquiera distinto no es un reintento sino otro pedido con una clave usada, y no se le devuelve "200 VERIFICADA" a
     * quien pidio RECHAZADA ni a otra persona.
     */
    private static Salida reintento(Decision previa, UUID cuentaId, Entrada entrada, ContextoSesion ctx) {
        if (!previa.cuentaId().equals(cuentaId)) {
            throw new ClaveDeOtraCuenta();
        }
        if (!previa.verificadaPor().equals(ctx.usuarioId())
                || !previa.decision().equals(entrada.decision())) {
            throw new ClaveDeOtroPedido();
        }
        return Salida.de(previa, false);
    }

    public record Entrada(String decision, String motivo, String evidenciaMfa, String huellaRevisada) {}

    public record Salida(
            UUID cuentaId, UUID verificacionId, String estado, OffsetDateTime disponibleDesde, boolean esNueva) {
        static Salida de(Decision d, boolean nueva) {
            return new Salida(d.cuentaId(), d.id(), d.decision(), d.bloqueadaHasta(), nueva);
        }
    }

    /** 404 · AP-CU18-04: la cuenta no existe (o la politica de fila no la muestra). */
    public static class CuentaNoEncontrada extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        public CuentaNoEncontrada(UUID cuentaId) {
            super(CodigoError.de(18, 4), "Esa cuenta no existe.");
        }
    }

    /** 409 · AP-CU18-12: la cuenta ya tiene decision; no se vuelve a decidir. */
    public static class YaDecidida extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        public YaDecidida(UUID cuentaId, String estado) {
            super(
                    CodigoError.de(18, 12),
                    "Esa cuenta ya fue decidida (" + estado + "): no se vuelve a decidir. Si la rechazaron, el titular"
                            + " pide revision volviendo a registrarla, y la revisa otro operador.");
        }
    }

    /** 403 · AP-CU18-15 · P-25b: quien tomo la decision revisada no revisa su propia decision (cuatro ojos). */
    public static class MismoOperadorQueRechazo extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        public MismoOperadorQueRechazo() {
            super(CodigoError.de(18, 15), "Esa cuenta la rechazaste vos: la revision la decide otro operador.");
        }
    }

    /** 409 · AP-CU18-16 · R10-30: la Idempotency-Key ya se uso para otro pedido (otro operador u otra decision). */
    public static class ClaveDeOtroPedido extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        public ClaveDeOtroPedido() {
            super(CodigoError.de(18, 16), "Esa Idempotency-Key ya se uso para otro pedido: usa una nueva.");
        }
    }

    /** 409 · AP-CU18-14: la Idempotency-Key ya se uso para decidir otra cuenta. */
    public static class ClaveDeOtraCuenta extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        public ClaveDeOtraCuenta() {
            super(CodigoError.de(18, 14), "Esa Idempotency-Key ya se uso para otra cuenta: usa una nueva.");
        }
    }
}
