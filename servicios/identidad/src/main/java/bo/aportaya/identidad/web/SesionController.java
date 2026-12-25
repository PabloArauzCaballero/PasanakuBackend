package bo.aportaya.identidad.web;

import bo.aportaya.identidad.aplicacion.CU195RegenerarRespaldos;
import bo.aportaya.identidad.aplicacion.CerrarSesion;
import bo.aportaya.identidad.aplicacion.EmitirAcceso;
import bo.aportaya.identidad.aplicacion.EnrolarTotp;
import bo.aportaya.identidad.aplicacion.RenovarSesion;
import bo.aportaya.identidad.aplicacion.RotarTotp;
import bo.aportaya.identidad.web.generado.SesionApi;
import bo.aportaya.identidad.web.generado.modelo.EntradaConfirmacionTotp;
import bo.aportaya.identidad.web.generado.modelo.EntradaRotacionTotp;
import bo.aportaya.identidad.web.generado.modelo.SalidaCodigosDeRespaldo;
import bo.aportaya.identidad.web.generado.modelo.SalidaConfirmacionTotp;
import bo.aportaya.identidad.web.generado.modelo.SalidaEstadoFactorTotp;
import bo.aportaya.identidad.web.generado.modelo.SalidaInicioEnrolamientoTotp;
import bo.aportaya.identidad.web.generado.modelo.SalidaRenovacion;
import bo.aportaya.plataforma.dominio.SinContextoDeSesion;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.Publico;
import bo.aportaya.plataforma.web.traza.Traza;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code POST /sesion/refrescar}: el backoffice recupera la sesion al recargar (ADR-010).
 *
 * <p>Traduce y delega, como el resto de las paginas: la rotacion, la ventana de gracia y la
 * revocacion por reuso son de {@link RenovarSesion} y de la base. Lo unico que decide aca
 * es el codigo HTTP, despues del {@code COMMIT}: un 401 por reuso deja escrita la revocacion.
 */
@RestController
public class SesionController implements SesionApi {

    private final RenovarSesion refresco;
    private final EmitirAcceso acceso;
    private final CookieDeRefresco cookie;
    private final HttpServletRequest peticion;
    private final HttpServletResponse respuesta;
    private final CerrarSesion cerrarSesion;
    private final bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion sesion;
    private final EnrolarTotp enrolarTotp;
    private final RotarTotp rotarTotp;
    private final CU195RegenerarRespaldos regenerarRespaldos;

    public SesionController(
            RenovarSesion refresco,
            EmitirAcceso acceso,
            CookieDeRefresco cookie,
            HttpServletRequest peticion,
            HttpServletResponse respuesta,
            CerrarSesion cerrarSesion,
            bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion sesion,
            EnrolarTotp enrolarTotp,
            RotarTotp rotarTotp,
            CU195RegenerarRespaldos regenerarRespaldos) {
        this.refresco = refresco;
        this.acceso = acceso;
        this.cookie = cookie;
        this.peticion = peticion;
        this.respuesta = respuesta;
        this.cerrarSesion = cerrarSesion;
        this.sesion = sesion;
        this.enrolarTotp = enrolarTotp;
        this.rotarTotp = rotarTotp;
        this.regenerarRespaldos = regenerarRespaldos;
    }

