package bo.aportaya.publicidad.enlaces.web;

import bo.aportaya.publicidad.enlaces.aplicacion.ConfiguracionDeEnlaces;
import bo.aportaya.publicidad.enlaces.aplicacion.ConsultarEnlaces.Pagina;
import bo.aportaya.publicidad.enlaces.dominio.Enlace.Cambio;
import bo.aportaya.publicidad.web.generado.modelo.CambioDeEnlace;
import bo.aportaya.publicidad.web.generado.modelo.Enlace;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeEnlaces;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeHistorialDeEnlace;
import bo.aportaya.publicidad.web.generado.modelo.PropuestaDeDestino;
import bo.aportaya.publicidad.web.generado.modelo.SituacionDeEnlace;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Del enlace guardado al del contrato: agrega las direcciones, que dependen del dominio configurado. */
final class MapeoDeEnlaces {

    private MapeoDeEnlaces() {}

    static Enlace enlace(
            bo.aportaya.publicidad.enlaces.dominio.Enlace e,
            ConfiguracionDeEnlaces configuracion,
            OffsetDateTime ahora,
            UUID quien) {
        var salida = new Enlace(
                e.id(),
                e.codigo(),
                e.nombre(),
                SituacionDeEnlace.fromValue(e.situacion(ahora)),
                Enlace.SinAppEnum.fromValue(e.sinApp()),
                e.version(),
                e.creadoPor(),
                e.creadoEn(),
                e.actualizadoEn());
        salida.setDestinoVigente(e.destinoVigente());
        salida.setVenceEn(e.venceEn());
        salida.setUrlCorta(configuracion.urlCorta(e.codigo()).orElse(null));
        salida.setUrlDelQr(configuracion.urlDelQr(e.codigo()).orElse(null));
        e.pendiente().ifPresent(p -> {
            var propuesta = new PropuestaDeDestino(
                    p.id(),
                    p.destino(),
                    p.anfitrion(),
                    p.propuestaPor(),
                    p.propuestaEn(),
                    p.propuestaPor().equals(quien));
            propuesta.setMotivo(p.motivo());
            salida.setPropuestaPendiente(propuesta);
        });
        return salida;
    }

    static PaginaDeEnlaces pagina(
            Pagina<bo.aportaya.publicidad.enlaces.dominio.Enlace> pagina,
            ConfiguracionDeEnlaces configuracion,
            OffsetDateTime ahora,
            UUID quien) {
        var salida = new PaginaDeEnlaces(pagina.items().stream()
                .map(e -> enlace(e, configuracion, ahora, quien))
                .toList());
        if (pagina.hayMas()) {
            var ultimo = pagina.items().getLast();
            salida.setProximoFecha(ultimo.creadoEn());
            salida.setProximoId(ultimo.id());
        }
        return salida;
    }

    static PaginaDeHistorialDeEnlace historial(Pagina<Cambio> pagina) {
        var salida = new PaginaDeHistorialDeEnlace(
                pagina.items().stream().map(MapeoDeEnlaces::cambio).toList());
        if (pagina.hayMas()) {
            var ultimo = pagina.items().getLast();
            salida.setProximoFecha(ultimo.hechoEn());
            salida.setProximoId(ultimo.id());
        }
        return salida;
    }

    private static CambioDeEnlace cambio(Cambio c) {
        var salida =
                new CambioDeEnlace(c.id(), CambioDeEnlace.AccionEnum.fromValue(c.accion()), c.hechoPor(), c.hechoEn());
        salida.setAntes(c.antes());
        salida.setDespues(c.despues());
        salida.setMotivo(c.motivo());
        return salida;
    }
}
