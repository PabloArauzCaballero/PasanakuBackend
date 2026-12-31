package bo.aportaya.inversiones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.inversiones.aplicacion.VistaCorrida;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** CU-123 · R-INV-11: lo que una persona pide correr a mano lo aprueba otra. Todo corre como {@code svc_inversiones}. */
class CU123DosPersonasTest extends BaseDeAnalisis {

    private static final LocalDate FECHA = LocalDate.of(2026, 10, 22);

    private static final String MOTIVO = "El reloj no corrió ese día";

    private UUID posicion;
    private ContextoSesion quien;
    private ContextoSesion otra;

    @BeforeEach
    void personas() {
        conSaldo("20000.00");
        posicion = posicionConfirmada(PRODUCTO_DPF, "10000.00");
        quien = comoPersonal(persona());
        otra = comoPersonal(persona());
    }

    /** Como lo emite identidad para el personal: sin ese rol, las politicas de fila no dejan ver las posiciones ajenas. */
    private static ContextoSesion comoPersonal(UUID id) {
        return ContextoSesion.de(id, "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    private UUID persona() {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO identidad.usuario (id, codigo_publico, nombres, apellidos, telefono_e164, fecha_nacimiento,
                                               estado, nivel_kyc, idioma, zona_horaria, fecha_registro)
                VALUES (?, ?, 'Persona', 'De prueba', ?, DATE '1990-01-01', 'ACTIVO', 'BASICO', 'es', 'America/La_Paz', now())
                """,
                id,
                id.toString().substring(0, 12),
                "+5917" + String.format("%07d", Math.floorMod(id.getLeastSignificantBits(), 10_000_000)));
        return id;
    }

    private int devengos() {
        return contar("select count(*)::int from inversiones.devengo_dpf where posicion_inversion_id = ?", posicion);
    }

    private VistaCorrida pedida() {
        return aMano.pedirDevengo(FECHA, MOTIVO, clave(), quien);
    }

    @Test
    @DisplayName(
            "Dado un devengo pedido a mano · Cuando lo quiere aprobar quien lo pidió · Entonces AP-CU123-05 y no se devenga nada")
    void laMismaPersonaNo() {
        var corrida = pedida();

        assertThat(corrida.estado()).isEqualTo("PEDIDA");
        assertThatThrownBy(() -> aMano.aprobar(corrida.id(), quien))
                .satisfies(e -> assertThat(codigoDe(e)).isEqualTo("AP-CU123-05"));

        assertThat(devengos()).isZero();
        assertThat(deLaCorrida(corrida.clave(), "estado")).isEqualTo("PEDIDA");
    }

    @Test
    @DisplayName(
            "Dado un devengo pedido a mano · Cuando lo aprueba otra persona · Entonces corre una sola vez y queda escrito quién lo pidió y quién lo aprobó")
    void otraPersonaSi() {
        var corrida = pedida();

        var hecha = aMano.aprobar(corrida.id(), otra);
        var repetida = aMano.aprobar(corrida.id(), otra);

        assertThat(hecha.estado()).isEqualTo("OK");
        assertThat(repetida.resultado()).isEqualTo(hecha.resultado()).containsKey("devengadas");
        assertThat(devengos()).isEqualTo(1);
        assertThat(deLaCorrida(corrida.clave(), "pedida_por"))
                .isEqualTo(quien.usuarioId().toString());
        assertThat(deLaCorrida(corrida.clave(), "aprobada_por"))
                .isEqualTo(otra.usuarioId().toString());
    }

    @Test
    @DisplayName("concurrencia: cuatro aprobaciones a la vez corren el trabajo una sola vez")
    void aLaVez() throws Exception {
        var corrida = pedida();
        Callable<String> intento = () -> {
            try {
                return aMano.aprobar(corrida.id(), otra).estado();
            } catch (RuntimeException e) {
                return codigoDe(e);
            }
        };
        try (var hilos = Executors.newFixedThreadPool(4)) {
            for (var f : hilos.invokeAll(List.of(intento, intento, intento, intento))) {
                assertThat(f.get()).isIn("OK", "AP-CU123-04");
            }
        }
        assertThat(devengos()).isEqualTo(1);
        assertThat(deLaCorrida(corrida.clave(), "estado")).isEqualTo("OK");
    }

    @Test
    @DisplayName(
            "reintento: pedir con la misma clave devuelve la misma corrida; con otra fecha u otra persona, AP-CU123-03")
    void mismaClave() {
        String clave = clave();
        var primera = aMano.pedirDevengo(FECHA, MOTIVO, clave, quien);

        assertThat(aMano.pedirDevengo(FECHA, MOTIVO, clave, quien).id()).isEqualTo(primera.id());
        assertThatThrownBy(() -> aMano.pedirDevengo(FECHA.plusDays(1), MOTIVO, clave, quien))
                .satisfies(e -> assertThat(codigoDe(e)).isEqualTo("AP-CU123-03"));
        assertThatThrownBy(() -> aMano.pedirDevengo(FECHA, MOTIVO, clave, otra))
                .satisfies(e -> assertThat(codigoDe(e)).isEqualTo("AP-CU123-03"));
    }

    @Test
    @DisplayName("reintento: una corrida aprobada que se cayo se retoma cuando vence, y nunca por quien la pidio")
    void seRetoma() {
        var corrida = pedida();
        dslFixtura.execute(
                "update inversiones.corrida_trabajo set estado = 'EN_CURSO', aprobada_por = ?, iniciada_en = ?::timestamptz where id = ?",
                otra.usuarioId(),
                AHORA.get().atOffset(java.time.ZoneOffset.UTC),
                corrida.id());

        assertThatThrownBy(() -> aMano.aprobar(corrida.id(), otra))
                .satisfies(e -> assertThat(codigoDe(e)).isEqualTo("AP-CU123-04"));
        AHORA.set(AHORA.get().plus(Duration.ofMinutes(11)));
        assertThatThrownBy(() -> aMano.aprobar(corrida.id(), quien))
                .satisfies(e -> assertThat(codigoDe(e)).isEqualTo("AP-CU123-05"));

        assertThat(aMano.aprobar(corrida.id(), otra).estado()).isEqualTo("OK");
        assertThat(devengos()).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza aprobar el propio reintento de instrucciones; con otra persona corre con el limite pedido")
    void elReintentoTambien() {
        var corrida = aMano.pedirReintento(50, MOTIVO, clave(), quien);

        assertThatThrownBy(() -> aMano.aprobar(corrida.id(), quien))
                .satisfies(e -> assertThat(codigoDe(e)).isEqualTo("AP-CU123-05"));
        assertThat(aMano.aprobar(corrida.id(), otra).resultado()).containsKeys("aplicadas", "atascadas");
        assertThat(deLaCorrida(corrida.clave(), "parametro")).isEqualTo("50");
    }

    @Test
    @DisplayName("rechaza aprobar una que no existe o que corrio el reloj (AP-CU123-06)")
    void noAprobable() {
        String clave = "DEV-" + UUID.randomUUID();
        operaciones.devengar(FECHA, clave, "PROGRAMADO", sistema());
        UUID delReloj = UUID.fromString(deLaCorrida(clave, "id"));

        for (UUID id : List.of(UUID.randomUUID(), delReloj)) {
            assertThatThrownBy(() -> aMano.aprobar(id, otra))
                    .satisfies(e -> assertThat(codigoDe(e)).isEqualTo("AP-CU123-06"));
        }
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "update inversiones.corrida_trabajo set estado = 'EN_CURSO' where id = '%1$s'",
                "update inversiones.corrida_trabajo set estado = 'EN_CURSO', aprobada_por = pedida_por where id = '%1$s'",
                "update inversiones.corrida_trabajo set estado = 'OK', terminada_en = now() where id = '%1$s'",
                "update inversiones.corrida_trabajo set pedida_por = '%2$s' where id = '%1$s'",
                "update inversiones.corrida_trabajo set pedida_por = null where id = '%1$s'",
                "update inversiones.corrida_trabajo set parametro = '2030-01-01' where id = '%1$s'",
                "insert into inversiones.corrida_trabajo (operacion, clave_idempotencia, hash_solicitud, origen, estado, iniciada_en) values ('DEVENGAR', '%1$s', repeat('a', 64), 'API', 'EN_CURSO', now())"
            })
    @DisplayName("rechaza por R-INV-11 tambien directo en la base, con el rol del servicio")
    void laBaseTampoco(String sql) {
        var corrida = pedida();

        assertThatThrownBy(() -> tx.en(() -> datos.conContexto(otra, d -> {
                    return d.execute(sql.formatted(corrida.id(), otra.usuarioId()));
                })))
                .hasStackTraceContaining("R-INV-11");

        assertThat(deLaCorrida(corrida.clave(), "estado")).isEqualTo("PEDIDA");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "update inversiones.corrida_trabajo set estado = 'EN_CURSO', aprobada_por = '%2$s' where id = '%1$s'",
                "update inversiones.corrida_trabajo set estado = 'RECHAZADA', rechazada_por = '%2$s', motivo_rechazo = 'no', terminada_en = now() where id = '%1$s'",
                "insert into inversiones.corrida_trabajo (operacion, clave_idempotencia, hash_solicitud, origen, estado, iniciada_en, pedida_por) values ('DEVENGAR', '%1$s', repeat('a', 64), 'API', 'PEDIDA', now(), '%2$s')"
            })
    @DisplayName("rechaza por R-INV-11 firmar a nombre de otra persona, directo en la base")
    void firmaAjena(String sql) {
        var corrida = pedida();
        UUID tercero = persona();

        assertThatThrownBy(() -> tx.en(() -> datos.conContexto(otra, d -> {
                    return d.execute(sql.formatted(corrida.id(), tercero));
                })))
                .hasStackTraceContaining("la firma la pone quien tiene la sesión");

        assertThat(deLaCorrida(corrida.clave(), "estado")).isEqualTo("PEDIDA");
    }

    private List<UUID> pendientes() {
        return aMano.pendientes(null, null, 100, otra).stream()
                .map(p -> p.corrida().id())
                .toList();
    }

    @Test
    @DisplayName(
            "Dado un devengo pedido a mano · Cuando otra persona lo rechaza con su motivo · Entonces no corre, deja de esperar y no se puede aprobar")
    void rechazada() {
        var corrida = pedida();
        assertThat(aMano.pendientes(null, null, 100, otra))
                .filteredOn(p -> p.corrida().id().equals(corrida.id()))
                .singleElement()
                .satisfies(p -> {
                    assertThat(p.alcance()).isPositive();
                    assertThat(p.motivo()).isEqualTo(MOTIVO);
                });
        assertThat(aMano.rechazar(corrida.id(), "No corresponde ese día", otra).estado())
                .isEqualTo("RECHAZADA");
        assertThat(aMano.rechazar(corrida.id(), "No corresponde ese día", otra).estado())
                .isEqualTo("RECHAZADA");

        assertThat(pendientes()).doesNotContain(corrida.id());
        assertThatThrownBy(() -> aMano.aprobar(corrida.id(), otra))
                .satisfies(e -> assertThat(codigoDe(e)).isEqualTo("AP-CU123-06"));
        assertThat(devengos()).isZero();
        assertThat(deLaCorrida(corrida.clave(), "motivo_rechazo")).isEqualTo("No corresponde ese día");
    }

    @Test
    @DisplayName(
            "Dado un devengo pedido a mano · Cuando quien lo pidió lo retira con su motivo · Entonces no corre y deja de esperar")
    void retirada() {
        var corrida = pedida();

        assertThat(aMano.rechazar(corrida.id(), "Lo pedí por error", quien).estado())
                .isEqualTo("RECHAZADA");

        assertThat(pendientes()).doesNotContain(corrida.id());
        assertThatThrownBy(() -> aMano.aprobar(corrida.id(), otra))
                .satisfies(e -> assertThat(codigoDe(e)).isEqualTo("AP-CU123-06"));
        assertThat(devengos()).isZero();
    }

    @Test
    @DisplayName("rechaza decir que no a una que ya corrio (AP-CU123-06)")
    void yaCorrio() {
        var corrida = pedida();
        aMano.aprobar(corrida.id(), otra);

        assertThatThrownBy(() -> aMano.rechazar(corrida.id(), "Tarde para decir que no", otra))
                .satisfies(e -> assertThat(codigoDe(e)).isEqualTo("AP-CU123-06"));
        assertThat(deLaCorrida(corrida.clave(), "estado")).isEqualTo("OK");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "update inversiones.corrida_trabajo set estado = 'RECHAZADA', terminada_en = now(), rechazada_por = '%2$s' where id = '%1$s'",
                "update inversiones.corrida_trabajo set rechazada_por = '%2$s', motivo_rechazo = 'x' where id = '%1$s'",
                "update inversiones.corrida_trabajo set motivo = 'otro' where id = '%1$s'"
            })
    @DisplayName("rechaza por R-INV-11 un rechazo mal hecho directo en la base, con el rol del servicio")
    void laBaseCuidaElRechazo(String sql) {
        var corrida = pedida();
        assertThatThrownBy(() -> tx.en(() -> datos.conContexto(otra, d -> {
                    return d.execute(sql.formatted(corrida.id(), otra.usuarioId()));
                })))
                .hasStackTraceContaining("R-INV-11");
        assertThat(deLaCorrida(corrida.clave(), "estado")).isEqualTo("PEDIDA");
    }

    @Test
    @DisplayName("rechaza por R-INV-11 volver a poner en marcha una corrida rechazada")
    void laRechazadaNoVuelve() {
        var corrida = pedida();
        aMano.rechazar(corrida.id(), "No corresponde ese día", otra);
        assertThatThrownBy(() -> tx.en(() -> {
                    dsl.execute(
                            "update inversiones.corrida_trabajo set estado = 'EN_CURSO', terminada_en = null, aprobada_por = ? where id = ?",
                            otra.usuarioId(),
                            corrida.id());
                }))
                .hasStackTraceContaining("R-INV-11");
    }
}
