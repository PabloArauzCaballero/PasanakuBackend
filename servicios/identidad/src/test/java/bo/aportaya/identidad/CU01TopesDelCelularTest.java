package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.MeterRegistry;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

/** CU-01 · ADR-100 · agotar el canal no puede ser barato: ninguna red ni numero gasta lo de todos. */
@TestPropertySource(
        properties = {
            "aportaya.identidad.whatsapp.total-por-dia=35",
            "aportaya.identidad.whatsapp.reserva-ingreso-por-dia=10"
        })
class CU01TopesDelCelularTest extends BaseDeCelular {

    @Autowired
    private MeterRegistry metricas;

    @Test
    @DisplayName(
            "Dada una red que agota lo suyo · Cuando despues se gasta la parte del alta · Entonces solo lo segundo se cuenta para la alarma")
    void soloElTotalGastadoSeCuenta() {
        double antes = agotados("alta");
        for (int i = 0; i < 5; i++) {
            pedirDesde(TelefonosDePrueba.unico(), "10.20.0.1", UUID.randomUUID());
        }
        assertThat(codigoDe(() -> pedirDesde(TelefonosDePrueba.unico(), "10.20.0.1", UUID.randomUUID())))
                .isEqualTo("AP-CU01-25");
        assertThat(agotados("alta")).isEqualTo(antes);

        for (int i = 0; i < 15; i++) {
            pedirDesde(TelefonosDePrueba.unico(), "10.21." + (i / 5) + ".1", UUID.randomUUID());
        }
        assertThat(codigoDe(() -> pedirDesde(TelefonosDePrueba.unico(), "10.21.9.1", UUID.randomUUID())))
                .isEqualTo("AP-CU01-23");
        assertThat(agotados("alta")).isEqualTo(antes + 1);
    }

    private double agotados(String parte) {
        return metricas.counter("aportaya.identidad.whatsapp.topes_agotados", "parte", parte)
                .count();
    }

    @Test
    @DisplayName(
            "Dada una red que gasto sus confirmaciones · Cuando prueba otro codigo · Entonces la pasarela no se consulta y otra red confirma")
    void unaRedNoGastaLasConfirmacionesDeTodos() {
        for (int i = 0; i < 3; i++) {
            fallarCincoVeces("10.1.0.1");
        }
        String suyo = TelefonosDePrueba.unico();
        UUID cuarto = pedirDesde(suyo, "10.1.0.1", UUID.randomUUID()).verificacionId();

        assertThat(codigoDe(() -> confirmarCon(cuarto, suyo, PasarelaEnMemoria.CODIGO)))
                .isEqualTo("AP-CU01-25");
        assertThat(doble().comprobaciones.get()).isEqualTo(15);
        confirmaDesde("10.1.0.2");
    }

    @Test
    @DisplayName(
            "Dado un numero con demasiados intentos desde varias redes · Cuando se prueba otro codigo suyo · Entonces espera")
    void unNumeroNoGastaLasConfirmacionesDeTodos() {
        String telefono = TelefonosDePrueba.unico();
        for (int i = 0; i < 3; i++) {
            UUID id = pedirDesde(telefono, "10.2.0." + i, UUID.randomUUID()).verificacionId();
            for (int intento = 0; intento < 5; intento++) {
                codigoDe(() -> confirmarCon(id, telefono, "000000"));
            }
            envejecer(id);
        }
        UUID otro = pedirDesde(telefono, "10.2.0.9", UUID.randomUUID()).verificacionId();

        assertThat(codigoDe(() -> confirmarCon(otro, telefono, PasarelaEnMemoria.CODIGO)))
                .isEqualTo("AP-CU01-25");
        assertThat(doble().comprobaciones.get()).isEqualTo(15);
    }

    @Test
    @DisplayName(
            "Dadas muchas redes adivinando en el alta · Cuando se llega a su parte · Entonces la pasarela no recibe mas de treinta y cinco")
    void elTotalQuedaDebajoDelTopeDeLaPasarela() {
        int frenados = 0;
        for (int i = 0; i < 12; i++) {
            String telefono = TelefonosDePrueba.unico();
            UUID id = pedirDesde(telefono, "10.3." + (i / 3) + ".1", UUID.randomUUID())
                    .verificacionId();
            for (int intento = 0; intento < 5; intento++) {
                if ("AP-CU01-25".equals(codigoDe(() -> confirmarCon(id, telefono, "000000")))) {
                    frenados++;
                }
            }
        }
        assertThat(doble().comprobaciones.get()).isEqualTo(35);
        assertThat(frenados).isEqualTo(25);
    }

    @Test
    @DisplayName("Dada una red IPv6 · Cuando cambia de direccion dentro de su /64 · Entonces cuenta como la misma red")
    void enIpv6CuentaElSesentaYCuatro() {
        for (int i = 1; i <= 5; i++) {
            pedirDesde(TelefonosDePrueba.unico(), "2001:db8:1:1::" + i, UUID.randomUUID());
        }

        assertThat(codigoDe(() -> pedirDesde(TelefonosDePrueba.unico(), "2001:db8:1:1:ffff::9", UUID.randomUUID())))
                .isEqualTo("AP-CU01-25");
        pedirDesde(TelefonosDePrueba.unico(), "2001:db8:1:2::1", UUID.randomUUID());
        assertThat(doble().envios.get()).isEqualTo(6);
    }

    @Test
    @DisplayName(
            "Dada la parte del alta en la hora o en el dia · Cuando se agota · Entonces el canal no esta disponible y se ofrece el correo")
    void agotadoElTotalSeOfreceElCorreo() {
        for (int i = 0; i < 20; i++) {
            pedirDesde(TelefonosDePrueba.unico(), "10.4." + (i / 5) + ".1", UUID.randomUUID());
        }
        assertThat(codigoDe(() -> pedirDesde(TelefonosDePrueba.unico(), "10.5.0.1", UUID.randomUUID())))
                .isEqualTo("AP-CU01-23");

        dsl.execute(
                """
                        UPDATE identidad.token_verificacion SET emitido_en = emitido_en - interval '61 minutes'\
                         WHERE canal_entrega = 'WHATSAPP' AND emitido_en > now() - interval '1 hour'""");
        for (int i = 0; i < 5; i++) {
            pedirDesde(TelefonosDePrueba.unico(), "10.5.0.2", UUID.randomUUID());
        }

        assertThat(codigoDe(() -> pedirDesde(TelefonosDePrueba.unico(), "10.5.0.3", UUID.randomUUID())))
                .isEqualTo("AP-CU01-23");
        assertThat(doble().envios.get()).isEqualTo(25);
    }

    private void fallarCincoVeces(String ip) {
        String telefono = TelefonosDePrueba.unico();
        UUID id = pedirDesde(telefono, ip, UUID.randomUUID()).verificacionId();
        for (int intento = 0; intento < 5; intento++) {
            codigoDe(() -> confirmarCon(id, telefono, "000000"));
        }
    }

    private void confirmaDesde(String ip) {
        String telefono = TelefonosDePrueba.unico();
        UUID id = pedirDesde(telefono, ip, UUID.randomUUID()).verificacionId();
        confirmarCon(id, telefono, PasarelaEnMemoria.CODIGO);
        assertThat(columna(id, "estado")).isEqualTo("CONSUMIDO");
    }
}
