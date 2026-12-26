package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.auditoria.aplicacion.CU189RegistrarErrorDeCliente;
import bo.aportaya.auditoria.aplicacion.CU190AtenderErroresDeClientes;
import bo.aportaya.auditoria.dominio.ErrorDeCliente;
import bo.aportaya.auditoria.dominio.GrupoDeErrores;
import bo.aportaya.auditoria.infraestructura.BitacoraRepositorio;
import bo.aportaya.auditoria.infraestructura.ErroresDeClienteRepositorio;
import bo.aportaya.auditoria.infraestructura.GruposDeErroresRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-190 contra Postgres real y con el rol {@code svc_auditoria}. Datos sinteticos. */
class CU190Test extends BaseDeAuditoria {

    private final CU189RegistrarErrorDeCliente cu189 = new CU189RegistrarErrorDeCliente(
            new Datos(dsl),
            new ErroresDeClienteRepositorio(),
            Reloj.delSistema(),
            new SimpleMeterRegistry(),
            1_000,
            1_000,
            1_000,
            1_000);
    private final CU190AtenderErroresDeClientes cu190 = new CU190AtenderErroresDeClientes(
            new Datos(dsl), new GruposDeErroresRepositorio(), new BitacoraRepositorio(), Reloj.delSistema());

    @BeforeEach
    void vaciar() {
        dslFixtura.execute("delete from auditoria.sesion_error_cliente");
        dslFixtura.execute("delete from auditoria.grupo_error_cliente");
    }

