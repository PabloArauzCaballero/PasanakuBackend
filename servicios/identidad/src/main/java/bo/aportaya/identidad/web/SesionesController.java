package bo.aportaya.identidad.web;

import bo.aportaya.identidad.aplicacion.CU04Autenticar;
import bo.aportaya.identidad.aplicacion.EmitirAcceso;
import bo.aportaya.identidad.aplicacion.EntradaAutenticacion;
import bo.aportaya.identidad.aplicacion.FrenoDeIngreso;
import bo.aportaya.identidad.aplicacion.PisoDeRespuesta;
import bo.aportaya.identidad.aplicacion.RenovarSesion;
import bo.aportaya.identidad.dominio.AtaduraDeEvidencia;
import bo.aportaya.identidad.dominio.PoliticaDeIntentos;
import bo.aportaya.identidad.dominio.ResultadoDeAutenticacion;
import bo.aportaya.identidad.web.generado.SesionesApi;
import bo.aportaya.identidad.web.generado.modelo.PermisoDeEnrolamiento;
import bo.aportaya.identidad.web.generado.modelo.SalidaAutenticacion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.web.seguridad.Publico;
import bo.aportaya.plataforma.web.traza.Traza;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * La pagina traduce y delega. Sin {@code if} de negocio, sin calculos, sin SQL y sin
 * transaccion.
 *
 * <p>Lo unico que decide aca es el codigo HTTP, y a partir de un resultado que el
 * organismo ya cerro: convertir el rechazo en {@code 422} DESPUES del {@code COMMIT}
 * es lo que deja escrito el intento fallido.
 */
@RestController
public class SesionesController implements SesionesApi {

    /**
     * El rol con el que se abre una sesion de la app.
     *
     * <p>Los roles de operador no se toman de aca: viajan como permisos efectivos dentro
     * del token, calculados de las asignaciones vigentes. Este es el piso —lo que
     * cualquiera con cuenta puede hacer— y por eso es fijo.
     */
    static final String ROL_DE_PARTICIPANTE = "PARTICIPANTE";

    /**
     * El rol con el que abre sesion un operador, a efectos de politicas de fila.
     *
     * <p>Es el que `fn_seg_rol_privilegiado()` reconoce. Sin esto, la sesion de un
     * operador salia con rol de participante y las politicas —que miran `app.rol`— no
     * le dejaban ver mas que lo suyo: el backoffice devolvia listas vacias, sin un
     * solo error, y parecia que no habia datos.
     *
     * <p>Es un solo rol para los tres ambitos privilegiados a proposito: distinguir
     * BACKOFFICE de CUMPLIMIENTO y AUDITOR en la fila es un refinamiento con su
     * propio ADR. Lo que autoriza cada operacion sigue siendo el permiso del token,
     * que se calcula de las asignaciones vigentes y es distinto para cada persona.
     */
    static final String ROL_DE_OPERADOR = "BACKOFFICE";

    /** El nivel de diligencia lo actualiza cumplimiento; al abrir sesion se parte del piso. */
    static final String NIVEL_POR_OMISION = "SIMPLIFICADA";

    private final CU04Autenticar cu04;
    private final bo.aportaya.identidad.aplicacion.CU04StepUp stepUp;
    private final bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion sesion;
    private final EmitirAcceso acceso;
    private final PoliticaDeIntentos politica;
    private final Duration vigenciaDeSesion;
    private final HttpServletRequest peticion;
    private final RenovarSesion refresco;
    private final CookieDeRefresco cookie;
    private final PisoDeRespuesta piso;

    public SesionesController(
            CU04Autenticar cu04,
            bo.aportaya.identidad.aplicacion.CU04StepUp stepUp,
            bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion sesion,
            EmitirAcceso acceso,
            HttpServletRequest peticion,
            RenovarSesion refresco,
            CookieDeRefresco cookie,
            @Value("${aportaya.acceso.intentos-maximos}") int intentosMaximos,
            @Value("${aportaya.acceso.duracion-bloqueo}") Duration duracionDelBloqueo,
            @Value("${aportaya.acceso.vigencia-sesion}") Duration vigenciaDeSesion,
            @Value("${aportaya.identidad.sin-enumeracion.piso-ms:0}") long pisoMs) {
        this.piso = new PisoDeRespuesta(pisoMs);
        this.cu04 = cu04;
        this.stepUp = stepUp;
        this.sesion = sesion;
        this.acceso = acceso;
        this.peticion = peticion;
        this.refresco = refresco;
        this.cookie = cookie;
        this.politica = new PoliticaDeIntentos(intentosMaximos, duracionDelBloqueo);
        this.vigenciaDeSesion = vigenciaDeSesion;
    }

