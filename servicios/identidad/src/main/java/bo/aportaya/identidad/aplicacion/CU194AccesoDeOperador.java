package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.AlcanceDeCuenta;
import bo.aportaya.identidad.dominio.CodigoDeRespaldo;
import bo.aportaya.identidad.dominio.PermisoDeEnrolamiento;
import bo.aportaya.identidad.dominio.ResultadoDeAutenticacion;
import bo.aportaya.identidad.dominio.puertos.DesafioDeFactor;
import bo.aportaya.identidad.infraestructura.CorreoDeAccesoRepositorio;
import bo.aportaya.identidad.infraestructura.FactorTotpRepositorio;
import bo.aportaya.identidad.infraestructura.RecuperacionesRepositorio;
import bo.aportaya.identidad.infraestructura.TokensDeCuentaRepositorio;
import bo.aportaya.plataforma.dominio.CodigoError;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Lo que el ingreso (CU-04) hace solo por el personal interno: el primer enrolamiento (CU-194), el codigo de respaldo
 * (CU-195) y frenar una recuperacion ajena cuando el dueno demuestra que conserva su telefono (CU-196).
 */
@Component
public class CU194AccesoDeOperador {

    private static final String CORREO = "CORREO";

    private final FactorTotpRepositorio factores;
    private final CorreoDeAccesoRepositorio correos;
    private final TokensDeCuentaRepositorio tokens;
    private final RecuperacionesRepositorio recuperaciones;
    private final CodigosDeRespaldo respaldos;
    private final BitacoraDeCuenta bitacora;
    private final Duration esperaEntreRecuperaciones;

    public CU194AccesoDeOperador(
            FactorTotpRepositorio factores,
            CorreoDeAccesoRepositorio correos,
            TokensDeCuentaRepositorio tokens,
            RecuperacionesRepositorio recuperaciones,
            CodigosDeRespaldo respaldos,
            BitacoraDeCuenta bitacora,
            @Value("${aportaya.acceso.recuperacion.espera-entre-clave-y-factor:PT72H}")
                    Duration esperaEntreRecuperaciones) {
        this.factores = factores;
        this.correos = correos;
        this.tokens = tokens;
        this.recuperaciones = recuperaciones;
        this.respaldos = respaldos;
        this.bitacora = bitacora;
        this.esperaEntreRecuperaciones = esperaEntreRecuperaciones;
    }

    DesafioDeFactor conRespaldo(
            DesafioDeFactor desafio, DSLContext dsl, EntradaAutenticacion entrada, OffsetDateTime ahora) {
        return new DesafioConRespaldo(desafio, respaldos, dsl, UUID.fromString(entrada.trazaId()), ahora);
    }

    /**
     * CU-194 · La clave ya se comprobo. Pide un codigo al correo registrado y, con el, entrega un permiso que solo sirve
     * para enrolar. La clave sola no alcanza: quien la robo podria poner SU telefono en la cuenta.
     *
     * <p>Vacio si esta cuenta no puede enrolarse sola: ya tuvo un TOTP confirmado (reemplazarlo es CU-196, con otra
     * persona) o no tiene un correo al que confiarle el codigo.
     */
    Optional<ResultadoDeAutenticacion> primerEnrolamiento(
            DSLContext dsl, UUID usuario, EntradaAutenticacion entrada, DesafioDeFactor desafio, OffsetDateTime ahora) {
        if (!respaldos.esDelPersonal(dsl, usuario, ahora) || factores.algunaVezConfirmoTotp(dsl, usuario)) {
            return Optional.empty();
        }
        // CU-196: con la clave recien recuperada por correo, el codigo al mismo correo entregaria los dos factores a
        // quien
        // solo controla la casilla.
        if (recuperaciones.seEncadena(
                dsl, usuario, AlcanceDeCuenta.FACTOR.name(), ahora.minus(esperaEntreRecuperaciones))) {
            return Optional.of(ResultadoDeAutenticacion.rechazado(
                    CierreDeIntento.CLAVE_RECIEN_RECUPERADA,
                    "Recuperaste tu clave hace poco. Por seguridad, vas a poder activar tu autenticador cuando pasen 72"
                            + " horas."));
        }
        Optional<String> destino = correos.correoParaEnrolar(dsl, usuario);
        if (destino.isEmpty()) {
            return Optional.empty();
        }
        if (entrada.codigoCorreo().isEmpty()) {
            desafio.emitir(usuario, CORREO, destino.get());
            return Optional.of(
                    desafio.entregaPorCorreoConfirmada(usuario)
                            ? ResultadoDeAutenticacion.enrolamientoPendiente()
                            : ResultadoDeAutenticacion.rechazado(
                                    CierreDeIntento.CORREO_NO_ENVIADO,
                                    "No pudimos enviar el codigo. Volve a intentarlo."));
        }
        if (!desafio.validar(usuario, CORREO, entrada.codigoCorreo().get())) {
            return Optional.of(ResultadoDeAutenticacion.rechazado(
                    CodigoError.de(4, 4), "Ese codigo no es valido o vencio. Pedi otro por correo."));
        }
        UUID correlacion = UUID.fromString(entrada.trazaId());
        var emitido = tokens.emitir(
                dsl,
                usuario,
                AlcanceDeCuenta.ENROLAR,
                destino.get(),
                ahora,
                entrada.ip(),
                entrada.agente(),
                correlacion);
        bitacora.registrar(
                dsl,
                BitacoraDeCuenta.Accion.ENROLAMIENTO_INICIADO,
                usuario,
                BitacoraDeCuenta.titular(usuario),
                "Primer ingreso: clave y codigo del correo comprobados",
                Map.of("venceEn", emitido.expiraEn().toString()),
                correlacion,
                ahora);
        return Optional.of(
                ResultadoDeAutenticacion.puedeEnrolar(new PermisoDeEnrolamiento(emitido.token(), emitido.expiraEn())));
    }

    /**
     * CU-196 · Entro con SU autenticador: un pedido vivo de cambiarlo no lo hizo el, o ya no hace falta. Un codigo de
     * respaldo no lo cancela: quien perdio el telefono puede entrar asi mientras espera.
     */
    void alAbrirSesion(DSLContext dsl, UUID usuario, EntradaAutenticacion entrada, OffsetDateTime ahora) {
        boolean conAutenticador = entrada.factorPresentado()
                .filter(valor -> CodigoDeRespaldo.normalizar(valor).isEmpty())
                .isPresent();
        if (conAutenticador
                && factores.tieneTotpConfirmado(dsl, usuario)
                && recuperaciones.cancelarCambioDeFactor(dsl, usuario, ahora)) {
            bitacora.registrar(
                    dsl,
                    BitacoraDeCuenta.Accion.RECUPERACION_CANCELADA,
                    usuario,
                    BitacoraDeCuenta.titular(usuario),
                    "El titular entro con su autenticador: el pedido de cambiarlo se cancela",
                    Map.of("alcance", AlcanceDeCuenta.FACTOR.name()),
                    UUID.fromString(entrada.trazaId()),
                    ahora);
        }
    }
}
