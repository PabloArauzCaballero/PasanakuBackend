package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.aplicacion.CU40EvaluarLimites;
import bo.aportaya.cumplimiento.aplicacion.CU40EvaluarLimites.EntradaLimite;
import bo.aportaya.cumplimiento.infraestructura.ConfiguracionDeCircuito;
import bo.aportaya.cumplimiento.infraestructura.ConsumoDeLimitesPorHttp;
import bo.aportaya.cumplimiento.infraestructura.LimiteRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.DependidoDeEnsayo;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * H4.S5.M2 · regla 98.8.4 y lote I: con {@code nucleo-financiero} apagado, CU-40 de cumplimiento FALLA CERRADO —
 * deniega con AP-CU40-04, no autoriza y no deja una evaluacion "permitida" en la bitacora. Se ejercita el caso de uso
 * real contra PostgreSQL real con el ADAPTADOR REAL ({@link ConsumoDeLimitesPorHttp}) apuntando a un servidor HTTP
 * de verdad que se apaga ({@link DependidoDeEnsayo}: el puerto deja de aceptar conexiones). Antes de apagarlo, la
 * misma evaluacion contra el mismo servidor vivo da el veredicto del contrato: lo que cambia es solo el dueno.
 */
class CU40CaidaDelDuenoTest extends BaseDeCumplimiento {

    private UUID cuenta;
    private ContextoSesion ctx;

    @BeforeEach
    void escenario() {
        UUID usuario = fixtura.usuario();
        cuenta = uif.cuentaBilletera(usuario, "BOB");
        ctx = ContextoSesion.de(
                usuario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
        dsl.execute("DELETE FROM catalogo.limite_operativo_billetera WHERE concepto LIKE 'RETIRO%'");
    }

    private CU40EvaluarLimites contra(DependidoDeEnsayo nucleo) {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(300);
        fabrica.setReadTimeout(300);
        var adaptador = new ConsumoDeLimitesPorHttp(
                RestClient.builder().requestFactory(fabrica),
                nucleo.urlBase(),
                new ConfiguracionDeCircuito(10, 50, Duration.ofSeconds(30), 3),
                CredencialDeServicio.fija("token-de-servicio-cumplimiento"));
        return new CU40EvaluarLimites(
                new Datos(dsl),
                new LimiteRepositorio(),
                adaptador,
                new Outbox("cumplimiento"),
                Reloj.delSistema(),
                // El mismo gestor que usan las demas pruebas: el de la fuente detras de `dsl`.
                transaccion.getTransactionManager());
    }

    private int evaluaciones() {
        return dslFixtura
                .fetchOne(
                        """
                        SELECT count(*)::int FROM cumplimiento.evento_dominio
                         WHERE tipo = 'cumplimiento.limites_evaluados' AND agregado_id = ?
                        """,
                        cuenta)
                .get(0, Integer.class);
    }

    @Test
    @DisplayName(
            "Dado nucleo-financiero vivo y luego apagado · Cuando se evalua el mismo retiro · Entonces vivo da el veredicto y apagado deniega con AP-CU40-04 sin rastro de permitido")
    void caidaDelDueno() {
        UUID limite = gobiernoFixtura.limite("RETIRO", "ESTANDAR", "MES", "5000.00", null);
        String respuesta =
                """
                {"cuentaId":"%s","nivelDebidaDiligencia":"ESTANDAR","alCorteDe":"2026-12-03T05:00:00Z",
                 "consumos":[{"limiteId":"%s","ventanaInicio":"2026-12-01T00:00:00Z","ventanaFin":"2027-01-01T00:00:00Z",
                              "montoAcumulado":{"monto":"4200.00","moneda":"BOB"},"cantidadAcumulada":8}]}
                """
                        .formatted(cuenta, limite);
        var entrada = new EntradaLimite(cuenta, "RETIRO", new BigDecimal("500.00"));

        try (var nucleo = new DependidoDeEnsayo().responder(200, respuesta)) {
            var cu40 = contra(nucleo);

            var vivo = cu40.evaluar(entrada, ctx);
            assertThat(vivo.permitido()).isTrue();
            assertThat(vivo.limitesEvaluados().get(0).disponible()).isEqualByComparingTo("800.00");
            assertThat(evaluaciones()).isEqualTo(1);

            nucleo.caer();

            assertThatThrownBy(() -> cu40.evaluar(entrada, ctx))
                    .isInstanceOf(ErrorDeNegocio.class)
                    .satisfies(e ->
                            assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU40-04"))
                    .hasMessageContaining("se deniega");
            // Falla cerrado y sin escribir nada: no hay una segunda evaluacion registrada como permitida.
            assertThat(evaluaciones()).isEqualTo(1);
        }
    }
}
