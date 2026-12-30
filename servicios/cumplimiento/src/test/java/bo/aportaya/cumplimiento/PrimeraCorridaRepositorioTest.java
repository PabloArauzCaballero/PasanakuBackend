package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** La consulta que se corre antes de desplegar dice lo mismo que despues crea la primera corrida. */
class PrimeraCorridaRepositorioTest extends EscenarioDeUmbrales {

    private static final String[] TIPOS = {"RECARGA", "RETIRO", "TRANSFERENCIA_P2P", "DEVOLUCION"};
    private static final String REGISTROS = "SELECT count(*)::int FROM cumplimiento.registro_operacion_relevante";

    @Test
    @DisplayName("anuncia exactamente los formularios que despues se crean, y al terminar no anuncia ninguno mas")
    void anunciaLosQueCrea() throws IOException {
        int ajenos = anunciados();
        for (int persona = 0; persona < 25; persona++) {
            usuario = fixtura.usuario();
            cuenta = uif.cuentaBilletera(usuario, "USD");
            for (int i = 0; i < 12; i++) {
                // Variado y siempre igual: montos chicos y, uno de cada cuatro, cerca o por encima del umbral.
                int n = persona * 7919 + i * 104729;
                String monto = (n % 4 == 0 ? 900 + n % 3001 : 50 + n % 503) + ".00";
                confirmar(TIPOS[n / 4 % TIPOS.length], monto, i * 2 / 3);
            }
        }
        int esperados = anunciados() - ajenos;
        assertThat(esperados).as("se cruzan umbrales de verdad").isGreaterThan(25);

        int antes = contar(REGISTROS);
        var corrida = puestaAlDia();
        while (corrida.ejecutar().recuperadas() > 0) {
            // cada corrida tiene un tope de paginas
        }
        assertThat(contar(REGISTROS) - antes).isEqualTo(esperados);
        assertThat(anunciados()).isEqualTo(ajenos);
    }

    @Test
    @DisplayName(
            "en bolivianos anuncia lo que crea el motor: borde, redondeo, oficial antes que manual, fin de semana y reemplazada")
    void anunciaLosQueCreaEnBolivianos() throws IOException {
        cotizacion("2026-11-10", "8", "BCB");
        cotizacion("2026-11-13", "8", "BCB"); // viernes: la del fin de semana que sigue
        cotizacion("2026-11-10", "4", "MANUAL");
        cotizacion("2026-11-20", "1", "MANUAL");
        dslFixtura.execute("UPDATE catalogo.tipo_cambio SET reemplazado_en = now() WHERE fecha = '2026-11-20'");
        cotizacion("2026-11-20", "8", "MANUAL");
        int ajenos = anunciados();
        int sinCotizacionAjenas = sinCotizacion();

        // El umbral de cargas de la prueba es 1.000 dolares: 7999,96 / 8 = 999,995, que al par sube; 7999,88 queda
        // abajo.
        UUID borde = enBolivianos("7999.96", 0);
        UUID debajo = enBolivianos("7999.88", 0);
        UUID ultimoDia = enBolivianos("8000.00", 5);
        UUID sinNinguna = enBolivianos("8000.00", 6);
        UUID conReemplazada = enBolivianos("7999.88", 10);

        int esperados = anunciados() - ajenos;
        assertThat(sinCotizacion() - sinCotizacionAjenas).isEqualTo(1);
        int antes = contar(REGISTROS);
        var corrida = puestaAlDia();
        while (corrida.ejecutar().recuperadas() > 0) {
            // cada corrida tiene un tope de paginas
        }
        assertThat(contar(REGISTROS) - antes).isEqualTo(esperados).isEqualTo(2);
        assertThat(registrosDe(borde)).isEqualTo(1);
        assertThat(registrosDe(ultimoDia)).isEqualTo(1);
        assertThat(registrosDe(debajo) + registrosDe(sinNinguna) + registrosDe(conReemplazada))
                .isZero();
        assertThat(estado(sinNinguna)).isEqualTo("PENDIENTE_TIPO_CAMBIO");
        assertThat(anunciados()).isEqualTo(ajenos);
    }

    /** La vigencia es un solo valor: el de los dos servicios y el que repite la consulta. */
    @Test
    @DisplayName("cumplimiento, tarifas y la consulta previa usan la misma vigencia")
    void unaSolaVigencia() throws IOException {
        String variable = "${TIPO_CAMBIO_ANTIGUEDAD_MAXIMA_DIAS:5}";
        assertThat(leer("servicios/cumplimiento/src/main/resources/application.yml"))
                .contains("vigencia-dias: " + variable);
        assertThat(leer("servicios/tarifas/src/main/resources/application.yml"))
                .contains("antiguedad-maxima-dias: " + variable);
        assertThat(leer("despliegue/ensayos/formularios_primera_corrida.sql")
                        .split("cotizacion_desde\\([ld]\\.fecha, ", -1))
                .hasSize(3)
                .allSatisfy(t -> assertThat(t)
                        .satisfiesAnyOf(x -> assertThat(x).startsWith("5 /* vigencia */"), x -> assertThat(x)
                                .startsWith("-- Cuantos")));
    }

    private UUID enBolivianos(String monto, int dia) {
        usuario = fixtura.usuario();
        cuentaBob = uif.cuentaBilletera(usuario, "BOB");
        return confirmar("RECARGA", monto, "BOB", mediodia(dia));
    }

    private int registrosDe(UUID transaccion) {
        return dslFixtura
                .fetchOne(REGISTROS + " WHERE transaccion_id = ?", transaccion)
                .get(0, Integer.class);
    }

    /** La segunda consulta: cuantas quedarian sin medir por falta de cotizacion. */
    private static int sinCotizacion() throws IOException {
        String archivo = leer("despliegue/ensayos/formularios_primera_corrida.sql");
        String consulta =
                archivo.substring(archivo.indexOf("SELECT CASE WHEN NOT EXISTS"), archivo.indexOf("ROLLBACK;"));
        return dslFixtura.fetch(consulta.strip().replaceFirst(";$", "")).stream()
                .filter(f -> "sin cotizacion".equals(f.get("motivo")))
                .mapToInt(f -> f.get("operaciones", Integer.class))
                .sum();
    }

    private static String leer(String ruta) throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(raiz.resolve("despliegue/ensayos"))) {
            raiz = raiz.getParent();
        }
        return Files.readString(raiz.resolve(ruta));
    }

    /** La fila TOTAL de la primera consulta del archivo. */
    private static int anunciados() throws IOException {
        String archivo = leer("despliegue/ensayos/formularios_primera_corrida.sql");
        String consulta = archivo.substring(archivo.indexOf("WITH RECURSIVE"), archivo.indexOf("-- Lo que la primera"));
        return dslFixtura.fetch(consulta.strip().replaceFirst(";$", "")).stream()
                .filter(f -> "TOTAL".equals(f.get("mes")))
                .findFirst()
                .orElseThrow()
                .get("formularios_nuevos", Integer.class);
    }
}
