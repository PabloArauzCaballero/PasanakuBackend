package bo.aportaya.entregas.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CuentaPorDecidirTest {

    private static final UUID ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final String[] DATOS = {
        "hash", "****6677", "Banco", "AHORRO", "BOB", "Titular Sintetico", "6100200", "EN_REVISION", "decision-1"
    };

    private static CuentaPorDecidir con(UUID id, UUID titular, String... d) {
        return new CuentaPorDecidir(id, titular, d[0], d[1], d[2], d[3], d[4], d[5], d[6], d[7], d[8]);
    }

    @Test
    @DisplayName("la misma cuenta da la misma huella; cambiar cualquier dato, la cuenta o el titular da otra")
    void cadaDatoCuenta() {
        var huellas = new HashSet<String>();
        assertThat(con(ID, ID, DATOS).huella()).isEqualTo(con(ID, ID, DATOS).huella());
        huellas.add(con(ID, ID, DATOS).huella());
        huellas.add(con(UUID.randomUUID(), ID, DATOS).huella());
        huellas.add(con(ID, UUID.randomUUID(), DATOS).huella());
        for (int i = 0; i < DATOS.length; i++) {
            String[] otros = DATOS.clone();
            otros[i] = DATOS[i] + "x";
            huellas.add(con(ID, ID, otros).huella());
        }
        assertThat(huellas).hasSize(3 + DATOS.length);
    }

    @Test
    @DisplayName(
            "limite · correr una letra de un dato al siguiente no da la misma huella, y sin decisión previa también hay")
    void sinAmbiguedad() {
        String[] a = DATOS.clone();
        String[] b = DATOS.clone();
        a[2] = "BancoA";
        a[3] = "HORRO";
        b[2] = "Banco";
        b[3] = "AHORRO";
        assertThat(con(ID, ID, a).huella()).isNotEqualTo(con(ID, ID, b).huella());
        String[] sinPrevia = DATOS.clone();
        sinPrevia[8] = null;
        assertThat(con(ID, ID, sinPrevia).huella()).matches("^[0-9a-f]{64}$");
    }
}
