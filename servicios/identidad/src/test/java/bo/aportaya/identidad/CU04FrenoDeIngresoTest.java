package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.aplicacion.EntradaAutenticacion;
import bo.aportaya.identidad.dominio.PoliticaDeIntentos;
import bo.aportaya.identidad.dominio.ResultadoDeAutenticacion;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.IntFunction;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

/** CU-04 §2a · las claves equivocadas de otro no dejan afuera a la duena. Con {@code svc_identidad} y PostgreSQL real. */
class CU04FrenoDeIngresoTest extends BaseDeClaveOlvidada {

    private static final String MALA = "clave-de-otro-1";

    private ResultadoDeAutenticacion entrar(String telefono, String clave, String huella, String ip, String codigo) {
        return servicio.execute(t -> ingreso.ejecutar(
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
                new PoliticaDeIntentos(5, Duration.ofMinutes(30))));
    }

    /** Lo que ve quien pregunta: codigo, mensaje y si le piden otro factor. */
    private static String loQueSeVe(ResultadoDeAutenticacion r) {
        return r.codigo().map(c -> c.valor()).orElse("-") + "|" + r.mensaje() + "|" + r.requiereFactorAdicional() + "|"
                + r.dispositivoConfiable() + "|" + r.exitoso();
    }

    private static String red(int i) {
        return "10." + (i / 250) + "." + (i % 250) + ".7";
    }

    private int con(Persona quien, String motivo) {
        return cuantos(
                "SELECT count(*) FROM identidad.intento_autenticacion WHERE usuario_id = ? AND motivo_fallo = ?",
                quien.id(),
                motivo);
    }

    private int avisos(Persona quien) {
        return cuantos(
                "SELECT count(*) FROM identidad.evento_dominio WHERE agregado_id = ? AND payload ->> 'eventoNotificable' = 'INTENTOS_DE_INGRESO'",
                quien.id());
    }

    @Test
    @DisplayName(
            "Dado un tercero que prueba 200 claves desde 200 redes · Cuando la dueña entra desde su teléfono · Entonces entra siempre, y nadie bloquea su cuenta")
    void doscientosIntentos() {
        Persona ana = persona();
        for (int i = 0; i < 200; i++) {
            assertThat(entrar(ana.telefono(), MALA, "ajeno-" + i, red(i), null).exitoso())
                    .isFalse();
            if (i % 20 == 19) {
                assertThat(entrar(ana.telefono(), CLAVE_VIEJA, CONOCIDO, "192.0.2.9", null)
                                .exitoso())
                        .as("la duena, tras %d intentos ajenos", i + 1)
                        .isTrue();
            }
        }
        assertThat(cuantos("SELECT count(*) FROM identidad.bloqueo_cuenta WHERE usuario_id = ?", ana.id()))
                .isZero();
        // Acertar la clave desde un lugar nuevo no alcanza, y no se nota.
        var mala = entrar(ana.telefono(), MALA, "ajeno-a", red(300), null);
        var buena = entrar(ana.telefono(), CLAVE_VIEJA, "ajeno-b", red(301), null);
        assertThat(loQueSeVe(buena)).isEqualTo(loQueSeVe(mala)).startsWith("AP-CU04-03");
        assertThat(avisos(ana)).as("uno al empezar y otro al llegar al techo").isEqualTo(2);
    }

    @Test
    @DisplayName(
            "Dada una dueña que se equivoca cinco veces en su teléfono · Cuando prueba de nuevo · Entonces espera un minuto, sin que se lo confirmemos a nadie, y entra")
    void laDuenaSeEquivoca() {
        Persona ana = persona();
        for (int i = 0; i < 4; i++) {
            assertThat(loQueSeVe(entrar(ana.telefono(), "me-equivoco-1", CONOCIDO, "192.0.2.9", null)))
                    .startsWith("AP-CU04-01");
        }
        var quinta = entrar(ana.telefono(), "me-equivoco-1", CONOCIDO, "192.0.2.9", null);
        var enEspera = entrar(ana.telefono(), CLAVE_VIEJA, CONOCIDO, "192.0.2.9", null);
        assertThat(loQueSeVe(enEspera)).isEqualTo(loQueSeVe(quinta));
        assertThat(con(ana, "EN_ESPERA")).isEqualTo(1);
        avanzar(Duration.ofSeconds(59));
        assertThat(entrar(ana.telefono(), CLAVE_VIEJA, CONOCIDO, "192.0.2.9", null)
                        .exitoso())
                .isFalse();
        avanzar(Duration.ofSeconds(1));
        assertThat(entrar(ana.telefono(), CLAVE_VIEJA, CONOCIDO, "192.0.2.9", null)
                        .exitoso())
                .isTrue();
        assertThat(avisos(ana)).isEqualTo(1);
        // Entrar pone la cuenta del telefono en cero.
        assertThat(loQueSeVe(entrar(ana.telefono(), "me-equivoco-1", CONOCIDO, "192.0.2.9", null)))
                .startsWith("AP-CU04-01");
        assertThat(entrar(ana.telefono(), CLAVE_VIEJA, CONOCIDO, "192.0.2.9", null)
                        .exitoso())
                .isTrue();
    }

