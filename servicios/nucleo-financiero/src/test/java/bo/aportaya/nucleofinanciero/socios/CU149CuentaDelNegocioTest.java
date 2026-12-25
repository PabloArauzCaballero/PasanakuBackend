package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.socios.aplicacion.ErrorDeSocio;
import bo.aportaya.nucleofinanciero.socios.dominio.DatosDelSocio.Identificado;
import bo.aportaya.nucleofinanciero.socios.dominio.DatosDelSocio.NoVerificable;
import bo.aportaya.nucleofinanciero.socios.dominio.QuienOpera;
import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios;
import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios.Representa;
import bo.aportaya.nucleofinanciero.socios.dominio.RolDelSocio;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/**
 * H2.S6.M1 y M2 (CU-149) contra PostgreSQL real: la cuenta del negocio del socio sobre {@code instrumento_fondeo}.
 * publicidad es DOBLE en sus dos contratos (consultarRepresentacion y la razon social + NIT), en tres niveles (regla 65).
 * Numeros de cuenta y NIT SINTETICOS.
 */
class CU149CuentaDelNegocioTest extends BaseDeCuentaDelNegocio {

    // ---------------------------------------------------------------- M1: registrar

    @Test
    @DisplayName(
            "cuadre: el operador registra → PENDIENTE, enfriamiento de 72 h, enmascarado, sin el numero en la base")
    void registraElOperador() {
        String numero = numeroSintetico();
        OffsetDateTime antes = OffsetDateTime.now(ZoneOffset.UTC);

        var c = registrar(numero, UUID.randomUUID().toString(), QuienOpera.OPERADOR, operador);

        assertThat(c.estadoVerificacion()).isEqualTo("PENDIENTE");
        assertThat(c.socioId()).isEqualTo(socio);
        assertThat(c.enmascarado()).isEqualTo("****" + numero.substring(numero.length() - 4));
        assertThat(c.bloqueadoHasta().orElseThrow())
                .isBetween(antes.plusHours(72).minusMinutes(1), antes.plusHours(73));
        int conElNumero = contar(
                """
                SELECT count(*) FROM nucleo_financiero.instrumento_fondeo WHERE row_to_json(instrumento_fondeo)::text
                LIKE ?
                """,
                "%" + numero + "%");
        assertThat(conElNumero).as("el numero no queda en ninguna columna").isZero();
        assertThat(datosDelSocio.ultimoToken.get()).isEqualTo("token-sintetico");
    }

    @Test
    @DisplayName("cuadre: titular con otras mayusculas, acentos y espacios, NIT con espacios → coincide")
    void titularLimite() {
        var c = registrar(
                cuentaCU,
                numeroSintetico(),
                "  comercial   sintética s.r.l. ",
                "10 2030 4050",
                UUID.randomUUID().toString(),
                QuienOpera.OPERADOR,
                operador);
        assertThat(c.titularCoincide()).isTrue();
    }

    @Test
    @DisplayName("rechaza el titular que no es el socio → 422 AP-CU149-05 y no se escribe nada")
    void titularInvalido() {
        assertThatThrownBy(() -> registrar(
                        cuentaCU, numeroSintetico(), "Otra Persona", NIT, "k1", QuienOpera.OPERADOR, operador))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU149-05"));
        assertThatThrownBy(() ->
                        registrar(cuentaCU, numeroSintetico(), RAZON, "999999", "k2", QuienOpera.OPERADOR, operador))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU149-05"));
        assertThat(filasDelSocio()).isZero();
    }

    @Test
    @DisplayName("rechaza la misma cuenta en otro socio → 409 AP-CU11-04 (R-BIL-35)")
    void mismaCuentaOtroSocio() {
        String numero = numeroSintetico();
        registrar(numero, UUID.randomUUID().toString(), QuienOpera.OPERADOR, operador);
        UUID primero = socio;
        socio = UUID.randomUUID();

        assertThatThrownBy(() -> registrar(numero, UUID.randomUUID().toString(), QuienOpera.OPERADOR, operador))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU11-04"));
        assertThat(filasDelSocio()).isZero();
        socio = primero;
        assertThat(filasDelSocio()).isEqualTo(1);
    }

