package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.LiberarRetiros;
import bo.aportaya.nucleofinanciero.infraestructura.RetirosPendientesRepositorio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.BanderaDeRetirosDeSocio;
import bo.aportaya.nucleofinanciero.socios.dominio.VinculosDelNegocio.Vinculo;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.List;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Condicion 188 · quien es o fue parte del negocio no firma la liberacion de su retiro. {@code publicidad} es un doble declarado: ella
 * decide que son los doce meses; aca se prueba que se hace con cada respuesta.
 */
class CU149FirmaConVinculoTest extends BaseDeRetiroDeSocio {

    private final ContextoSesion ana = tesorera();
    private final ContextoSesion beto = tesorera();
    private final ContextoSesion carla = tesorera();
    private volatile Vinculo deAna = Vinculo.AJENA;
    private UUID orden;
    private UUID otra;
    private LiberarRetiros liberar;

    @BeforeEach
    void pedidos() {
        cuentaLista();
        orden = retirar("300.00", UUID.randomUUID().toString()).salida().ordenRetiroId();
        otra = retirar("20.00", UUID.randomUUID().toString()).salida().ordenRetiroId();
        liberar = new LiberarRetiros(
                new Datos(dsl),
                transaccion.getTransactionManager(),
                new RetirosPendientesRepositorio(),
                new BanderaDeRetirosDeSocio(true, ""),
                (negocio, persona) -> {
                    assertThat(negocio).isEqualTo(socio);
                    assertThat(TransactionSynchronizationManager.isActualTransactionActive())
                            .as("se pregunta fuera de la transaccion")
                            .isFalse();
                    return persona.equals(ana.usuarioId()) ? deAna : Vinculo.AJENA;
                },
                new Outbox("nucleo_financiero"));
    }

    private static ContextoSesion tesorera() {
        return ContextoSesion.de(
                UUID.randomUUID(), "TESORERIA", new Traza(UUID.randomUUID().toString()));
    }

    private void rechazado(String codigo, ThrowingCallable intento) {
        assertThatThrownBy(intento).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().valor())
                .isEqualTo(codigo));
    }

    private void nadieFirmo() {
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM nucleo_financiero.orden_retiro
                         WHERE cuenta_billetera_id = ? AND (liberacion_propuesta_por IS NOT NULL OR liberada_por IS NOT NULL)
                        """,
                        cuentaDelSocio))
                .isZero();
    }

    @Test
    @DisplayName("rechaza · con parte en el negocio no propone ni autoriza, tampoco en un lote")
    void conParte() {
        deAna = Vinculo.PARTE;
        rechazado("AP-CU11-24", () -> liberar.proponer(List.of(orden, otra), true, ana));
        nadieFirmo();

        liberar.proponer(List.of(orden, otra), true, beto);
        rechazado("AP-CU11-24", () -> liberar.autorizar(List.of(orden, otra), true, ana));
        assertThat(liberar.autorizar(List.of(orden, otra), true, carla)).isEqualTo(2);
    }

    @Test
    @DisplayName(
            "rechaza · sin declarar que no se tiene parte no se firma; declarado, cada firma queda registrada con su persona")
    void declaracion() {
        rechazado("AP-CU11-24", () -> liberar.proponer(List.of(orden), false, beto));
        nadieFirmo();
        liberar.proponer(List.of(orden), true, beto);
        rechazado("AP-CU11-24", () -> liberar.autorizar(List.of(orden), false, carla));
        liberar.autorizar(List.of(orden), true, carla);
        liberar.autorizar(List.of(orden), true, carla);

        assertThat(dslFixtura
                        .fetch(
                                """
                                SELECT payload ->> 'firma', payload ->> 'firmadaPor', payload ->> 'declaraSinParte'
                                  FROM nucleo_financiero.evento_dominio
                                 WHERE tipo = 'nucleo_financiero.liberacion_firmada' AND agregado_id = ? ORDER BY 1 DESC
                                """,
                                orden)
                        .map(f -> f.get(0) + " " + f.get(1) + " " + f.get(2)))
                .containsExactly(
                        "PROPUESTA " + beto.usuarioId() + " true", "LIBERACION " + carla.usuarioId() + " true");
    }

    @Test
    @DisplayName("rechaza · si no se puede saber nadie firma: 503 para reintentar, y la propuesta hecha queda")
    void noSeSabe() {
        liberar.proponer(List.of(orden), true, beto);
        deAna = Vinculo.NO_SE_SABE;
        for (ThrowingCallable intento : List.<ThrowingCallable>of(
                () -> liberar.proponer(List.of(otra), true, ana), () -> liberar.autorizar(List.of(orden), true, ana))) {
            assertThatThrownBy(intento).isInstanceOfSatisfying(ServicioNoDisponible.class, e -> assertThat(
                            e.codigo().valor())
                    .isEqualTo("AP-CU11-26"));
        }
        assertThat(liberar.autorizar(List.of(orden), true, carla)).isOne();
    }

    @Test
    @DisplayName(
            "rechaza · quien propuso se sumo al negocio antes de la segunda firma: su propuesta se retira y otra persona la hace de nuevo")
    void seSumoDespues() {
        liberar.proponer(List.of(orden), true, ana);
        liberar.proponer(List.of(otra), true, beto);
        deAna = Vinculo.PARTE;

        rechazado("AP-CU11-23", () -> liberar.autorizar(List.of(orden, otra), true, carla));
        assertThat(estadoDe(orden)).isEqualTo("AUTORIZADA");
        rechazado("AP-CU11-23", () -> liberar.autorizar(List.of(orden), true, carla));
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM nucleo_financiero.evento_dominio
                         WHERE tipo = 'nucleo_financiero.liberacion_firmada' AND agregado_id = ?
                           AND payload ->> 'firma' = 'RETIRADA_POR_TENER_PARTE' AND payload ->> 'firmadaPor' = ?
                           AND payload ->> 'retiradaAlFirmar' = ? AND payload ->> 'declaraSinParte' = 'false'
                        """,
                        orden,
                        ana.usuarioId().toString(),
                        carla.usuarioId().toString()))
                .as("queda dicho que se retiro, de quien era y quien estaba firmando; no como una declaracion")
                .isOne();
        assertThat(liberar.proponer(List.of(orden, otra), true, beto))
                .as("la de otra sigue propuesta")
                .isOne();
        assertThat(liberar.autorizar(List.of(orden, otra), true, carla)).isEqualTo(2);
    }

    @Test
    @DisplayName(
            "reintento · repetir la autorizacion de una ya liberada no la deshace, aunque quien propuso hoy tenga parte")
    void yaLiberada() {
        liberar.proponer(List.of(orden), true, ana);
        assertThat(liberar.autorizar(List.of(orden), true, beto)).isOne();
        deAna = Vinculo.PARTE;

        assertThat(liberar.autorizar(List.of(orden), true, beto)).isZero();
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.orden_retiro WHERE id = ? AND liberada_por IS NOT NULL",
                        orden))
                .isOne();
    }
}