    private static <T> T comoServicio(Supplier<T> hacer) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_auditoria");
            return hacer.get();
        });
    }

    private UUID llega(String superficie, String pantalla, UUID sesion, String version, int veces) {
        return comoServicio(() -> cu189.registrar(
                        ErrorDeCliente.limpio(
                                superficie,
                                version,
                                "Chrome 131",
                                pantalla,
                                "TypeError",
                                Optional.of("AP-CU30-02"),
                                List.of("abrir (main.js:1:2)", "main (main.js:3:4)"),
                                sesion,
                                Optional.of("0123456789abcdef0123456789abcdef"),
                                veces),
                        contexto()))
                .orElseThrow();
    }

    private GrupoDeErrores.Ficha mover(UUID id, String desde, String hacia) {
        return comoServicio(() -> cu190.cambiarEstado(id, desde, hacia, "nota de prueba", contexto()));
    }

    private static String codigoDe(Throwable t) {
        return ((ErrorDeNegocio) t).codigo().valor();
    }

    @Test
    @DisplayName(
            "Dado un error visto en dos versiones · Cuando se abre su ficha · Entonces dice cuantas veces, a cuantas"
                    + " sesiones y desde que versiones")
    void ficha() {
        UUID una = UUID.randomUUID();
        UUID id = llega("BACKOFFICE", "/a", una, "1.0.0", 3);
        llega("BACKOFFICE", "/a", una, "1.1.0", 1);
        llega("BACKOFFICE", "/a", UUID.randomUUID(), "1.1.0", 1);
        var f = comoServicio(() -> cu190.ficha(id, contexto()));
        assertThat(f.grupo().veces()).isEqualTo(5);
        assertThat(f.grupo().sesiones()).isEqualTo(2);
        assertThat(f.versiones())
                .extracting(GrupoDeErrores.EnVersion::version, GrupoDeErrores.EnVersion::veces, v -> v.sesiones())
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple("1.0.0", 3L, 1L),
                        org.assertj.core.groups.Tuple.tuple("1.1.0", 2L, 2L));
        assertThat(f.pasos()).containsExactly("abrir (main.js:1:2)", "main (main.js:3:4)");
        assertThat(f.trazas()).hasSize(3);
    }

    @Test
    @DisplayName(
            "Dado errores de varias superficies · Cuando se filtra y se pagina · Entonces cada uno sale una sola vez")
    void lista() {
        for (String p : List.of("/a", "/b", "/c")) {
            llega("BACKOFFICE", p, UUID.randomUUID(), "1", 1);
        }
        llega("SITIO", "/a", UUID.randomUUID(), "1", 1);
        var primera =
                comoServicio(() -> cu190.listar(Optional.of("NUEVO"), Optional.of("BACKOFFICE"), 1, 2, contexto()));
        var segunda =
                comoServicio(() -> cu190.listar(Optional.of("NUEVO"), Optional.of("BACKOFFICE"), 2, 2, contexto()));
        assertThat(primera.total()).isEqualTo(3);
        assertThat(java.util.stream.Stream.concat(primera.items().stream(), segunda.items().stream())
                        .map(GrupoDeErrores::pantalla))
                .containsExactlyInAnyOrder("/a", "/b", "/c");
        assertThat(comoServicio(() -> cu190.listar(Optional.of("RESUELTO"), Optional.empty(), 1, 50, contexto()))
                        .items())
                .isEmpty();
    }

    @Test
    @DisplayName(
            "Dado un error nuevo · Cuando se lo toma y se lo resuelve · Entonces queda RESUELTO con su fecha · Y la"
                    + " bitácora tiene una fila por cada cambio")
    void resolver() {
        UUID id = llega("SITIO", "/a", UUID.randomUUID(), "1", 1);
        mover(id, "NUEVO", "EN_CURSO");
        var f = mover(id, "EN_CURSO", "RESUELTO");
        assertThat(f.grupo().estado()).isEqualTo("RESUELTO");
        assertThat(f.grupo().resueltoEn()).isPresent();
        assertThat(rastros(id)).isEqualTo(2);
    }

    @Test
    @DisplayName(
            "Dado un error que ya cambió · Cuando otra persona lo mueve con el estado viejo · Entonces responde 409"
                    + " ERROR_CAMBIO_DE_ESTADO y la bitácora no suma")
    void carrera() {
        UUID id = llega("SITIO", "/a", UUID.randomUUID(), "1", 1);
        mover(id, "NUEVO", "EN_CURSO");
        assertThatThrownBy(() -> mover(id, "NUEVO", "RESUELTO")).satisfies(t -> {
            assertThat(codigoDe(t)).isEqualTo("AP-CU190-02");
            assertThat(((ErrorDeNegocio) t).estadoHttp()).isEqualTo(409);
        });
        assertThat(rastros(id)).isEqualTo(1);
    }

    @Test
    @DisplayName("Dado un error · Cuando se pide marcarlo REAPARECIO a mano · Entonces responde 422 CAMBIO_NO_ADMITIDO")
    void aMano() {
        UUID id = llega("SITIO", "/a", UUID.randomUUID(), "1", 1);
        assertThatThrownBy(() -> mover(id, "NUEVO", "REAPARECIO"))
                .satisfies(t -> assertThat(codigoDe(t)).isEqualTo("AP-CU190-01"));
    }

    @Test
    @DisplayName("Dado un identificador que no existe · Cuando se pide su ficha o moverlo · Entonces responde 404"
            + " ERROR_INEXISTENTE")
    void inexistente() {
        UUID nadie = UUID.randomUUID();
        assertThatThrownBy(() -> comoServicio(() -> cu190.ficha(nadie, contexto())))
                .satisfies(t -> assertThat(codigoDe(t)).isEqualTo("AP-CU190-03"));
        assertThatThrownBy(() -> mover(nadie, "NUEVO", "RESUELTO"))
                .satisfies(t -> assertThat(((ErrorDeNegocio) t).estadoHttp()).isEqualTo(404));
    }

    private static int rastros(UUID id) {
        return dslFixtura
                .fetchOne(
                        """
                        select count(*)::int as n from comun.bitacora_evento
                         where entidad = 'grupo_error_cliente' and entidad_id = ?
                        """,
                        id)
                .get("n", Integer.class);
    }
}
