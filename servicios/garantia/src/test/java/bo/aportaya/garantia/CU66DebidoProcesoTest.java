package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.aplicacion.CU66ReemplazarParticipante;
import bo.aportaya.garantia.aplicacion.CU66ReemplazarParticipante.EntradaReemplazo;
import bo.aportaya.garantia.aplicacion.InterruptorDeReemplazoYDisolucion;
import bo.aportaya.garantia.infraestructura.BitacoraDeGarantia;
import bo.aportaya.garantia.infraestructura.DeudaRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.garantia.infraestructura.GestionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.Duration;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-66 · debido proceso (regla 91.4, R-GAR-40): nadie sale de un grupo mientras puede defenderse, y proponer, aprobar y
 * ejecutar lo hace gente distinta. Contra PostgreSQL con el rol real del servicio. Datos sinteticos.
 */
class CU66DebidoProcesoTest extends BaseDeGarantia {

    private UUID imputado;
    private FixturaDeGarantia.Escenario escenario;
    private UUID expediente;
    private ContextoSesion organizador;

    @BeforeEach
    void armarCaso() {
        imputado = fixtura.usuario();
        escenario = fixtura.escenario(imputado);
        organizador = contextoDe(fixtura.usuario());
        expediente = transaccion
                .execute(t -> expedienteCU.declarar(
                        new EntradaDeclaracion(
                                "EXP-" + UUID.randomUUID().toString().substring(0, 8),
                                imputado,
                                escenario.participanteId(),
                                escenario.grupoId(),
                                escenario.periodoId(),
                                escenario.cupoId(),
                                escenario.obligacionId(),
                                "APORTE_IMPAGO",
                                "GRAVE",
                                "AUTOMATICO_VENCIMIENTO",
                                Dinero.de("300.00", Moneda.BOB),
                                31,
                                true,
                                "ACTA_ACUERDO",
                                "Constancia sintetica",
                                null,
                                null),
                        ComoElServicio.operador(organizador)))
                .expedienteId();
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    @Test
    @DisplayName("rechaza proponer, aprobar o ejecutar mientras la persona puede defenderse (AP-CU66-07)")
    void sinFirmeza() {
        RELOJ.desplazar(Duration.ZERO);
        rechaza("AP-CU66-07", () -> proponer());
        assertThat(contar("SELECT count(*) FROM garantia.reemplazo_participante WHERE registro_id = ?", expediente))
                .isZero();

        RELOJ.desplazar(PLAZO_DE_DESCARGO.plusDays(1));
        UUID reemplazo = proponer();
        RELOJ.desplazar(Duration.ZERO); // como si el plazo se hubiera reabierto
        rechaza("AP-CU66-07", () -> aprobar(reemplazo, operador()));
        assertThat(estado(reemplazo)).isEqualTo("PROPUESTO");

        RELOJ.desplazar(PLAZO_DE_DESCARGO.plusDays(1));
        aprobar(reemplazo, operador());
        RELOJ.desplazar(Duration.ZERO);
        rechaza("AP-CU66-07", () -> ejecutar(reemplazoCU, reemplazo, operador()));
        assertThat(estado(reemplazo)).isEqualTo("APROBADO");
    }

    @Test
    @DisplayName(
            "rechaza que lo apruebe quien lo propuso o a quien se reemplaza, y que lo ejecute quien ya intervino (AP-CU66-08); queda registrado quién hizo cada paso")
    void personasDistintas() {
        UUID reemplazo = proponer();
        rechaza("AP-CU66-08", () -> aprobar(reemplazo, organizador));
        rechaza("AP-CU66-08", () -> aprobar(reemplazo, contextoDe(imputado)));
        ContextoSesion riesgos = operador();
        assertThat(aprobar(reemplazo, riesgos)).isTrue();
        assertThat(aprobar(reemplazo, operador())).as("ya estaba aprobado").isFalse();
        rechaza("AP-CU66-08", () -> ejecutar(reemplazoCU, reemplazo, organizador));
        rechaza("AP-CU66-08", () -> ejecutar(reemplazoCU, reemplazo, riesgos));
        ContextoSesion tercera = operador();
        ejecutar(reemplazoCU, reemplazo, tercera);
        assertThat(contar(
                        """
                        SELECT count(*) FROM garantia.reemplazo_participante
                         WHERE id = ? AND propuesto_por = ? AND aprobado_por = ? AND ejecutado_por = ? AND aprobado_en IS NOT NULL
                        """,
                        reemplazo,
                        organizador.usuarioId(),
                        riesgos.usuarioId(),
                        tercera.usuarioId()))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(DISTINCT actor_usuario_id) FROM comun.bitacora_evento WHERE entidad_id = ?",
                        reemplazo))
                .isEqualTo(3);
    }

    @Test
    @DisplayName("rechaza por R-GAR-40 en la base, y por no saber quién lo propuso si es de antes de guardarlo")
    void laBaseTambien() {
        UUID reemplazo = proponer();
        assertThat(rechazaLaBase(
                        "UPDATE garantia.reemplazo_participante SET estado = 'APROBADO', aprobado_por = propuesto_por WHERE id = ?",
                        reemplazo))
                .contains("R-GAR-40");
        assertThat(rechazaLaBase(
                        "UPDATE garantia.reemplazo_participante SET estado = 'APROBADO' WHERE id = ?", reemplazo))
                .contains("R-GAR-40");
        assertThat(rechazaLaBase(
                        "UPDATE garantia.reemplazo_participante SET propuesto_por = NULL WHERE id = ?", reemplazo))
                .contains("R-GAR-41");
        // Una fila de antes de guardarlo: se la fabrica sin el disparador, solo en la base de pruebas.
        transaccionDelDueno.execute(t -> {
            dslFixtura.execute("SET LOCAL session_replication_role = replica");
            return dslFixtura.execute(
                    "UPDATE garantia.reemplazo_participante SET propuesto_por = NULL WHERE id = ?", reemplazo);
        });
        rechaza("AP-CU66-08", () -> aprobar(reemplazo, operador()));
        assertThat(estado(reemplazo)).isEqualTo("PROPUESTO");
    }

    @Test
    @DisplayName("rechaza ejecutar con el interruptor apagado (AP-CU66-09): sigue aprobado y no sale ningún aviso")
    void apagado() {
        UUID reemplazo = proponer();
        aprobar(reemplazo, operador());
        var datos = new Datos(dsl);
        var expedientes = new ExpedienteRepositorio();
        var sinPrender = new CU66ReemplazarParticipante(
                datos,
                new GestionRepositorio(),
                new FondoRepositorio(),
                new DeudaRepositorio(),
                expedientes,
                new Outbox("garantia"),
                RELOJ,
                firmeza,
                new BitacoraDeGarantia(),
                new InterruptorDeReemplazoYDisolucion(false));
        rechaza("AP-CU66-09", () -> ejecutar(sinPrender, reemplazo, operador()));
        assertThat(estado(reemplazo)).isEqualTo("APROBADO");
        assertThat(contar(
                        "SELECT count(*) FROM garantia.evento_dominio WHERE tipo = 'garantia.reemplazo_ejecutado' AND agregado_id = ?",
                        reemplazo))
                .isZero();
    }

    private UUID proponer() {
        UUID entrante = fixtura.otroParticipante(escenario.grupoId());
        return transaccion
                .execute(t -> propuestaCU.proponer(
                        new EntradaReemplazo(
                                expediente, escenario.cupoId(), entrante, Dinero.de("0.00", Moneda.BOB), true),
                        organizador))
                .reemplazoId();
    }

    private boolean aprobar(UUID reemplazo, ContextoSesion quien) {
        return Boolean.TRUE.equals(transaccion.execute(t -> reemplazoCU.aprobar(reemplazo, quien)));
    }

    private void ejecutar(CU66ReemplazarParticipante cu, UUID reemplazo, ContextoSesion quien) {
        transaccion.execute(t -> cu.ejecutar(reemplazo, quien));
    }

    private ContextoSesion operador() {
        return ComoElServicio.operador(contextoDe(fixtura.usuario()));
    }

    private static String estado(UUID reemplazo) {
        return dslFixtura
                .fetchOne("SELECT estado FROM garantia.reemplazo_participante WHERE id = ?", reemplazo)
                .get(0, String.class);
    }

    static void rechaza(String codigo, ThrowingCallable accion) {
        assertThatThrownBy(accion).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().valor())
                .isEqualTo(codigo));
    }
}
