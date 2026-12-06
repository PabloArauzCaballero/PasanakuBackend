package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.dominio.CalificacionAgregada;
import bo.aportaya.publicidad.dominio.CursorDelCatalogo;
import bo.aportaya.publicidad.infraestructura.CatalogoDeAliadosRepositorio;
import bo.aportaya.publicidad.infraestructura.CatalogoDeAliadosRepositorio.Publicacion;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * La tienda de aliados de la app (CORR-C H4, decision de Pablo D1-b): lo que esta a la venta.
 *
 * <p>Solo lectura. Todavia no hay compra: el precio se muestra y ningun flujo mueve saldo con el
 * (la compra con retencion de 7 dias es el trabajo siguiente). El cursor llega validado de la web
 * (las dos mitades juntas o ninguna).
 *
 * <p>MKT Ola 1 (contrato 1.3.0): sin filtros nuevos el catalogo responde como en 1.1.0, y ademas trae la categoria, la
 * calificacion (solo resenas PUBLICADAS) y el {@code proximoCursor} opaco de RECIENTES, para que la app pueda seguir
 * paginando con el cursor de {@link CU140ExplorarLaTienda} sin cambiar de pagina a mitad de camino.
 */
@Service
public class CU138ConsultarCatalogoDeAliados {

    private final Datos datos;
    private final CatalogoDeAliadosRepositorio catalogo;
    private final Reloj reloj;

    public CU138ConsultarCatalogoDeAliados(Datos datos, CatalogoDeAliadosRepositorio catalogo, Reloj reloj) {
        this.datos = datos;
        this.catalogo = catalogo;
        this.reloj = reloj;
    }

    @Transactional(readOnly = true)
    public Pagina pagina(Optional<OffsetDateTime> fecha, Optional<UUID> id, int limite, ContextoSesion ctx) {
        var ahora = ahora();
        var items = datos.conContexto(ctx, dsl -> catalogo.pagina(dsl, ahora, fecha, id, limite)).stream()
                .map(CU138ConsultarCatalogoDeAliados::fila)
                .toList();
        // Pagina llena => puede haber mas: el cursor es la ultima fila. Pagina corta => se termino.
        Optional<FilaDelCatalogo> ultima =
                items.size() == limite ? Optional.of(items.get(items.size() - 1)) : Optional.empty();
        return new Pagina(
                items,
                ultima.map(FilaDelCatalogo::publicadaDesde),
                ultima.map(FilaDelCatalogo::publicacionId),
                ultima.map(f -> CursorDelCatalogo.recientes(
                                CursorDelCatalogo.HUELLA_SIN_FILTROS, f.publicadaDesde(), f.publicacionId())
                        .codificar()));
    }

    @Transactional(readOnly = true)
    public Optional<FilaDelCatalogo> una(UUID publicacionId, ContextoSesion ctx) {
        var ahora = ahora();
        return datos.conContexto(ctx, dsl -> catalogo.una(dsl, publicacionId, ahora))
                .map(CU138ConsultarCatalogoDeAliados::fila);
    }

    /** La fila tal como la ve la web; la comparte CU-140 para que las dos rutas devuelvan lo mismo. */
    static FilaDelCatalogo fila(Publicacion p) {
        return new FilaDelCatalogo(
                p.id(),
                p.socioId(),
                p.nombreDelSocio(),
                p.titulo(),
                Optional.ofNullable(p.texto()),
                Optional.ofNullable(p.imagenUrl()),
                p.precio(),
                p.moneda(),
                p.entregaEstimadaDias(),
                p.vigenteDesde(),
                Optional.ofNullable(p.vigenteHasta()),
                Optional.ofNullable(p.logoDelSocio()),
                Optional.ofNullable(p.categoriaCodigo())
                        .map(codigo -> new CategoriaDeLaFila(codigo, p.categoriaNombre())),
                p.calificacion());
    }

    private OffsetDateTime ahora() {
        return OffsetDateTime.ofInstant(reloj.ahora(), ZoneOffset.UTC);
    }

    public record Pagina(
            List<FilaDelCatalogo> items,
            Optional<OffsetDateTime> proximoFecha,
            Optional<UUID> proximoId,
            Optional<String> proximoCursor) {}

    public record CategoriaDeLaFila(String codigo, String nombre) {}

    public record FilaDelCatalogo(
            UUID publicacionId,
            UUID socioId,
            String nombreDelSocio,
            String titulo,
            Optional<String> descripcion,
            Optional<String> imagenUrl,
            BigDecimal precio,
            String moneda,
            int entregaEstimadaDias,
            OffsetDateTime publicadaDesde,
            Optional<OffsetDateTime> vigenteHasta,
            Optional<String> logoDelSocio,
            Optional<CategoriaDeLaFila> categoria,
            CalificacionAgregada calificacion) {}
}
