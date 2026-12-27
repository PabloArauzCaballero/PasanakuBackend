package bo.aportaya.notificaciones.web;

import bo.aportaya.notificaciones.aplicacion.CU182MedirCampanaPush.Medida;
import bo.aportaya.notificaciones.aplicacion.CambiarPoliticaDeAvisos.Vigente;
import bo.aportaya.notificaciones.dominio.campanas.Campana;
import bo.aportaya.notificaciones.dominio.campanas.Contenido;
import bo.aportaya.notificaciones.dominio.campanas.PoliticaDeMarketing;
import bo.aportaya.notificaciones.dominio.campanas.TextoDeCampana;
import bo.aportaya.notificaciones.web.generado.modelo.CampanaPush;
import bo.aportaya.notificaciones.web.generado.modelo.EntradaCampanaPush;
import bo.aportaya.notificaciones.web.generado.modelo.EntradaEdicionDeCampana;
import bo.aportaya.notificaciones.web.generado.modelo.EntradaPoliticaDeCampanas;
import bo.aportaya.notificaciones.web.generado.modelo.MedidaDeCampana;
import bo.aportaya.notificaciones.web.generado.modelo.PoliticaDeCampanas;
import bo.aportaya.notificaciones.web.generado.modelo.PropuestaDePoliticaDeCampanas;
import bo.aportaya.notificaciones.web.generado.modelo.PublicoDeCampana;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.LocalTime;
import java.util.UUID;

/** Entre el contrato de {@code /campanas-push} y los casos de uso. */
final class MapeoDeCampanas {

    private MapeoDeCampanas() {}

    static Contenido contenido(EntradaCampanaPush e) {
        return new Contenido(
                e.getNombre().strip(),
                new TextoDeCampana(e.getTitulo(), e.getCuerpo(), e.getRuta()),
                e.getPublico().getValue(),
                e.getObjetivo().getValue(),
                e.getProgramadaPara());
    }

    static Contenido contenido(EntradaEdicionDeCampana e) {
        return new Contenido(
                e.getNombre().strip(),
                new TextoDeCampana(e.getTitulo(), e.getCuerpo(), e.getRuta()),
                e.getPublico().getValue(),
                e.getObjetivo().getValue(),
                e.getProgramadaPara());
    }

    static CampanaPush campana(Campana c, UUID quienMira) {
        var salida = new CampanaPush()
                .campanaId(c.id())
                .nombre(c.nombre())
                .titulo(c.texto().titulo())
                .cuerpo(c.texto().cuerpo())
                .ruta(c.texto().ruta())
                .publico(CampanaPush.PublicoEnum.fromValue(c.publico()))
                .objetivo(CampanaPush.ObjetivoEnum.fromValue(c.objetivo()))
                .estado(CampanaPush.EstadoEnum.fromValue(c.estado()))
                .edicion(c.edicion())
                .creadaEn(c.creadaEn())
                .creadaPorMi(c.creadaPor().equals(quienMira));
        c.programadaPara().ifPresent(salida::setProgramadaPara);
        c.motivoRechazo().ifPresent(salida::setMotivoRechazo);
        c.preparadaEn().ifPresent(salida::setEmpezoEn);
        c.finalizadaEn().ifPresent(salida::setTerminoEn);
        return salida;
    }

    static MedidaDeCampana medida(Medida m) {
        var salida = new MedidaDeCampana()
                .codigo(MedidaDeCampana.CodigoEnum.fromValue(m.codigo()))
                .nombre(m.nombre())
                .definicion(m.definicion());
        m.valor().ifPresent(salida::setValor);
        return salida;
    }

    static PublicoDeCampana publico(PublicoDeCampana.CodigoEnum codigo, int personas) {
        var salida = new PublicoDeCampana().codigo(codigo).personas(personas);
        return switch (codigo) {
            case TODOS ->
                salida.nombre("Todas las personas que aceptaron avisos")
                        .descripcion("Quienes dieron permiso para recibir novedades y ofertas en su teléfono.");
            case ANDROID ->
                salida.nombre("Quienes usan Android").descripcion("De esas personas, las que usan Android.");
            case IOS -> salida.nombre("Quienes usan iPhone").descripcion("De esas personas, las que usan iPhone.");
            case TOCARON_ANTES ->
                salida.nombre("Quienes ya se interesaron")
                        .descripcion("Personas que tocaron alguno de tus avisos anteriores.");
        };
    }

    static PoliticaDeMarketing politica(EntradaPoliticaDeCampanas e) {
        try {
            return new PoliticaDeMarketing(
                    LocalTime.parse(e.getDescansoDesde()),
                    LocalTime.parse(e.getDescansoHasta()),
                    e.getMaximoEnvios(),
                    e.getVentanaDias(),
                    false);
        } catch (IllegalArgumentException invalida) {
            throw new ErrorDeNegocio(CodigoError.de(181, 1), invalida.getMessage() + ".");
        }
    }

    static PoliticaDeCampanas politica(Vigente vigente, UUID quien) {
        PoliticaDeMarketing p = vigente.politica();
        var salida = new PoliticaDeCampanas()
                .descansoDesde(p.descansoDesde().toString())
                .descansoHasta(p.descansoHasta().toString())
                .maximoEnvios(p.maximoEnvios())
                .ventanaDias(p.ventanaDias())
                .provisoria(p.provisoria());
        vigente.pendiente()
                .ifPresent(c -> salida.setPropuesta(new PropuestaDePoliticaDeCampanas()
                        .id(c.id())
                        .descansoDesde(c.valores().descansoDesde().toString())
                        .descansoHasta(c.valores().descansoHasta().toString())
                        .maximoEnvios(c.valores().maximoEnvios())
                        .ventanaDias(c.valores().ventanaDias())
                        .esPropia(c.propuestaPor().equals(quien))
                        .propuestaEn(c.propuestaEn())));
        return salida;
    }
}