    @Override
    @Publico("CU-04: el ingreso es el momento en que todavia no hay sesion")
    public ResponseEntity<SalidaAutenticacion> autenticar(
            bo.aportaya.identidad.web.generado.modelo.EntradaAutenticacion cuerpo) {
        // El telefono es dato personal: no va al MDC ni a ningun log (regla 90.2.1). Se marca el caso, no la persona.
        Traza.marcarCasoDeUso("CU-04", "ingreso");

        long inicio = piso.iniciar();
        ResultadoDeAutenticacion resultado = cu04.ejecutar(mapear(cuerpo), politica);
        if (FrenoDeIngreso.ocultaSiLaClaveEstaba(resultado)) {
            // Ya sin transaccion ni conexion: la clave buena hace mas trabajo que la mala, y no se tiene que notar.
            piso.completar(inicio);
        }

        if (!resultado.exitoso()) {
            throw new ErrorDeNegocio(resultado.codigo().orElseThrow(), resultado.mensaje());
        }
        SalidaAutenticacion salida = mapear(resultado);
        var respuesta = ResponseEntity.ok();
        // ADR-010: el backoffice (WEB) recibe ademas el refresh en una cookie httpOnly. La
        // app no: guarda el bearer en el almacen seguro del telefono.
        String plataforma =
                cuerpo.getPlataforma() != null ? cuerpo.getPlataforma().getValue() : "ANDROID";
        boolean web = "WEB".equals(plataforma);
        if (salida.getTokenAcceso() != null) {
            var emitido = refresco.emitir(
                    resultado.usuarioId().orElseThrow(),
                    resultado.sesionId().orElseThrow(),
                    OrigenDeLaPeticion.real(peticion),
                    Optional.ofNullable(peticion.getHeader("User-Agent")).orElse("desconocido"),
                    Traza.actual());
            if (web) {
                respuesta.header(HttpHeaders.SET_COOKIE, cookie.emitir(emitido.token(), emitido.expiraEn()));
            } else {
                salida.setTokenRefresco(emitido.token());
            }
        }
        return respuesta.header(HttpHeaders.CACHE_CONTROL, "no-store").body(salida);
    }

    /** Tambien con la cuenta suspendida, solo para pagar su cuota: lo decide el caso de uso (CU-134, D-10). */
    @Override
    @bo.aportaya.plataforma.web.seguridad.PermitidoEnRestriccion
    @bo.aportaya.plataforma.web.seguridad.Permiso("PARTICIPANTE")
    @bo.aportaya.plataforma.web.seguridad.PermisoAlternativo({"BACKOFFICE", "OPERADOR", "PORTAL_SOCIO"})
    public ResponseEntity<bo.aportaya.identidad.web.generado.modelo.SalidaDesafioDeStepUp> abrirDesafioDeStepUp(
            java.util.UUID idempotencyKey, bo.aportaya.identidad.web.generado.modelo.EntradaDesafioDeStepUp cuerpo) {
        Traza.marcarCasoDeUso("CU-04", cuerpo.getProposito().getValue());
        String proposito = cuerpo.getProposito().getValue();
        // REV-13 M1: la evidencia ADMIN es de OPERADOR (contrato step-up-jwt.md §v2). La ruta admite participantes
        // (RETIRO, CAMBIO_CUENTA), asi que la funcion se valida aca, en el servidor: un participante no obtiene una
        // evidencia firmada de operador, ni con atadura ni sin ella (regla 90.1.4). 403 sin detalle, como siempre.
        if (AtaduraDeEvidencia.PROPOSITO.equals(proposito)
                && !ROL_DE_OPERADOR.equals(sesion.actual().rol())
                && !bo.aportaya.identidad.dominio.PerfilDeAcceso.ROL_DE_OPERADOR_SIN_DATOS.equals(
                        sesion.actual().rol())) {
            throw new org.springframework.security.access.AccessDeniedException("step-up ADMIN sin rol de operador");
        }
        // Step-up v2 (R10-03): los cinco campos de atadura, o ninguno (v1). Se validan en el dominio, todo-o-nada.
        var atadura = AtaduraDeEvidencia.de(
                proposito,
                cuerpo.getAudiencia() != null ? cuerpo.getAudiencia().getValue() : null,
                cuerpo.getActo() != null ? cuerpo.getActo().getValue() : null,
                cuerpo.getRecurso() != null ? cuerpo.getRecurso().toString() : null,
                cuerpo.getMonto(),
                cuerpo.getMoneda() != null ? cuerpo.getMoneda().getValue() : null);
        // F1.L4.M17: la ligadura de un retiro (cuenta, destino, monto, moneda, clave), los cinco o ninguno.
        var li = cuerpo.getLigadura();
        var ligadura = bo.aportaya.identidad.dominio.LigaduraDeRetiro.de(
                proposito,
                li == null ? null : li.getCuentaBilleteraId().toString(),
                li == null ? null : li.getInstrumentoDestinoId().toString(),
                li == null ? null : li.getMonto(),
                li == null ? null : li.getMoneda().getValue(),
                li == null ? null : li.getClaveIdempotencia());
        var d = ligadura.isPresent()
                ? stepUp.abrir(proposito, atadura, ligadura, sesion.actual())
                : atadura.isPresent()
                        ? stepUp.abrir(proposito, atadura, sesion.actual())
                        : stepUp.abrir(proposito, sesion.actual());
        var salida = new bo.aportaya.identidad.web.generado.modelo.SalidaDesafioDeStepUp();
        salida.setDesafioId(d.id());
        salida.setExpiraEn(d.expiraEn().atOffset(java.time.ZoneOffset.UTC));
        if (d.tipoDeFactor() != null) {
            salida.setTipoDeFactor(
                    bo.aportaya.identidad.web.generado.modelo.SalidaDesafioDeStepUp.TipoDeFactorEnum.fromValue(
                            d.tipoDeFactor()));
        }
        return ResponseEntity.status(org.springframework.http.HttpStatus.CREATED)
                .body(salida);
    }

