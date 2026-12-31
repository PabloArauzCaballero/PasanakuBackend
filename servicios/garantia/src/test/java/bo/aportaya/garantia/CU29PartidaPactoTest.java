package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.aplicacion.AnotarElAporteAlFondo;
import bo.aportaya.garantia.aplicacion.ReintegrarAlFondo;
import bo.aportaya.garantia.aplicacion.ReintegrarAlFondo.Vuelta;
import bo.aportaya.garantia.aplicacion.ResolverPartidasAAclarar;
import bo.aportaya.garantia.infraestructura.AporteDelFondoRepositorio;
import bo.aportaya.garantia.infraestructura.DeudaDeLaCuotaRepositorio;
import bo.aportaya.garantia.infraestructura.DeudaRepositorio;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.garantia.infraestructura.PasosDePartidaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El evento que sale de garantia es, campo por campo, el que nucleo-financiero prueba del otro lado. */
class CU29PartidaPactoTest extends BaseDeCobertura {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final UUID titular = fixtura.usuario();

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    @Test
    @DisplayName("cuadre: el evento de una reposicion y el de un sobrante son los del pacto con el libro")
    void elDelPacto() throws IOException {
        cumple("reposicion", false);
        cumple("sobrante", true);
    }

    private void cumple(String caso, boolean sobrante) throws IOException {
        Caso c = caso("200.00");
        cubrir(cuota(c, "50.00", 1));
        UUID referencia = UUID.randomUUID();
        var vuelta = new Vuelta(
                UUID.randomUUID(),
                UUID.randomUUID(),
                c.grupo(),
                c.obligacion(),
                referencia,
                c.participante(),
                Dinero.de("80.00", Moneda.BOB));
        transaccion.execute(
                t -> sobrante ? reintegros().sobrante(vuelta) : reintegros().reposicion(vuelta));
        UUID partida = dslFixtura
                .fetchOne(
                        "SELECT id FROM garantia.movimiento_fondo WHERE clave_idempotencia = ?",
                        "ACLARAR|" + referencia)
                .get(0, UUID.class);
        var resolutor = resolutor();
        resolutor.proponer(partida, "pago de mas", persona("TESORERIA"));
        resolutor.autorizar(partida, "revisado", persona("CONTABILIDAD"));

        String emitido = dslFixtura
                .fetchOne(
                        "SELECT payload::text FROM garantia.evento_dominio WHERE tipo = ? AND payload ->> 'partidaId' = ?",
                        ResolverPartidasAAclarar.EVENTO,
                        partida.toString())
                .get(0, String.class)
                .replace(partida.toString(), "PARTIDA")
                .replace(c.grupo().toString(), "GRUPO")
                .replace(titular.toString(), "USUARIO");

        assertThat(JSON.readTree(emitido)).isEqualTo(pacto().get(caso));
    }

    private static JsonNode pacto() throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(raiz.resolve("contratos/pactos"))) {
            raiz = raiz.getParent();
        }
        return JSON.readTree(Files.readString(raiz.resolve("contratos/pactos/garantia-nucleo-partida-devuelta.json")));
    }

    private ContextoSesion persona(String rol) {
        return ContextoSesion.de(
                fixtura.usuario(), rol, new Traza(UUID.randomUUID().toString()));
    }

    private ResolverPartidasAAclarar resolutor() {
        return new ResolverPartidasAAclarar(
                new Datos(dsl),
                transaccion.getTransactionManager(),
                new PasosDePartidaRepositorio(),
                new FondoRepositorio(),
                participante -> Optional.of(titular),
                new Outbox("garantia"),
                Reloj.delSistema());
    }

    private ReintegrarAlFondo reintegros() {
        var porCuota = new DeudaDeLaCuotaRepositorio();
        return new ReintegrarAlFondo(
                new Datos(dsl),
                new DeudaRepositorio(),
                porCuota,
                new FondoRepositorio(),
                new Outbox("garantia"),
                Reloj.delSistema(),
                new AnotarElAporteAlFondo(
                        new Datos(dsl),
                        new FondoRepositorio(),
                        new AporteDelFondoRepositorio(),
                        porCuota,
                        Reloj.delSistema()));
    }
}
