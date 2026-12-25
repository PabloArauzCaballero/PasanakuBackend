package bo.aportaya.cumplimiento.cribados;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.cribados.aplicacion.CU143DecidirCoincidencia;
import bo.aportaya.cumplimiento.cribados.aplicacion.CU143ResolverCribado;
import bo.aportaya.cumplimiento.cribados.dominio.FichaDeCribado;
import bo.aportaya.cumplimiento.cribados.dominio.ParticipacionEnExpediente.Respuesta;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-143 paso 6a · cuatro ojos al decidir una coincidencia y pedir mas datos, contra PostgreSQL real. */
class CU143DecidirCoincidenciaTest extends BaseDeCribados {

    /** Doble declarado de publicidad: contesta siempre lo mismo. */
    private static CU143DecidirCoincidencia con(Respuesta r) {
        return new CU143DecidirCoincidencia(consultar, (socio, usuario) -> r, resolver, pedirDatos, liberar);
    }

    private static Optional<FichaDeCribado> descartar(Respuesta r, UUID cribado, UUID quien) {
        return transaccion.execute(t -> con(r).resolver(
                        cribado, "DESCARTADA", "Homonimo sintetico", "Cedula sintetica revisada", oficial(quien)));
    }

    private static Optional<FichaDeCribado> pedir(Respuesta r, UUID cribado, UUID quien) {
        return transaccion.execute(
                t -> con(r).pedirDatos(cribado, List.of("DOMICILIO"), "Falta comparar el domicilio", oficial(quien)));
    }

    private static int eventos(UUID cribado, String tipo) {
        return dslFixtura.fetchCount(org.jooq
                .impl
                .DSL
                .selectFrom("cumplimiento.evento_dominio")
                .where("agregado_id = ? AND tipo = ?", cribado, tipo));
    }

    @Test
    @DisplayName(
            "rechaza a quien intervino en el expediente (403 AP-CU143-15) y si no se sabe quien intervino (503): nada cambia")
    void cuatroOjos() {
        UUID cribado = coincidencia().cribadoId();
        UUID quien = usuario();
        for (var decide : List.<org.assertj.core.api.ThrowableAssert.ThrowingCallable>of(
                () -> descartar(Respuesta.INTERVINO, cribado, quien),
                () -> pedir(Respuesta.INTERVINO, cribado, quien))) {
            assertThatThrownBy(decide).isInstanceOfSatisfying(CU143DecidirCoincidencia.Intervino.class, e -> assertThat(
                            e.codigo().valor())
                    .isEqualTo("AP-CU143-15"));
        }
        for (var decide : List.<org.assertj.core.api.ThrowableAssert.ThrowingCallable>of(
                () -> descartar(Respuesta.SIN_SABER, cribado, quien),
                () -> pedir(Respuesta.SIN_SABER, cribado, quien))) {
            assertThatThrownBy(decide).isInstanceOf(CU143DecidirCoincidencia.NoSeSupoQuienIntervino.class);
        }
        assertThat(leer(cribado).orElseThrow().resultado()).isEqualTo("COINCIDENCIA_POTENCIAL");
        assertThat(bitacora(cribado, "CAMBIO_ESTADO") + bitacora(cribado, "ACTUALIZACION"))
                .isZero();
    }

    @Test
    @DisplayName(
            "Dado un oficial ajeno al expediente · Cuando descarta · Entonces queda quien, cuando, por que y con que evidencia")
    void ajeno() {
        UUID cribado = coincidencia().cribadoId();
        UUID quien = usuario();
        assertThat(descartar(Respuesta.NO_INTERVINO, cribado, quien)
                        .orElseThrow()
                        .resultado())
                .isEqualTo("DESCARTADA");
        var fila = dslFixtura.fetchOne(
                "SELECT actor_usuario_id, valor_nuevo ->> 'fundamento' AS f, valor_nuevo ->> 'evidencia' AS e FROM comun.bitacora_evento WHERE entidad_id = ? AND accion = 'CAMBIO_ESTADO'",
                cribado);
        assertThat(fila.get(0, UUID.class)).isEqualTo(quien);
        assertThat(fila.get("f", String.class)).isEqualTo("Homonimo sintetico");
        assertThat(fila.get("e", String.class)).isEqualTo("Cedula sintetica revisada");
        assertThat(descartar(Respuesta.NO_INTERVINO, UUID.randomUUID(), quien)).isEmpty();
    }