    @Test
    @DisplayName(
            "Dada una cuenta que existe y otra que no · Cuando se prueban igual, desde uno o muchos lugares · Entonces se responde lo mismo en cada intento")
    void noSeNota() {
        Persona ana = persona();
        String nadie = TelefonosDePrueba.unico();
        List<IntFunction<String[]>> formas =
                List.of(i -> new String[] {"fijo", "198.51.100.4"}, i -> new String[] {"vario-" + i, red(i)});
        for (var forma : formas) {
            List<String> existe = new ArrayList<>();
            List<String> noExiste = new ArrayList<>();
            for (int i = 0; i < 30; i++) {
                String[] desde = forma.apply(i);
                String codigo = i % 7 == 6 ? "123456" : null;
                existe.add(loQueSeVe(entrar(ana.telefono(), MALA, desde[0], desde[1], codigo)));
                noExiste.add(loQueSeVe(entrar(nadie, MALA, desde[0], desde[1], codigo)));
                avanzar(Duration.ofSeconds(20));
            }
            assertThat(existe).isEqualTo(noExiste);
            assertThat(existe).noneMatch(r -> r.contains("AP-CU04-02") || r.contains("AP-CU04-05"));
        }
    }

    @Test
    @DisplayName(
            "Dado el techo alcanzado · Cuando la dueña entra desde un teléfono nuevo con su clave y su código · Entonces entra, y ese teléfono ya es conocido")
    void elPasoMas() {
        Persona ana = persona();
        for (int i = 0; i < 20; i++) {
            entrar(ana.telefono(), MALA, "ajeno-" + i, red(i), null);
        }
        entrar(ana.telefono(), MALA, "ajeno-x", red(21), null);
        Mockito.verify(factor, Mockito.never()).emitir(Mockito.any(), Mockito.any(), Mockito.any());
        assertThat(loQueSeVe(entrar(ana.telefono(), CLAVE_VIEJA, "tel-nuevo", "203.0.113.5", null)))
                .startsWith("AP-CU04-03");
        Mockito.verify(factor).emitir(ana.id(), "CORREO", ana.correo());

        // Clave mala con cualquier codigo, y clave buena con codigo malo: la misma respuesta.
        var claveMala = entrar(ana.telefono(), MALA, "ajeno-y", red(22), "000000");
        var codigoMalo = entrar(ana.telefono(), CLAVE_VIEJA, "ajeno-z", red(23), "000000");
        assertThat(loQueSeVe(codigoMalo)).isEqualTo(loQueSeVe(claveMala)).startsWith("AP-CU04-04");

        Mockito.when(factor.validar(ana.id(), "CORREO", "424242")).thenReturn(true);
        assertThat(entrar(ana.telefono(), CLAVE_VIEJA, "tel-nuevo", "203.0.113.5", "424242")
                        .exitoso())
                .isTrue();
        assertThat(entrar(ana.telefono(), CLAVE_VIEJA, "tel-nuevo", "203.0.113.5", null)
                        .exitoso())
                .isTrue();
    }

