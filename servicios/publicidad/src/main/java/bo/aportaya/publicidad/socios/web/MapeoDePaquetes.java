package bo.aportaya.publicidad.socios.web;

import bo.aportaya.publicidad.socios.dominio.PaqueteDeSocio;
import bo.aportaya.publicidad.web.generado.modelo.EntradaEdicionDePaquete;
import bo.aportaya.publicidad.web.generado.modelo.EntradaPaquete;
import bo.aportaya.publicidad.web.generado.modelo.ListaDePaquetes;
import bo.aportaya.publicidad.web.generado.modelo.ListaDePaquetesCategoriasDisponiblesInner;
import bo.aportaya.publicidad.web.generado.modelo.Paquete;
import bo.aportaya.publicidad.web.generado.modelo.PaqueteDelSocio;
import bo.aportaya.publicidad.web.generado.modelo.PaqueteDelSocioUso;
import java.util.List;
import java.util.TreeSet;
import java.util.UUID;

/** CU-165 · los paquetes, del contrato al dominio y de vuelta. */
public final class MapeoDePaquetes {

    private MapeoDePaquetes() {}

    public static PaqueteDeSocio nuevo(EntradaPaquete e) {
        return new PaqueteDeSocio(
                null,
                e.getCodigo(),
                e.getNombre(),
                e.getDescripcion(),
                e.getMaxProductos(),
                e.getMaxSucursales(),
                e.getMaxUsuarios(),
                e.getIncluyeChat(),
                e.getIncluyePublicidad(),
                e.getIncluyeImportacion(),
                e.getTodasLasCategorias(),
                new TreeSet<>(e.getCategorias()),
                "ACTIVO",
                0,
                0);
    }

    public static PaqueteDeSocio editado(UUID paqueteId, EntradaEdicionDePaquete e) {
        return new PaqueteDeSocio(
                paqueteId,
                null,
                e.getNombre(),
                e.getDescripcion(),
                e.getMaxProductos(),
                e.getMaxSucursales(),
                e.getMaxUsuarios(),
                e.getIncluyeChat(),
                e.getIncluyePublicidad(),
                e.getIncluyeImportacion(),
                e.getTodasLasCategorias(),
                new TreeSet<>(e.getCategorias()),
                e.getEstado().getValue(),
                e.getVersion(),
                0);
    }

    public static Paquete paquete(PaqueteDeSocio p) {
        return new Paquete(
                        p.id(),
                        p.codigo(),
                        p.nombre(),
                        p.descripcion(),
                        p.incluyeChat(),
                        p.incluyePublicidad(),
                        p.incluyeImportacion(),
                        p.todasLasCategorias(),
                        List.copyOf(p.categorias()),
                        Paquete.EstadoEnum.fromValue(p.estado()),
                        p.version(),
                        p.negocios())
                .maxProductos(p.maxProductos())
                .maxSucursales(p.maxSucursales())
                .maxUsuarios(p.maxUsuarios());
    }

    public static ListaDePaquetes lista(List<PaqueteDeSocio> ps, List<PaqueteDeSocio.Categoria> categorias) {
        return new ListaDePaquetes(
                ps.stream().map(MapeoDePaquetes::paquete).toList(),
                categorias.stream()
                        .map(c -> new ListaDePaquetesCategoriasDisponiblesInner(c.codigo(), c.nombre()))
                        .toList());
    }

    public static PaqueteDelSocio delSocio(PaqueteDeSocio.Vigente v) {
        return new PaqueteDelSocio(
                paquete(v.paquete()), v.desde(), new PaqueteDelSocioUso(v.productos(), v.usuarios()));
    }
}
