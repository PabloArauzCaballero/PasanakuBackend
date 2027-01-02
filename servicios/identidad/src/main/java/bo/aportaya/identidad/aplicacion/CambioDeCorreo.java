package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.CorreoDeAccesoRepositorio;
import bo.aportaya.identidad.infraestructura.CorreoDelPerfilRepositorio;
import bo.aportaya.identidad.infraestructura.CredencialRepositorio;
import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import bo.aportaya.identidad.infraestructura.VerificacionCorreoRepositorio;
import bo.aportaya.identidad.infraestructura.VinculoDeCorreoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** CU-09 §6 · la escritura: el correo, la prueba, el rastro de auditoria y el aviso a notificaciones, todo junto. */
@Service
public class CambioDeCorreo {

    static final String HECHO = "identidad.persona_correo_cambiado";
    private static final String ACCION_AL_CAMBIAR = "CORREO_CAMBIADO";
    private static final String ACCION_AL_AGREGAR = "CORREO_AGREGADO";
    private static final String MOTIVO_DEL_CORTE = "cambio de correo del titular";

    private final Datos datos;
    private final AccesoRepositorio accesos;
    private final UsuarioRepositorio usuarios;
    private final CorreoDeAccesoRepositorio correos;
    private final CorreoDelPerfilRepositorio perfil;
    private final VerificacionCorreoRepositorio verificaciones;
    private final VinculoDeCorreoRepositorio vinculos = new VinculoDeCorreoRepositorio();
    private final CorreoDeContacto contacto;
    private final CredencialRepositorio credenciales;
    private final Outbox outbox;
    private final Reloj reloj;

    public CambioDeCorreo(
            Datos datos,
            AccesoRepositorio accesos,
            UsuarioRepositorio usuarios,
            CorreoDeAccesoRepositorio correos,
            CorreoDelPerfilRepositorio perfil,
            VerificacionCorreoRepositorio verificaciones,
            CorreoDeContacto contacto,
            CredencialRepositorio credenciales,
            Outbox outbox,
            Reloj reloj) {
        this.datos = datos;
        this.accesos = accesos;
        this.usuarios = usuarios;
        this.correos = correos;
        this.perfil = perfil;
        this.verificaciones = verificaciones;
        this.contacto = contacto;
        this.credenciales = credenciales;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    /** Solo la persona sobre su cuenta habilitada: el correo del personal lo administra otra persona (CU-194). */
    @Transactional(readOnly = true)
    public void exigirCuentaPropia(ContextoSesion ctx) {
        datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> {
                    FirmaSegunLaCuenta.exigir(dsl, accesos, ctx.usuarioId());
                    if (usuarios.perfilDe(dsl, ctx.usuarioId()).esOperador()) {
                        throw new ErrorDeNegocio(
                                CodigoError.de(9, 15), "El correo de esta cuenta no se cambia desde aca.");
                    }
                    return null;
                }));
    }

    @Transactional(readOnly = true)
    public Optional<String> verificadoDe(ContextoSesion ctx) {
        return datos.conContexto(
                ctx, dsl -> Datos.comoSistema(dsl, () -> correos.correoVerificadoDe(dsl, ctx.usuarioId())));
    }

    /**
     * Cambia el correo, cierra las demas sesiones como el cambio de clave y deja pedidos los avisos.
     *
     * @return el correo de antes solo si hay que avisarle desde aca: sin llaves de contacto notificaciones no lo puede leer
     */
    @Transactional
    public Optional<String> aplicar(UUID verificacionId, String correo, ContextoSesion ctx) {
        UUID persona = ctx.usuarioId();
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> {
                    accesos.serializarPorUsuario(dsl, persona);
                    Optional<String> anterior = correos.correoVerificadoDe(dsl, persona);
                    if (vinculos.esDeOtraCuenta(dsl, correo, persona)) {
                        throw new ErrorDeNegocio(CodigoError.de(1, 9), "El codigo no es correcto.");
                    }
                    perfil.guardar(dsl, persona, correo);
                    verificaciones.vincularAlAlta(dsl, verificacionId, correo, persona, ahora);
                    perfil.anularCodigosDeClave(dsl, persona, ahora);
                    contacto.sincronizar(dsl, persona, ctx.traza());
                    credenciales.cerrarSesiones(
                            dsl, persona, Optional.ofNullable(ctx.sesion()), MOTIVO_DEL_CORTE, ahora);
                    contacto.avisarCambio(dsl, persona, anterior, ctx.traza());
                    var accion = anterior.isPresent() ? ACCION_AL_CAMBIAR : ACCION_AL_AGREGAR;
                    outbox.emitir(
                            dsl,
                            new EventoDominio(
                                    HECHO,
                                    "usuario",
                                    persona,
                                    Map.of(
                                            "version",
                                            "1",
                                            "accion",
                                            String.valueOf(accion),
                                            "actorId",
                                            persona.toString(),
                                            "actorRol",
                                            BitacoraDeCuenta.ROL_DEL_TITULAR,
                                            "origen",
                                            "APP_MOVIL",
                                            "afectadoId",
                                            persona.toString(),
                                            "motivo",
                                            "La persona lo confirmo desde su perfil (CU-09)",
                                            "ocurridoEn",
                                            ahora.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)),
                                    UUID.fromString(ctx.traza().id())));
                    return anterior.filter(casilla -> !contacto.encendido());
                }));
    }
}
