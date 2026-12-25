package bo.aportaya.publicidad.enlaces;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.publicidad.enlaces.dominio.Enlace;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-185 · los criterios de aceptacion, con el rol real de la base. */
class CU185Test extends BaseDeEnlaces {

    @Test
    @DisplayName(
            "Dado un dominio de la lista permitida · Cuando el operador crea un enlace hacia él · Entonces el enlace nace ACTIVO y su código redirige a ese destino")
    void enLaLista() {
        Enlace enlace = crear(PERMITIDO);

        assertThat(enlace.estado()).isEqualTo("ACTIVO");
        assertThat(enlace.pendiente()).isEmpty();
        assertThat(abrir(enlace)).contains(PERMITIDO);
        assertThat(acciones(enlace)).containsExactly("DESTINO_PUBLICADO", "CREADO");
    }

    @Test
    @DisplayName(
            "Dado un dominio que no está en la lista permitida · Cuando el operador crea un enlace hacia él · Entonces el código no redirige hasta que otra persona lo aprueba")
    void fueraDeLaLista() {
        Enlace enlace = crear(AJENO);
        assertThat(enlace.estado()).isEqualTo("SIN_DESTINO");
        assertThat(abrir(enlace)).isEmpty();

        pasan(1);
        var decidido =
                cu185.decidir(enlace.id(), enlace.pendiente().orElseThrow().id(), true, null, aprobador);

        assertThat(decidido.estado()).isEqualTo("ACTIVO");
        assertThat(decidido.pendiente()).isEmpty();
        assertThat(abrir(enlace)).contains(AJENO);
        assertThat(acciones(enlace)).containsExactly("DESTINO_PUBLICADO", "DESTINO_PROPUESTO", "CREADO");
    }

    @Test
    @DisplayName(
            "Dada una propuesta de destino pendiente · Cuando la decide la misma persona que la propuso · Entonces recibe 422 AP-CU185-03 y el destino no cambia")
    void cuatroOjos() {
        Enlace enlace = crear(AJENO);
        UUID propuesta = enlace.pendiente().orElseThrow().id();

        rechaza("AP-CU185-03", () -> cu185.decidir(enlace.id(), propuesta, true, null, operador));

        assertThat(abrir(enlace)).isEmpty();
        assertThat(consultas.uno(enlace.id(), operador).pendiente()).isPresent();
    }

    @Test
    @DisplayName(
            "Dado un enlace activo con su QR impreso · Cuando se publica un destino nuevo · Entonces el mismo código redirige al destino nuevo y el historial dice quién lo cambió")
    void cambiaSinReimprimir() {
        Enlace enlace = crear(PERMITIDO);
        pasan(1);

        // Hacia un dominio de afuera: sigue el anterior hasta que alguien aprueba.
        Enlace propuesto = cu185.proponerDestino(enlace.id(), AJENO, "cambio de sede", enlace.version(), operador);
        assertThat(abrir(enlace)).contains(PERMITIDO);

        pasan(1);
        Enlace nuevo =
                cu185.decidir(enlace.id(), propuesto.pendiente().orElseThrow().id(), true, "lo miré", aprobador);

        assertThat(nuevo.codigo()).isEqualTo(enlace.codigo());
        assertThat(abrir(enlace)).contains(AJENO);
        var ultimo = consultas.historial(enlace.id(), 1, null, null, operador);
        assertThat(ultimo.hayMas()).isTrue();
        assertThat(ultimo.items()).singleElement().satisfies(c -> {
            assertThat(c.hechoPor()).isEqualTo(aprobador.usuarioId());
            assertThat(c.antes()).isEqualTo(PERMITIDO);
            assertThat(c.despues()).isEqualTo(AJENO);
            assertThat(c.motivo()).isEqualTo("lo miré");
        });
    }

