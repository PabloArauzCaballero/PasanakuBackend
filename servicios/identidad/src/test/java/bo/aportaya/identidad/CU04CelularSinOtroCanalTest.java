package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.aplicacion.CU04Autenticar;
import bo.aportaya.identidad.aplicacion.EntradaAutenticacion;
import bo.aportaya.identidad.dominio.PoliticaDeIntentos;
import bo.aportaya.identidad.dominio.ResultadoDeAutenticacion;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.locks.LockSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** CU-04 §2a · quien se registro solo con celular no queda fuera de su cuenta porque otro pruebe claves (ADR-100). */
class CU04CelularSinOtroCanalTest extends BaseDeCelular {

    private static final String CLAVE = "clave-fuerte-sin-cifras";

    @Autowired
    private CU04Autenticar ingreso;

    @Autowired
    private MeterRegistry metricas;

    @Test
    @DisplayName(
            "Dada la parte del ingreso tambien gastada · Cuando quien solo tiene celular entra · Entonces se cuenta para la alarma")
    void laReservaGastadaSeCuenta() {
        String telefono = cuentaSoloConCelular("7200005");
        clavesMalasDesdeMuchosLugares(telefono);
        llenarLaParteDelAlta("10.30.");
        // Ocho de esos pasan a contar como codigos de ingreso: el alta vuelve a tener lugar y el total se llena.
        dsl.execute(
                """
                        UPDATE identidad.token_verificacion SET clave_idempotencia = 'ingreso:' || id\
                         WHERE id IN (SELECT id FROM identidad.token_verificacion WHERE canal_entrega = 'WHATSAPP'\
                         AND clave_idempotencia NOT LIKE 'ingreso:%' ORDER BY emitido_en DESC LIMIT 8)""");
        llenarLaParteDelAlta("10.31.");
        var contador = metricas.counter("aportaya.identidad.whatsapp.topes_agotados", "parte", "ingreso");
        double antes = contador.count();

        entrar(telefono, CLAVE, "telefono-nuevo", "10.9.0.6", null);

        long hasta = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        while (contador.count() == antes && System.nanoTime() < hasta) {
            LockSupport.parkNanos(Duration.ofMillis(20).toNanos());
        }
        assertThat(contador.count()).isGreaterThan(antes);
    }

    private void llenarLaParteDelAlta(String red) {
        String ultimo = null;
        for (int i = 0; i < 40 && !"AP-CU01-23".equals(ultimo); i++) {
            String ip = red + (i / 4) + ".1";
            ultimo = codigoDe(() -> pedirDesde(TelefonosDePrueba.unico(), ip, UUID.randomUUID()));
        }
        assertThat(ultimo).isEqualTo("AP-CU01-23");
    }

    @Test
    @DisplayName(
            "Dada una cuenta solo con celular y muchas claves malas ajenas · Cuando la duena entra · Entonces el codigo llega por WhatsApp")
    void elCodigoLlegaPorWhatsApp() {
        String telefono = cuentaSoloConCelular("7200001");
        clavesMalasDesdeMuchosLugares(telefono);
        int antes = doble().envios.get();

        var sinCodigo = entrar(telefono, CLAVE, "telefono-nuevo", "10.9.0.1", null);
        assertThat(sinCodigo.requiereFactorAdicional()).isTrue();
        esperarEnvios(antes + 1);

        assertThat(entrar(telefono, CLAVE, "telefono-nuevo", "10.9.0.1", PasarelaEnMemoria.CODIGO)
                        .exitoso())
                .isTrue();
    }

    @Test
    @DisplayName(
            "Dado el techo pasado · Cuando quien no sabe la clave prueba claves o codigos · Entonces no sale nada y no entra")
    void quienAdivinaNoGanaNada() {
        String telefono = cuentaSoloConCelular("7200002");
        clavesMalasDesdeMuchosLugares(telefono);
        int antes = doble().envios.get();

        var mala = entrar(telefono, "otra-clave-mala", "ajeno", "10.9.0.2", null);
        var buena = entrar(telefono, CLAVE, "ajeno-2", "10.9.0.3", null);
        assertThat(mala.mensaje()).isEqualTo(buena.mensaje());
        assertThat(mala.requiereFactorAdicional()).isEqualTo(buena.requiereFactorAdicional());
        esperarEnvios(antes + 1);
        assertThat(doble().envios.get()).isEqualTo(antes + 1);

        assertThat(entrar(telefono, CLAVE, "ajeno-2", "10.9.0.3", "000000").exitoso())
                .isFalse();
        assertThat(entrar(telefono, "otra-clave-mala", "ajeno", "10.9.0.2", PasarelaEnMemoria.CODIGO)
                        .exitoso())
                .isFalse();
    }

