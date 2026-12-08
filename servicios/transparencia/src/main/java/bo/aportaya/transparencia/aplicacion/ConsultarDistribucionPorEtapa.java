package bo.aportaya.transparencia.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.transparencia.infraestructura.EtapaRepositorio;
import bo.aportaya.transparencia.infraestructura.ModeloRepositorio;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * D10 (Pablo, 2026-12-08): «en la Etapa N hay X personas». Solo el conteo por etapa del modelo vigente; nadie queda
 * identificado (regla 90.2.8). Lista vacia si no hay modelo vigente, como {@link ListarEtapas}.
 */
@Service
public class ConsultarDistribucionPorEtapa {

    private final Datos datos;
    private final ModeloRepositorio modelos;
    private final EtapaRepositorio etapas;
    private final Reloj reloj;

    public ConsultarDistribucionPorEtapa(Datos datos, ModeloRepositorio modelos, EtapaRepositorio etapas, Reloj reloj) {
        this.datos = datos;
        this.modelos = modelos;
        this.etapas = etapas;
        this.reloj = reloj;
    }

    @Transactional(readOnly = true)
    public List<ConteoDeEtapa> ejecutar(ContextoSesion ctx) {
        return datos.conContexto(
                ctx, dsl -> modelos.modeloVigente(dsl, reloj.ahora().atOffset(ZoneOffset.UTC))
                        .map(modelo -> Datos.comoSistema(dsl, () -> etapas.personasPorEtapa(dsl, modelo.id()).stream()
                                .map(c -> new ConteoDeEtapa(c.codigo(), c.nombre(), c.orden(), c.personas()))
                                .toList()))
                        .orElse(List.of()));
    }

    /** Una etapa y cuantas personas hay en ella. Nada que identifique a nadie. */
    public record ConteoDeEtapa(String codigo, String nombre, short orden, long personas) {}
}
