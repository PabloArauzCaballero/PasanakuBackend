package bo.aportaya.nucleofinanciero.socios.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.puertos.SegundoFactor;
import bo.aportaya.nucleofinanciero.infraestructura.RegistroDeIdempotencia;
import bo.aportaya.nucleofinanciero.socios.dominio.CuentaDelNegocio;
import bo.aportaya.nucleofinanciero.socios.dominio.DatosDelSocio;
import bo.aportaya.nucleofinanciero.socios.dominio.QuienOpera;
import bo.aportaya.nucleofinanciero.socios.dominio.RolDelSocio;
import bo.aportaya.nucleofinanciero.socios.infraestructura.CuentaDelNegocioRepositorio;
import bo.aportaya.nucleofinanciero.socios.infraestructura.HuellaDeCuenta;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-149 · La cuenta bancaria del negocio del socio: consultar, registrar o cambiar, y verificar.
 *
 * <p>Registrar: el operador (KYB) o el ADMIN del socio (otro rol → 403 AP-CU149-02). El titular tiene que ser la razon
 * social con el NIT del socio, que dice publicidad con el token de quien pide (422 AP-CU149-05). Queda PENDIENTE y en
 * enfriamiento ({@code aportaya.socios.retiros.enfriamiento}); la misma cuenta en otro socio → 409 AP-CU11-04 (R-BIL-35).
 *
 * <p>Cuando registra o cambia la cuenta un usuario del socio (el ADMIN del portal), exige el step-up de identidad de un
 * solo uso, el mismo verificador que el retiro: sin evidencia → 422 AP-CU11-02; ajena, vencida o usada → 422
 * AP-CU11-07, y la cuenta no cambia (H7 de R0 #620). Se verifica fuera de la transaccion y se decide adentro, despues
 * de la idempotencia: el reintento con la misma clave devuelve lo ya registrado aunque el {@code jti} ya se haya
 * consumido. El operador del KYB no la envia.
 *
 * <p>Verificar: un operador DISTINTO de quien registro (cuatro ojos, 403 AP-CU149-04). No acorta el enfriamiento.
 *
 * <p>Toda llamada a publicidad va ANTES de la transaccion (invariante 6, ADR-022): los metodos no llevan
 * {@code @Transactional} y abren la transaccion con {@link TransactionTemplate} despues (hallazgo H1 de R0 #636).
 */
@Service
public class CU149CuentaDelNegocioDeSocio {

    static final Set<RolDelSocio> SOLO_ADMIN = Set.of(RolDelSocio.ADMIN);
    static final String OPERACION_VERIFICAR = "VERIFICAR_CUENTA_SOCIO";
    private static final CodigoError ROL_INSUFICIENTE = CodigoError.de(149, 2);
    private static final CodigoError CLAVE_DE_OTRA_OPERACION = CodigoError.de(11, 13);
    private static final CodigoError MFA_REQUERIDO = CodigoError.de(11, 2);
    private static final CodigoError MFA_INVALIDO = CodigoError.de(11, 7);
    /** El rastro de quien registro vive mas que el enfriamiento: la verificacion puede llegar dias despues. */
    private static final Duration RASTRO_EXTRA = Duration.ofDays(90);

    private final Datos datos;
    private final TransactionTemplate escritura;
    private final TransactionTemplate lectura;
    private final AccesoDeSocio acceso;
    private final DatosDelSocio datosDelSocio;
    private final SegundoFactor segundoFactor;
    private final CuentaDelNegocioRepositorio cuentas;
    private final HuellaDeCuenta huella;
    private final RegistroDeIdempotencia idempotencia;
    private final Reloj reloj;
    private final Duration enfriamiento;
    private final Outbox outbox;

    public CU149CuentaDelNegocioDeSocio(
            Datos datos,
            PlatformTransactionManager transacciones,
            AccesoDeSocio acceso,
            DatosDelSocio datosDelSocio,
            SegundoFactor segundoFactor,
            CuentaDelNegocioRepositorio cuentas,
            HuellaDeCuenta huella,
            RegistroDeIdempotencia idempotencia,
            Reloj reloj,
            Outbox outbox,
            @Value("${aportaya.socios.retiros.enfriamiento:PT72H}") Duration enfriamiento) {
        this.outbox = outbox;
        this.datos = datos;
        this.escritura = new TransactionTemplate(transacciones);
        this.lectura = new TransactionTemplate(transacciones);
        this.lectura.setReadOnly(true);
        this.acceso = acceso;
        this.datosDelSocio = datosDelSocio;
        this.segundoFactor = segundoFactor;
        this.cuentas = cuentas;
        this.huella = huella;
        this.idempotencia = idempotencia;
        this.reloj = reloj;
        this.enfriamiento = enfriamiento;
    }

    public CuentaDelNegocio consultar(UUID socioId, QuienOpera quien, ContextoSesion ctx) {
        if (quien == QuienOpera.PORTAL) {
            acceso.exigir(socioId, ctx, SOLO_ADMIN, ROL_INSUFICIENTE);
        }
        return lectura.execute(t -> datos.conContexto(ctx, dsl -> cuentas.vigente(dsl, socioId)))
                .orElseThrow(ErrorDeSocio::sinCuenta);
    }

    public CuentaDelNegocio registrar(
            UUID socioId, EntradaCuenta entrada, String clave, QuienOpera quien, String token, ContextoSesion ctx) {
        if (quien == QuienOpera.SERVICIO) {
            throw new ErrorDeSocio(HttpStatus.FORBIDDEN, ROL_INSUFICIENTE, "Un servicio no registra cuentas.");
        }
        if (quien == QuienOpera.PORTAL) {
            acceso.exigir(socioId, ctx, SOLO_ADMIN, ROL_INSUFICIENTE);
        }
        String hash = huella.de(entrada.numeroCuenta()).orElseThrow(ErrorDeSocio::registroNoDisponible);
        switch (datosDelSocioSinFallar(socioId, quien, token)) {
            case DatosDelSocio.NoVerificable nv -> throw ErrorDeSocio.noVerificable();
            case DatosDelSocio.NoExiste ne -> throw ErrorDeSocio.noRepresenta();
            case DatosDelSocio.Identificado socio -> {
                if (!socio.esTitular(entrada.titularNombre(), entrada.titularDocumento())) {
                    throw new ErrorDeNegocio(
                            CodigoError.de(149, 5),
                            "El titular tiene que ser la razon social del socio con su NIT, tal como figuran en su"
                                    + " expediente.");
                }
            }
        }
        Optional<CodigoError> sinStepUp = quien == QuienOpera.PORTAL ? stepUp(entrada, ctx) : Optional.empty();
        String huellaPedido = sha256(socioId + "|" + entrada.entidadFinanciera().strip() + "|" + hash + "|"
                + entrada.titularNombre().strip() + "|"
                + entrada.titularDocumento().strip());
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return escritura.execute(t -> datos.conContexto(ctx, dsl -> {
            var previa = idempotencia.buscar(
                    dsl,
                    ctx.usuarioId(),
                    CuentaDelNegocioRepositorio.OPERACION_REGISTRO,
                    clave,
                    huellaPedido,
                    CLAVE_DE_OTRA_OPERACION);
            if (previa.isPresent()) {
                UUID id = UUID.fromString(previa.get().replaceAll(".*\"instrumentoId\"\\s*:\\s*\"([^\"]+)\".*", "$1"));
                return cuentas.porId(dsl, id).orElseThrow();
            }
            sinStepUp.ifPresent(codigo -> {
                throw new ErrorDeNegocio(
                        codigo,
                        codigo.equals(MFA_REQUERIDO)
                                ? "Confirma el cambio de la cuenta del negocio con tu segundo factor (evidenciaMfa)."
                                : "La confirmacion de segundo factor no es valida, vencio o ya se uso: pedi una nueva.");
            });
            cuentas.turnarse(dsl, socioId);
            boolean teniaOtra = cuentas.vigente(dsl, socioId).isPresent();
            OffsetDateTime hasta = ahora.plus(enfriamiento);
            UUID id = cuentas.registrar(
                            dsl,
                            socioId,
                            entrada.entidadFinanciera().strip(),
                            hash,
                            HuellaDeCuenta.enmascarado(entrada.numeroCuenta()),
                            entrada.titularNombre().strip(),
                            entrada.titularDocumento().strip(),
                            hasta)
                    .orElseThrow(() -> new ErrorDeSocio(
                            HttpStatus.CONFLICT,
                            CodigoError.de(11, 4),
                            "Esa cuenta ya esta registrada para otro negocio: una cuenta es de un solo socio."));
            cuentas.anotarRegistro(dsl, ctx.usuarioId(), clave, huellaPedido, id, ahora, hasta.plus(RASTRO_EXTRA));
            avisar(dsl, socioId, id, teniaOtra, ctx);
            return cuentas.porId(dsl, id).orElseThrow();
        }));
    }

    /**
     * Control contra fraude: quien maneja el negocio se entera de que cambio la cuenta que recibe su plata, aunque el cambio lo
     * haya hecho otro. Con el cambio y no despues (outbox), y solo identificadores: ni el numero ni el titular.
     */
    private void avisar(DSLContext dsl, UUID socioId, UUID instrumentoId, boolean teniaOtra, ContextoSesion ctx) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "nucleo_financiero.cuenta_de_negocio_registrada",
                        "instrumento_fondeo",
                        instrumentoId,
                        Map.of(
                                "socioComercialId", socioId.toString(),
                                "instrumentoId", instrumentoId.toString(),
                                "registradaPor", ctx.usuarioId().toString(),
                                "motivo", teniaOtra ? "CAMBIO" : "ALTA"),
                        UUID.fromString(ctx.traza().id())));
    }

    public CuentaDelNegocio verificar(UUID socioId, boolean verificar, String clave, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        String huellaPedido = sha256(socioId + "|" + verificar);
        return escritura.execute(t -> datos.conContexto(ctx, dsl -> {
            var previa = idempotencia.buscar(
                    dsl, ctx.usuarioId(), OPERACION_VERIFICAR, clave, huellaPedido, CLAVE_DE_OTRA_OPERACION);
            if (previa.isPresent()) {
                return cuentas.vigente(dsl, socioId).orElseThrow(ErrorDeSocio::sinCuenta);
            }
            cuentas.turnarse(dsl, socioId);
            var cuenta = cuentas.vigente(dsl, socioId).orElseThrow(ErrorDeSocio::sinCuenta);
            var registro = cuentas.registradoPor(dsl, cuenta.id());
            if (registro.isEmpty() || registro.get().equals(ctx.usuarioId())) {
                // Sin rastro de quien registro no se puede probar que son dos personas: se niega (falla cerrado).
                throw new ErrorDeSocio(
                        HttpStatus.FORBIDDEN,
                        CodigoError.de(149, 4),
                        "Quien registro la cuenta no puede verificarla: tiene que hacerlo otra persona.");
            }
            if (!cuentas.decidir(dsl, cuenta.id(), verificar, ahora)) {
                throw new ErrorDeSocio(
                        HttpStatus.CONFLICT,
                        CodigoError.de(149, 3),
                        "La cuenta ya no esta pendiente de verificacion: registrala otra vez para decidir de nuevo.");
            }
            idempotencia.guardar(
                    dsl,
                    ctx.usuarioId(),
                    OPERACION_VERIFICAR,
                    clave,
                    huellaPedido,
                    200,
                    "{\"instrumentoId\":\"" + cuenta.id() + "\"}",
                    ahora);
            return cuentas.porId(dsl, cuenta.id()).orElseThrow();
        }));
    }

    /**
     * El circuito {@code datosDelSocio} ya traduce la falla a {@code NoVerificable}; esto cubre al adaptador sin proxy o
     * una excepcion que se escape: nunca se toma como «coincide» ni termina en 500 (falla cerrado, 503).
     */
    private DatosDelSocio.Respuesta datosDelSocioSinFallar(
            UUID socioId, QuienOpera quien, String credencialDeQuienPide) {
        try {
            return datosDelSocio.consultar(socioId, quien, credencialDeQuienPide);
        } catch (RuntimeException sinRespuesta) {
            return new DatosDelSocio.NoVerificable(sinRespuesta.getClass().getSimpleName());
        }
    }

    /** El veredicto del step-up del usuario del socio, consultado FUERA de la transaccion (consume el {@code jti}). */
    private Optional<CodigoError> stepUp(EntradaCuenta entrada, ContextoSesion ctx) {
        String evidencia = entrada.evidenciaMfa();
        if (evidencia == null || evidencia.isBlank()) {
            return Optional.of(MFA_REQUERIDO);
        }
        return segundoFactor.verificado(ctx.usuarioId(), evidencia) ? Optional.empty() : Optional.of(MFA_INVALIDO);
    }

    static String sha256(String texto) {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(texto.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * {@code numeroCuenta} y {@code evidenciaMfa} viajan solo aca: no se registran, no se loguean, no se devuelven.
     * {@code evidenciaMfa} es nula cuando registra el operador del KYB.
     */
    public record EntradaCuenta(
            String entidadFinanciera,
            String numeroCuenta,
            String titularNombre,
            String titularDocumento,
            String evidenciaMfa) {

        /** Lo que registra el operador del KYB: sin step-up. */
        public EntradaCuenta(
                String entidadFinanciera, String numeroCuenta, String titularNombre, String titularDocumento) {
            this(entidadFinanciera, numeroCuenta, titularNombre, titularDocumento, null);
        }

        @Override
        public String toString() {
            return "EntradaCuenta[entidadFinanciera=" + entidadFinanciera + ", numeroCuenta=****, evidenciaMfa="
                    + (evidenciaMfa == null ? "null" : "****") + "]";
        }
    }
}
