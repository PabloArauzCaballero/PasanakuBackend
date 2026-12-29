package bo.aportaya.auditoria.web;

import bo.aportaya.auditoria.aplicacion.AtenderDerechosDeDatos;
import bo.aportaya.auditoria.aplicacion.AtenderDerechosDeDatos.Cursor;
import bo.aportaya.auditoria.aplicacion.CU07EjercerDerechos;
import bo.aportaya.auditoria.dominio.RespuestaFija;
import bo.aportaya.auditoria.dominio.SolicitudDeDatos;
import bo.aportaya.auditoria.dominio.SolicitudDeDatos.Borrado;
import bo.aportaya.auditoria.dominio.TipoDeSolicitud;
import bo.aportaya.auditoria.web.generado.modelo.DatoQueSeConserva;
import bo.aportaya.auditoria.web.generado.modelo.DerechoAtendido;
import bo.aportaya.auditoria.web.generado.modelo.DetalleDeDerecho;
import bo.aportaya.auditoria.web.generado.modelo.EntradaBorradoDeDatos;
import bo.aportaya.auditoria.web.generado.modelo.EntradaDerechos;
import bo.aportaya.auditoria.web.generado.modelo.EntradaMiDerecho;
import bo.aportaya.auditoria.web.generado.modelo.EntradaRespuestaDeDerecho;
import bo.aportaya.auditoria.web.generado.modelo.FilaDeDerecho;
import bo.aportaya.auditoria.web.generado.modelo.MiDerecho;
import bo.aportaya.auditoria.web.generado.modelo.MisDerechos;
import bo.aportaya.auditoria.web.generado.modelo.PaginaDeDerechos;
import bo.aportaya.auditoria.web.generado.modelo.RespuestaPosible;
import bo.aportaya.auditoria.web.generado.modelo.SalidaDerechos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.web.seguridad.ActorAutenticado;
import bo.aportaya.plataforma.web.seguridad.CuatroOjos;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** CU-07 en el borde: traduce. El {@code @Permiso} vive en {@link AuditoriaController}; el titular y quien atiende salen del token. */
@Component
class DerechosDeDatosWeb {

    private static final CodigoError MISMA_PERSONA = CodigoError.de(7, 6);

    private final CU07EjercerDerechos pedir;
    private final AtenderDerechosDeDatos atender;
    private final SesionDeLaPeticion sesion;
    private final CuatroOjos cuatroOjos;

    DerechosDeDatosWeb(
            CU07EjercerDerechos pedir,
            AtenderDerechosDeDatos atender,
            SesionDeLaPeticion sesion,
            CuatroOjos cuatroOjos) {
        this.pedir = pedir;
        this.atender = atender;
        this.sesion = sesion;
        this.cuatroOjos = cuatroOjos;
    }

    MisDerechos mios() {
        Traza.marcarCasoDeUso("CU-07", "mis-derechos");
        var m = pedir.mios(sesion.actual());
        return new MisDerechos()
                .diasHabilesDePlazo(m.diasDePlazo())
                .pedidos(m.pedidos().stream().map(DerechosDeDatosWeb::mio).toList())
                .seConserva(m.seConserva().stream()
                        .map(c -> new DatoQueSeConserva()
                                .que(c.que())
                                .anios(c.anios())
                                .bases(c.bases()))
                        .toList());
    }

    MiDerecho pedirElMio(UUID claveIdempotencia, EntradaMiDerecho cuerpo) {
        var ctx = sesion.actual();
        Traza.marcarCasoDeUso("CU-07", "pedir-el-mio");
        return mio(pedir.ejecutar(
                new CU07EjercerDerechos.EntradaDerechos(
                        ctx.usuarioId(), cuerpo.getTipo().getValue(), cuerpo.getDescripcion(), Optional.empty()),
                claveIdempotencia,
                ctx));
    }

    SalidaDerechos abrirParaOtro(UUID claveIdempotencia, EntradaDerechos cuerpo) {
        Traza.marcarCasoDeUso("CU-07", String.valueOf(cuerpo.getUsuarioId()));
        var s = pedir.ejecutar(
                new CU07EjercerDerechos.EntradaDerechos(
                        cuerpo.getUsuarioId(),
                        cuerpo.getTipo().getValue(),
                        cuerpo.getDescripcion(),
                        Optional.ofNullable(cuerpo.getUltimaActividad())),
                claveIdempotencia,
                sesion.actual());
        return new SalidaDerechos(s.id(), s.limite(), SalidaDerechos.EstadoEnum.fromValue(s.estado()), List.of());
    }

    PaginaDeDerechos cola(Boolean abiertas, Integer limite, OffsetDateTime despuesDe, UUID despuesDeId) {
        Traza.marcarCasoDeUso("CU-07", "cola");
        Optional<Cursor> desde = despuesDe == null || despuesDeId == null
                ? Optional.empty()
                : Optional.of(new Cursor(despuesDe, despuesDeId));
        var ctx = sesion.actual();
        UUID quien = ctx.usuarioId();
        var p = atender.cola(!Boolean.FALSE.equals(abiertas), desde, limite, ctx);
        var salida = new PaginaDeDerechos()
                .items(p.items().stream().map(s -> fila(s, quien)).toList());
        p.proximo().ifPresent(c -> salida.proximoDespuesDe(c.limite()).proximoDespuesDeId(c.id()));
        return salida;
    }