    @Test
    @DisplayName(
            "Dado que faltan datos · Cuando el oficial los pide · Entonces la coincidencia sigue pendiente y viaja que falta, no por que")
    void masDatos() {
        UUID cribado = coincidencia().cribadoId();
        assertThat(pedir(Respuesta.NO_INTERVINO, cribado, usuario())
                        .orElseThrow()
                        .resultado())
                .isEqualTo("COINCIDENCIA_POTENCIAL");
        assertThat(eventos(cribado, "cumplimiento.cribado_datos_pedidos")).isEqualTo(1);
        assertThat(eventos(cribado, "cumplimiento.cribado_resuelto")).isZero();
        String carga = dslFixtura
                .fetchOne("SELECT payload::text FROM cumplimiento.evento_dominio WHERE agregado_id = ?", cribado)
                .get(0, String.class);
        assertThat(carga).contains("DOMICILIO").doesNotContain("comparar");
    }

    @Test
    @DisplayName(
            "rechaza pedir datos de una coincidencia ya resuelta (409 AP-CU143-10) o de un control limpio (409 AP-CU143-11)")
    void nadaQuePedir() {
        UUID resuelto = coincidencia().cribadoId();
        descartar(Respuesta.NO_INTERVINO, resuelto, usuario());
        UUID limpio = cribarCon(UUID.randomUUID(), UUID.randomUUID(), "Panaderia Sintetica SRL", "1234567")
                .cribadoId();
        for (var caso :
                java.util.Map.of(resuelto, "AP-CU143-10", limpio, "AP-CU143-11").entrySet()) {
            assertThatThrownBy(() -> pedir(Respuesta.NO_INTERVINO, caso.getKey(), usuario()))
                    .isInstanceOfSatisfying(
                            CU143ResolverCribado.Conflicto.class,
                            e -> assertThat(e.codigo().valor()).isEqualTo(caso.getValue()));
        }
    }

    private static Optional<FichaDeCribado> liberar(Respuesta r, UUID cribado, UUID quien) {
        return transaccion.execute(t ->
                con(r).liberar(cribado, "Resolucion judicial sintetica", "Expediente sintetico 1", oficial(quien)));
    }

