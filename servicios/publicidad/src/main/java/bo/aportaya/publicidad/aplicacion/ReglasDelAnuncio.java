package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.publicidad.dominio.SubastaDelEspacio;
import bo.aportaya.publicidad.infraestructura.FichaDeAnuncianteRepositorio;
import java.time.OffsetDateTime;

/** CU-183 · Lo que tiene que cumplir un anuncio antes de crearse, y lo que se le dice a la persona si no lo cumple. */
final class ReglasDelAnuncio {

    private ReglasDelAnuncio() {}

    static void exigirDatos(CU183GestionarAnuncio.Nuevo n, OffsetDateTime ahora) {
        if (!n.fechaFin().isAfter(n.fechaInicio()) || !n.fechaFin().isAfter(ahora)) {
            throw invalido("La fecha de fin tiene que ser posterior al inicio y no puede haber pasado.");
        }
        if (n.presupuestoTotal().signum() <= 0 || n.presupuestoDiario().signum() <= 0) {
            throw invalido("Los presupuestos tienen que ser mayores a cero.");
        }
        if (n.presupuestoDiario().compareTo(n.presupuestoTotal()) > 0) {
            throw invalido("Lo que se gasta por dia no puede ser mas que el total.");
        }
        if (n.precio().signum() <= 0 || (!n.porToque() && !SubastaDelEspacio.cabeExactoPorVista(n.precio()))) {
            throw invalido("El precio por mil vistas va de a 10 centavos y es mayor a cero.");
        }
        if (n.porToque() && n.precio().compareTo(n.presupuestoDiario()) > 0) {
            throw invalido("Un toque cuesta mas que lo que se gasta por dia: el anuncio no saldria nunca.");
        }
    }

    static void exigirImagenYCuenta(CU183GestionarAnuncio.Nuevo n, FichaDeAnuncianteRepositorio.Ficha ficha) {
        // AP-CU175-06 · la base tambien lo rechaza, pero sin decirle a nadie que hacer.
        if (ficha.paqueteSinPublicidad()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(175, 6), "El paquete de ese negocio no incluye publicidad (R-PUB-32).");
        }
        if (!ficha.moneda().equals(n.moneda())) {
            throw invalido("La cuenta de ese anunciante es en " + ficha.moneda() + ".");
        }
        if (!ficha.imagenAprobada()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(183, 2), "Elegi una imagen de ese anunciante que ya este aprobada.");
        }
        if (n.porToque() && !ficha.tienePaginaEnLaTienda()) {
            throw invalido("Ese anunciante no tiene pagina en la tienda, asi que el anuncio no se puede tocar: elegi"
                    + " cobrar por vistas.");
        }
    }

    static ErrorDeNegocio invalido(String mensaje) {
        return new ErrorDeNegocio(CodigoError.de(183, 3), mensaje);
    }
}
