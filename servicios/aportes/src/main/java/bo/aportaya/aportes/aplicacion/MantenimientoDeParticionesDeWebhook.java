package bo.aportaya.aportes.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * F1.L1.M16 · el mantenimiento mensual de las particiones de {@code aportes.webhook_pasarela} (P-15: 24 meses de
 * retencion). <b>No decide nada</b>: llama a {@code aportes.fn_webhook_mantener_particiones}, que vive en la base porque
 * DETACH/DROP de una particion exige ser dueno de la tabla y el rol de la aplicacion no lo es. La funcion crea las
 * particiones del mes en curso y de los siguientes y suelta las que vencieron, <b>sin un solo DELETE sobre un aviso</b>
 * (regla 91.1.3). Es idempotente: una segunda corrida el mismo dia no encuentra nada que crear ni soltar.
 */
@Service
public class MantenimientoDeParticionesDeWebhook {

    /** P-15: 24 meses de retencion del aviso en crudo. Dato de politica, no se infiere (97.5.4). */
    public static final int MESES_DE_RETENCION = 24;

    /** Cuantos meses por delante se dejan creados: asi un aviso nunca cae al desborde por falta de particion. */
    public static final int MESES_ADELANTE = 3;

    private final Datos datos;

    public MantenimientoDeParticionesDeWebhook(Datos datos) {
        this.datos = datos;
    }

    /** Lo que hizo la corrida; solo conteos, nunca contenido de avisos. */
    public record Resultado(int creadas, int sueltas, int eliminadas, long clavesPurgadas, int pendientes) {}

    @Transactional
    public Resultado correr(ContextoSesion ctx, LocalDate hoy, boolean eliminar) {
        return datos.conContexto(ctx, dsl -> {
            var fila = dsl.fetchOne(
                    """
                    SELECT creadas, sueltas, eliminadas, claves_purgadas, pendientes
                      FROM aportes.fn_webhook_mantener_particiones(?::date, ?, ?, ?)
                    """,
                    hoy.toString(),
                    MESES_DE_RETENCION,
                    MESES_ADELANTE,
                    eliminar);
            return new Resultado(
                    fila.get("creadas", Integer.class),
                    fila.get("sueltas", Integer.class),
                    fila.get("eliminadas", Integer.class),
                    fila.get("claves_purgadas", Long.class),
                    fila.get("pendientes", Integer.class));
        });
    }
}
