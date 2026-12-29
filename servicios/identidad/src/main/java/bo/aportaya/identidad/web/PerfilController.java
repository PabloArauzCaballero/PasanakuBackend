package bo.aportaya.identidad.web;

import bo.aportaya.identidad.aplicacion.CU07FotoDePerfil;
import bo.aportaya.identidad.aplicacion.ComprobarVerificacionDeCorreo;
import bo.aportaya.identidad.aplicacion.ConsultarMiPerfil;
import bo.aportaya.identidad.aplicacion.ConsultarNombreDelTitular;
import bo.aportaya.identidad.aplicacion.ConsultarPersonasParaCribado;
import bo.aportaya.identidad.aplicacion.ConsultarTitulares;
import bo.aportaya.identidad.aplicacion.ConsumirInvitacion;
import bo.aportaya.identidad.aplicacion.EmitirTokenDeAlta;
import bo.aportaya.identidad.web.generado.modelo.ConsultaDeNombreDelTitular;
import bo.aportaya.identidad.web.generado.modelo.ConsultaDeTitulares;
import bo.aportaya.identidad.web.generado.modelo.ConsultaParaCribado;
import bo.aportaya.identidad.web.generado.modelo.CorreoAComprobar;
import bo.aportaya.identidad.web.generado.modelo.MiPerfil;
import bo.aportaya.identidad.web.generado.modelo.NombreDelTitular;
import bo.aportaya.identidad.web.generado.modelo.PersonaParaCribado;
import bo.aportaya.identidad.web.generado.modelo.PersonasParaCribado;
import bo.aportaya.identidad.web.generado.modelo.TitularDeExpediente;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

/**
 * El perfil propio (CU-07) y las dos rutas internas que {@code kyc} le pide a identidad (H4.S3.M4).
 *
 * <p>Vive aparte de {@link UsuariosController} por tamano (el barrido corta en 300 lineas). Hasta el corte se llamaba
 * {@code ExpedienteController} y atendia tambien la subida de fotos, el estado de la verificacion, la fecha del
 * documento y la verificacion diferida: esas cuatro se mudaron a {@code kyc} con la misma ruta publica.
 */
public abstract class PerfilController extends InvitacionesController {

    private final SesionDeLaPeticion sesion;
    private final ConsultarMiPerfil miPerfil;
    private CU07FotoDePerfil fotoDePerfil;
    private ConsultarTitulares titulares;
    private ConsultarNombreDelTitular nombreDelTitular;
    private ComprobarVerificacionDeCorreo comprobacionDeCorreo;
    private OperadorQueOrigina operador;
    private ConsultarPersonasParaCribado cribado;

    /** El token que devuelve el alta y autoriza las fotos de ESA persona (las valida kyc); lo emite la subclase. */
    protected final EmitirTokenDeAlta tokenDeAlta;

    protected PerfilController(
            ConsumirInvitacion consumo,
            SesionDeLaPeticion sesion,
            HttpServletRequest peticion,
            ConsultarMiPerfil miPerfil,
            EmitirTokenDeAlta tokenDeAlta) {
        super(consumo, sesion, peticion);
        this.miPerfil = miPerfil;
        this.sesion = sesion;
        this.tokenDeAlta = tokenDeAlta;
    }

    /** CU-07: el correo de la propia cuenta. Sin id en la ruta: sale de la sesion. */
    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<MiPerfil> consultarMiPerfil() {
        Traza.marcarCasoDeUso("CU-07", "mi-perfil");
        var p = miPerfil.ejecutar(sesion.actual());
        var salida = new MiPerfil(
                p.usuarioId(), p.correoVerificado(), MiPerfil.EstadoDeCuentaEnum.fromValue(p.estadoDeCuenta()));
        salida.setCorreo(p.correo());
        salida.setNombreVisible(p.nombreVisible());
        salida.setNombreCompleto(p.nombreCompleto());
        salida.setTelefono(p.telefono());
        salida.setTieneFotoDePerfil(p.tieneFotoDePerfil());
        return ResponseEntity.ok(salida);
    }

    /**
     * Por setter y no por constructor: {@link UsuariosController} ya recibe muchas dependencias y vive
     * al borde de las 300 lineas. Spring lo inyecta antes de atender cualquier peticion.
     */
    @Autowired
    void conFotoDePerfil(CU07FotoDePerfil fotoDePerfil) {
        this.fotoDePerfil = fotoDePerfil;
    }

    /** La ruta interna para nucleo-financiero (CU-15), por setter por la misma razon. */
    @Autowired
    void conNombreDelTitular(ConsultarNombreDelTitular nombreDelTitular) {
        this.nombreDelTitular = nombreDelTitular;
    }

    /** Las dos piezas de las rutas internas para kyc, por setter por la misma razon. */
    @Autowired
    void conRutasParaKyc(
            ConsultarTitulares titulares,
            ComprobarVerificacionDeCorreo comprobacionDeCorreo,
            OperadorQueOrigina operador) {
        this.titulares = titulares;
        this.comprobacionDeCorreo = comprobacionDeCorreo;
        this.operador = operador;
    }

