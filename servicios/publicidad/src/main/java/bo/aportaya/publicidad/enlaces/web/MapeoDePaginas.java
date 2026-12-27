package bo.aportaya.publicidad.enlaces.web;

import bo.aportaya.publicidad.enlaces.aplicacion.ConfiguracionDePaginas;
import bo.aportaya.publicidad.enlaces.aplicacion.ConsultarEnlaces.Pagina;
import bo.aportaya.publicidad.enlaces.dominio.Bloque;
import bo.aportaya.publicidad.enlaces.dominio.PaginaDeEnlaces;
import bo.aportaya.publicidad.enlaces.infraestructura.PaginaRepositorio.Fila;
import bo.aportaya.publicidad.web.generado.modelo.BloqueDePagina;
import bo.aportaya.publicidad.web.generado.modelo.BloqueVisible;
import bo.aportaya.publicidad.web.generado.modelo.ListaDePaginas;
import bo.aportaya.publicidad.web.generado.modelo.ListaDeVersiones;
import bo.aportaya.publicidad.web.generado.modelo.PaginaPublicable;
import bo.aportaya.publicidad.web.generado.modelo.PaginaVisible;
import bo.aportaya.publicidad.web.generado.modelo.ResumenDePagina;
import bo.aportaya.publicidad.web.generado.modelo.VersionDePagina;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** De las paginas guardadas a las del contrato. */
final class MapeoDePaginas {

    private MapeoDePaginas() {}

    static List<Bloque> bloques(List<BloqueDePagina> entrada) {
        return entrada.stream()
                .map(b -> new Bloque(b.getTipo().getValue(), b.getTexto(), b.getDestino()))
                .toList();
    }

    static PaginaPublicable pagina(PaginaDeEnlaces p, ConfiguracionDePaginas configuracion, UUID quien) {
        var salida = new PaginaPublicable(
                p.id(),
                p.codigo(),
                p.nombre(),
                contrato(p.borrador()),
                p.version(),
                p.creadoPor(),
                p.creadoEn(),
                p.actualizadoEn());
        salida.setPublicada(p.publicada().map(v -> version(v, quien)).orElse(null));
        salida.setPendiente(p.pendiente().map(v -> version(v, quien)).orElse(null));
        salida.setUrlPublica(configuracion.url(p.codigo()).orElse(null));
        return salida;
    }

    static ListaDePaginas lista(Pagina<Fila> pagina, ConfiguracionDePaginas configuracion) {
        var salida = new ListaDePaginas(pagina.items().stream()
                .map(f -> resumen(f, configuracion))
                .toList());
        if (pagina.hayMas()) {
            var ultima = pagina.items().getLast().pagina();
            salida.setProximoFecha(ultima.creadoEn());
            salida.setProximoId(ultima.id());
        }
        return salida;
    }

    static ListaDeVersiones versiones(
            Pagina<bo.aportaya.publicidad.enlaces.dominio.VersionDePagina> pagina, UUID quien) {
        var salida = new ListaDeVersiones(
                pagina.items().stream().map(v -> version(v, quien)).toList());
        if (pagina.hayMas()) {
            salida.setProximoNumero(pagina.items().getLast().numero());
        }
        return salida;
    }

    /** Solo lo que el publico necesita: texto y posicion. Los destinos se abren por posicion. */
    static PaginaVisible visible(List<Bloque> bloques) {
        var salida = new ArrayList<BloqueVisible>(bloques.size());
        for (int i = 0; i < bloques.size(); i++) {
            var b = bloques.get(i);
            salida.add(new BloqueVisible(i, BloqueVisible.TipoEnum.fromValue(b.tipo()), b.texto()));
        }
        return new PaginaVisible(salida);
    }

    private static ResumenDePagina resumen(Fila fila, ConfiguracionDePaginas configuracion) {
        var p = fila.pagina();
        var salida = new ResumenDePagina(
                p.id(),
                p.codigo(),
                p.nombre(),
                p.publicadaId() != null,
                fila.porAprobar(),
                p.creadoEn(),
                p.actualizadoEn());
        salida.setUrlPublica(configuracion.url(p.codigo()).orElse(null));
        return salida;
    }

    private static VersionDePagina version(
            bo.aportaya.publicidad.enlaces.dominio.VersionDePagina v, UUID quien) {
        var salida = new VersionDePagina(
                v.id(),
                v.numero(),
                VersionDePagina.EstadoEnum.fromValue(v.estado()),
                VersionDePagina.ViaEnum.fromValue(v.via()),
                contrato(v.bloques()),
                v.propuestaPor(),
                v.propuestaEn(),
                v.propuestaPor().equals(quien));
        salida.setRestauradaDe(v.restauradaDe());
        salida.setResueltaPor(v.resueltaPor());
        salida.setResueltaEn(v.resueltaEn());
        salida.setMotivoDecision(v.motivoDecision());
        return salida;
    }

    private static List<BloqueDePagina> contrato(List<Bloque> bloques) {
        return bloques.stream()
                .map(b -> {
                    var salida = new BloqueDePagina(BloqueDePagina.TipoEnum.fromValue(b.tipo()), b.texto());
                    salida.setDestino(b.destino());
                    return salida;
                })
                .toList();
    }
}
