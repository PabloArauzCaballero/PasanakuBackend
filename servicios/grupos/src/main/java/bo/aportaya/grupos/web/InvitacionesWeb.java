package bo.aportaya.grupos.web;

import bo.aportaya.grupos.aplicacion.CU69Enlace;
import bo.aportaya.grupos.aplicacion.CU69Invitar;
import bo.aportaya.grupos.aplicacion.Consultas;
import bo.aportaya.grupos.dominio.AdmisionSinConfirmar;
import bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.grupos.web.generado.modelo.DetalleEnlaceInvitacion;
import bo.aportaya.grupos.web.generado.modelo.EntradaAceptacionInvitacion;
import bo.aportaya.grupos.web.generado.modelo.EntradaEnlaceInvitacion;
import bo.aportaya.grupos.web.generado.modelo.EntradaInvitacion;
import bo.aportaya.grupos.web.generado.modelo.SalidaAceptacionInvitacion;
import bo.aportaya.grupos.web.generado.modelo.SalidaInvitacion;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Coordina identidad y grupos antes de las transacciones del enlace de CU-69. */
@Component
public class InvitacionesWeb {
    private final CU69Invitar cu69;
    private final CU69Enlace enlaces;
    private final Consultas consultas;
    private final HechosDeOtrosServicios afuera;
    private final SesionDeLaPeticion sesion;
    private final HttpServletRequest peticion;
    private final int topeDeReenvios;
    private final boolean admisionHumanaObligatoria;

    /** Comportamiento de TEST: aceptar por enlace sigue creando el participante (interruptor apagado). */
    public InvitacionesWeb(
            CU69Invitar cu69,
            CU69Enlace enlaces,
            Consultas consultas,
            HechosDeOtrosServicios afuera,
            SesionDeLaPeticion sesion,
            HttpServletRequest peticion,
            int topeDeReenvios) {
        this(cu69, enlaces, consultas, afuera, sesion, peticion, topeDeReenvios, false);
    }

    @Autowired
    public InvitacionesWeb(
            CU69Invitar cu69,
            CU69Enlace enlaces,
            Consultas consultas,
            HechosDeOtrosServicios afuera,
            SesionDeLaPeticion sesion,
            HttpServletRequest peticion,
            @Value("${aportaya.grupo.tope-de-reenvios-de-invitacion}") int topeDeReenvios,
            @Value("${aportaya.grupos.admision.humana-obligatoria}") boolean admisionHumanaObligatoria) {
        this.admisionHumanaObligatoria = admisionHumanaObligatoria;
        this.cu69 = cu69;
        this.enlaces = enlaces;
        this.consultas = consultas;
        this.afuera = afuera;
        this.sesion = sesion;
        this.peticion = peticion;
        this.topeDeReenvios = topeDeReenvios;
    }

    /**
     * Resuelve identidad fuera de la transaccion y emite el enlace con la clave del cliente: reintentar
     * recupera el mismo enlace. Si la invitacion no llega a existir, el enlace emitido se revoca.
     *
     * <p>Todo numero sigue el mismo camino y recibe la misma respuesta: se emite siempre, porque ahi cuenta
     * {@code identidad} el tope de quien invita ({@code AP-CU69-08}), y no se averigua si ese numero tiene cuenta ni si ya
     * integra el grupo. Eso se comprueba cuando la persona invitada usa el enlace, en su propia sesion.
     */
    public SalidaInvitacion invitar(UUID grupoId, UUID clave, EntradaInvitacion cuerpo) {
        var ctx = sesion.actual();
        cu69.comprobarEmisor(grupoId, ctx);
        String telefono = cuerpo.getTelefonoInvitado();
        // Sin respuesta no se sabe si pidio no recibir mensajes: no se envia nada y se dice, en vez de un 201 que no
        // creo
        // nada (TEST, 2026-12-25). No revela nada de esa persona: depende de notificaciones, no de quien se invita.
        boolean suprimido = afuera.contactoSuprimidoSiResponde(telefono, "INVITACION_GRUPO", ctx.usuarioId())
                .orElseThrow(() -> new ServicioNoDisponible(
                        CodigoError.de(69, 20), "No pudimos crear la invitación ahora, probá en un minuto.", 30));
        var token = afuera.tokenDeInvitacion(clave, grupoId, cuerpo.getCanal().getValue(), telefono, ctx.usuarioId());
        CU69Invitar.Resultado salida;
        try {
            salida = cu69.invitar(
                    new CU69Invitar.EntradaInvitacion(
                            grupoId,
                            telefono,
                            cuerpo.getNombreSugerido(),
                            cuerpo.getCanal().getValue(),
                            suprimido,
                            topeDeReenvios,
                            token.tokenId(),
                            token.expiraEn()),
                    ctx);
        } catch (ErrorDeNegocio rechazada) {
            // Un enlace emitido que no llego a ser invitacion no debe quedar vivo sin dueno.
            // El 69-06 es otra invitacion con esa clave: ese enlace SI tiene dueno.
            if (!"AP-CU69-06".equals(rechazada.codigo().valor())) {
                afuera.revocarTokenDeInvitacion(token.tokenId(), ctx.usuarioId());
            }
            throw rechazada;
        }
        var respuesta = new SalidaInvitacion();
        respuesta.setInvitacionId(salida.invitacionId());
        respuesta.setMensaje(salida.mensaje());
        respuesta.setToken(token.token());
        respuesta.setExpiraEn(token.expiraEn());
        respuesta.setEnlace("aportaya://unirse/" + token.tokenId() + "." + token.token());
        return respuesta;
    }

