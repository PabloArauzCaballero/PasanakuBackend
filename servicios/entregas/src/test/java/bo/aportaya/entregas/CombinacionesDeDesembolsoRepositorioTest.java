package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.dominio.puertos.ProveedorDeLasOrdenes;
import bo.aportaya.entregas.infraestructura.AchInterbancariaSimulada;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.builder.SpringApplicationBuilder;

/**
 * Las ocho mezclas de entrega automatica, banco simulado y proveedor de desembolso, levantando el servicio entero. El
 * banco simulado existe solo con su interruptor y el del proveedor, y una orden automatica solo tiene proveedor si hay
 * banco que la conteste.
 */
class CombinacionesDeDesembolsoRepositorioTest {

    @ParameterizedTest(name = "automatica={0} banco-simulado={1} proveedor={2}")
    @CsvSource({
        "false, false, false",
        "false, false, true",
        "false, true, false",
        "false, true, true",
        "true, false, false",
        "true, false, true",
        "true, true, false",
        "true, true, true"
    })
    @DisplayName("el servicio arranca con cualquier mezcla y no emite ordenes que nadie vaya a contestar")
    void arrancaYNoDejaOrdenesSinRespuesta(boolean automatica, boolean banco, boolean proveedor) {
        var base = BaseDePrueba.contenedor();
        List<String> opciones = new ArrayList<>(List.of(
                "--server.port=0",
                "--spring.profiles.active=test",
                "--spring.application.name=entregas-mezclas",
                "--spring.datasource.url=" + base.getJdbcUrl(),
                "--spring.datasource.username=" + base.getUsername(),
                "--spring.datasource.password=" + base.getPassword(),
                "--spring.kafka.bootstrap-servers=" + BaseDePrueba.kafka().getBootstrapServers(),
                "--aportaya.jwt.jwks-uri=http://identidad:8080/.well-known/jwks.json",
                "--SEGURIDAD_PIMIENTA=pimienta-de-prueba",
                "--ENTREGAS_STEP_UP_EXIGIDO_DESDE=2026-12-15T00:00:00Z",
                "--ENTREGAS_LLAVE_CIFRADO_CUENTAS=llave-de-cifrado-de-prueba",
                "--aportaya.entrega-automatica.habilitada=" + automatica,
                "--aportaya.entrega-automatica.metodo-desembolso=ACH_INTERBANCARIA",
                "--aportaya.entrega-automatica.proveedor-desembolso-id=a0c00000-0000-4000-8000-000000000001",
                "--aportaya.proveedor-desembolso.ach-simulado.habilitado=" + banco,
                "--aportaya.proveedor-desembolso.habilitado=" + proveedor,
                "--aportaya.proveedor-desembolso.secreto=secreto-sintetico-de-las-mezclas"));

        try (var servicio = new SpringApplicationBuilder(Aplicacion.class).run(opciones.toArray(String[]::new))) {
            assertThat(servicio.getBeanNamesForType(AchInterbancariaSimulada.class))
                    .hasSize(banco && proveedor ? 1 : 0);
            var ordenes = servicio.getBeanProvider(ProveedorDeLasOrdenes.class).getIfAvailable();
            if (automatica) {
                assertThat(ordenes.para("ACH_INTERBANCARIA").isPresent()).isEqualTo(banco && proveedor);
            } else {
                assertThat(ordenes).isNull();
            }
        }
    }
}
