package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.publicidad.socios.aplicacion.TransaccionDeSocios;
import bo.aportaya.publicidad.socios.dominio.SocioDeLaCompra;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** {@link SocioDeLaCompra} leyendo {@code compra_a_aliado.socio_comercial_id} (ya comprometida antes de retener). */
@Component
public class SocioDeLaCompraRepositorio implements SocioDeLaCompra {

    private final TransaccionDeSocios tx;

    public SocioDeLaCompraRepositorio(TransaccionDeSocios tx) {
        this.tx = tx;
    }

    @Override
    public Optional<UUID> de(UUID compraId) {
        var sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        return tx.en(sistema, dsl -> dsl.fetchOptional(
                        "SELECT socio_comercial_id FROM publicidad.compra_a_aliado WHERE id = ?::uuid", compraId)
                .map(r -> r.get(0, UUID.class)));
    }
}
