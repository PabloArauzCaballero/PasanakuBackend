package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.dominio.puertos.SegundoFactor;
import bo.aportaya.nucleofinanciero.infraestructura.RegistroDeIdempotencia;
import bo.aportaya.nucleofinanciero.socios.aplicacion.AccesoDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CU149CuentaDelNegocioDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CU149CuentaDelNegocioDeSocio.EntradaCuenta;
import bo.aportaya.nucleofinanciero.socios.dominio.CuentaDelNegocio;
import bo.aportaya.nucleofinanciero.socios.dominio.DatosDelSocio.Identificado;
import bo.aportaya.nucleofinanciero.socios.dominio.DatosDelSocio.NoVerificable;
import bo.aportaya.nucleofinanciero.socios.dominio.QuienOpera;
import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios.Representa;
import bo.aportaya.nucleofinanciero.socios.dominio.RolDelSocio;
import bo.aportaya.nucleofinanciero.socios.infraestructura.CuentaDelNegocioRepositorio;
import bo.aportaya.nucleofinanciero.socios.infraestructura.HuellaDeCuenta;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H2.S6.M1 y M2 (CU-149) contra PostgreSQL real: la cuenta del negocio del socio sobre {@code instrumento_fondeo}.
 * publicidad es DOBLE en sus dos contratos (consultarRepresentacion y la razon social + NIT), en tres niveles (regla 65).
 * Numeros de cuenta y NIT SINTETICOS.
 */
class CU149CuentaDelNegocioTest extends BaseDeSocios {

    static final String RAZON = "Comercial Sintetica S.R.L.";
    static final String NIT = "1020304050";

    RepresentacionDoble representacion;
    DatosDelSocioDoble datosDelSocio;
    /** Doble del step-up de identidad (regla 65): valida si tiene el prefijo y no se uso antes (un solo uso). */
    final Set<String> evidenciasUsadas = ConcurrentHashMap.newKeySet();

    final SegundoFactor stepUpDoble = (usuario, evidencia) ->
            evidencia.startsWith("step-up-sintetico-valido-") && evidenciasUsadas.add(evidencia);
    CU149CuentaDelNegocioDeSocio cuentaCU;
    UUID socio;
    ContextoSesion operador;
    ContextoSesion otroOperador;
    ContextoSesion admin;

    @BeforeEach
    void preparar() {
        representacion = new RepresentacionDoble();
        datosDelSocio = new DatosDelSocioDoble();
        cuentaCU = caso("pimienta-sintetica-de-prueba");
        socio = UUID.randomUUID();
        operador = contextoDe(usuario());
        otroOperador = contextoDe(usuario());
        admin = contextoDe(usuario());
    }

    CU149CuentaDelNegocioDeSocio caso(String pimienta) {
        return new CU149CuentaDelNegocioDeSocio(
                new Datos(dsl),
                transaccion.getTransactionManager(),
                new AccesoDeSocio(representacion),
                datosDelSocio,
                stepUpDoble,
                new CuentaDelNegocioRepositorio(),
                new HuellaDeCuenta(pimienta),
                new RegistroDeIdempotencia(),
                Reloj.delSistema(),
                Duration.ofHours(72));
    }

    CuentaDelNegocio registrar(String numero, String clave, QuienOpera quien, ContextoSesion ctx) {
        return registrar(cuentaCU, numero, RAZON, NIT, clave, quien, ctx);
    }

    /** Una evidencia de step-up nueva y valida (sintetica). */
    static String stepUp() {
        return "step-up-sintetico-valido-" + UUID.randomUUID();
    }

    /** Lo que registra el ADMIN desde el portal, con su evidencia de step-up (o sin ella, si es nula). */
    CuentaDelNegocio registrarDesdeElPortal(String numero, String clave, String evidencia) {
        return cuentaCU.registrar(
                socio,
                new EntradaCuenta("Banco Sintetico", numero, RAZON, NIT, evidencia),
                clave,
                QuienOpera.PORTAL,
                "token-sintetico",
                admin);
    }

    CuentaDelNegocio registrar(
            CU149CuentaDelNegocioDeSocio cu,
            String numero,
            String titular,
            String nit,
            String clave,
            QuienOpera quien,
            ContextoSesion ctx) {
        return cu.registrar(
                socio,
                new EntradaCuenta("Banco Sintetico", numero, titular, nit),
                clave,
                quien,
                "token-sintetico",
                ctx);
    }

    CuentaDelNegocio verificar(boolean decision, String clave, ContextoSesion ctx) {
        return cuentaCU.verificar(socio, decision, clave, ctx);
    }

    int filasDelSocio() {
        return contar("SELECT count(*) FROM nucleo_financiero.instrumento_fondeo WHERE socio_comercial_id = ?", socio);
    }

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
    @DisplayName("rechaza sin pimienta configurada → 503 y no se escribe (un hash sin secreto es reversible)")
    void sinPimienta() {
        assertThatThrownBy(
                        () -> registrar(caso(""), numeroSintetico(), RAZON, NIT, "s1", QuienOpera.OPERADOR, operador))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU148-02"))
                .hasMessageNotContaining("acceso")
                .hasMessageContaining("registro de la cuenta");
        assertThat(filasDelSocio()).isZero();
    }