    @Test
    @DisplayName(
            "Dado el codigo del ingreso · Cuando se comprueba · Entonces la pasarela se consulta sin transaccion abierta")
    void laPasarelaNoSeConsultaDentroDeLaTransaccion() {
        String telefono = cuentaSoloConCelular("7200003");
        clavesMalasDesdeMuchosLugares(telefono);
        int antes = doble().envios.get();
        entrar(telefono, CLAVE, "telefono-nuevo", "10.9.0.4", null);
        esperarEnvios(antes + 1);
        // El alta ya comprobo su codigo: se mira solo lo que hace el ingreso.
        int comprobadas = doble().comprobaciones.get();
        doble().comprobadaEnTransaccion = false;

        assertThat(entrar(telefono, CLAVE, "telefono-nuevo", "10.9.0.4", PasarelaEnMemoria.CODIGO)
                        .exitoso())
                .isTrue();
        assertThat(doble().comprobaciones.get()).isEqualTo(comprobadas + 1);
        assertThat(doble().comprobadaEnTransaccion).isFalse();
    }

    @Test
    @DisplayName(
            "Dado el alta agotada por otros, tambien con su numero · Cuando quien solo tiene celular entra · Entonces su codigo sale y sirve")
    void elAltaNoGastaLaParteDelIngreso() {
        String telefono = cuentaSoloConCelular("7200004");
        clavesMalasDesdeMuchosLugares(telefono);
        // Otros piden con SU numero hasta su tope de la hora, y despues llenan la parte del alta con otros numeros.
        for (int i = 0; i < 3; i++) {
            envejecer(pedirDesde(telefono, "10.7.0." + i, UUID.randomUUID()).verificacionId());
        }
        var pedidos = new ArrayList<String>();
        var ids = new ArrayList<UUID>();
        for (int i = 0; i < 16; i++) {
            String otro = TelefonosDePrueba.unico();
            pedidos.add(otro);
            ids.add(pedirDesde(otro, "10.6." + (i / 4) + ".1", UUID.randomUUID())
                    .verificacionId());
        }
        assertThat(codigoDe(() -> pedirDesde(TelefonosDePrueba.unico(), "10.6.9.1", UUID.randomUUID())))
                .isEqualTo("AP-CU01-23");
        for (int i : new int[] {0, 1, 2, 4, 5, 6, 8}) {
            for (int intento = 0; intento < 5; intento++) {
                codigoDe(() -> confirmarCon(ids.get(i), pedidos.get(i), "000000"));
            }
        }
        assertThat(codigoDe(() -> confirmarCon(ids.get(9), pedidos.get(9), PasarelaEnMemoria.CODIGO)))
                .isEqualTo("AP-CU01-25");
        int antes = doble().envios.get();

        entrar(telefono, CLAVE, "telefono-nuevo", "10.9.0.5", null);
        esperarEnvios(antes + 1);

        assertThat(entrar(telefono, CLAVE, "telefono-nuevo", "10.9.0.5", PasarelaEnMemoria.CODIGO)
                        .exitoso())
                .isTrue();
    }

    private String cuentaSoloConCelular(String documento) {
        String telefono = TelefonosDePrueba.unico();
        UUID id = pedirPara(telefono);
        confirmarCon(id, telefono, PasarelaEnMemoria.CODIGO);
        registrar.ejecutar(porWhatsApp(telefono, id, null, documento), delAlta());
        envejecer(id);
        return telefono;
    }

    private void clavesMalasDesdeMuchosLugares(String telefono) {
        for (int i = 0; i < 20; i++) {
            entrar(telefono, "otra-clave-mala", "ajeno-" + i, "10.8." + i + ".1", null);
        }
    }

    private ResultadoDeAutenticacion entrar(String telefono, String clave, String huella, String ip, String codigo) {
        return ingreso.ejecutar(
                new EntradaAutenticacion(
                        telefono,
                        clave.toCharArray(),
                        huella,
                        "ANDROID",
                        ip,
                        "prueba",
                        UUID.randomUUID().toString(),
                        Optional.ofNullable(codigo),
                        false,
                        Duration.ofHours(8)),
                new PoliticaDeIntentos(5, Duration.ofMinutes(30)));
    }

    /** El codigo sale despues del pedido: se espera a la condicion, con un tope. */
    private void esperarEnvios(int cuantos) {
        long hasta = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        while (doble().envios.get() < cuantos && System.nanoTime() < hasta) {
            LockSupport.parkNanos(Duration.ofMillis(20).toNanos());
        }
        assertThat(doble().envios.get()).isGreaterThanOrEqualTo(cuantos);
    }
}
