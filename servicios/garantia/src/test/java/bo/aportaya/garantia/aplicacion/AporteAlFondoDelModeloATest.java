package bo.aportaya.garantia.aplicacion;

import static bo.aportaya.plataforma.dominio.Moneda.BOB;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.dominio.AporteAlFondo;
import bo.aportaya.garantia.dominio.puertos.SaldoDelFondoEnElMayor;
import bo.aportaya.garantia.infraestructura.ParametrosDelModeloA;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

/**
 * F3.S3.M1 · el aporte al fondo, en los tres niveles del contrato (regla 65 para el mayor: DOBLE declarado) con
 * parametros SINTETICOS de prueba (no son una propuesta; D32 los fija Pablo).
 */
class AporteAlFondoDelModeloATest {

    private static ParametrosDelModeloA parametros() {
        var env = new StandardEnvironment();
        var p = "aportaya.modelo-a.parametros.";
        env.getPropertySources()
                .addFirst(new MapPropertySource(
                        "sintetico",
                        Map.ofEntries(
                                Map.entry(p + "porcentaje-del-fondo-por-nivel.NIVEL-INICIAL", "2.00"),
                                Map.entry(p + "porcentaje-del-fondo-por-nivel.NIVEL-ALTO", "1.50"),
                                Map.entry(p + "dias-de-gracia", "3"),
                                Map.entry(p + "tasa-de-recargo", "1.25"),
                                Map.entry(p + "tope-del-recargo.valor", "10.00"),
                                Map.entry(p + "tope-del-recargo.unidad", "PORCENTAJE_DE_LA_CUOTA"),
                                Map.entry(p + "umbral-de-solvencia.valor", "500.00"),
                                Map.entry(p + "umbral-de-solvencia.unidad", "MONTO"),
                                Map.entry(p + "umbral-de-solvencia.moneda", "BOB"),
                                Map.entry(p + "umbral-de-disolucion-automatica.valor", "3"),
                                Map.entry(p + "umbral-de-disolucion-automatica.unidad", "CUOTAS_IMPAGAS"))));
        return new ParametrosDelModeloA(env);
    }

    /** DOBLE del mayor: responde lo que se le configura; vacio = no respondio. */
    private static SaldoDelFondoEnElMayor mayorQueResponde(String saldo) {
        return (grupo, moneda) -> Optional.of(Dinero.de(saldo, moneda));
    }

    private static final SaldoDelFondoEnElMayor MAYOR_CAIDO = (grupo, moneda) -> Optional.empty();

    @Test
    @DisplayName(
            "correcto · cuota 500.00 al 2.00 % del nivel inicial: 10.00 al fondo, 490.00 al pozo, asiento D caja / H fondo")
    void correcto() {
        var s = new AporteAlFondoDelModeloA(parametros(), mayorQueResponde("10.00"));

        var aporte = s.calcular("NIVEL-INICIAL", Dinero.de("500.00", BOB));

        assertThat(aporte.alFondo()).isEqualTo(Dinero.de("10.00", BOB));
        assertThat(aporte.alPozo()).isEqualTo(Dinero.de("490.00", BOB));
        var partidas = aporte.partidas();
        assertThat(partidas).hasSize(2);
        assertThat(partidas.get(0))
                .containsEntry("cuenta", "CAJA_CUSTODIA_POR_LIQUIDAR")
                .containsEntry("debe", "10.00");
        assertThat(partidas.get(1)).containsEntry("cuenta", "FONDO_DEL_GRUPO").containsEntry("haber", "10.00");
        // Ningun asiento del fondo toca cuentas de la empresa: todas las cuentas estan en la lista del modelo A.
        assertThat(partidas)
                .allSatisfy(x -> assertThat(AporteAlFondo.CUENTAS_DEL_MODELO_A).contains((String) x.get("cuenta")));
        // El saldo sale del mayor (doble), no de una suma ad-hoc.
        assertThat(s.saldoDelFondo(UUID.randomUUID(), BOB)).isEqualTo(Dinero.de("10.00", BOB));
    }

    @Test
    @DisplayName(
            "limite · el residuo no se pierde (333.33 al 1.50 % = 4.99 y 328.34), 0 % no asienta, 100 % lo manda todo al fondo")
    void limite() {
        var s = new AporteAlFondoDelModeloA(parametros(), mayorQueResponde("0.00"));

        var inexacto = s.calcular("NIVEL-ALTO", Dinero.de("333.33", BOB));
        assertThat(inexacto.alFondo()).isEqualTo(Dinero.de("4.99", BOB));
        assertThat(inexacto.alFondo().mas(inexacto.alPozo())).isEqualTo(inexacto.cuota());

        var cero = AporteAlFondo.de(Dinero.de("500.00", BOB), BigDecimal.ZERO);
        assertThat(cero.partidas()).isEmpty();

        var todo = AporteAlFondo.de(Dinero.de("500.00", BOB), new BigDecimal("100"));
        assertThat(todo.alPozo().esCero()).isTrue();
        assertThat(todo.alFondo()).isEqualTo(Dinero.de("500.00", BOB));
    }

    @Test
    @DisplayName(
            "invalido · nivel sin porcentaje, porcentaje fuera de 0..100, cuota negativa y mayor caido se rechazan")
    void invalido() {
        var s = new AporteAlFondoDelModeloA(parametros(), MAYOR_CAIDO);

        assertThatThrownBy(() -> s.calcular("NIVEL-INVENTADO", Dinero.de("500.00", BOB)))
                .isInstanceOf(ErrorDeDominio.class)
                .hasMessageContaining("NIVEL-INVENTADO");
        assertThatThrownBy(() -> AporteAlFondo.de(Dinero.de("500.00", BOB), new BigDecimal("100.01")))
                .isInstanceOf(ErrorDeDominio.class);
        assertThatThrownBy(() -> AporteAlFondo.de(Dinero.de("500.00", BOB), new BigDecimal("-1")))
                .isInstanceOf(ErrorDeDominio.class);
        assertThatThrownBy(() -> AporteAlFondo.de(Dinero.de("-1.00", BOB), BigDecimal.ONE))
                .isInstanceOf(ErrorDeDominio.class);
        // Mayor sin respuesta: no hay saldo, NUNCA se lee como cero.
        assertThatThrownBy(() -> s.saldoDelFondo(UUID.randomUUID(), Moneda.BOB)).isInstanceOf(ErrorDeDominio.class);
    }
}