    public DetalleEnlaceInvitacion consultar(EntradaEnlaceInvitacion cuerpo) {
        var datos = enlaces.datosDe(cuerpo.getTokenId(), sesion.actual());
        exigirEnlaceValido(cuerpo.getTokenId(), cuerpo.getToken(), datos.telefono(), "NINGUNO");
        return new DetalleEnlaceInvitacion()
                .grupoId(datos.grupoId())
                .nombre(datos.nombre())
                .montoAporte(datos.montoAporte().toPlainString())
                .moneda(datos.moneda())
                .periodicidad(datos.periodicidad())
                .reglamento(datos.reglamento())
                .hashReglamento(datos.hashReglamento());
    }

    public SalidaAceptacionInvitacion aceptar(UUID clave, EntradaAceptacionInvitacion cuerpo) {
        var ctx = sesion.actual();
        if (admisionHumanaObligatoria) {
            enlaces.exigirQueNoIntegre(cuerpo.getTokenId(), ctx);
            // Interruptor aportaya.grupos.admision.humana-obligatoria: esta puerta crea al participante ACTIVO sin
            // expediente humano. No se toca nada (ni se valida ni se consume el enlace): el canje es el camino.
            throw new ErrorDeNegocio(
                    CodigoError.de(69, 10),
                    "Este grupo exige admision humana: usa el canje de la invitacion; tu solicitud queda pendiente de backoffice.");
        }
        // Un reintento con la misma Idempotency-Key devuelve la participación original (regla 96.3.3); el enlace
        // ya está consumido y revalidarlo daría un 422 por algo que sí salió bien.
        var repetida = enlaces.repeticion(cuerpo.getTokenId(), clave, ctx);
        if (repetida.isPresent()) {
            return new SalidaAceptacionInvitacion()
                    .grupoId(repetida.get().grupoId())
                    .participanteId(repetida.get().participanteId());
        }
        // Antes que los requisitos para entrar: quien ya esta adentro no los tiene que cumplir otra vez.
        enlaces.exigirQueNoIntegre(cuerpo.getTokenId(), ctx);
        var datos = enlaces.datosDe(cuerpo.getTokenId(), ctx);
        exigirEnlaceValido(cuerpo.getTokenId(), cuerpo.getToken(), datos.telefono(), datos.kycMinimo());
        var restriccion = afuera.restriccion(ctx.usuarioId());
        if (!restriccion.confirmada()) throw AdmisionSinConfirmar.alEntrar();
        if (restriccion.vigente()) {
            throw new ErrorDeNegocio(CodigoError.de(68, 1), "Tenés una restricción vigente.");
        }
        // La etapa minima del grupo y el desbloqueo de la etapa propia (2026-10-30): sin historial cuenta la etapa del
        // puntaje base, no un cero. Reemplaza la comparacion directa con el puntaje, que tomaba «sin historial» por
        // cero.
        EtapaDelIngreso.exigir(afuera, consultas.condicionesDeIngreso(datos.grupoId(), ctx), ctx.usuarioId());
        var reputacion = afuera.reputacion(ctx.usuarioId());
        if (!Boolean.TRUE.equals(cuerpo.getAceptaReglamento())) {
            throw new ErrorDeNegocio(CodigoError.de(69, 5), "Tenés que aceptar el reglamento del grupo.");
        }
        var salida = enlaces.aceptar(
                cuerpo.getTokenId(),
                clave,
                cuerpo.getHashReglamento(),
                peticion.getRemoteAddr(),
                reputacion.puntaje(),
                ctx);
        return new SalidaAceptacionInvitacion().grupoId(salida.grupoId()).participanteId(salida.participanteId());
    }

    private void exigirEnlaceValido(UUID tokenId, String token, String telefono, String kycMinimo) {
        if (!afuera.enlaceDeInvitacionValido(tokenId, token, telefono, kycMinimo)) {
            throw new ErrorDeNegocio(CodigoError.de(69, 5), "Esa invitacion ya no es valida.");
        }
    }
}