    @Test
    @DisplayName(
            "Dado un enlace activo · Cuando se pausa, vence o su código no existe · Entonces la respuesta pública es la misma en los tres casos")
    void nadaEsNada() {
        Enlace pausado = crear(PERMITIDO);
        cu185.cambiarEstado(pausado.id(), true, "se terminó la feria", pausado.version(), operador);
        Enlace conFecha = cu185.crear(
                "Con vencimiento", PERMITIDO, AHORA.get().plusSeconds(60).atOffset(ZoneOffset.UTC), null, operador);
        assertThat(abrir(conFecha)).contains(PERMITIDO);

        pasan(60); // el instante exacto del vencimiento ya no redirige

        assertThat(abrir(pausado)).isEmpty();
        assertThat(abrir(conFecha)).isEmpty();
        assertThat(abrir.destinoDe("ZZZZZZZZZZ", new Traza(UUID.randomUUID().toString())))
                .isEmpty();
        assertThat(consultas.uno(conFecha.id(), operador).situacion(consultas.ahora()))
                .isEqualTo("VENCIDO");
    }

    @Test
    @DisplayName(
            "Dado un enlace que otra persona cambió después de abrirlo · Cuando se guarda con la versión vieja · Entonces recibe 409 AP-CU185-02 y no se pisa el cambio")
    void noSePisa() {
        Enlace visto = crear(PERMITIDO);
        cu185.editar(visto.id(), "Nombre de otra persona", null, visto.version(), aprobador);

        rechaza("AP-CU185-02", () -> cu185.editar(visto.id(), "El mío", null, visto.version(), operador));

        assertThat(consultas.uno(visto.id(), operador).nombre()).isEqualTo("Nombre de otra persona");
    }

    @Test
    @DisplayName("reintento: publicar un destino en pausa no lo reanuda, y repetir la pausa no agrega historial")
    void pausaYReanuda() {
        Enlace e = crear(PERMITIDO);
        pasan(1);
        e = cu185.cambiarEstado(e.id(), true, "revisión", e.version(), operador);
        pasan(1);
        e = cu185.cambiarEstado(e.id(), true, "revisión", e.version(), operador);
        e = cu185.proponerDestino(e.id(), PERMITIDO + "/2", null, e.version(), operador);
        assertThat(e.estado()).isEqualTo("PAUSADO");
        assertThat(abrir(e)).isEmpty();

        pasan(1);
        e = cu185.cambiarEstado(e.id(), false, null, e.version(), operador);
        assertThat(abrir(e)).contains(PERMITIDO + "/2");
        assertThat(acciones(e))
                .containsExactly("REANUDADO", "DESTINO_PUBLICADO", "PAUSADO", "DESTINO_PUBLICADO", "CREADO");
    }

    @Test
    @DisplayName("concurrencia: dos personas deciden lo mismo a la vez y solo una decision queda")
    void unaSolaDecision() throws Exception {
        Enlace enlace = crear(AJENO);
        UUID propuesta = enlace.pendiente().orElseThrow().id();
        List<Callable<String>> decisiones = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            boolean aprueba = i % 2 == 0;
            var quien = persona();
            decisiones.add(() -> {
                try {
                    cu185.decidir(enlace.id(), propuesta, aprueba, "motivo", quien);
                    return "DECIDIO";
                } catch (bo.aportaya.plataforma.dominio.ErrorDeNegocio e) {
                    return e.codigo().valor();
                }
            });
        }
        List<String> resultados = new ArrayList<>();
        try (var hilos = Executors.newFixedThreadPool(8)) {
            for (var f : hilos.invokeAll(decisiones)) {
                resultados.add(f.get());
            }
        }
        assertThat(resultados).filteredOn("DECIDIO"::equals).hasSize(1);
        assertThat(resultados).filteredOn("AP-CU185-04"::equals).hasSize(7);
        assertThat(acciones(enlace)).hasSize(3);
    }

    @Test
    @DisplayName("cuadre: el listado filtra por situacion y por aprobar, y el cursor no repite ni saltea")
    void listado() {
        List<UUID> creados = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            pasan(1);
            creados.addFirst(crear(AJENO).id());
        }
        List<UUID> vistos = new ArrayList<>();
        var pagina = consultas.listar("SIN_DESTINO", true, 2, null, null, operador);
        while (vistos.size() < creados.size()) {
            pagina.items().forEach(e -> vistos.add(e.id()));
            var ultimo = pagina.items().getLast();
            pagina = consultas.listar("SIN_DESTINO", true, 2, ultimo.creadoEn(), ultimo.id(), operador);
        }
        assertThat(vistos.subList(0, 5)).containsExactlyElementsOf(creados);
        assertThat(consultas.listar("ACTIVO", true, 100, null, null, operador).items())
                .noneMatch(e -> creados.contains(e.id()));
    }
}
