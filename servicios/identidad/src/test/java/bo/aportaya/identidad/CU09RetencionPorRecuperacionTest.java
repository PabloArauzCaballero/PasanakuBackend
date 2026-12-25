package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.aplicacion.CU09RecuperarConAyuda;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-09 §4b · un pedido sin sesion nunca puede, ni solo ni repetido, impedirle a la duena usar su plata. Contra PostgreSQL
 * real, con el rol del servicio.
 */
class CU09RetencionPorRecuperacionTest extends BaseDeRecuperacionAsistida {

    private Persona conFactor() {
        Persona duenia = persona();
        fixtura.factor(duenia.id(), "TOTP", true, true);
        assertThat(retiro(duenia)).isEqualTo("OK");
        return duenia;
    }

    private String retiro(Persona quien) {
        try {
            servicio.execute(t -> stepUp.abrir("RETIRO", como(quien.id())));
            return "OK";
        } catch (ErrorDeNegocio e) {
            return e.codigo().valor();
        }
    }

    private void trabajoDiario() {
        vencimiento.ejecutar(new Traza(UUID.randomUUID().toString()));
    }

    @Test
    @DisplayName(
            "rechaza · un extrano que insiste doscientos dias no frena la plata ni una vez, haya frenado o no la duena")
    void elExtranoQueInsiste() {
        for (boolean frena : new boolean[] {true, false}) {
            Persona duenia = conFactor();
            for (int dia = 0; dia < 200; dia += 5) {
                enRevision(duenia);
                assertThat(retiro(duenia)).as("dia %d, frena %s", dia, frena).isEqualTo("OK");
                if (frena) {
                    frenar(duenia);
                }
                assertThat(retiro(duenia)).as("dia %d, despues", dia).isEqualTo("OK");
                avanzar(Duration.ofDays(5));
                trabajoDiario();
            }
        }
    }

    @Test
    @DisplayName("cuadre: se retiene desde que el equipo comprueba la identidad y se suelta al frenar o al rechazar")
    void soloSiAvanzo() {
        Persona duenia = conFactor();
        Pedido p = enRevision(duenia);
        assertThat(retiro(duenia)).isEqualTo("OK");
        verificar(p.id(), ana);
        assertThat(retiro(duenia)).isEqualTo("AP-CU09-14");
        frenar(duenia);
        assertThat(retiro(duenia)).as("frenarlo la suelta").isEqualTo("OK");

        Pedido otro = enRevision(duenia);
        verificar(otro.id(), ana);
        frenar(duenia);
        assertThat(retiro(duenia))
                .as("el segundo freno tambien: hay que volver a comprobar")
                .isEqualTo("OK");
        enVivo = true;
        verificar(otro.id(), ana);
        assertThat(retiro(duenia))
                .as("telefono robado: comprobada en vivo, no sale plata")
                .isEqualTo("AP-CU09-14");
        servicio.execute(t -> equipo.rechazar(otro.id(), "No es la misma persona", operador(ana)));
        assertThat(retiro(duenia)).isEqualTo("OK");
    }

    @Test
    @DisplayName("rechaza · el tope es por cuenta: siete dias sumando todos los pedidos, y vuelve pasados noventa")
    void topeAcumulado() {
        Persona duenia = conFactor();
        for (int vuelta = 0; vuelta < 2; vuelta++) {
            Pedido p = enRevision(duenia);
            verificar(p.id(), ana);
            avanzar(Duration.ofDays(3));
            assertThat(retiro(duenia)).isEqualTo("AP-CU09-14");
            servicio.execute(t -> equipo.rechazar(p.id(), "No es la misma persona", operador(ana)));
        }
        Pedido p = enRevision(duenia);
        verificar(p.id(), ana);
        avanzar(Duration.ofHours(23));
        assertThat(retiro(duenia)).isEqualTo("AP-CU09-14");
        avanzar(Duration.ofHours(1).plusSeconds(1));
        assertThat(retiro(duenia)).as("seis dias de antes y uno de ahora").isEqualTo("OK");
        servicio.execute(t -> equipo.rechazar(p.id(), "No es la misma persona", operador(ana)));

        avanzar(Duration.ofDays(91));
        Pedido lejano = enRevision(duenia);
        verificar(lejano.id(), ana);
        assertThat(retiro(duenia)).isEqualTo("AP-CU09-14");
    }

    @Test
    @DisplayName(
            "cuadre: al recuperar la cuenta se cierran los demas pedidos, y a las veinticuatro horas ya sale plata")
    void alCompletarSeCierranLosDemas() {
        Persona duenia = conFactor();
        Pedido p = aprobado(duenia);
        Pedido otro = enRevision(duenia);
        Pedido sinFotos = correoConfirmado(duenia.telefono());
        avanzar(ESPERA);
        var codigo = ayuda.pedirCodigoFinal(p.id(), p.credencial(), origen());
        assertThat(confirmar(codigo.pedidoId(), correo.ultimo().codigo(), CLAVE_NUEVA)
                        .exito())
                .isTrue();
        assertThat(ayuda.consultar(otro.id(), otro.credencial(), origen()).estado())
                .isEqualTo("VENCIDA");
        assertThat(ayuda.consultar(sinFotos.id(), sinFotos.credencial(), origen())
                        .estado())
                .isEqualTo("VENCIDA");
        assertThat(retiro(duenia)).isEqualTo("AP-CU09-14");
        avanzar(Duration.ofHours(25));
        assertThat(retiro(duenia)).isEqualTo("OK");
    }

    @Test
    @DisplayName("rechaza · topes por cuenta y por aparato, iguales exista o no la cuenta")
    void topesPorCuentaYAparato() {
        var topes = new bo.aportaya.identidad.aplicacion.TopesDeRecuperacionAsistida(
                new bo.aportaya.identidad.infraestructura.RecuperacionAsistidaRepositorio(), 3, 2, 3, 1000);
        org.springframework.test.util.ReflectionTestUtils.setField(ayuda, "topes", topes);
        for (String telefono : new String[] {persona().telefono(), TelefonosDePrueba.unico()}) {
            assertThat(mandados(telefono, null, 4)).as("por cuenta").isEqualTo(2);
        }
        String aparato = "aparato-" + UUID.randomUUID();
        int total = 0;
        for (int i = 0; i < 5; i++) {
            total += mandados(TelefonosDePrueba.unico(), aparato, 1);
        }
        assertThat(total).as("por aparato").isEqualTo(3);
    }

    private int mandados(String telefono, String aparato, int veces) {
        int antes = correo.enviados.size();
        for (int i = 0; i < veces; i++) {
            UUID id = UUID.randomUUID();
            ayuda.solicitar(
                    new CU09RecuperarConAyuda.Solicitud(id, telefono, "c-" + id + "@ejemplo.test", false, aparato),
                    origen());
        }
        return correo.enviados.size() - antes;
    }
}