    @Test
    @DisplayName(
            "rechaza · cambiar de telefono en la misma red, o de direccion en la misma red IPv6, no da intentos nuevos")
    void laMismaRed() {
        Persona ana = persona();
        for (int i = 0; i < 5; i++) {
            entrar(ana.telefono(), MALA, "rota-" + i, "198.51.100.4", null);
        }
        entrar(ana.telefono(), CLAVE_VIEJA, "rota-9", "198.51.100.4", null);
        assertThat(con(ana, "EN_ESPERA")).isEqualTo(1);
        // Otra red si puede.
        assertThat(entrar(ana.telefono(), CLAVE_VIEJA, "otro", "198.51.100.5", null)
                        .exitoso())
                .isTrue();

        Persona eva = persona();
        for (int i = 0; i < 5; i++) {
            entrar(eva.telefono(), MALA, "v6-" + i, "2001:db8:1:2::" + (i + 1), null);
        }
        entrar(eva.telefono(), CLAVE_VIEJA, "v6-9", "2001:db8:1:2:aaaa::9", null);
        assertThat(con(eva, "EN_ESPERA")).isEqualTo(1);
        assertThat(entrar(eva.telefono(), CLAVE_VIEJA, "v6-8", "2001:db8:1:3::1", null)
                        .exitoso())
                .isTrue();
    }

    @Test
    @DisplayName("cuadre · la espera se duplica con cada fallo evaluado, y probar durante la espera no la alarga")
    void laEsperaCrece() {
        Persona ana = persona();
        for (int i = 0; i < 5; i++) {
            entrar(ana.telefono(), MALA, "fijo", "198.51.100.4", null);
        }
        for (int i = 0; i < 10; i++) {
            entrar(ana.telefono(), MALA, "fijo", "198.51.100.4", null);
        }
        assertThat(con(ana, "CREDENCIAL_INVALIDA")).isEqualTo(5);
        avanzar(Duration.ofMinutes(1));
        entrar(ana.telefono(), MALA, "fijo", "198.51.100.4", null);
        assertThat(con(ana, "CREDENCIAL_INVALIDA")).isEqualTo(6);
        avanzar(Duration.ofSeconds(119));
        entrar(ana.telefono(), MALA, "fijo", "198.51.100.4", null);
        assertThat(con(ana, "CREDENCIAL_INVALIDA")).isEqualTo(6);
        avanzar(Duration.ofSeconds(1));
        entrar(ana.telefono(), MALA, "fijo", "198.51.100.4", null);
        assertThat(con(ana, "CREDENCIAL_INVALIDA")).isEqualTo(7);
    }

    @Test
    @DisplayName("compensa · recuperar la clave pone todo en cero, y un telefono revocado deja de ser conocido")
    void recuperarYRevocar() {
        Persona ana = persona();
        for (int i = 0; i < 25; i++) {
            entrar(ana.telefono(), MALA, "ajeno-" + i, red(i), null);
        }
        avanzar(Duration.ofSeconds(1));
        confirmar(pedirCodigo(ana.telefono(), CONOCIDO), correo.ultimo().codigo(), CLAVE_NUEVA);
        assertThat(entrar(ana.telefono(), CLAVE_NUEVA, "tel-nuevo", "203.0.113.5", null)
                        .exitoso())
                .isTrue();
        dsl.execute("UPDATE identidad.dispositivo SET revocado_en = now() WHERE usuario_id = ?", ana.id());
        avanzar(Duration.ofSeconds(1));
        for (int i = 0; i < 20; i++) {
            entrar(ana.telefono(), MALA, "otra-vez-" + i, red(i), null);
        }
        assertThat(loQueSeVe(entrar(ana.telefono(), MALA, CONOCIDO, "192.0.2.9", null)))
                .startsWith("AP-CU04-03");
    }

    @Test
    @DisplayName(
            "rechaza · una cuenta frenada por otro motivo no entra, y pasado el techo no se dice que la clave estaba bien")
    void otroFreno() {
        Persona ana = persona();
        dsl.execute(
                """
                INSERT INTO identidad.bloqueo_cuenta (id, usuario_id, motivo, bloqueada_en)
                VALUES (gen_random_uuid(), ?, 'FRAUDE', now())
                """,
                ana.id());
        assertThat(loQueSeVe(entrar(ana.telefono(), MALA, CONOCIDO, "192.0.2.9", null)))
                .startsWith("AP-CU04-01");
        assertThat(loQueSeVe(entrar(ana.telefono(), CLAVE_VIEJA, CONOCIDO, "192.0.2.9", null)))
                .startsWith("AP-CU04-02");
        for (int i = 0; i < 20; i++) {
            entrar(ana.telefono(), MALA, "ajeno-" + i, red(i), null);
        }
        assertThat(loQueSeVe(entrar(ana.telefono(), CLAVE_VIEJA, "ajeno-q", red(40), null)))
                .startsWith("AP-CU04-03");
    }