    @Test
    @DisplayName("reintento: la misma clave devuelve la misma cuenta; la clave con otro cuerpo → 422 AP-CU11-13")
    void idempotente() {
        String clave = UUID.randomUUID().toString();
        String numero = numeroSintetico();
        var primera = registrar(numero, clave, QuienOpera.OPERADOR, operador);
        var segunda = registrar(numero, clave, QuienOpera.OPERADOR, operador);

        assertThat(segunda.id()).isEqualTo(primera.id());
        assertThat(filasDelSocio()).isEqualTo(1);
        assertThatThrownBy(() -> registrar(numeroSintetico(), clave, QuienOpera.OPERADOR, operador))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU11-13"));
        System.out.println("IDEMPOTENCIA | registrarCuentaBancariaDeSocio x2 misma clave -> " + primera.id() + " = "
                + segunda.id() + " | filas del socio = " + filasDelSocio());
    }

    @Test
    @DisplayName("rechaza la misma clave con otro titular u otro NIT de la misma cuenta: 422 AP-CU11-13 (H10 · M8)")
    void mismaClaveOtroTitular() {
        String clave = UUID.randomUUID().toString();
        String numero = numeroSintetico();
        var primera = registrar(numero, clave, QuienOpera.OPERADOR, operador);

        assertThatThrownBy(() -> registrar(
                        cuentaCU, numero, "COMERCIAL SINTETICA S.R.L.", NIT, clave, QuienOpera.OPERADOR, operador))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU11-13"));
        assertThatThrownBy(
                        () -> registrar(cuentaCU, numero, RAZON, "10 2030 4050", clave, QuienOpera.OPERADOR, operador))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU11-13"));
        assertThat(cuentaCU.consultar(socio, QuienOpera.OPERADOR, operador).id())
                .isEqualTo(primera.id());
        assertThat(filasDelSocio()).isEqualTo(1);
    }

    @Test
    @DisplayName("cuadre: cambiar la cuenta deja la anterior VENCIDO y no principal; la nueva vuelve a enfriamiento")
    void cambiarLaCuenta() {
        var vieja = registrar(numeroSintetico(), UUID.randomUUID().toString(), QuienOpera.OPERADOR, operador);
        var nueva = registrar(numeroSintetico(), UUID.randomUUID().toString(), QuienOpera.OPERADOR, operador);

        assertThat(nueva.id()).isNotEqualTo(vieja.id());
        assertThat(contar(
                        """
                        SELECT count(*) FROM nucleo_financiero.instrumento_fondeo
                        WHERE id = ? AND NOT es_principal AND estado_verificacion = 'VENCIDO'
                        """,
                        vieja.id()))
                .isEqualTo(1);
        assertThat(transaccion
                        .execute(t -> cuentaCU.consultar(socio, QuienOpera.OPERADOR, operador))
                        .id())
                .isEqualTo(nueva.id());
    }

    @Test
    @DisplayName(
            "rechaza desde el portal: ADMIN registra; VENTAS → 403 AP-CU149-02; publicidad sin respuesta → 503 sin escribir")
    void desdeElPortal() {
        representacion.veredicto.set(new Representa(RolDelSocio.VENTAS, "ACTIVO"));
        assertThatThrownBy(() -> registrar(numeroSintetico(), "p1", QuienOpera.PORTAL, admin))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU149-02"));

        representacion.veredicto.set(new Representa(RolDelSocio.ADMIN, "ACTIVO"));
        datosDelSocio.respuesta.set(new NoVerificable("doble: no responde"));
        assertThatThrownBy(() -> registrar(numeroSintetico(), "p2", QuienOpera.PORTAL, admin))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU148-02"));
        assertThat(filasDelSocio()).isZero();

        datosDelSocio.falla.set(new IllegalStateException("doble: publicidad respondio 500"));
        assertThatThrownBy(() -> registrarDesdeElPortal(numeroSintetico(), "p4", stepUp()))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU148-02"));
        assertThat(filasDelSocio()).isZero();
        datosDelSocio.falla.set(null);

        datosDelSocio.respuesta.set(new Identificado(RAZON, NIT));
        assertThat(registrarDesdeElPortal(numeroSintetico(), "p3", stepUp()).estadoVerificacion())
                .isEqualTo("PENDIENTE");
        assertThat(transaccion
                        .execute(t -> cuentaCU.consultar(socio, QuienOpera.PORTAL, admin))
                        .estadoVerificacion())
                .isEqualTo("PENDIENTE");
    }

