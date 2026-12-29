package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.PersonaParaCribar;
import bo.aportaya.identidad.infraestructura.PersonasParaCribadoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.RastroDeLectura;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Condicion 125 (CU-143) · nombre y fecha de nacimiento para que cumplimiento los compare con las listas. No los guarda: los pide
 * cada vez. Solo llega la identidad de servicio de cumplimiento (lo decide la guardia de la ruta), y cada persona devuelta
 * deja su rastro en la misma transaccion: si no se puede escribir, no se contesta. Es una tarea del sistema, sin operador.
 */
@Service
public class ConsultarPersonasParaCribado {

    private static final String JUSTIFICACION = "CU-143: comparar con las listas (cumplimiento)";

    private final Datos datos;
    private final PersonasParaCribadoRepositorio personas;
    private final Reloj reloj;

    public ConsultarPersonasParaCribado(Datos datos, PersonasParaCribadoRepositorio personas, Reloj reloj) {
        this.datos = datos;
        this.personas = personas;
        this.reloj = reloj;
    }

    @Transactional
    public List<PersonaParaCribar> despuesDe(UUID ultimo, int limite, String ip, ContextoSesion ctx) {
        return conRastro(ip, ctx, dsl -> personas.despuesDe(dsl, ultimo, limite));
    }

    @Transactional
    public List<PersonaParaCribar> de(List<UUID> usuarioIds, String ip, ContextoSesion ctx) {
        return conRastro(ip, ctx, dsl -> personas.de(dsl, usuarioIds));
    }

    private List<PersonaParaCribar> conRastro(
            String ip, ContextoSesion ctx, Function<DSLContext, List<PersonaParaCribar>> lectura) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> {
                    var leidas = lectura.apply(dsl);
                    leidas.forEach(p -> RastroDeLectura.registrar(
                            dsl, ctx.usuarioId(), p.usuarioId(), "FICHA_PARTICIPANTE", JUSTIFICACION, ip, ahora));
                    return leidas;
                }));
    }
}
