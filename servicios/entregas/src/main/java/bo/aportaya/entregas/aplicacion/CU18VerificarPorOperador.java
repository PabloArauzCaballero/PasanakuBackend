package bo.aportaya.entregas.aplicacion;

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
import org.springframework.beans.factory.annotation.Value;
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
 * <p>Idempotente por {@code Idempotency-Key}: el reintento devuelve la decision guardada sin pedir otra evidencia ni
 * escribir; la misma clave sobre otra cuenta se rechaza. Una cuenta ya decidida no se vuelve a decidir (409): una
 * RECHAZADA no se reabre desde aca, el titular registra otra cuenta.
 */
@Service
public class CU18VerificarPorOperador {

    static final Set<String> DECISIONES = Set.of("VERIFICADA", "RECHAZADA");
    static final int MOTIVO_MINIMO = 10;
    static final int MOTIVO_MAXIMO = 300;

    private static final org.slf4j.Logger BITACORA = org.slf4j.LoggerFactory.getLogger(CU18VerificarPorOperador.class);

    private final Datos datos;
    private final VerificacionDeCuentaRepositorio verificaciones;
    private final ExigenciaDeStepUp stepUp;
    private final Outbox outbox;
    private final Reloj reloj;
    private final Duration enfriamiento;

    public CU18VerificarPorOperador(
            Datos datos,
            VerificacionDeCuentaRepositorio verificaciones,
            ExigenciaDeStepUp stepUp,
            Outbox outbox,
            Reloj reloj,
            @Value("${aportaya.cuentas.enfriamiento}") Duration enfriamiento) {
        this.datos = datos;
        this.verificaciones = verificaciones;
        this.stepUp = stepUp;
        this.outbox = outbox;
        this.reloj = reloj;
        if (enfriamiento == null || enfriamiento.isNegative() || enfriamiento.isZero()) {
            // Regla 90.3.4: sin enfriamiento, verificar y cobrar en el mismo minuto vuelve a ser posible.
            throw new IllegalStateException(
                    "aportaya.cuentas.enfriamiento tiene que ser positivo: entregas no arranca");
        }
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
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            var previa = verificaciones.porClave(dsl, clave);
            if (previa.isPresent()) {
                return reintento(previa.get(), cuentaId);
            }
            var cuenta = verificaciones.bloquear(dsl, cuentaId).orElseThrow(() -> new CuentaNoEncontrada(cuentaId));
            if (cuenta.titularId().equals(ctx.usuarioId())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(18, 10), "No decidis sobre tu propia cuenta: la decide otro operador.");
            }
            if (!"PENDIENTE".equals(cuenta.estado())) {
                throw new YaDecidida(cuentaId, cuenta.estado());
            }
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
                    verificada ? ahora.plus(enfriamiento) : null);
            if (!verificaciones.guardar(dsl, decision)) {
                // Otro pedido gano la carrera entre la lectura y la escritura: la clave, la cuenta o el jti.
                var ganadora = verificaciones.porClave(dsl, clave);
                if (ganadora.isPresent()) {
                    return reintento(ganadora.get(), cuentaId);
                }
                if (verificaciones.deLaCuenta(dsl, cuentaId).isPresent()) {
                    throw new YaDecidida(cuentaId, "decidida");
                }
                throw ExigenciaDeStepUp.yaUsada(ExigenciaDeStepUp.Acto.VERIFICAR_CUENTA_DESTINO);
            }
            if (!verificaciones.aplicar(dsl, decision)) {
                throw new YaDecidida(cuentaId, "decidida");
            }
            verificaciones.bitacora(
                    dsl, decision, ctx.rol(), UUID.fromString(ctx.traza().id()));
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            verificada ? "entregas.cuenta_destino_verificada" : "entregas.cuenta_destino_rechazada",
                            "cuenta_bancaria_beneficiario",
                            cuentaId,
                            // Solo identificadores y fechas: ni numero, ni titular, ni motivo (regla 90.2.1).
                            verificada
                                    ? Map.of(
                                            "verificacionId", decision.id().toString(),
                                            "titularId", cuenta.titularId().toString(),
                                            "verificadaPor", ctx.usuarioId().toString(),
                                            "disponibleDesde",
                                                    decision.bloqueadaHasta().toString())
                                    : Map.of(
                                            "verificacionId", decision.id().toString(),
                                            "titularId", cuenta.titularId().toString(),
                                            "verificadaPor", ctx.usuarioId().toString()),
                            UUID.fromString(ctx.traza().id())));
            BITACORA.info(
                    "CU-18 · P-25 cuenta destino decidida por operador: cuenta={}, decision={}, verificacion={}",
                    cuentaId,
                    entrada.decision(),
                    decision.id());
            return Salida.de(decision, true);
        });
    }

    private static Salida reintento(Decision previa, UUID cuentaId) {
        if (!previa.cuentaId().equals(cuentaId)) {
            throw new ClaveDeOtraCuenta();
        }
        return Salida.de(previa, false);
    }

    public record Entrada(String decision, String motivo, String evidenciaMfa) {}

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
                            + " registra otra cuenta.");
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
