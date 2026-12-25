package bo.aportaya.tarifas.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.tarifas.infraestructura.ParametroCongeladoRepositorio;
import bo.aportaya.tarifas.infraestructura.ParametroCongeladoRepositorio.Congelado;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-132 · congelar los parametros financieros del grupo al consumir {@code grupos.grupo_iniciado} (R-TAR-17).
 *
 * <ul>
 *   <li><b>Una sola vez por evento</b>: la marca de {@code evento_consumido} y las filas congeladas van en la MISMA
 *       transaccion; un reintento del broker no escribe nada.
 *   <li><b>Una sola copia por grupo, parametro y nivel</b>: la unicidad de la base decide. Otro {@code grupo_iniciado}
 *       del mismo grupo (evento distinto) devuelve {@link Resultado#YA_CONGELADO} y no cambia lo congelado.
 *   <li><b>Una version aprobada despues no cambia al grupo</b>: se congela la version vigente al momento de iniciar.
 * </ul>
 */
@Service
public class CongelarParametrosDelGrupo {

    /** Quien consume, para la marca de eventos ya procesados. */
    public static final String CONSUMIDOR = "tarifas.congelar-parametros-del-grupo";

    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-0000000000f7");

    public enum Resultado {
        CONGELADO,
        YA_CONGELADO,
        DUPLICADO
    }

    /** Lo que {@code grupos.grupo_iniciado} aporta a este consumidor: solo el grupo (el resto es de otros). */
    public record GrupoIniciado(UUID eventoId, UUID correlationId, UUID grupoId) {}

    private final Datos datos;
    private final ParametroCongeladoRepositorio congelados;
    private final Reloj reloj;
    private final Consumidos consumidos = new Consumidos("tarifas");

    public CongelarParametrosDelGrupo(Datos datos, ParametroCongeladoRepositorio congelados, Reloj reloj) {
        this.datos = datos;
        this.congelados = congelados;
        this.reloj = reloj;
    }

    @Transactional
    public Resultado procesar(GrupoIniciado grupo) {
        ContextoSesion ctx = ContextoSesion.deSistema(
                PROCESO, new Traza(grupo.correlationId().toString()));
        return datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, grupo.eventoId(), CONSUMIDOR)) {
                return Resultado.DUPLICADO;
            }
            int escritas =
                    congelados.congelar(dsl, grupo.grupoId(), reloj.ahora().atOffset(ZoneOffset.UTC));
            return escritas > 0 ? Resultado.CONGELADO : Resultado.YA_CONGELADO;
        });
    }

    /** La consulta por grupo: lo que quedo congelado, sin identidades. */
    @Transactional(readOnly = true)
    public List<Congelado> deGrupo(UUID grupoId, UUID correlationId) {
        ContextoSesion ctx = ContextoSesion.deSistema(PROCESO, new Traza(correlationId.toString()));
        return datos.conContexto(ctx, dsl -> congelados.deGrupo(dsl, grupoId));
    }
}
