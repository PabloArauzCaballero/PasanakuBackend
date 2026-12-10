package bo.aportaya.transparencia.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.transparencia.dominio.GrupoPerfecto;
import bo.aportaya.transparencia.dominio.puertos.PeriodosDelCiclo;
import bo.aportaya.transparencia.infraestructura.LogroDeGrupoRepositorio;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * H3.S7.M3 · Otorga «Grupo perfecto» al cerrar un ciclo. Una vez por ciclo: la clave determinista de
 * {@link GrupoPerfecto#claveDeIdempotencia} y el indice {@code UNIQUE} de la base deciden, no un SELECT previo. Al
 * otorgarse emite {@code transparencia.grupo_perfecto_otorgado} por outbox (en la misma transaccion) para que
 * {@code garantia} devuelva el fondo antes (CU-29).
 *
 * <p>Falla cerrado: sin los periodos de sus duenos no se otorga ni se descarta nada ({@code AP-CU74-90}, reintentable).
 */
@Service
public class OtorgarGrupoPerfecto {

    static final String CODIGO = "GRUPO_PERFECTO";
    private static final int REINTENTAR_EN_SEGUNDOS = 30;

    public enum Resultado {
        OTORGADO,
        YA_OTORGADO,
        PENDIENTE_DE_EXPEDIENTES,
        NO_CORRESPONDE
    }

    private final Datos datos;
    private final LogroDeGrupoRepositorio logros;
    private final Outbox outbox;
    private final Reloj reloj;
    private final ObjectProvider<PeriodosDelCiclo> periodos;
    private final int minimoDeParticipantes;

    public OtorgarGrupoPerfecto(
            Datos datos,
            LogroDeGrupoRepositorio logros,
            Outbox outbox,
            Reloj reloj,
            ObjectProvider<PeriodosDelCiclo> periodos,
            @Value("${aportaya.logros.grupo-perfecto.minimo-de-participantes}") int minimoDeParticipantes) {
        this.datos = datos;
        this.logros = logros;
        this.outbox = outbox;
        this.reloj = reloj;
        this.periodos = periodos;
        this.minimoDeParticipantes = minimoDeParticipantes;
    }

    @Transactional
    public Resultado alCerrarElCiclo(UUID grupoId, int ciclo, ContextoSesion ctx) {
        PeriodosDelCiclo.Ciclo hechos = leer(grupoId, ciclo);
        var veredicto = GrupoPerfecto.evaluar(hechos.cerrado(), hechos.periodosPorPersona(), minimoDeParticipantes);
        switch (veredicto) {
            case NO_CORRESPONDE:
                return Resultado.NO_CORRESPONDE;
            case PENDIENTE_DE_EXPEDIENTES:
                return Resultado.PENDIENTE_DE_EXPEDIENTES;
            default:
                break;
        }
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            var id = logros.otorgar(
                    dsl, grupoId, ciclo, CODIGO, GrupoPerfecto.claveDeIdempotencia(grupoId, ciclo), ahora);
            if (id.isEmpty()) {
                return Resultado.YA_OTORGADO;
            }
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "transparencia.grupo_perfecto_otorgado",
                            "logro_de_grupo",
                            id.get(),
                            Map.of("grupoId", grupoId.toString(), "ciclo", Integer.toString(ciclo)),
                            UUID.fromString(ctx.traza().id())));
            return Resultado.OTORGADO;
        });
    }

    private PeriodosDelCiclo.Ciclo leer(UUID grupoId, int ciclo) {
        var puerto = periodos.getIfAvailable();
        try {
            if (puerto != null) {
                var respuesta = puerto.de(grupoId, ciclo);
                if (respuesta.isPresent()) {
                    return respuesta.get();
                }
            }
        } catch (RuntimeException caido) {
            // Un fallo de cualquier dueño es «no se sabe»: la rama de abajo falla cerrado.
        }
        throw new ServicioNoDisponible(
                CodigoError.de(74, 90),
                "No pudimos leer los periodos del ciclo ahora: no se otorga el logro. Reintenta en unos segundos.",
                REINTENTAR_EN_SEGUNDOS);
    }
}
