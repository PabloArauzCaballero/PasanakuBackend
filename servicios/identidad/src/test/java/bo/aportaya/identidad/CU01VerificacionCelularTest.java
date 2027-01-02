package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.identidad.dominio.puertos.CodigoPorWhatsApp;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** CU-01 · el codigo del celular por WhatsApp contra PostgreSQL real (ADR-100). La pasarela es un doble declarado. */
class CU01VerificacionCelularTest extends BaseDeCelular {

    @Autowired
    private WebApplicationContext aplicacion;

    @Test
    @DisplayName(
            "Dado el interruptor encendido · Cuando la app pregunta los canales · Entonces ofrece correo y WhatsApp")
    void losCanalesSePidenAlServicio() throws Exception {
        MockMvcBuilders.webAppContextSetup(aplicacion)
                .build()
                .perform(get("/usuarios/verificaciones/canales"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canales[0]").value("CORREO"))
                .andExpect(jsonPath("$.canales[1]").value("WHATSAPP"));
    }

    @Test
    @DisplayName(
            "Dado el codigo correcto · Cuando se crea la cuenta · Entonces el telefono queda confirmado y sin correo")
    void elAltaPorWhatsAppConfirmaElTelefono() {
        String telefono = TelefonosDePrueba.unico();
        UUID id = pedirPara(telefono);
        assertThat(columna(id, "estado")).isEqualTo("ENVIADO");
        confirmarCon(id, telefono, PasarelaEnMemoria.CODIGO);
        assertThat(columna(id, "estado")).isEqualTo("CONSUMIDO");
        assertThat(columna(id, "intentos_fallidos")).isEqualTo("0");
        // Ni el codigo ni el numero quedan en la fila.
        assertThat(dsl.fetchValue("SELECT row_to_json(t)::text FROM identidad.token_verificacion t WHERE id = ?", id)
                        .toString())
                .doesNotContain(PasarelaEnMemoria.CODIGO)
                .doesNotContain(telefono.substring(4));

        var salida = registrar.ejecutar(porWhatsApp(telefono, id, null, "7100001"), delAlta());

        var fila = dsl.fetchOne(
                "SELECT telefono_verificado_en, correo FROM identidad.usuario WHERE id = ?", salida.usuarioId());
        assertThat(fila.get("telefono_verificado_en")).isNotNull();
        assertThat(fila.get("correo")).isNull();
        assertThat(columna(id, "usuario_id")).isEqualTo(salida.usuarioId().toString());
    }

    @Test
    @DisplayName(
            "Dado un alta por WhatsApp · Cuando falta la confirmacion, es de otro numero o trae correo · Entonces se rechaza")
    void sinConfirmacionPropiaNoHayAlta() {
        String telefono = TelefonosDePrueba.unico();
        String ajeno = TelefonosDePrueba.unico();
        UUID id = pedirPara(ajeno);
        UUID sinConfirmar = pedirPara(telefono);
        confirmarCon(id, ajeno, PasarelaEnMemoria.CODIGO);
        long antes = cuentasCon(telefono);

        assertThat(codigoDe(() -> registrar.ejecutar(porWhatsApp(telefono, id, null, "7100002"), delAlta())))
                .isEqualTo("AP-CU01-28");
        assertThat(codigoDe(() -> registrar.ejecutar(porWhatsApp(telefono, sinConfirmar, null, "7100003"), delAlta())))
                .isEqualTo("AP-CU01-28");
        assertThat(codigoDe(() -> registrar.ejecutar(porWhatsApp(telefono, null, null, "7100004"), delAlta())))
                .isEqualTo("AP-CU01-28");
        assertThat(codigoDe(() -> registrar.ejecutar(porWhatsApp(ajeno, id, "otra@persona.bo", "7100005"), delAlta())))
                .isEqualTo("AP-CU01-28");
        assertThat(cuentasCon(telefono)).isEqualTo(antes);
    }

    @Test
    @DisplayName(
            "Dado un numero con cuenta · Cuando pide el codigo y repite el alta · Entonces la respuesta es la de un numero libre")
    void unNumeroConCuentaRecibeLaMismaRespuesta() {
        String telefono = TelefonosDePrueba.unico();
        UUID primera = pedirPara(telefono);
        confirmarCon(primera, telefono, PasarelaEnMemoria.CODIGO);
        var real = registrar.ejecutar(porWhatsApp(telefono, primera, null, "7100006"), delAlta());
        envejecer(primera);

        var otraVez = pedirDesde(telefono, "10.0.0.2", UUID.randomUUID());
        assertThat(otraVez.destinoEnmascarado()).endsWith(telefono.substring(telefono.length() - 2));
        assertThat(otraVez.reenviarEnSegundos()).isEqualTo(60);
        confirmarCon(otraVez.verificacionId(), telefono, PasarelaEnMemoria.CODIGO);
        var senuelo = registrar.ejecutar(porWhatsApp(telefono, otraVez.verificacionId(), null, "7100007"), delAlta());

        assertThat(senuelo.estado()).isEqualTo(real.estado());
        assertThat(senuelo.usuarioId()).isNotEqualTo(real.usuarioId());
        assertThat(cuentasCon(telefono)).isEqualTo(1);
        assertThat(columna(otraVez.verificacionId(), "usuario_id")).isEqualTo("null");
        assertThat(avisosDe(real.usuarioId())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un codigo malo cinco veces · Cuando se prueba el bueno · Entonces ya no sirve y la pasarela no se consulta")
    void losIntentosSeCuentanEnNuestraBase() {
        String telefono = TelefonosDePrueba.unico();
        UUID id = pedirPara(telefono);
        for (int i = 0; i < 5; i++) {
            assertThat(codigoDe(() -> confirmarCon(id, telefono, "000000"))).isEqualTo("AP-CU01-26");
        }
        assertThat(codigoDe(() -> confirmarCon(id, telefono, PasarelaEnMemoria.CODIGO)))
                .isEqualTo("AP-CU01-27");
        assertThat(doble().comprobaciones.get()).isEqualTo(5);
    }

    @Test
    @DisplayName(
            "Dado un codigo usado, vencido, de otro numero o perdido en un reinicio · Cuando se confirma · Entonces no sirve")
    void unCodigoQueNoSirveNoConfirma() {
        String telefono = TelefonosDePrueba.unico();
        UUID usado = pedirPara(telefono);
        confirmarCon(usado, telefono, PasarelaEnMemoria.CODIGO);
        assertThat(codigoDe(() -> confirmarCon(usado, telefono, PasarelaEnMemoria.CODIGO)))
                .isEqualTo("AP-CU01-27");

        String otro = TelefonosDePrueba.unico();
        UUID vencido = pedirPara(otro);
        assertThat(codigoDe(() -> confirmarCon(vencido, telefono, PasarelaEnMemoria.CODIGO)))
                .isEqualTo("AP-CU01-27");
        dsl.execute(
                """
                        UPDATE identidad.token_verificacion SET emitido_en = emitido_en - interval '1 hour',\
                         expira_en = expira_en - interval '1 hour' WHERE id = ?""",
                vencido);
        assertThat(codigoDe(() -> confirmarCon(vencido, otro, PasarelaEnMemoria.CODIGO)))
                .isEqualTo("AP-CU01-27");

        String tercero = TelefonosDePrueba.unico();
        UUID perdido = pedirPara(tercero);
        doble().reiniciar();
        assertThat(codigoDe(() -> confirmarCon(perdido, tercero, PasarelaEnMemoria.CODIGO)))
                .isEqualTo("AP-CU01-27");
        assertThat(columna(perdido, "estado")).isEqualTo("ENVIADO");
    }

    @Test
    @DisplayName(
            "Dada la pasarela caida o un numero sin WhatsApp · Cuando se pide o confirma · Entonces nada queda confirmado")
    void lasFallasDeLaPasarelaNoConfirmanNiGastanIntentos() {
        String telefono = TelefonosDePrueba.unico();
        UUID id = pedirPara(telefono);
        doble().caida = true;
        assertThat(codigoDe(() -> confirmarCon(id, telefono, PasarelaEnMemoria.CODIGO)))
                .isEqualTo("AP-CU01-23");
        assertThat(columna(id, "intentos_fallidos")).isEqualTo("0");
        assertThat(columna(id, "estado")).isEqualTo("ENVIADO");

        envejecer(id);
        assertThat(codigoDe(() -> pedirPara(telefono))).isEqualTo("AP-CU01-23");
        // El envio fallido no invalida el codigo que ya habia llegado.
        assertThat(columna(id, "estado")).isEqualTo("ENVIADO");

        doble().caida = false;
        doble().proximoEnvio = bo.aportaya.identidad.dominio.puertos.CodigoPorWhatsApp.Envio.sinWhatsApp();
        assertThat(codigoDe(() -> pedirPara(TelefonosDePrueba.unico()))).isEqualTo("AP-CU01-24");
        doble().proximoEnvio = bo.aportaya.identidad.dominio.puertos.CodigoPorWhatsApp.Envio.esperar(30);
        assertThat(codigoDe(() -> pedirPara(TelefonosDePrueba.unico()))).isEqualTo("AP-CU01-25");
    }

    @Test
    @DisplayName("Dado un pedido recien hecho · Cuando se repite o se pide otro · Entonces no sale un segundo mensaje")
    void elReintentoNoMandaDosVeces() {
        String telefono = TelefonosDePrueba.unico();
        UUID clave = UUID.randomUUID();
        var primero = pedirDesde(telefono, "10.0.0.3", clave);
        var repetido = pedirDesde(telefono, "10.0.0.3", clave);
        assertThat(repetido.verificacionId()).isEqualTo(primero.verificacionId());
        assertThat(codigoDe(() -> pedirPara(telefono))).isEqualTo("AP-CU01-25");
        assertThat(doble().envios.get()).isEqualTo(1);

        envejecer(primero.verificacionId());
        pedirPara(telefono);
        assertThat(columna(primero.verificacionId(), "estado")).isEqualTo("INVALIDADO");
    }

    @Test
    @DisplayName(
            "Dada una pasarela lenta · Cuando no contesta a tiempo · Entonces el codigo que llega sirve y el anterior no se invalida")
    void unEnvioLentoNoInutilizaElCodigo() {
        String telefono = TelefonosDePrueba.unico();
        UUID anterior = pedirPara(telefono);
        envejecer(anterior);
        doble().proximoEnvio = CodigoPorWhatsApp.Envio.incierto();

        UUID lento = pedirPara(telefono);

        assertThat(columna(anterior, "estado")).isEqualTo("ENVIADO");
        confirmarCon(lento, telefono, PasarelaEnMemoria.CODIGO);
        assertThat(columna(lento, "estado")).isEqualTo("CONSUMIDO");
    }

    @Test
    @DisplayName("Dada una red que ya pidio su tope · Cuando pide para otro numero · Entonces espera y no sale nada")
    void elTopePorRedNoDependeDeLaPasarela() {
        for (int i = 0; i < 5; i++) {
            pedirDesde(TelefonosDePrueba.unico(), "10.9.9.9", UUID.randomUUID());
        }
        assertThat(codigoDe(() -> pedirDesde(TelefonosDePrueba.unico(), "10.9.9.9", UUID.randomUUID())))
                .isEqualTo("AP-CU01-25");
        assertThat(doble().envios.get()).isEqualTo(5);
    }

    @Test
    @DisplayName("Dados diez pedidos a la vez del mismo numero · Cuando corren · Entonces sale un solo mensaje")
    void enviosSimultaneos() throws Exception {
        String telefono = TelefonosDePrueba.unico();
        var resultados = aLaVez(10, () -> codigoDe(() -> pedirPara(telefono)));
        assertThat(resultados).filteredOn("sin error"::equals).hasSize(1);
        assertThat(resultados).filteredOn("AP-CU01-25"::equals).hasSize(9);
        assertThat(doble().envios.get()).isEqualTo(1);
    }

    @Test
    @DisplayName("Dados veinte intentos a la vez · Cuando corren · Entonces la pasarela recibe como mucho cinco")
    void intentosSimultaneos() throws Exception {
        String telefono = TelefonosDePrueba.unico();
        UUID id = pedirPara(telefono);
        var resultados = aLaVez(20, () -> codigoDe(() -> confirmarCon(id, telefono, "000000")));
        assertThat(resultados).filteredOn("AP-CU01-26"::equals).hasSize(5);
        assertThat(resultados).filteredOn("AP-CU01-27"::equals).hasSize(15);
        assertThat(doble().comprobaciones.get()).isEqualTo(5);
    }

    @Test
    @DisplayName("Dado el interruptor apagado · Cuando se pide, confirma o crea por WhatsApp · Entonces se rechaza")
    void apagadoNoHayCelular() {
        String telefono = TelefonosDePrueba.unico();
        UUID id = pedirPara(telefono);
        confirmarCon(id, telefono, PasarelaEnMemoria.CODIGO);
        doble().apagada = true;
        assertThat(codigoDe(() -> pedirPara(TelefonosDePrueba.unico()))).isEqualTo("AP-CU01-23");
        assertThat(codigoDe(() -> confirmarCon(id, telefono, PasarelaEnMemoria.CODIGO)))
                .isEqualTo("AP-CU01-23");
        assertThat(codigoDe(() -> registrar.ejecutar(porWhatsApp(telefono, id, null, "7100008"), delAlta())))
                .isEqualTo("AP-CU01-23");
        assertThat(cuentasCon(telefono)).isZero();
    }

    private long cuentasCon(String telefono) {
        return ((Number) dsl.fetchValue("SELECT count(*) FROM identidad.usuario WHERE telefono_e164 = ?", telefono))
                .longValue();
    }

    private static java.util.List<String> aLaVez(int cuantos, Supplier<String> accion) throws Exception {
        var hilos = Executors.newFixedThreadPool(cuantos);
        try {
            var largada = new java.util.concurrent.CountDownLatch(1);
            var pendientes = new ArrayList<Future<String>>();
            for (int i = 0; i < cuantos; i++) {
                pendientes.add(hilos.submit(() -> {
                    largada.await();
                    return accion.get();
                }));
            }
            largada.countDown();
            var resultados = new ArrayList<String>();
            for (var pendiente : pendientes) {
                resultados.add(pendiente.get());
            }
            return resultados;
        } finally {
            hilos.shutdownNow();
        }
    }
}
