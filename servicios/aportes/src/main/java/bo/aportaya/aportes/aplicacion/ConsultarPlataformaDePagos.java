package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.dominio.PlataformaDePagos.Proveedor;
import bo.aportaya.aportes.dominio.PlataformaDePagos.Webhook;
import bo.aportaya.aportes.infraestructura.AprobacionDeReembolsoRepositorio;
import bo.aportaya.aportes.infraestructura.AprobacionDeReembolsoRepositorio.Desde;
import bo.aportaya.aportes.infraestructura.AprobacionDeReembolsoRepositorio.PorDevolver;
import bo.aportaya.aportes.infraestructura.PlataformaDePagosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Sistemas › Proveedores y Webhooks: lo que aportes sabe de sus integraciones, solo lectura. */
@Service
public class ConsultarPlataformaDePagos {

    private final Datos datos;
    private final PlataformaDePagosRepositorio repositorio;
    private final AprobacionDeReembolsoRepositorio aprobaciones = new AprobacionDeReembolsoRepositorio();

    public ConsultarPlataformaDePagos(Datos datos, PlataformaDePagosRepositorio repositorio) {
        this.datos = datos;
        this.repositorio = repositorio;
    }

    @Transactional(readOnly = true)
    public List<Proveedor> proveedores(ContextoSesion ctx) {
        return datos.conContexto(ctx, repositorio::proveedores);
    }

    /** CU-19 · los reembolsos aprobados cuya plata todavia no volvio, el mas viejo primero. */
    @Transactional(readOnly = true)
    public PaginaPorDevolver reembolsosPorDevolver(Optional<Desde> desde, int limite, ContextoSesion ctx) {
        // Uno de mas para saber si hay otra pagina sin contar toda la tabla.
        var filas = datos.conContexto(
                ctx, dsl -> Datos.comoSistema(dsl, () -> aprobaciones.porDevolver(dsl, desde, limite + 1)));
        boolean hayMas = filas.size() > limite;
        var pagina = hayMas ? filas.subList(0, limite) : filas;
        var ultimo = hayMas ? pagina.get(limite - 1) : null;
        return new PaginaPorDevolver(
                pagina, hayMas ? Optional.of(new Desde(ultimo.aprobadoEn(), ultimo.reembolsoId())) : Optional.empty());
    }

    public record PaginaPorDevolver(List<PorDevolver> items, Optional<Desde> proximo) {}

    @Transactional(readOnly = true)
    public List<Webhook> webhooks(int limite, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> repositorio.webhooks(dsl, limite));
    }
}
