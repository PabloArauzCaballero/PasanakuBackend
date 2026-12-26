package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.HechosDelGrupoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lo que {@code transparencia} necesita del mayor para sellar un bloque (CU-72, F4.L5.M52): los asientos de un grupo
 * en un periodo, ya resueltos. Antes quien llamaba mandaba los hechos en el cuerpo y el sello firmaba lo que le dijeran.
 *
 * <p>Solo la identidad de servicio {@code SERVICIO_TRANSPARENCIA} (o el propio backend) lo pide: la ruta lo exige con
 * {@code @Permiso} y esta clase lo vuelve a exigir por el rol del contexto (AP-CU72-07). El periodo es acotado
 * (AP-CU72-08): un intervalo invertido o de mas de un anio no es un periodo, es una descarga del mayor.
 */
@Service
public class ConsultarHechosDelGrupo {

    static final String SERVICIO_TRANSPARENCIA = "SERVICIO_TRANSPARENCIA";
    static final Duration PERIODO_MAXIMO = Duration.ofDays(366);

    private final Datos datos;
    private final HechosDelGrupoRepositorio hechos;

    public ConsultarHechosDelGrupo(Datos datos, HechosDelGrupoRepositorio hechos) {
        this.datos = datos;
        this.hechos = hechos;
    }

    @Transactional(readOnly = true)
    public List<Asiento> de(UUID grupoId, OffsetDateTime desde, OffsetDateTime hasta, ContextoSesion ctx) {
        ReglasDeEjecucion.exigirServicio(ctx, SERVICIO_TRANSPARENCIA, CodigoError.de(72, 7));
        if (!hasta.isAfter(desde) || Duration.between(desde, hasta).compareTo(PERIODO_MAXIMO) > 0) {
            throw new ErrorDeNegocio(
                    CodigoError.de(72, 8), "El periodo debe ser un intervalo positivo de a lo sumo 366 dias.");
        }
        return datos.conContexto(ctx, dsl -> hechos.deLosAsientos(dsl, grupoId, desde, hasta));
    }

    /**
     * Desde cuando hay algo que sellar en el grupo. Sin esto, quien sella el primer bloque no tiene de donde arrancar: el
     * periodo de {@link #de} es acotado y «desde siempre» se rechaza.
     */
    @Transactional(readOnly = true)
    public Optional<OffsetDateTime> primero(UUID grupoId, ContextoSesion ctx) {
        ReglasDeEjecucion.exigirServicio(ctx, SERVICIO_TRANSPARENCIA, CodigoError.de(72, 7));
        return datos.conContexto(ctx, dsl -> hechos.primero(dsl, grupoId));
    }

    /**
     * Cuantos hechos sellables tiene cada grupo, para que transparencia encuentre los que quedaron sin sello. De a paginas
     * por grupo: {@code despuesDe} es el ultimo de la anterior.
     */
    @Transactional(readOnly = true)
    public List<Conteo> porGrupo(OffsetDateTime antesDe, Optional<UUID> despuesDe, int limite, ContextoSesion ctx) {
        ReglasDeEjecucion.exigirServicio(ctx, SERVICIO_TRANSPARENCIA, CodigoError.de(72, 7));
        return datos.conContexto(ctx, dsl -> hechos.porGrupo(dsl, antesDe, despuesDe, limite));
    }

    public record Conteo(UUID grupoId, int hechos) {}

    /** Un asiento del grupo con sus importes por moneda; el repositorio lo arma y la web lo publica. */
    public record Asiento(
            UUID id,
            long numero,
            OffsetDateTime fecha,
            String origenTipo,
            UUID origenId,
            String estado,
            List<PorMoneda> porMoneda) {}

    public record PorMoneda(String moneda, BigDecimal debe, BigDecimal haber) {}
}
