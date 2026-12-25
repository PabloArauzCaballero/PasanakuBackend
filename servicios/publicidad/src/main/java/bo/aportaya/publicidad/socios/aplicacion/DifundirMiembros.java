package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.publicidad.socios.infraestructura.DifusionDeMiembrosRepositorio;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * CU-145 · avisa quien representa a cada negocio y con que rol ({@code publicidad.miembro_de_socio_actualizado}, ADR-070):
 * sin este aviso el chat no sabe quien atiende y el negocio no ve su bandeja. El aviso y la marca van en la MISMA
 * transaccion (outbox, regla 98.3.3). Cubre todo camino de escritura y tambien los vinculos anteriores a R-PUB-22.
 */
@Service
public class DifundirMiembros {

    private final TransaccionDeSocios tx;
    private final DifusionDeMiembrosRepositorio miembros;
    private final Outbox outbox;

    public DifundirMiembros(TransaccionDeSocios tx, DifusionDeMiembrosRepositorio miembros, Outbox outbox) {
        this.tx = tx;
        this.miembros = miembros;
        this.outbox = outbox;
    }

    /** Difunde hasta {@code tope} y devuelve cuantos; si devuelve el tope, puede quedar mas. */
    public int correr(int tope) {
        UUID correlacion = UUID.randomUUID();
        var sistema = ContextoSesion.deSistema(UUID.randomUUID(), new Traza(correlacion.toString()));
        return tx.comoSistema(sistema, dsl -> {
            var pendientes = miembros.tomar(dsl, tope);
            for (var m : pendientes) {
                outbox.emitir(
                        dsl,
                        new EventoDominio(
                                "publicidad.miembro_de_socio_actualizado",
                                "representante_socio_comercial",
                                m.id(),
                                Map.of(
                                        "socioId", m.socioId().toString(),
                                        "usuarioId", m.usuarioId().toString(),
                                        "rol", m.rol(),
                                        "activo", m.activo(),
                                        "version", m.version()),
                                correlacion));
                miembros.marcar(dsl, m);
            }
            return pendientes.size();
        });
    }
}
