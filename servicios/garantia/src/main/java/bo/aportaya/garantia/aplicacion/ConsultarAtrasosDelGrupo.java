package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.dominio.ResolucionDelAtraso;
import bo.aportaya.garantia.infraestructura.ExpedientesDeAtrasoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * En que quedo cada atraso de aporte de un grupo (CU-74 de {@code transparencia}, H3.S7.M3, «Grupo perfecto»).
 * Transparencia no lee este esquema (regla 98.1.1): pregunta y recibe una etiqueta por obligacion, sin personas ni
 * importes.
 *
 * <p>Solo la identidad de servicio {@code SERVICIO_TRANSPARENCIA} (o el propio backend): la ruta lo exige con
 * {@code @Permiso} y esta clase lo repite por el rol del contexto (AP-CU74-22). Quien lo llama no es el titular del
 * expediente, asi que la lectura corre como sistema (como {@code ConsultarRestriccion}) DESPUES de autorizar. La
 * resolucion se deduce de los hechos con {@link ResolucionDelAtraso}: nunca un campo que alguien escribe (regla 91.4).
 */
@Service
public class ConsultarAtrasosDelGrupo {

    static final String SERVICIO_TRANSPARENCIA = "SERVICIO_TRANSPARENCIA";

    private final Datos datos;
    private final ExpedientesDeAtrasoRepositorio expedientes;
    private final FirmezaDelExpediente firmeza;
    private final Reloj reloj;

    public ConsultarAtrasosDelGrupo(
            Datos datos, ExpedientesDeAtrasoRepositorio expedientes, FirmezaDelExpediente firmeza, Reloj reloj) {
        this.datos = datos;
        this.expedientes = expedientes;
        this.firmeza = firmeza;
        this.reloj = reloj;
    }

    public record Atraso(UUID obligacionId, ResolucionDelAtraso resolucion) {}

    @Transactional(readOnly = true)
    public List<Atraso> de(UUID grupoId, ContextoSesion ctx) {
        if (!ctx.esSistema() && !SERVICIO_TRANSPARENCIA.equals(ctx.rol())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(74, 22),
                    "Esta operacion solo la ejecuta el servicio " + SERVICIO_TRANSPARENCIA + ".");
        }
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> {
                    var salida = new ArrayList<Atraso>();
                    for (var e : expedientes.deAtrasoDelGrupo(dsl, grupoId)) {
                        salida.add(new Atraso(
                                e.obligacionId(),
                                ResolucionDelAtraso.de(firmeza.hechosDe(dsl, e), firmeza.plazoDeApelacion(), ahora)));
                    }
                    return List.copyOf(salida);
                }));
    }
}