    @Override
    @org.springframework.web.bind.annotation.RequestMapping(
            method = org.springframework.web.bind.annotation.RequestMethod.POST,
            value = "/sesion/refrescar",
            consumes = org.springframework.http.MediaType.ALL_VALUE)
    @Publico("ADR-010: la credencial es la cookie de refresh, no un token de acceso, que es justo lo que se renueva")
    public ResponseEntity<SalidaRenovacion> renovarSesion(
            bo.aportaya.identidad.web.generado.modelo.EntradaRenovacion entradaRenovacion) {
        Optional<String> cookiePresentada = cookie.leer(peticion);
        String token =
                cookiePresentada.orElseGet(() -> entradaRenovacion == null ? null : entradaRenovacion.getRefresco());
        var renovacion = refresco.renovar(
                token,
                Optional.ofNullable(peticion.getRemoteAddr()).orElse("0.0.0.0"),
                Optional.ofNullable(peticion.getHeader("User-Agent")).orElse("desconocido"),
                Traza.actual());

        if (!renovacion.renovada()) {
            // La cookie se borra: un refresh rechazado no tiene que volver a mandarse.
            if (cookiePresentada.isPresent()) respuesta.addHeader(HttpHeaders.SET_COOKIE, cookie.borrar());
            throw new SinContextoDeSesion("el refresh no es valido (ausente, vencido, revocado o reusado)");
        }

        String rol =
                renovacion.esOperador() ? SesionesController.ROL_DE_OPERADOR : SesionesController.ROL_DE_PARTICIPANTE;
        var emitido = acceso.ejecutar(
                renovacion.usuarioId().orElseThrow(),
                rol,
                SesionesController.NIVEL_POR_OMISION,
                null,
                renovacion.sesionId().orElseThrow());
        var siguiente = renovacion.siguiente().orElseThrow();

        SalidaRenovacion salida = new SalidaRenovacion();
        salida.setAcceso(emitido.token());
        salida.setRol(rol);
        salida.setPermisos(emitido.permisos());
        if (cookiePresentada.isPresent()) {
            return ResponseEntity.ok()
                    .header(HttpHeaders.SET_COOKIE, cookie.emitir(siguiente.token(), siguiente.expiraEn()))
                    .body(salida);
        }
        salida.setRefresco(siguiente.token());
        return ResponseEntity.ok(salida);
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermisoAlternativo({"BACKOFFICE", "OPERADOR", "PORTAL_SOCIO"})
    public ResponseEntity<Void> cerrarSesion() {
        cerrarSesion.ejecutar(sesion.actual().usuarioId(), sesion.idDeLaSesion(), Traza.actual());
        if (cookie.leer(peticion).isPresent()) respuesta.addHeader(HttpHeaders.SET_COOKIE, cookie.borrar());
        return ResponseEntity.noContent().build();
    }

    /**
     * F1.S3.M2: el titular enrola su TOTP. El usuario es el del token; no hay cuerpo. La
     * semilla viaja una sola vez y con {@code Cache-Control: no-store}.
     */
    @Override
    @Permiso("PARTICIPANTE")
    @PermisoAlternativo({"BACKOFFICE", "OPERADOR"})
    public ResponseEntity<SalidaInicioEnrolamientoTotp> iniciarEnrolamientoTotp() {
        Traza.marcarCasoDeUso("CU-04", "enrolar-totp");
        return creado(enrolarTotp.iniciar(sesion.actual()));
    }

    /** L2: whether the holder has a confirmed TOTP; the backoffice guard forces enrolment when it does not. */
    @Override
    @Permiso("PARTICIPANTE")
    @PermisoAlternativo({"BACKOFFICE", "OPERADOR"})
    public ResponseEntity<SalidaEstadoFactorTotp> consultarFactorTotp() {
        Traza.marcarCasoDeUso("CU-04", "estado-totp");
        var salida = new SalidaEstadoFactorTotp();
        salida.setConfirmado(enrolarTotp.confirmado(sesion.actual()));
        salida.setCodigosDeRespaldoDisponibles(regenerarRespaldos.disponibles(sesion.actual()));
        return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "no-store").body(salida);
    }

    /** L2: rotate the TOTP with an inline step-up (a current code of the active factor). The seed travels once. */
    @Override
    @Permiso("PARTICIPANTE")
    @PermisoAlternativo({"BACKOFFICE", "OPERADOR"})
    public ResponseEntity<SalidaInicioEnrolamientoTotp> iniciarRotacionTotp(EntradaRotacionTotp cuerpo) {
        Traza.marcarCasoDeUso("CU-04", "rotar-totp");
        return creado(rotarTotp.iniciar(
                cuerpo.getCodigoActual(),
                sesion.actual(),
                Optional.ofNullable(peticion.getRemoteAddr()).orElse("0.0.0.0"),
                Optional.ofNullable(peticion.getHeader("User-Agent")).orElse("desconocido")));
    }

    /** CU-195: codigos nuevos con un codigo vigente del autenticador; viajan una sola vez. */
    @Override
    @Permiso("BACKOFFICE")
    @PermisoAlternativo("OPERADOR")
    public ResponseEntity<SalidaCodigosDeRespaldo> regenerarCodigosDeRespaldo(EntradaConfirmacionTotp cuerpo) {
        Traza.marcarCasoDeUso("CU-195", "regenerar-respaldo");
        var salida = new SalidaCodigosDeRespaldo();
        salida.setCodigos(regenerarRespaldos.ejecutar(
                cuerpo.getCodigo(),
                sesion.actual(),
                Optional.ofNullable(peticion.getRemoteAddr()).orElse("0.0.0.0"),
                Optional.ofNullable(peticion.getHeader("User-Agent")).orElse("desconocido")));
        return ResponseEntity.status(org.springframework.http.HttpStatus.CREATED)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(salida);
    }

    private static ResponseEntity<SalidaInicioEnrolamientoTotp> creado(EnrolarTotp.Inicio inicio) {
        var salida = new SalidaInicioEnrolamientoTotp();
        salida.setFactorId(inicio.factorId());
        salida.setSemilla(inicio.semillaBase32());
        salida.setUriOtpauth(inicio.uriOtpauth());
        return ResponseEntity.status(org.springframework.http.HttpStatus.CREATED)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(salida);
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermisoAlternativo({"BACKOFFICE", "OPERADOR"})
    public ResponseEntity<SalidaConfirmacionTotp> confirmarEnrolamientoTotp(
            UUID factorId, EntradaConfirmacionTotp cuerpo) {
        Traza.marcarCasoDeUso("CU-04", factorId.toString());
        var confirmacion = enrolarTotp.confirmar(factorId, cuerpo.getCodigo(), sesion.actual());
        var salida = new SalidaConfirmacionTotp();
        salida.setFactorId(confirmacion.factorId());
        salida.setConfirmadoEn(confirmacion.confirmadoEn());
        salida.setCodigosDeRespaldo(confirmacion.codigosDeRespaldo());
        return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "no-store").body(salida);
    }
}
