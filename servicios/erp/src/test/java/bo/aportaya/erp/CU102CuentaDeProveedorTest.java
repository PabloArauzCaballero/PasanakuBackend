package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.erp.dominio.CuentaBancaria;
import bo.aportaya.plataforma.dominio.CifradorSimetrico;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-102 · la cuenta bancaria del proveedor: dos personas, cifrada y con espera (R-CTB-60). */
class CU102CuentaDeProveedorTest extends EscenarioDeCuentaDeProveedor {

    @Test
    @DisplayName("Dada una cuenta nueva propuesta por Ana · Cuando la confirma Ana · Entonces el sistema devuelve"
            + " MISMA_PERSONA_EN_LA_CUENTA; con otra persona queda confirmada y empieza la espera")
    void dosPersonas() {
        UUID cuenta = proponer(NUMERO, cargador);
        assertThat(lista(cargador)).singleElement().satisfies(c -> {
            assertThat(c.estado()).isEqualTo("PENDIENTE");
            assertThat(c.propuestaPorLaSesion()).isTrue();
            assertThat(c.enmascarado()).isEqualTo("****7777");
        });
        rechazaCon("AP-CU102-11", () -> proponer("22223333", aprobador));
        rechazaCon("AP-CU102-12", () -> responder(cuenta, true, cargador));
        responder(cuenta, true, aprobador);
        rechazaCon("AP-CU102-13", () -> responder(cuenta, false, aprobador));
        assertThat(lista(aprobador)).singleElement().satisfies(c -> {
            assertThat(c.estado()).isEqualTo("EN_ESPERA");
            assertThat(c.pagableDesde().orElseThrow())
                    .isAfter(OffsetDateTime.now().plus(Duration.ofHours(23)));
        });
    }

    @Test
    @DisplayName(
            "Dado un proveedor con su cuenta vigente · Cuando se confirma otra · Entonces la anterior queda reemplazada, no se"
                    + " borra, y la espera empieza de nuevo; si se descarta, sigue la de antes")
    void cambio() {
        UUID primera = proponer(NUMERO, cargador);
        responder(primera, true, aprobador);
        pasoLaEspera(primera);
        UUID descartada = proponer("55556666", cargador);
        responder(descartada, false, cargador);
        assertThat(lista(cargador)).extracting(CuentaBancaria::estado).containsExactly("DESCARTADA", "VIGENTE");

        UUID segunda = proponer("33334444", aprobador);
        responder(segunda, true, cargador);
        assertThat(lista(cargador))
                .extracting(CuentaBancaria::estado)
                .containsExactly("EN_ESPERA", "DESCARTADA", "REEMPLAZADA");
    }

    @Test
    @DisplayName(
            "Dada una cuenta con su número · Cuando se guarda · Entonces queda cifrada, atada a su fila, y nadie recibe más que"
                    + " sus últimos cuatro dígitos")
    void cifrada() {
        UUID cuenta = proponer(NUMERO, cargador);
        var fila = dslFixtura.fetchOne("SELECT * FROM erp.cuenta_de_proveedor WHERE id = ?", cuenta);
        String cifrado = fila.get("numero_cuenta_cifrado", String.class);
        assertThat(fila.toString()).doesNotContain(NUMERO);
        assertThat(CifradorSimetrico.descifrar(cifrado, LLAVE, cuenta.toString()))
                .isEqualTo(NUMERO);
        assertThatThrownBy(() -> CifradorSimetrico.descifrar(
                        cifrado, LLAVE, UUID.randomUUID().toString()))
                .isInstanceOf(SecurityException.class);
        assertThat(lista(cargador).toString()).doesNotContain(NUMERO).doesNotContain(cifrado);
    }

    @Test
    @DisplayName(
            "Dado un número que no es de una cuenta, o un tercero que no es proveedor · Cuando se propone · Entonces el sistema"
                    + " devuelve CUENTA_NO_ADMITIDA")
    void noAdmitidas() {
        for (String malo : List.of("12345", "123456789012345678901", "1234-5678", "")) {
            rechazaCon("AP-CU102-10", () -> proponer(malo, cargador));
        }
        UUID cliente = fixtura.tercero("CLIENTE", "NIT-CLI-" + anio);
        rechazaCon("AP-CU102-10", () -> conSuRol(() -> cuentas.proponer(cliente, BANCO, NUMERO, cargador)));
        rechazaCon("AP-CU102-13", () -> responder(UUID.randomUUID(), true, aprobador));
        UUID cuenta = proponer(NUMERO, cargador);
        UUID otro = fixtura.tercero("PROVEEDOR", "NIT-OTR-" + anio);
        rechazaCon(
                "AP-CU102-13",
                () -> conSuRol(() -> {
                    cuentas.resolver(otro, cuenta, true, NUMERO, aprobador);
                    return null;
                }));
    }

