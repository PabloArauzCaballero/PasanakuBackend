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
            // Apagar uno que ya existe no pide seguir viendo el indicador.
            if (p.activo() || avisos.de(dsl, ctx.usuarioId(), p.codigo()).isEmpty()) {
                IndicadorALaVista.exigir(dsl, tableros, duenos, p.codigo(), ahora());
            }
            if (p.activo()
                    || IndicadorALaVista.todos(dsl, tableros, duenos, ahora()).contains(p.codigo())) {
                avisos.guardar(dsl, ctx.usuarioId(), p.codigo(), p.unidad(), p.sentido(), p.umbral(), p.activo());
            } else {
                // Sin ver el indicador solo se apaga: el umbral guardado no cambia.
                avisos.apagar(dsl, ctx.usuarioId(), p.codigo());
            }
            return avisos.de(dsl, ctx.usuarioId(), p.codigo()).orElseThrow();
        });
    }

    /** Todos los propios, tambien los de un indicador que ya no ve, para poder apagarlos. No llevan cifras. */
    @Transactional(readOnly = true)
    public Pagina<Umbral> listar(ContextoSesion ctx, int pagina, int limite) {
        return datos.conContexto(ctx, dsl -> avisos.deLaPersona(dsl, ctx.usuarioId(), pagina, limite));
    }

    private OffsetDateTime ahora() {
        return OffsetDateTime.ofInstant(reloj.ahora(), ZoneOffset.UTC);
    }
}