    @Test
    @DisplayName(
            "Dado una coincidencia confirmada · Cuando un oficial ajeno la libera con motivo · Entonces sigue confirmada, queda el rastro y sale un solo aviso sin el motivo")
    void liberarUnaConfirmada() {
        UUID confirmo = usuario();
        UUID cribado = coincidencia().cribadoId();
        transaccion.execute(t -> con(Respuesta.NO_INTERVINO)
                .resolver(cribado, "CONFIRMADA", "Es la misma persona", "Cedula sintetica", oficial(confirmo)));
        // Quien la confirmo no la libera: ni el servicio ni la base.
        assertThatThrownBy(() -> liberar(Respuesta.NO_INTERVINO, cribado, confirmo))
                .isInstanceOf(CU143DecidirCoincidencia.Intervino.class)
                .hasMessageContaining("Vos confirmaste");
        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE cumplimiento.cribado_contraparte SET liberado_por = resuelto_por, liberado_en = now(), motivo_liberacion = 'Motivo de prueba' WHERE id = ?",
                        cribado))
                .hasMessageContaining("ck_cribado_contraparte_liberado");
        assertThat(leer(cribado).orElseThrow().liberadoEn()).isNull();
        assertThatThrownBy(() -> liberar(Respuesta.INTERVINO, cribado, usuario()))
                .isInstanceOf(CU143DecidirCoincidencia.Intervino.class);
        UUID quien = usuario();
        var libre = liberar(Respuesta.NO_INTERVINO, cribado, quien).orElseThrow();
        assertThat(libre.resultado()).isEqualTo("CONFIRMADA");
        assertThat(libre.liberadoEn()).isNotNull();
        assertThat(liberar(Respuesta.NO_INTERVINO, cribado, quien)).isPresent();
        assertThat(eventos(cribado, "cumplimiento.cribado_liberado")).isEqualTo(1);
        assertThat(bitacora(cribado, "APROBACION")).isEqualTo(1);
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT payload::text FROM cumplimiento.evento_dominio WHERE agregado_id = ? AND tipo = 'cumplimiento.cribado_liberado'",
                                cribado)
                        .get(0, String.class))
                .contains(quien.toString())
                .doesNotContain("judicial");
        assertThatThrownBy(() -> liberar(Respuesta.NO_INTERVINO, cribado, usuario()))
                .isInstanceOfSatisfying(
                        CU143ResolverCribado.Conflicto.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU143-16"));
        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE cumplimiento.cribado_contraparte SET resultado = 'DESCARTADA' WHERE id = ?", cribado))
                .hasMessageContaining("R-UIF-14");
    }

    @Test
    @DisplayName("rechaza liberar una coincidencia sin resolver o descartada (409 AP-CU143-16)")
    void nadaQueLiberar() {
        UUID pendiente = coincidencia().cribadoId();
        UUID descartada = coincidencia().cribadoId();
        descartar(Respuesta.NO_INTERVINO, descartada, usuario());
        for (UUID c : List.of(pendiente, descartada)) {
            assertThatThrownBy(() -> liberar(Respuesta.NO_INTERVINO, c, usuario()))
                    .isInstanceOf(CU143ResolverCribado.Conflicto.class);
        }
        assertThat(liberar(Respuesta.NO_INTERVINO, UUID.randomUUID(), usuario()))
                .isEmpty();
    }

    @Test
    @DisplayName(
            "frena solo una confirmada sin liberar: ni la pendiente, ni la descartada, ni la de otro, ni la ya liberada")
    void frenada() {
        UUID negocio = UUID.randomUUID();
        assertThat(frenada(negocio)).as("sin controles").isFalse();
        var pendiente = cribarCon(UUID.randomUUID(), negocio, "EMPRESA SINTÉTICA RESTRINGIDA S.R.L.", null);
        assertThat(frenada(negocio)).as("sin resolver").isFalse();
        resolverCon(pendiente.cribadoId(), "DESCARTADA", usuario());
        assertThat(frenada(negocio)).as("descartada").isFalse();
        var primera = cribarCon(UUID.randomUUID(), negocio, "EMPRESA SINTÉTICA RESTRINGIDA S.R.L.", null);
        var segunda = cribarCon(UUID.randomUUID(), negocio, "EMPRESA SINTÉTICA RESTRINGIDA S.R.L.", null);
        resolverCon(primera.cribadoId(), "CONFIRMADA", usuario());
        resolverCon(segunda.cribadoId(), "CONFIRMADA", usuario());
        assertThat(frenada(negocio)).isTrue();
        assertThat(frenada(UUID.randomUUID())).as("otro negocio").isFalse();
        liberar(Respuesta.NO_INTERVINO, primera.cribadoId(), usuario());
        assertThat(frenada(negocio)).as("queda la segunda").isTrue();
        liberar(Respuesta.NO_INTERVINO, segunda.cribadoId(), usuario());
        assertThat(frenada(negocio)).isFalse();
    }

    private static boolean frenada(UUID negocio) {
        return Boolean.TRUE.equals(transaccion.execute(t -> consultar.frenada(negocio, publicidad())));
    }
}