    /** La ruta interna para cumplimiento, por setter por la misma razon. */
    @Autowired
    void conRutasParaCumplimiento(ConsultarPersonasParaCribado cribado) {
        this.cribado = cribado;
    }

    /** CU-07: la foto de perfil propia. Sin id en la ruta: sale de la sesion. */
    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<Void> cambiarMiFotoDePerfil(MultipartFile archivo) {
        Traza.marcarCasoDeUso("CU-07", "foto-de-perfil");
        try (var datos = archivo.getInputStream()) { // se cierra tambien ante un rechazo
            fotoDePerfil.cambiar(sesion.actual(), datos, archivo.getSize(), archivo.getOriginalFilename());
        } catch (java.io.IOException e) {
            throw new bo.aportaya.plataforma.dominio.ErrorDeDominio(
                    "Se corto la subida de la foto. Probá de nuevo.", e);
        }
        return ResponseEntity.noContent().build();
    }

    /** Los bytes, por el servicio dueno: el almacen no es publico (ADR-034). 404 sin cuerpo si no hay foto. */
    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<org.springframework.core.io.Resource> verMiFotoDePerfil() {
        return fotoDePerfil
                .ver(sesion.actual())
                .map(contenido -> ResponseEntity.ok()
                        .contentType(org.springframework.http.MediaType.parseMediaType(
                                contenido.tipoMime() == null ? "application/octet-stream" : contenido.tipoMime()))
                        .contentLength(contenido.bytes())
                        // Es la cara de alguien: no se queda en caches compartidas.
                        .header("Cache-Control", "private, no-store")
                        .body((org.springframework.core.io.Resource)
                                new org.springframework.core.io.InputStreamResource(contenido.datos())))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /**
     * H4.S3.M4 (AMB-F10) · nombre y contacto de los titulares de unos expedientes, SOLO para la identidad de servicio de
     * kyc. Cada persona devuelta deja su lectura en {@code comun.registro_acceso_datos} (90.2.7), a nombre del operador
     * que la origino en kyc y que acredita {@code Token-Del-Operador} (P-F6-2, {@link OperadorQueOrigina}).
     */
    @Override
    @Permiso("SERVICIO_KYC")
    public ResponseEntity<List<TitularDeExpediente>> consultarTitulares(
            String tokenDelOperador, ConsultaDeTitulares cuerpo) {
        Traza.marcarCasoDeUso("CU-02", "titulares-para-kyc");
        var leidos = titulares.ejecutar(cuerpo.getUsuarioIds(), ip(), operador.de(tokenDelOperador)).stream()
                .map(t -> new TitularDeExpediente(t.usuarioId(), t.nombres(), t.apellidos())
                        .telefono(t.telefono())
                        .correo(t.correo())
                        .fechaNacimiento(t.fechaNacimiento())
                        .edad(t.edad()))
                .toList();
        return ResponseEntity.ok(leidos);
    }

    /** CU-15 · el nombre que nucleo-financiero imprime en el extracto; nada mas que el nombre. */
    @Override
    @Permiso("SERVICIO_NUCLEO_FINANCIERO")
    public ResponseEntity<NombreDelTitular> consultarNombreDelTitular(
            String tokenDelOperador, ConsultaDeNombreDelTitular cuerpo) {
        Traza.marcarCasoDeUso("CU-15", "nombre-del-titular");
        return nombreDelTitular
                .ejecutar(cuerpo.getUsuarioId(), ip(), operador.de(tokenDelOperador))
                .map(n -> ResponseEntity.ok(new NombreDelTitular(cuerpo.getUsuarioId(), n)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** Condicion 125 (CU-143): lo que cumplimiento compara con las listas. Solo su identidad de servicio. */
    @Override
    @Permiso("SERVICIO_CUMPLIMIENTO")
    public ResponseEntity<PersonasParaCribado> consultarPersonasParaCribado(ConsultaParaCribado cuerpo) {
        Traza.marcarCasoDeUso("CU-143", "personas-para-cribado");
        var ids = cuerpo.getUsuarioIds();
        var leidas = ids == null || ids.isEmpty()
                ? cribado.despuesDe(cuerpo.getDespuesDe(), cuerpo.getLimite(), ip(), sesion.actual())
                : cribado.de(ids, ip(), sesion.actual());
        var salida = new PersonasParaCribado();
        leidas.forEach(p -> salida.addPersonasItem(
                new PersonaParaCribado(p.usuarioId(), p.nombreCompleto()).fechaNacimiento(p.nacimiento())));
        return ResponseEntity.ok(salida);
    }

    /**
     * H4.S3.M4 (AMB-F5) · antes de guardar un borrador, kyc pregunta si ese codigo de correo ya se confirmo y es de
     * ese correo. 204 o el mismo AP-CU01-09 para todo lo demas. Solo la identidad de servicio de kyc.
     */
    @Override
    @Permiso("SERVICIO_KYC")
    public ResponseEntity<Void> comprobarVerificacionDeCorreo(UUID verificacionId, CorreoAComprobar cuerpo) {
        Traza.marcarCasoDeUso("CU-01", "comprobar-correo-para-kyc");
        comprobacionDeCorreo.ejecutar(verificacionId, cuerpo.getCorreo(), sesion.actual());
        return ResponseEntity.noContent().build();
    }
}
