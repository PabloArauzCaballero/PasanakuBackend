package bo.aportaya.publicidad.web;

import bo.aportaya.publicidad.aplicacion.CU183GestionarAnuncio;
import bo.aportaya.publicidad.dominio.Desempeno;
import bo.aportaya.publicidad.dominio.SubastaDelEspacio;
import bo.aportaya.publicidad.dominio.anuncios.Anuncio;
import bo.aportaya.publicidad.dominio.anuncios.AnuncioMostrado;
import bo.aportaya.publicidad.dominio.anuncios.ImagenSubida;
import bo.aportaya.publicidad.dominio.anuncios.LugarConCupo;
import bo.aportaya.publicidad.dominio.anuncios.PublicoElegible;
import bo.aportaya.publicidad.web.generado.modelo.AnuncioCompleto;
import bo.aportaya.publicidad.web.generado.modelo.AnuncioParaMostrar;
import bo.aportaya.publicidad.web.generado.modelo.DesempenoDeAnuncio;
import bo.aportaya.publicidad.web.generado.modelo.Dinero;
import bo.aportaya.publicidad.web.generado.modelo.EntradaAnuncioCompleto;
import bo.aportaya.publicidad.web.generado.modelo.ImagenDeAnuncio;
import bo.aportaya.publicidad.web.generado.modelo.LugarDeAnuncio;
import bo.aportaya.publicidad.web.generado.modelo.PublicoDeAnuncio;
import java.math.BigDecimal;

/** De los registros del dominio al contrato de {@code /anuncios}, y al reves. */
final class MapeoDeAnuncios {

    /** Un anunciante que no es socio puede ser una persona: su nombre no se le muestra a nadie (regla 90.2). */
    private static final String SIN_NOMBRE_PUBLICO = "Alguien de la comunidad";

    private MapeoDeAnuncios() {}

    static LugarDeAnuncio lugar(LugarConCupo l) {
        return new LugarDeAnuncio()
                .codigo(LugarDeAnuncio.CodigoEnum.fromValue(l.lugar().name()))
                .nombre(l.lugar().nombre())
                .descripcion(l.lugar().descripcion())
                .capacidad(l.capacidad())
                .ocupados(l.ocupados());
    }

    static PublicoDeAnuncio publico(PublicoElegible p) {
        return new PublicoDeAnuncio()
                .codigo(PublicoDeAnuncio.CodigoEnum.fromValue(p.publico().name()))
                .nombre(p.nombre())
                .personasAproximadas(p.personasAproximadas().orElse(null));
    }

    static ImagenDeAnuncio imagen(ImagenSubida i) {
        return new ImagenDeAnuncio()
                .piezaCreativaId(i.id())
                .titulo(i.titulo())
                .texto(i.texto().orElse(null))
                .estadoModeracion(ImagenDeAnuncio.EstadoModeracionEnum.fromValue(i.estado()))
                .motivo(i.motivo().orElse(null))
                .creadaEn(i.creadaEn());
    }

    static CU183GestionarAnuncio.Nuevo nuevo(EntradaAnuncioCompleto e) {
        return new CU183GestionarAnuncio.Nuevo(
                e.getCuentaPublicitariaId(),
                e.getPiezaCreativaId(),
                e.getNombre().strip(),
                bo.aportaya.publicidad.dominio.LugarDeAnuncio.valueOf(
                        e.getLugar().getValue()),
                bo.aportaya.publicidad.dominio.PublicoDeAnuncio.valueOf(
                        e.getPublico().getValue()),
                e.getFechaInicio(),
                e.getFechaFin(),
                e.getMoneda().getValue(),
                new BigDecimal(e.getPresupuestoTotal()),
                new BigDecimal(e.getPresupuestoDiario()),
                e.getCobro() == EntradaAnuncioCompleto.CobroEnum.POR_TOQUE,
                new BigDecimal(e.getPrecio()),
                e.getTopePorPersonaDia());
    }

    static AnuncioCompleto anuncio(Anuncio a) {
        return new AnuncioCompleto()
                .campanaId(a.campanaId())
                .cuentaPublicitariaId(a.cuentaPublicitariaId())
                .sinAutor(a.sinAutor())
                .nombre(a.nombre())
                .anunciante(a.anunciante())
                .piezaCreativaId(a.piezaId())
                .titulo(a.titulo())
                .texto(a.texto().orElse(null))
                .lugar(AnuncioCompleto.LugarEnum.fromValue(a.lugar().name()))
                .nombreDelLugar(a.lugar().nombre())
                .nombreDelPublico(a.publico())
                .publico(a.codigoDePublico()
                        .map(p -> AnuncioCompleto.PublicoEnum.fromValue(p.name()))
                        .orElse(null))
                .estado(AnuncioCompleto.EstadoEnum.fromValue(a.estado()))
                .pausadoPorLaPlataforma(a.pausadoPorLaPlataforma())
                .noSalePor(a.noSalePor()
                        .map(AnuncioCompleto.NoSalePorEnum::fromValue)
                        .orElse(null))
                .fechaInicio(a.fechaInicio())
                .fechaFin(a.fechaFin().orElse(null))
                .presupuestoTotal(dinero(a.presupuestoTotal(), a.moneda()))
                .presupuestoDiario(dinero(a.presupuestoDiario(), a.moneda()))
                .cobro(
                        SubastaDelEspacio.CPC.equals(a.modeloPuja())
                                ? AnuncioCompleto.CobroEnum.POR_TOQUE
                                : AnuncioCompleto.CobroEnum.POR_MIL_VISTAS)
                .precio(dinero(a.precio(), a.moneda()))
                .topePorPersonaDia(a.topePorPersonaDia().orElse(null))
                .desempeno(desempeno(a.desempeno()));
    }

    private static DesempenoDeAnuncio desempeno(Desempeno d) {
        return new DesempenoDeAnuncio()
                .medicion(
                        d.sinMedicion()
                                ? DesempenoDeAnuncio.MedicionEnum.SIN_MEDICION
                                : DesempenoDeAnuncio.MedicionEnum.CON_DATOS)
                .vistas(d.vistas())
                .personas(d.personas())
                .admiteToques(d.admiteToques())
                .toques(d.toques())
                .porcentajeDeToques(
                        d.porcentajeDeToques().map(BigDecimal::toPlainString).orElse(null))
                .gastado(MapeoDePublicidad.costo(d.gastado()));
    }

    static AnuncioParaMostrar paraMostrar(AnuncioMostrado m) {
        return new AnuncioParaMostrar()
                .impresionId(m.impresionId())
                .anunciante(m.nombreDelSocio().orElse(SIN_NOMBRE_PUBLICO))
                .titulo(m.titulo())
                .texto(m.texto().orElse(null))
                .socioId(m.socioId().orElse(null));
    }

    private static Dinero dinero(BigDecimal monto, String moneda) {
        return new Dinero().monto(MapeoDePublicidad.monto(monto)).moneda(Dinero.MonedaEnum.fromValue(moneda));
    }
}