    @Test
    @DisplayName(
            "rechaza socio ajeno: quien no representa a ese socio no ve su cuenta bancaria desde el portal → 404 AP-CU148-03,"
                    + " igual que si el socio no existiera; con el vínculo y el rol sí")
    void cuentaDeSocioAjeno() {
        representacion.veredicto.set(new Representa(RolDelSocio.ADMIN, "ACTIVO"));
        datosDelSocio.respuesta.set(new Identificado(RAZON, NIT));
        registrar(numeroSintetico(), "ajeno-1", QuienOpera.OPERADOR, operador);

        representacion.veredicto.set(new RepresentacionDeSocios.NoRepresenta());
        assertThatThrownBy(() -> transaccion.execute(t -> cuentaCU.consultar(socio, QuienOpera.PORTAL, admin)))
                .isInstanceOfSatisfying(ErrorDeSocio.class, e -> {
                    assertThat(e.estado()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(codigo(e)).isEqualTo("AP-CU148-03");
                });

        representacion.veredicto.set(new Representa(RolDelSocio.VENTAS, "ACTIVO"));
        assertThatThrownBy(() -> transaccion.execute(t -> cuentaCU.consultar(socio, QuienOpera.PORTAL, admin)))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU149-02"));

        representacion.veredicto.set(new Representa(RolDelSocio.ADMIN, "ACTIVO"));
        assertThat(transaccion
                        .execute(t -> cuentaCU.consultar(socio, QuienOpera.PORTAL, admin))
                        .estadoVerificacion())
                .isEqualTo("PENDIENTE");
    }

    @Test
    @DisplayName("rechaza sin pimienta configurada → 503 y no se escribe (un hash sin secreto es reversible)")
    void sinPimienta() {
        assertThatThrownBy(
                        () -> registrar(caso(""), numeroSintetico(), RAZON, NIT, "s1", QuienOpera.OPERADOR, operador))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU148-02"))
                .hasMessageNotContaining("acceso")
                .hasMessageContaining("registro de la cuenta");
        assertThat(filasDelSocio()).isZero();
    }

    @Test
    @DisplayName(
            "cuadre: registrar y cambiar la cuenta avisan una vez cada uno, solo con identificadores; el reintento y el rechazo no")
    void avisaElCambio() {
        String clave = UUID.randomUUID().toString();
        String numero = numeroSintetico();
        var primera = registrar(numero, clave, QuienOpera.OPERADOR, operador);
        registrar(numero, clave, QuienOpera.OPERADOR, operador);
        var segunda = registrar(numeroSintetico(), UUID.randomUUID().toString(), QuienOpera.OPERADOR, operador);
        assertThatThrownBy(() -> registrar(
                        cuentaCU, numeroSintetico(), "Otra Persona", NIT, "k-mala", QuienOpera.OPERADOR, operador))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU149-05"));

        var avisos = dslFixtura.fetch(
                """
                SELECT payload::text AS todo, payload->>'instrumentoId' AS id, payload->>'motivo' AS motivo,
                       payload->>'registradaPor' AS quien
                  FROM nucleo_financiero.evento_dominio
                 WHERE tipo = 'nucleo_financiero.cuenta_de_negocio_registrada' AND payload->>'socioComercialId' = ?
                 ORDER BY ocurrido_en
                """,
                socio.toString());

        assertThat(avisos.map(a -> a.get("motivo") + " " + a.get("id")))
                .containsExactly("ALTA " + primera.id(), "CAMBIO " + segunda.id());
        assertThat(avisos.map(a -> a.get("quien", String.class)))
                .containsOnly(operador.usuarioId().toString());
        assertThat(avisos.get(0).get("todo", String.class))
                .doesNotContain(numero)
                .doesNotContain(RAZON)
                .doesNotContain(NIT);
    }
}
