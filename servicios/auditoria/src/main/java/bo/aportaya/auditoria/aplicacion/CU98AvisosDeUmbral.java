package bo.aportaya.auditoria.aplicacion;

import bo.aportaya.auditoria.dominio.Pagina;
import bo.aportaya.auditoria.dominio.Umbral;
import bo.aportaya.auditoria.infraestructura.AvisoDeUmbralRepositorio;
import bo.aportaya.auditoria.infraestructura.TableroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** CU-98 · el umbral propio de cada persona (D4). Cada una configura y ve solo los suyos. */
@Service
public class CU98AvisosDeUmbral {

    private final Datos datos;
    private final AvisoDeUmbralRepositorio avisos;
    private final TableroRepositorio tableros;
    private final Reloj reloj;

    public CU98AvisosDeUmbral(Datos datos, AvisoDeUmbralRepositorio avisos, TableroRepositorio tableros, Reloj reloj) {
        this.datos = datos;
        this.avisos = avisos;
        this.tableros = tableros;
        this.reloj = reloj;
    }

    public record Pedido(String codigo, String unidad, Umbral.Sentido sentido, BigDecimal umbral, boolean activo) {}

    @Transactional
    public Umbral configurar(Pedido p, ContextoSesion ctx, Set<String> duenos) {
        return datos.conContexto(ctx, dsl -> {
            IndicadorALaVista.exigir(dsl, tableros, duenos, p.codigo(), ahora());
            avisos.guardar(dsl, ctx.usuarioId(), p.codigo(), p.unidad(), p.sentido(), p.umbral(), p.activo());
            return avisos.de(dsl, ctx.usuarioId(), p.codigo()).orElseThrow();
        });
    }

    /** Los propios, y solo de indicadores que todavia puede ver. */
    @Transactional(readOnly = true)
    public Pagina<Umbral> listar(ContextoSesion ctx, Set<String> duenos, int pagina, int limite) {
        return datos.conContexto(
                ctx,
                dsl -> avisos.deLaPersona(
                        dsl, ctx.usuarioId(), IndicadorALaVista.todos(dsl, tableros, duenos, ahora()), pagina, limite));
    }

    private OffsetDateTime ahora() {
        return OffsetDateTime.ofInstant(reloj.ahora(), ZoneOffset.UTC);
    }
}