    @Test
    @DisplayName("rechaza · un correo escrito de otra forma cuenta como el mismo, exista o no la cuenta")
    void elMismoCorreoDeOtraForma() {
        Persona ana = persona();
        String nadie = "nadie-" + UUID.randomUUID() + "@ejemplo.test";
        for (int i = 0; i < 20; i++) {
            entrar(ana.correo(), MALA, "ajeno-" + i, red(i), null);
            entrar(nadie, MALA, "ajeno-" + i, red(i), null);
        }
        for (String forma : List.of("%s", " %s ", "MAYUSCULAS")) {
            String deAna = "MAYUSCULAS".equals(forma) ? ana.correo().toUpperCase(java.util.Locale.ROOT) : forma.formatted(ana.correo());
            String deNadie = "MAYUSCULAS".equals(forma) ? nadie.toUpperCase(java.util.Locale.ROOT) : forma.formatted(nadie);
            assertThat(loQueSeVe(entrar(deAna, MALA, "otro", red(50), null)))
                    .isEqualTo(loQueSeVe(entrar(deNadie, MALA, "otro", red(50), null)))
                    .startsWith("AP-CU04-03");
        }
    }

    @Test
    @DisplayName("rechaza · pasado el techo con el telefono, preguntar con el correo no dice que son de la misma persona")
    void elTelefonoNoDelataAlCorreo() {
        Persona ana = persona();
        Persona eva = persona();
        for (int i = 0; i < 25; i++) {
            entrar(ana.telefono(), MALA, "ajeno-" + i, red(i), null);
        }
        for (String codigo : new String[] {null, "000000"}) {
            assertThat(loQueSeVe(entrar(ana.correo(), MALA, "otro", red(60), codigo)))
                    .isEqualTo(loQueSeVe(entrar(eva.correo(), MALA, "otro", red(61), codigo)))
                    .isEqualTo(loQueSeVe(entrar("nadie-" + UUID.randomUUID() + "@ejemplo.test", MALA, "otro", red(62), codigo)))
                    .startsWith("AP-CU04-01");
        }
        // Con la clave buena el codigo se exige igual, y a la duena se le dice.
        assertThat(loQueSeVe(entrar(ana.correo(), CLAVE_VIEJA, "tel-nuevo", "203.0.113.5", null)))
                .startsWith("AP-CU04-03");
        Mockito.verify(factor).emitir(ana.id(), "CORREO", ana.correo());
    }

    @Test
    @DisplayName("limite · con la clave buena se evaluan diez codigos por dia entre todos los lugares; despues ni el bueno, y se responde igual")
    void diezCodigosPorDia() {
        Persona ana = persona();
        for (int i = 0; i < 20; i++) {
            entrar(ana.telefono(), MALA, "ajeno-" + i, red(i), null);
        }
        Mockito.when(factor.validar(ana.id(), "CORREO", "424242")).thenReturn(true);
        List<String> respuestas = new ArrayList<>();
        for (int i = 0; i < 60; i++) {
            respuestas.add(loQueSeVe(entrar(ana.telefono(), CLAVE_VIEJA, "muchos-" + i, red(100 + i), "000000")));
        }
        Mockito.verify(factor, Mockito.times(10)).validar(ana.id(), "CORREO", "000000");
        var elBueno = entrar(ana.telefono(), CLAVE_VIEJA, "muchos-x", red(400), "424242");
        assertThat(respuestas).containsOnly(loQueSeVe(elBueno));
        assertThat(elBueno.exitoso()).isFalse();
        // La duena sigue entrando desde el suyo, y al dia siguiente tambien desde uno nuevo.
        assertThat(entrar(ana.telefono(), CLAVE_VIEJA, CONOCIDO, "192.0.2.9", null).exitoso())
                .isTrue();
        avanzar(Duration.ofHours(25));
        assertThat(entrar(ana.telefono(), CLAVE_VIEJA, "tel-nuevo", "203.0.113.5", null)
                        .exitoso())
                .isTrue();
    }
}
