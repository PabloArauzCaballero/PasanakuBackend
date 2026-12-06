package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.publicidad.socios.dominio.CuentaDelNegocio.Cuenta;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** H2.S1.M1 · la bandeja y la ficha del expediente contra PostgreSQL real: paginacion determinista y faltantes. */
class ExpedientesDeSocioRepositorioTest extends BaseDeSocios {

    @Test
    @DisplayName("la bandeja pagina por cursor sin repetir ni perder expedientes, filtrada por estado")
    void paginaSinRepetir() {
        UUID operador = usuario();
        for (int i = 0; i < 5; i++) {
            cu143.abrir(entradaSintetica(), UUID.randomUUID().toString(), sesionDe(operador));
        }
        Set<UUID> vistos = new HashSet<>();
        String cursor = null;
        int paginas = 0;
        do {
            var p = expedientes.listar("BORRADOR", 2, cursor, sesionDe(operador));
            p.filas().forEach(f -> assertThat(vistos.add(f.resumen().socioId())).isTrue());
            p.filas().forEach(f -> assertThat(f.resumen().estado()).isEqualTo("BORRADOR"));
            cursor = p.proximoCursor().orElse(null);
            paginas++;
        } while (cursor != null && paginas < 1000);
        assertThat(vistos.size()).isGreaterThanOrEqualTo(5);
        assertThat(contar("SELECT count(*) FROM publicidad.expediente_kyb_socio WHERE estado = 'BORRADOR'"))
                .isEqualTo(vistos.size());
    }

    @Test
    @DisplayName("la ficha recién abierta lista todo lo que falta, con la cuenta que informa núcleo")
    void fichaConFaltantes() {
        UUID operador = usuario();
        nucleo.cuenta = Cuenta.leida("****4321", "PENDIENTE");
        var v = cu143.abrir(entradaSintetica(), UUID.randomUUID().toString(), sesionDe(operador));
        assertThat(v.faltantes())
                .containsExactly(
                        "DOCUMENTO_NIT",
                        "DOCUMENTO_MATRICULA_SEPREC",
                        "DOCUMENTO_PODER_REPRESENTANTE",
                        "REPRESENTANTE_LEGAL",
                        "KYC_REPRESENTANTE",
                        "CRIBADO",
                        "CUENTA_BANCARIA_VERIFICADA");
        assertThat(v.cuenta()).isPresent();
        var fila = expedientes.listar(null, 100, null, sesionDe(operador)).filas().stream()
                .filter(f -> f.resumen().socioId().equals(v.ficha().socioId()))
                .findFirst();
        // la bandeja no pregunta a nucleo: cuenta los faltantes locales (6)
        fila.ifPresent(f -> assertThat(f.faltantes()).isEqualTo(6));
    }

    @Test
    @DisplayName("con núcleo caído la ficha se ve igual, sin cuenta y con la cuenta entre los faltantes")
    void fichaConNucleoCaido() {
        UUID operador = usuario();
        nucleo.cuenta = Cuenta.noDisponible();
        var v = cu143.abrir(entradaSintetica(), UUID.randomUUID().toString(), sesionDe(operador));
        assertThat(v.cuenta()).isEmpty();
        assertThat(v.faltantes()).contains("CUENTA_BANCARIA_VERIFICADA");
    }

    @Test
    @DisplayName("un socio inexistente es 404 y un cursor o un estado ilegibles son 400")
    void inexistenteYEntradaMala() {
        UUID operador = usuario();
        assertThatThrownBy(() -> expedientes.ver(UUID.randomUUID(), sesionDe(operador)))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, e -> assertThat(e.estado()).isEqualTo(404));
        assertThatThrownBy(() -> expedientes.listar(null, 10, "no-es-un-cursor", sesionDe(operador)))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, e -> assertThat(e.estado()).isEqualTo(400));
        assertThatThrownBy(() -> expedientes.listar("CUALQUIERA", 10, null, sesionDe(operador)))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, e -> assertThat(e.estado()).isEqualTo(400));
    }
}