    /** Tambien con la cuenta suspendida, solo para pagar su cuota: lo decide el caso de uso (CU-134, D-10). */
    @Override
    @bo.aportaya.plataforma.web.seguridad.PermitidoEnRestriccion
    @bo.aportaya.plataforma.web.seguridad.Permiso("PARTICIPANTE")
    @bo.aportaya.plataforma.web.seguridad.PermisoAlternativo({"BACKOFFICE", "OPERADOR", "PORTAL_SOCIO"})
    public ResponseEntity<bo.aportaya.identidad.web.generado.modelo.SalidaEvidenciaDeStepUp> verificarDesafioDeStepUp(
            java.util.UUID desafioId, bo.aportaya.identidad.web.generado.modelo.EntradaVerificacionDeStepUp cuerpo) {
        Traza.marcarCasoDeUso("CU-04", desafioId.toString());
        var e = stepUp.verificar(desafioId, cuerpo.getFactor().getValor(), sesion.actual());
        var salida = new bo.aportaya.identidad.web.generado.modelo.SalidaEvidenciaDeStepUp();
        salida.setEvidencia(e.jwt());
        salida.setExpiraEn(e.expiraEn().atOffset(java.time.ZoneOffset.UTC));
        salida.setJti(e.jti());
        return ResponseEntity.ok(salida);
    }

    private EntradaAutenticacion mapear(bo.aportaya.identidad.web.generado.modelo.EntradaAutenticacion cuerpo) {
        return new EntradaAutenticacion(
                identificador(cuerpo),
                cuerpo.getCredencial() != null ? cuerpo.getCredencial().toCharArray() : new char[0],
                cuerpo.getHuellaDispositivo(),
                cuerpo.getPlataforma() != null ? cuerpo.getPlataforma().getValue() : "ANDROID",
                OrigenDeLaPeticion.real(peticion),
                Optional.ofNullable(peticion.getHeader("User-Agent")).orElse("desconocido"),
                Traza.actual(),
                Optional.ofNullable(cuerpo.getFactor())
                        .map(bo.aportaya.identidad.web.generado.modelo.FactorPresentado::getValor),
                false,
                vigenciaDeSesion,
                Optional.ofNullable(cuerpo.getCodigoCorreo()));
    }

    /**
     * El telefono o el correo, exactamente uno (contrato {@code EntradaAutenticacion}).
     * Ninguno o los dos es una entrada mal formada: sale 400 AP-VAL-02 por el manejador
     * global, nunca un 500 ni un 422 que parezca una credencial mala.
     */
    private static String identificador(bo.aportaya.identidad.web.generado.modelo.EntradaAutenticacion cuerpo) {
        boolean hayTelefono = cuerpo.getTelefonoE164() != null;
        boolean hayCorreo = cuerpo.getCorreo() != null && !cuerpo.getCorreo().isBlank();
        if (hayTelefono == hayCorreo) {
            throw new jakarta.validation.ConstraintViolationException(
                    "telefonoE164 o correo, exactamente uno", java.util.Set.of());
        }
        return hayTelefono ? cuerpo.getTelefonoE164() : cuerpo.getCorreo();
    }

    /**
     * La respuesta, con el token cuando la sesion quedo abierta.
     *
     * <p>Si todavia falta el segundo factor **no se emite token**, y no es un detalle:
     * un token emitido antes del factor es una sesion completa que alguien obtuvo con
     * media credencial.
     */
    private SalidaAutenticacion mapear(ResultadoDeAutenticacion resultado) {
        SalidaAutenticacion salida =
                new SalidaAutenticacion(resultado.requiereFactorAdicional(), resultado.dispositivoConfiable());
        resultado.sesionId().ifPresent(salida::setSesionId);
        resultado.expiraEn().ifPresent(salida::setExpiraEn);

        // CU-194: el permiso de enrolamiento no es un token de acceso ni abre sesion: ni token ni cookie en esta
        // respuesta.
        resultado
                .enrolamiento()
                .ifPresent(permiso ->
                        salida.setEnrolamiento(new PermisoDeEnrolamiento(permiso.token(), permiso.venceEn())));

        if (!resultado.requiereFactorAdicional()) {
            resultado
                    .usuarioId()
                    .map(usuario -> acceso.ejecutar(
                            usuario,
                            resultado.esOperador() ? ROL_DE_OPERADOR : ROL_DE_PARTICIPANTE,
                            NIVEL_POR_OMISION,
                            null,
                            resultado.sesionId().orElseThrow()))
                    .ifPresent(emitido -> salida.setTokenAcceso(emitido.token()));
        }
        return salida;
    }
}