    @Test
    @DisplayName(
            "Dado un servidor sin la llave o sin la espera definida · Cuando se carga o se confirma una cuenta · Entonces el"
                    + " sistema devuelve CUENTAS_NO_DISPONIBLES y no escribe; descartar se puede")
    void sinConfigurar() {
        assertThatThrownBy(() -> conSuRol(() -> caso("", "PT24H").proponer(proveedor, BANCO, NUMERO, cargador)))
                .isInstanceOf(ServicioNoDisponible.class);
        assertThat(lista(cargador)).isEmpty();
        UUID cuenta = proponer(NUMERO, cargador);
        var sinEspera = caso(LLAVE, "");
        assertThatThrownBy(() -> transaccion.executeWithoutResult(
                        t -> sinEspera.resolver(proveedor, cuenta, true, NUMERO, aprobador)))
                .isInstanceOf(ServicioNoDisponible.class);
        assertThat(lista(cargador).get(0).estado()).isEqualTo("PENDIENTE");
        transaccion.executeWithoutResult(t -> sinEspera.resolver(proveedor, cuenta, false, null, aprobador));
        assertThatThrownBy(() -> caso("corta", "PT24H")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> caso(LLAVE, "PT0S")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName(
            "Dada una cuenta propuesta · Cuando quien confirma escribe otro número, o ninguno · Entonces el sistema"
                    + " devuelve NUMERO_NO_COINCIDE y sigue pendiente; descartar no lo pide")
    void seReescribe() {
        UUID cuenta = proponer(NUMERO, cargador);
        for (String otro : java.util.Arrays.asList("10009998887778", "99997777", "", null)) {
            rechazaCon("AP-CU102-15", () -> responder(cuenta, true, otro, aprobador));
        }
        assertThat(lista(aprobador)).singleElement().satisfies(c -> assertThat(c.estado())
                .isEqualTo("PENDIENTE"));
        responder(cuenta, false, null, aprobador);
        assertThat(lista(aprobador).get(0).estado()).isEqualTo("DESCARTADA");
    }

    @Test
    @DisplayName(
            "Dado un motivo o una entidad que traen el número, con o sin separadores · Cuando se propone · Entonces el"
                    + " sistema devuelve MOTIVO_CON_EL_NUMERO y no guarda nada")
    void elMotivoNoLoTrae() {
        for (String texto : List.of(
                "Alta " + NUMERO, "cuenta 1000 9998 887777", "1000-9998-887777", "nro:1000.9998/887777 nueva")) {
            var motivo = new CuentaBancaria.Datos("Banco", "AHORRO", "BOB", texto);
            rechazaCon("AP-CU102-16", () -> conSuRol(() -> cuentas.proponer(proveedor, motivo, NUMERO, cargador)));
            var entidad = new CuentaBancaria.Datos(texto, "AHORRO", "BOB", "Alta");
            rechazaCon("AP-CU102-16", () -> conSuRol(() -> cuentas.proponer(proveedor, entidad, NUMERO, cargador)));
        }
        assertThat(lista(cargador)).isEmpty();
    }

    @Test
    @DisplayName("concurrencia: seis propuestas a la vez para un proveedor dejan una sola")
    void aLaVez() throws Exception {
        List<Callable<Boolean>> pedidos = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            String numero = "7000000" + i;
            pedidos.add(() -> {
                try {
                    proponer(numero, cargador);
                    return true;
                } catch (ErrorDeNegocio yaHay) {
                    return false;
                }
            });
        }
        int entraron = 0;
        try (var hilos = Executors.newFixedThreadPool(6)) {
            for (var r : hilos.invokeAll(pedidos)) {
                entraron += r.get() ? 1 : 0;
            }
        }
        assertThat(entraron).isEqualTo(1);
        assertThat(lista(cargador)).hasSize(1);
    }

    @Test
    @DisplayName(
            "rechaza por R-CTB-60: la base no guarda un número en claro, ni una confirmación de la misma persona o sin espera")
    void laBase() {
        String alta =
                """
                INSERT INTO erp.cuenta_de_proveedor (id, tercero_comercial_id, entidad_financiera, tipo_cuenta,
                       numero_cuenta_cifrado, version_llave, numero_enmascarado, moneda, motivo, propuesta_por, propuesta_en)
                VALUES (gen_random_uuid(), ?, 'Banco', 'AHORRO', ?, 1, ?, 'BOB', 'x', ?, now())
                """;
        assertThat(rechazaLaBase(alta, proveedor, NUMERO, "****7777", cargador.usuarioId()))
                .contains("sin_claro");
        assertThat(rechazaLaBase(alta, proveedor, "enc:v1:x", NUMERO, cargador.usuarioId()))
                .contains("sin_claro");
        UUID cuenta = proponer(NUMERO, cargador);
        String respuesta =
                """
                INSERT INTO erp.resolucion_de_cuenta_de_proveedor
                       (id, cuenta_de_proveedor_id, resultado, resuelta_por, resuelta_en, pagable_desde)
                VALUES (gen_random_uuid(), ?, 'CONFIRMADA', ?, now(), now() + ?::interval)
                """;
        assertThat(rechazaLaBase(respuesta, cuenta, cargador.usuarioId(), "1 day"))
                .contains("R-CTB-60/MISMA_PERSONA");
        assertThat(rechazaLaBase(respuesta, cuenta, aprobador.usuarioId(), "0 seconds"))
                .contains("ck_resolucion_de_cuenta_espera");
        assertThat(rechazaLaBase(
                        "UPDATE erp.cuenta_de_proveedor SET numero_enmascarado = '****0000' WHERE id = ?", cuenta))
                .isNotEmpty();
    }
}
