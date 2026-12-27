package bo.aportaya.cumplimiento.infraestructura;

import java.time.LocalDate;
import java.util.List;
import org.jooq.DSLContext;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Fuera de {@code local} y {@code test} el servicio no arranca si a un concepto que el producto ofrece le falta su umbral
 * vigente con la norma que lo respalda (regla 97.5.4). No propone ningun valor: dice cual falta y termina.
 */
@Component
@Profile("!local & !test")
public class GuardiaDeUmbralesUif implements ApplicationRunner {

    /** Lo que ofrece el producto (ADR-039: sin efectivo, cambio, giros ni remesas) y el formulario de su articulo. */
    private static final List<String[]> EXIGIDOS = List.of(
            new String[] {"PCC-01", "CARGA_BILLETERA", "true"},
            new String[] {"PCC-01", "RETIRO_BILLETERA", "true"},
            new String[] {"ROG-03", "TRANSFERENCIA_BILLETERA", "true"},
            new String[] {"ROG-03", "ELECTRONICA", "false"},
            new String[] {"ROG-03", "ELECTRONICA", "true"});

    private final DSLContext dsl;
    private final bo.aportaya.plataforma.dominio.Reloj reloj;

    public GuardiaDeUmbralesUif(DSLContext dsl, bo.aportaya.plataforma.dominio.Reloj reloj) {
        this.dsl = dsl;
        this.reloj = reloj;
    }

    @Override
    public void run(ApplicationArguments argumentos) {
        verificar(
                reloj.ahora().atZone(bo.aportaya.plataforma.dominio.Reloj.ZONA).toLocalDate());
    }

    void verificar(LocalDate hoy) {
        List<String> faltan = EXIGIDOS.stream()
                .filter(e -> !vigente(e, hoy))
                .map(e -> e[0] + " " + e[1] + (Boolean.parseBoolean(e[2]) ? " acumulado" : " por operacion"))
                .toList();
        if (!faltan.isEmpty()) {
            throw new IllegalStateException("Faltan umbrales de la UIF vigentes y con su norma en"
                    + " catalogo.umbral_reporte_uif: " + String.join(", ", faltan)
                    + ". Los carga Cumplimiento con su fuente; el servicio no arranca sin ellos.");
        }
    }

    private boolean vigente(String[] exigido, LocalDate hoy) {
        return dsl.fetchOne(
                        """
                        SELECT EXISTS (SELECT 1 FROM catalogo.umbral_reporte_uif
                                        WHERE formulario = ? AND concepto_operacion = ? AND es_acumulado = ?::boolean
                                          AND activo AND length(btrim(base_normativa)) > 0
                                          AND vigente_desde <= ?::date
                                          AND (vigente_hasta IS NULL OR vigente_hasta >= ?::date))
                        """,
                        exigido[0],
                        exigido[1],
                        exigido[2],
                        hoy,
                        hoy)
                .get(0, Boolean.class);
    }
}
