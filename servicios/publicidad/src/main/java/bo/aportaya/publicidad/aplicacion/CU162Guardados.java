package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados.FilaDelCatalogo;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.Cursor;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.NoEncontrado;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.Pagina;
import bo.aportaya.publicidad.infraestructura.CatalogoDeAliadosRepositorio;
import bo.aportaya.publicidad.infraestructura.GuardadosRepositorio;
import bo.aportaya.publicidad.infraestructura.GuardadosRepositorio.Guardado;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-162 · lo que una persona guardo de la tienda. Guardar y quitar son idempotentes por estado: repetirlos no cambia
 * nada. Solo ella lo ve (politica de fila) y no se informa al negocio.
 */
@Service
public class CU162Guardados {

    private final Datos datos;
    private final GuardadosRepositorio guardados;
    private final CatalogoDeAliadosRepositorio catalogo;
    private final TransactionTemplate transaccion;
    private final Reloj reloj;
    private final int porPersona;

    public CU162Guardados(
            Datos datos,
            GuardadosRepositorio guardados,
            CatalogoDeAliadosRepositorio catalogo,
            PlatformTransactionManager transacciones,
            Reloj reloj,
            @Value("${aportaya.publicidad.tienda.guardados-por-persona}") int porPersona) {
        this.datos = datos;
        this.guardados = guardados;
        this.catalogo = catalogo;
        this.transaccion = new TransactionTemplate(transacciones);
        this.reloj = reloj;
        this.porPersona = porPersona;
    }

    public void guardar(UUID publicacionId, ContextoSesion ctx) {
        transaccion.executeWithoutResult(t -> datos.conContexto(ctx, dsl -> {
            if (!guardados.cuales(dsl, ctx.usuarioId(), List.of(publicacionId)).isEmpty()) {
                return null;
            }
            catalogo.una(dsl, publicacionId, ahora()).orElseThrow(NoEncontrado::new);
            if (guardados.cuantos(dsl, ctx.usuarioId()) >= porPersona) {
                throw new ErrorDeNegocio(
                        CodigoError.de(162, 1),
                        "Llegaste a " + porPersona + " guardados. Quita alguno para sumar otro.");
            }
            guardados.guardar(dsl, ctx.usuarioId(), publicacionId, ahora());
            return null;
        }));
    }

    public void quitar(UUID publicacionId, ContextoSesion ctx) {
        transaccion.executeWithoutResult(t -> datos.conContexto(ctx, dsl -> {
            guardados.quitar(dsl, ctx.usuarioId(), publicacionId, ahora());
            return null;
        }));
    }

    public Pagina<Fila> listar(Integer limite, String cursor, ContextoSesion ctx) {
        int n = ConsultarMisCompras.tamano(limite);
        var desde = Cursor.leer(Cursor.GUARDADOS, cursor);
        return ConsultarMisCompras.enLectura(transaccion, datos, ctx, dsl -> {
            var pagina = Pagina.de(
                    guardados.pagina(dsl, ctx.usuarioId(), desde.map(Cursor::fecha), desde.map(Cursor::id), n + 1),
                    n,
                    g -> new Cursor(Cursor.GUARDADOS, g.guardadaEn(), g.id()));
            var ids = pagina.items().stream().map(Guardado::publicacionId).toList();
            var publicaciones = catalogo.porIds(dsl, ids, ahora()).stream()
                    .collect(Collectors.toMap(p -> p.publicacion().id(), p -> p));
            return pagina.mapear(g -> {
                var p = publicaciones.get(g.publicacionId());
                return new Fila(
                        CU138ConsultarCatalogoDeAliados.fila(p.publicacion()).conGuardada(true),
                        p.aLaVenta(),
                        g.guardadaEn());
            });
        });
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }

    public record Fila(FilaDelCatalogo publicacion, boolean disponible, OffsetDateTime guardadoEn) {}
}
