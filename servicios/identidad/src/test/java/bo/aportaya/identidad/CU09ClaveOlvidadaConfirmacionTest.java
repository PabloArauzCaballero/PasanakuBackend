package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-09 §4-§5 · presentar el codigo: un solo uso, un solo rechazo, y todo o nada. */
class CU09ClaveOlvidadaConfirmacionTest extends BaseDeClaveOlvidada {

    @Test
    @DisplayName(
            "Dada una persona con dos sesiones abiertas y el código que llegó a su correo · Cuando lo presenta con una clave nueva · Entonces entra solo con la clave nueva · Y todas sus sesiones quedan cerradas · Y queda el rastro y el pedido de aviso, uno solo de cada uno")
    void elRecorridoEntero() {
        Persona ana = persona();
        fixtura.sesionAbierta(ana.id());
        fixtura.sesionAbierta(ana.id());
        UUID pedido = pedirCodigo(ana.telefono(), "x");

        var resultado = confirmar(pedido, correo.ultimo().codigo(), CLAVE_NUEVA);

        assertThat(resultado.exito()).isTrue();
        assertThat(resultado.sesionesCerradas()).isEqualTo(2);
        assertThat(resultado.retirosDesde()).isEqualTo(ahora().plusHours(24));
        assertThat(cuantos(
                        "SELECT count(*) FROM identidad.sesion WHERE usuario_id = ? AND revocada_en IS NULL", ana.id()))
                .isZero();
        assertThat(cuantos(
                        "SELECT count(*) FROM identidad.dispositivo WHERE usuario_id = ? AND es_confiable", ana.id()))
                .isZero();
        assertThat(historialDe(ana.id())).isEqualTo(1);
        for (String evento : new String[] {
            "identidad.credencial_cambiada",
            "identidad.persona_clave_recuperada",
            "identidad.aviso_de_acceso_solicitado"
        }) {
            assertThat(cuantos(
                            "SELECT count(*) FROM identidad.evento_dominio WHERE agregado_id = ? AND tipo = ?",
                            ana.id(),
                            evento))
                    .as(evento)
                    .isEqualTo(1);
        }
        avanzar(Duration.ofSeconds(1));
        assertThat(ingresar(ana.telefono(), CLAVE_VIEJA, "x").exitoso()).isFalse();
        assertThat(ingresar(ana.telefono(), CLAVE_NUEVA, "x").exitoso()).isTrue();
    }

    @Test
    @DisplayName(
            "Dada una persona frenada por intentos fallidos · Cuando recupera su clave · Entonces entra en el momento con la nueva · Y los errores anteriores dejan de contar")
    void levantaElFrenoPorIntentos() {
        Persona ana = persona();
        for (int i = 0; i < 5; i++) {
            ingresar(ana.telefono(), "equivocada-" + i, "x");
        }
        assertThat(ingresar(ana.telefono(), CLAVE_VIEJA, "x").exitoso()).isFalse();
        UUID pedido = pedirCodigo(ana.telefono(), "x");
        assertThat(confirmar(pedido, correo.ultimo().codigo(), CLAVE_NUEVA).exito())
                .isTrue();
        avanzar(Duration.ofSeconds(1));

        assertThat(ingresar(ana.telefono(), "un-dedazo-mas", "x").exitoso()).isFalse();
        assertThat(ingresar(ana.telefono(), CLAVE_NUEVA, "x").exitoso()).isTrue();
    }

    @Test
    @DisplayName(
            "rechaza · un codigo errado, vencido, usado, ajeno o de un pedido inexistente da el MISMO TOKEN_INVALIDO")
    void unSoloRechazo() {
        Persona ana = persona();
        UUID errado = pedirCodigo(ana.telefono(), "x");
        String bueno = correo.ultimo().codigo();
        Persona beto = persona();
        UUID deBeto = pedirCodigo(beto.telefono(), "x");
        String codigoDeBeto = correo.ultimo().codigo();
        Persona caro = persona();
        UUID vencido = pedirCodigo(caro.telefono(), "x");
        String codigoVencido = correo.ultimo().codigo();

        var rechazos = new java.util.ArrayList<String>();
        rechazos.add(texto(confirmar(errado, otroQue(bueno), CLAVE_NUEVA)));
        if (!bueno.equals(codigoDeBeto)) {
            rechazos.add(texto(confirmar(errado, codigoDeBeto, CLAVE_NUEVA)));
        }
        rechazos.add(texto(confirmar(UUID.randomUUID(), bueno, CLAVE_NUEVA)));
        assertThat(confirmar(deBeto, codigoDeBeto, CLAVE_NUEVA).exito()).isTrue();
        rechazos.add(texto(confirmar(deBeto, codigoDeBeto, "una-clave-distinta-3")));
        avanzar(Duration.ofMinutes(15));
        rechazos.add(texto(confirmar(vencido, codigoVencido, CLAVE_NUEVA)));

        assertThat(rechazos).allMatch(r -> r.startsWith("AP-CU09-04 ")).hasSizeGreaterThanOrEqualTo(4);
        assertThat(rechazos.stream().distinct()).hasSize(1);
    }