    // ---------------------------------------------------------------- step-up del usuario del socio (H7 de R0 #620)

    @Test
    @DisplayName("Dado el ADMIN del socio con la cuenta del negocio ya verificada · Cuando la cambia sin evidencia de"
            + " step-up · Entonces recibe 422 AP-CU11-02 y la cuenta registrada sigue siendo la anterior")
    void cambiarSinStepUp() {
        var anterior = registrar(numeroSintetico(), UUID.randomUUID().toString(), QuienOpera.OPERADOR, operador);
        verificar(true, UUID.randomUUID().toString(), otroOperador);

        assertThatThrownBy(() -> registrarDesdeElPortal(
                        numeroSintetico(), UUID.randomUUID().toString(), null))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU11-02"));
        assertThatThrownBy(() -> registrarDesdeElPortal(
                        numeroSintetico(), UUID.randomUUID().toString(), "  "))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU11-02"));

        var vigente = cuentaCU.consultar(socio, QuienOpera.OPERADOR, operador);
        assertThat(vigente.id()).isEqualTo(anterior.id());
        assertThat(vigente.estadoVerificacion()).isEqualTo("VERIFICADO");
        assertThat(filasDelSocio()).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza el step-up invalido o ya usado al cambiar la cuenta desde el portal: 422 AP-CU11-07 sin"
            + " escribir")
    void stepUpInvalidoOUsado() {
        var anterior = registrar(numeroSintetico(), UUID.randomUUID().toString(), QuienOpera.OPERADOR, operador);
        String usada = stepUp();
        registrarDesdeElPortal(numeroSintetico(), UUID.randomUUID().toString(), usada);
        int filas = filasDelSocio();

        assertThatThrownBy(() -> registrarDesdeElPortal(
                        numeroSintetico(), UUID.randomUUID().toString(), usada))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU11-07"));
        assertThatThrownBy(() -> registrarDesdeElPortal(
                        numeroSintetico(), UUID.randomUUID().toString(), "evidencia-sintetica-de-otro-usuario-0001"))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU11-07"));
        assertThat(filasDelSocio()).isEqualTo(filas);
        assertThat(anterior.id()).isNotNull();
    }

    @Test
    @DisplayName("reintento del portal con la misma clave: devuelve la misma cuenta aunque el step-up ya se consumio")
    void reintentoDelPortal() {
        String clave = UUID.randomUUID().toString();
        String numero = numeroSintetico();
        String evidencia = stepUp();

        var primera = registrarDesdeElPortal(numero, clave, evidencia);
        var segunda = registrarDesdeElPortal(numero, clave, evidencia);

        assertThat(segunda.id()).isEqualTo(primera.id());
        assertThat(filasDelSocio()).isEqualTo(1);
    }

    // ---------------------------------------------------------------- M2: verificar

    @Test
    @DisplayName(
            "rechaza M2 · cuatro ojos: quien registro no verifica (403 AP-CU149-04); otro operador VERIFICA sin acortar")
    void verificarCuatroOjos() {
        var registrada = registrar(numeroSintetico(), UUID.randomUUID().toString(), QuienOpera.OPERADOR, operador);

        assertThatThrownBy(() -> verificar(true, UUID.randomUUID().toString(), operador))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU149-04"));

        var verificada = verificar(true, UUID.randomUUID().toString(), otroOperador);
        assertThat(verificada.estadoVerificacion()).isEqualTo("VERIFICADO");
        assertThat(verificada.verificadoEn()).isPresent();
        assertThat(verificada.bloqueadoHasta()).isEqualTo(registrada.bloqueadoHasta());
    }

    @Test
    @DisplayName(
            "reintento M2 · misma clave devuelve lo mismo; decidir otra vez una cuenta ya decidida → 409 AP-CU149-03")
    void verificarIdempotente() {
        registrar(numeroSintetico(), UUID.randomUUID().toString(), QuienOpera.OPERADOR, operador);
        String clave = UUID.randomUUID().toString();
        var primera = verificar(false, clave, otroOperador);
        var segunda = verificar(false, clave, otroOperador);

        assertThat(primera.estadoVerificacion()).isEqualTo("RECHAZADO");
        assertThat(segunda.id()).isEqualTo(primera.id());
        assertThatThrownBy(() -> verificar(true, UUID.randomUUID().toString(), otroOperador))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU149-03"));
    }

    @Test
    @DisplayName("rechaza M2 · sin cuenta registrada → 404; sin rastro de quien registro → 403 (falla cerrado)")
    void verificarSinCuentaOSinRastro() {
        assertThatThrownBy(() -> verificar(true, UUID.randomUUID().toString(), otroOperador))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU148-03"));

        var c = registrar(numeroSintetico(), UUID.randomUUID().toString(), QuienOpera.OPERADOR, operador);
        dslFixtura.execute(
                "DELETE FROM nucleo_financiero.respuesta_idempotente WHERE cuerpo_respuesta ->> 'instrumentoId' = ?",
                c.id().toString());
        assertThatThrownBy(() -> verificar(true, UUID.randomUUID().toString(), otroOperador))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU149-04"));
    }
}
