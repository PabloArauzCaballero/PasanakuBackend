package bo.aportaya.grupos.aplicacion;

import bo.aportaya.grupos.dominio.MiRetiroDeGrupo;
import bo.aportaya.grupos.infraestructura.MisRetirosDeGruposRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** CU-65 · que pasa con lo que aporto quien se fue. Solo lo de quien pregunta. */
@Service
public class ConsultarMisRetirosDeGrupos {

    private final Datos datos;
    private final MisRetirosDeGruposRepositorio retiros;

    public ConsultarMisRetirosDeGrupos(Datos datos, MisRetirosDeGruposRepositorio retiros) {
        this.datos = datos;
        this.retiros = retiros;
    }

    @Transactional(readOnly = true)
    public Pagina listar(Optional<UUID> despuesDe, int limite, ContextoSesion ctx) {
        // Se lee como sistema porque quien se fue ya no ve el grupo ni su calendario; la persona sale de la sesion.
        var filas = datos.conContexto(
                ctx, dsl -> Datos.comoSistema(dsl, () -> retiros.de(dsl, ctx.usuarioId(), despuesDe, limite + 1)));
        if (filas.size() <= limite) {
            return new Pagina(filas, Optional.empty());
        }
        var items = List.copyOf(filas.subList(0, limite));
        return new Pagina(items, Optional.of(items.get(limite - 1).solicitudId()));
    }

    public record Pagina(List<MiRetiroDeGrupo> items, Optional<UUID> proximo) {}
}