    @Test
    @DisplayName(
            "rechaza · al tercer error el codigo muere aunque despues se acierte; al segundo antes de vencer todavia sirve")
    void losBordes() {
        Persona ana = persona();
        UUID justo = pedirCodigo(ana.telefono(), "x");
        String codigo = correo.ultimo().codigo();
        avanzar(Duration.ofMinutes(15).minusSeconds(1));
        assertThat(confirmar(justo, codigo, CLAVE_NUEVA).exito()).isTrue();

        Persona beto = persona();
        UUID pedido = pedirCodigo(beto.telefono(), "x");
        String bueno = correo.ultimo().codigo();
        for (int i = 0; i < 3; i++) {
            assertThat(confirmar(pedido, otroQue(bueno), CLAVE_NUEVA).exito()).isFalse();
        }
        assertThat(estadoDelPedido(pedido)).isEqualTo("BLOQUEADO_POR_INTENTOS");
        assertThat(confirmar(pedido, bueno, CLAVE_NUEVA).exito()).isFalse();
        assertThat(cuantos("SELECT count(*) FROM identidad.intento_validacion_token WHERE token_id = ?", pedido))
                .isEqualTo(4);
        assertThat(hasheador.coincide(CLAVE_VIEJA.toCharArray(), hashDe(beto.id())))
                .isTrue();
    }

    @Test
    @DisplayName("rechaza · una clave debil o ya usada se explica y NO gasta el codigo")
    void laClaveDebilNoGastaElCodigo() {
        Persona ana = persona();
        UUID primero = pedirCodigo(ana.telefono(), "x");
        assertThat(confirmar(primero, correo.ultimo().codigo(), CLAVE_NUEVA).exito())
                .isTrue();
        avanzar(Duration.ofMinutes(3));
        UUID pedido = pedirCodigo(ana.telefono(), "x");
        String codigo = correo.ultimo().codigo();

        assertThat(texto(confirmar(pedido, codigo, "corta"))).startsWith("AP-CU09-02 ");
        assertThat(texto(confirmar(pedido, codigo, "mi-" + ana.telefono()))).startsWith("AP-CU09-02 ");
        assertThat(texto(confirmar(pedido, codigo, "        "))).startsWith("AP-CU09-02 ");
        assertThat(texto(confirmar(pedido, codigo, CLAVE_VIEJA))).startsWith("AP-CU09-03 ");
        assertThat(confirmar(pedido, codigo, "la-tercera-es-la-buena").exito()).isTrue();
    }

    @Test
    @DisplayName("rechaza · si entre el pedido y el codigo la cuenta quedo frenada por otro motivo, la clave no cambia")
    void laCuentaCambioEnElMedio() {
        Persona ana = persona();
        UUID pedido = pedirCodigo(ana.telefono(), "x");
        dsl.execute(
                """
                INSERT INTO identidad.bloqueo_cuenta (id, usuario_id, motivo, bloqueada_en)
                VALUES (gen_random_uuid(), ?, 'CUENTA_COMPROMETIDA', now())
                """,
                ana.id());
        assertThat(texto(confirmar(pedido, correo.ultimo().codigo(), CLAVE_NUEVA)))
                .startsWith("AP-CU09-04 ");
        assertThat(hasheador.coincide(CLAVE_VIEJA.toCharArray(), hashDe(ana.id())))
                .isTrue();
    }

    @Test
    @DisplayName("reintento · repetir la confirmacion ya hecha responde lo mismo y no repite el efecto")
    void repetirNoRepiteElEfecto() {
        Persona ana = persona();
        UUID pedido = pedirCodigo(ana.telefono(), "x");
        String codigo = correo.ultimo().codigo();
        var primera = confirmar(pedido, codigo, CLAVE_NUEVA);
        String hash = hashDe(ana.id());
        avanzar(Duration.ofSeconds(5));

        var segunda = confirmar(pedido, codigo, CLAVE_NUEVA);

        assertThat(segunda.exito()).isTrue();
        assertThat(segunda.retirosDesde()).isEqualTo(primera.retirosDesde());
        assertThat(hashDe(ana.id())).isEqualTo(hash);
        assertThat(cuantos(
                        "SELECT count(*) FROM identidad.evento_dominio WHERE agregado_id = ? AND tipo = 'identidad.persona_clave_recuperada'",
                        ana.id()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("concurrencia: dos codigos distintos de la misma persona a la vez cambian la clave UNA sola vez")
    void dosALaVez() throws Exception {
        for (int vuelta = 0; vuelta < 5; vuelta++) {
            Persona ana = persona();
            UUID uno = pedirCodigo(ana.telefono(), "x");
            String codigoUno = correo.ultimo().codigo();
            avanzar(Duration.ofMinutes(3));
            UUID dos = pedirCodigo(ana.telefono(), "x");
            String codigoDos = correo.ultimo().codigo();
            var largada = new CyclicBarrier(2);
            try (var hilos = Executors.newFixedThreadPool(2)) {
                Callable<Boolean> a = () -> {
                    largada.await();
                    return confirmar(uno, codigoUno, "la-clave-del-primero").exito();
                };
                Callable<Boolean> b = () -> {
                    largada.await();
                    return confirmar(dos, codigoDos, "la-clave-del-segundo").exito();
                };
                var resultados = hilos.invokeAll(java.util.List.of(a, b));
                assertThat(resultados.get(0).get() ^ resultados.get(1).get())
                        .as("gana uno solo")
                        .isTrue();
                String ganadora = resultados.get(0).get() ? "la-clave-del-primero" : "la-clave-del-segundo";
                assertThat(hasheador.coincide(ganadora.toCharArray(), hashDe(ana.id())))
                        .isTrue();
            }
            assertThat(historialDe(ana.id())).isEqualTo(1);
        }
    }

    private static String texto(bo.aportaya.identidad.aplicacion.CU09ConfirmarClaveOlvidada.Resultado r) {
        assertThat(r.exito()).isFalse();
        return r.rechazo().codigo().valor() + " " + r.rechazo().getMessage();
    }
}
