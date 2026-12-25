package bo.aportaya.erp.aplicacion;

import bo.aportaya.erp.dominio.HechoContable;
import bo.aportaya.erp.infraestructura.EnlacesDeAsientoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * El libro avisa que registro un asiento y el ERP lo une a su documento (ADR-096). El aviso llega al menos una vez: el
 * mismo mensaje, o el mismo hecho en otro mensaje, deja un solo enlace. Si el hecho ya estaba unido a OTRO asiento hay dos
 * asientos para un hecho: se rechaza en vez de elegir uno.
 */
@Service
public class EnlazarAsiento {

    static final String CONSUMIDOR = "erp.enlace_de_asiento";

    private final Datos datos;
    private final EnlacesDeAsientoRepositorio enlaces;
    private final Consumidos consumidos;

    public EnlazarAsiento(
            Datos datos, EnlacesDeAsientoRepositorio enlaces, @Value("${aportaya.esquema}") String esquema) {
        this.datos = datos;
        this.enlaces = enlaces;
        this.consumidos = new Consumidos(esquema);
    }

    @Transactional
    public Resultado enlazar(AsientoRegistrado aviso, ContextoSesion ctx) {
        if (HechoContable.Tipo.deOrigen(aviso.origenTipo()).isEmpty()) {
            return Resultado.DE_OTRO_SERVICIO;
        }
        return datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, aviso.eventoId(), CONSUMIDOR)) {
                return Resultado.YA_ENLAZADO;
            }
            if (enlaces.enlazar(dsl, aviso.origenTipo(), aviso.origenId(), aviso.hecho(), aviso.asientoId())) {
                return Resultado.ENLAZADO;
            }
            UUID previo = enlaces.asientoDe(dsl, aviso.origenTipo(), aviso.origenId(), aviso.hecho())
                    .orElseThrow();
            if (!previo.equals(aviso.asientoId())) {
                throw new IllegalStateException("El hecho %s de %s ya tiene el asiento %s y llego el %s"
                        .formatted(aviso.hecho(), aviso.origenId(), previo, aviso.asientoId()));
            }
            return Resultado.YA_ENLAZADO;
        });
    }

    public enum Resultado {
        ENLAZADO,
        YA_ENLAZADO,
        DE_OTRO_SERVICIO
    }

    public record AsientoRegistrado(UUID eventoId, UUID asientoId, String origenTipo, UUID origenId, String hecho) {}
}