    DetalleDeDerecho abrir(UUID id) {
        Traza.marcarCasoDeUso("CU-07", id.toString());
        var d = atender.abrir(id, sesion.actual(), OrigenDeLaPeticion.ip());
        var s = d.solicitud();
        return new DetalleDeDerecho()
                .solicitudId(s.id())
                .titularId(s.titularId())
                .tipo(DetalleDeDerecho.TipoEnum.fromValue(s.tipo()))
                .descripcion(s.descripcion())
                .estado(DetalleDeDerecho.EstadoEnum.fromValue(s.estado()))
                .recibidaEn(s.recibidaEn())
                .vence(s.limite())
                .respuesta(s.respuesta().orElse(null))
                .atendidaEn(s.atendidaEn().orElse(null))
                .esPropia(d.esPropia())
                .propuestoPorVos(d.propuestoPorVos())
                .borradoAprobado(s.borradoConfirmado())
                .borradoHabilitado(d.borradoHabilitado())
                // Quien trabaja aca y pidio lo suyo ve lo mismo que en la app: ni la propuesta, ni su motivo, ni la
                // nota.
                .esperaConfirmacion(!d.esPropia() && esperaConfirmacion(s))
                .notaInterna(d.esPropia() ? null : s.notaInterna().orElse(null))
                .motivoDelBorrado(
                        d.esPropia() ? null : s.borrado().map(Borrado::motivo).orElse(null))
                .ultimaActividad(d.esPropia() ? null : s.ultimaActividad().orElse(null))
                .retenidoPorLey(d.retenidasPorLey())
                .respuestasPosibles(
                        s.abierta() && !d.esPropia()
                                ? RespuestaFija.de(TipoDeSolicitud.valueOf(s.tipo())).stream()
                                        .map(r -> new RespuestaPosible()
                                                .respuesta(RespuestaPosible.RespuestaEnum.fromValue(r.name()))
                                                .resultado(RespuestaPosible.ResultadoEnum.fromValue(r.resultado()))
                                                .texto(r.para(TipoDeSolicitud.valueOf(s.tipo()))))
                                        .toList()
                                : List.of());
    }

    DerechoAtendido responder(UUID id, EntradaRespuestaDeDerecho cuerpo) {
        return atendido(atender.responder(
                id,
                RespuestaFija.valueOf(cuerpo.getRespuesta().getValue()),
                Optional.ofNullable(cuerpo.getNotaInterna()),
                firma(id)));
    }

    DerechoAtendido proponerBorrado(UUID id, EntradaBorradoDeDatos cuerpo) {
        return atendido(atender.proponerBorrado(id, cuerpo.getUltimaActividad(), cuerpo.getMotivo(), firma(id)));
    }

    DerechoAtendido confirmarBorrado(UUID id) {
        return atendido(atender.confirmarBorrado(id, segundaFirma(id)));
    }

    DerechoAtendido descartarBorrado(UUID id) {
        return atendido(atender.descartarBorrado(id, segundaFirma(id)));
    }

    private ContextoSesion firma(UUID id) {
        Traza.marcarCasoDeUso("CU-07", id.toString());
        cuatroOjos.actor();
        return sesion.actual();
    }

    private ContextoSesion segundaFirma(UUID id) {
        Traza.marcarCasoDeUso("CU-07", id.toString());
        var ctx = sesion.actual();
        cuatroOjos.segundaFirma(ActorAutenticado.registrado(atender.propuestoPor(id, ctx), null), MISMA_PERSONA);
        return ctx;
    }

    private static MiDerecho mio(SolicitudDeDatos s) {
        return new MiDerecho()
                .solicitudId(s.id())
                .tipo(MiDerecho.TipoEnum.fromValue(s.tipo()))
                .descripcion(s.descripcion())
                .estado(MiDerecho.EstadoEnum.fromValue(s.estado()))
                .recibidaEn(s.recibidaEn())
                .respondemosHasta(s.limite())
                .borradoAprobado(s.abierta() && s.borradoConfirmado())
                .respuesta(s.respuesta().orElse(null))
                .atendidaEn(s.atendidaEn().orElse(null));
    }

    private static boolean esperaConfirmacion(SolicitudDeDatos s) {
        return s.abierta() && s.borrado().isPresent() && !s.borradoConfirmado();
    }

    private static FilaDeDerecho fila(SolicitudDeDatos s, UUID quienMira) {
        String titular = s.titularId().toString();
        return new FilaDeDerecho()
                .solicitudId(s.id())
                .titularEnmascarado("****" + titular.substring(titular.length() - 4))
                .tipo(FilaDeDerecho.TipoEnum.fromValue(s.tipo()))
                .estado(FilaDeDerecho.EstadoEnum.fromValue(s.estado()))
                .recibidaEn(s.recibidaEn())
                .vence(s.limite())
                .esperaConfirmacion(!s.titularId().equals(quienMira) && esperaConfirmacion(s))
                .borradoAprobado(s.borradoConfirmado());
    }

    private static DerechoAtendido atendido(SolicitudDeDatos s) {
        return new DerechoAtendido()
                .solicitudId(s.id())
                .estado(DerechoAtendido.EstadoEnum.fromValue(s.estado()))
                .borradoAprobado(s.borradoConfirmado());
    }
}
