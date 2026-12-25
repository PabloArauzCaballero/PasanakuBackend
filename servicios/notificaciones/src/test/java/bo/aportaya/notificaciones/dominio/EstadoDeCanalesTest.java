package bo.aportaya.notificaciones.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.dominio.EleccionDeProveedor.Candidato;
import bo.aportaya.notificaciones.dominio.EstadoDeCanales.DeCanal;
import bo.aportaya.notificaciones.dominio.EstadoDeCanales.Estado;
import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** L11 · Why each channel does or does not send: the four states, without IN_APP. */
class EstadoDeCanalesTest {

    private static Candidato fila(String codigo, boolean activo, String... canales) {
        return new Candidato(codigo, List.of(canales), 1, BigDecimal.ZERO, 100, activo);
    }

    private static DeCanal de(List<DeCanal> estados, Canal canal) {
        return estados.stream().filter(e -> e.canal() == canal).findFirst().orElseThrow();
    }

    @Test
    @DisplayName("Sin filas: todo canal sale SIN_CONFIGURAR, y IN_APP no se lista")
    void sinProveedores() {
        var estados = EstadoDeCanales.de(List.of(), EnumSet.allOf(Canal.class));

        assertThat(estados).extracting(DeCanal::estado).containsOnly(Estado.SIN_CONFIGURAR);
        assertThat(estados).extracting(DeCanal::canal).doesNotContain(Canal.IN_APP);
    }

    @Test
    @DisplayName("Con filas pero adaptador simulado: SIMULADO aunque la fila este activa")
    void simulado() {
        var estados = EstadoDeCanales.de(List.of(fila("SMS_X", true, "SMS")), Set.of());

        assertThat(de(estados, Canal.SMS)).isEqualTo(new DeCanal(Canal.SMS, Estado.SIMULADO, 1, 0));
    }

    @Test
    @DisplayName("Adaptador real y ninguna fila activa: INACTIVO con la cuenta de inactivos")
    void inactivo() {
        var estados = EstadoDeCanales.de(
                List.of(fila("CORREO_A", false, "CORREO"), fila("CORREO_B", false, "CORREO", "SMS")),
                Set.of(Canal.CORREO));

        assertThat(de(estados, Canal.CORREO)).isEqualTo(new DeCanal(Canal.CORREO, Estado.INACTIVO, 0, 2));
        assertThat(de(estados, Canal.SMS).estado()).isEqualTo(Estado.SIMULADO);
    }

    @Test
    @DisplayName("Adaptador real y al menos una fila activa: ACTIVO")
    void activo() {
        var estados = EstadoDeCanales.de(
                List.of(fila("PUSH_A", true, "PUSH"), fila("PUSH_B", false, "PUSH")), Set.of(Canal.PUSH));

        assertThat(de(estados, Canal.PUSH)).isEqualTo(new DeCanal(Canal.PUSH, Estado.ACTIVO, 1, 1));
    }
}
