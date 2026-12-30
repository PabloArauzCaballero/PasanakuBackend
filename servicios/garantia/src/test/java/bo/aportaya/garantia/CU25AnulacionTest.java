package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.SalidaDeclaracion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.garantia.aplicacion.AnulacionDeExpedientes.Impedimento;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDescargo;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaResolucion;
import bo.aportaya.garantia.aplicacion.ConsultarExpediente;
import bo.aportaya.garantia.dominio.AvisoGuardado.Tipo;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import bo.aportaya.plataforma.pruebas.SufijoUnico;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-GAR-32 · anular un expediente pide dos personas y cierra a favor de la persona. Conecta como {@code svc_garantia}. */
class CU25AnulacionTest extends BaseDeAnulacion {

    @Test
    @DisplayName(
            "Dado un expediente anulado a mano entre dos personas · Cuando el sistema vuelve a declarar la cuota · Entonces no lo reabre; cuando lo retoma una persona · Entonces abre otro que apunta al anterior, con su propio plazo")
    void anuladoAManoLoRetomaUnaPersona() {
        Caso c = sinAviso();
        var propuesto = proponer(c, operador());
        confirmar(c, propuesto.propuesta().propuestaId(), operador());
        var sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));

        var solo = declararDeNuevo(c, sistema);
        var persona = declararDeNuevo(c, operador());

        assertThat(solo.esNuevo()).as("el sistema no deshace lo que decidieron dos personas").isFalse();
        assertThat(solo.expedienteId()).isEqualTo(c.expedienteId());
        assertThat(persona.esNuevo()).isTrue();
        assertThat(persona.expedienteId()).isNotEqualTo(c.expedienteId());
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT reemplaza_a_id FROM garantia.registro_incumplimiento WHERE id = ?",
                                persona.expedienteId())
                        .get(0, UUID.class))
                .isEqualTo(c.expedienteId());
        assertThat(declararDeNuevo(c, operador()).expedienteId()).isEqualTo(persona.expedienteId());
    }

    private SalidaDeclaracion declararDeNuevo(Caso c, ContextoSesion quien) {
        var f = dslFixtura.fetchOne(
                "SELECT participante_id, grupo_id, periodo_id, cupo_id, obligacion_id FROM garantia.registro_incumplimiento WHERE id = ?",
                c.expedienteId());
        return transaccion.execute(t -> expedienteSinAvisoCU.declarar(
                new EntradaDeclaracion(
                        "EXP-" + SufijoUnico.nuevo(),
                        c.usuario(),
                        f.get("participante_id", UUID.class),
                        f.get("grupo_id", UUID.class),
                        f.get("periodo_id", UUID.class),
                        f.get("cupo_id", UUID.class),
                        f.get("obligacion_id", UUID.class),
                        "APORTE_IMPAGO",
                        "GRAVE",
                        "AUDITORIA_INTERNA",
                        Dinero.de("300.00", Moneda.BOB),
                        30,
                        false,
                        "LOG_SISTEMA",
                        "Vencido y sin pago",
                        null,
                        null),
                quien));
    }

    @Test
    @DisplayName(
            "Dado un expediente vivo con su persona restringida · Cuando una persona propone anularlo y otra lo confirma · Entonces queda anulado por error, se levanta la restriccion y sale el aviso de atraso desestimado")
    void dosPersonasAnulan() {
        Caso c = sinAviso();
        restriccionDeAntes(c);
        ContextoSesion primera = operador();
        ContextoSesion segunda = operador();
        int antes = eventosDelExpediente(c);

        var propuesto = proponer(c, primera);

        assertThat(propuesto.anulado()).isFalse();
        assertThat(propuesto.propuesta().esMia()).isTrue();
        assertThat(eventosDelExpediente(c)).as("proponer no publica nada").isEqualTo(antes);
        assertThat(anulaciones(c)).isZero();
        assertThat(consultar(c, segunda).propuesta().esMia()).isFalse();
        assertThat(proponer(c, primera).propuesta().propuestaId())
                .as("repetir devuelve la que hay")
                .isEqualTo(propuesto.propuesta().propuestaId());
        rechazaCon(() -> proponer(c, segunda), "AP-CU25-27");

        var anulado = confirmar(c, propuesto.propuesta().propuestaId(), segunda);

        assertThat(anulado.anulado()).isTrue();
        assertThat(anulado.propuesta()).isNull();
        assertThat(anulado.impedimento()).isEqualTo(Impedimento.EXPEDIENTE_TERMINADO);
        assertThat(confirmar(c, propuesto.propuesta().propuestaId(), segunda).anulado())
                .isTrue();
        assertThat(anulaciones(c)).isEqualTo(1);
        assertThat(desestimados(c)).isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.lista_restriccion_interna WHERE usuario_id = ? AND retirado_en IS NULL",
                        c.usuario()))
                .isZero();
        var fila = dslFixtura.fetchOne(
                """
                SELECT motivo, ejecutado_por, es_automatico, motivo_anulacion FROM garantia.historial_estado_incumplimiento
                 WHERE registro_id = ? AND estado_nuevo = 'ANULADO_POR_ERROR'
                """,
                c.expedienteId());
        assertThat(fila.get("motivo", String.class)).isEqualTo(MOTIVO);
        assertThat(fila.get("ejecutado_por", UUID.class)).isEqualTo(segunda.usuarioId());
        assertThat(fila.get("es_automatico", Boolean.class)).isFalse();
        assertThat(fila.get("motivo_anulacion")).isNull();
    }

    @Test
    @DisplayName(
            "Dado un expediente con una anulacion propuesta · Cuando la confirma quien la propuso, o la persona del expediente intenta proponer o decidir · Entonces se rechaza y el expediente no cambia, tampoco escribiendo directo en la base")
    void nadieSolo() {
        Caso c = sinAviso();
        ContextoSesion primera = operador();
        ContextoSesion imputada = ComoElServicio.operador(c.suyo());
        rechazaCon(() -> proponer(c, imputada), "AP-CU25-24");
        UUID propuesta = proponer(c, primera).propuesta().propuestaId();

        rechazaCon(() -> confirmar(c, propuesta, primera), "AP-CU25-25");
        rechazaCon(() -> confirmar(c, propuesta, imputada), "AP-CU25-24");
        rechazaCon(() -> rechazar(c, propuesta, imputada), "AP-CU25-24");
        rechazaCon(() -> confirmar(c, UUID.randomUUID(), operador()), "AP-CU25-26");

        assertThat(consultar(c, imputada).impedimento()).isEqualTo(Impedimento.ES_TU_EXPEDIENTE);
        assertThat(consultar(c, imputada).propuesta()).isNull();
        assertThat(anulaciones(c)).isZero();
        String decidir =
                """
                INSERT INTO garantia.decision_de_anulacion
                    (id, propuesta_de_anulacion_id, decision, propuesta_por, decidida_por, decidida_en)
                VALUES (gen_random_uuid(), ?, 'CONFIRMADA', ?, ?, now())
                """;
        assertThat(rechazaLaBase(decidir, propuesta, primera.usuarioId(), primera.usuarioId()))
                .contains("ck_decision_de_anulacion_dos_personas");
        assertThat(rechazaLaBase(decidir, propuesta, c.usuario(), c.usuario())).contains("R-GAR-32");
        assertThat(rechazaLaBase(decidir, propuesta, primera.usuarioId(), c.usuario()))
                .contains("R-GAR-32");
        assertThat(rechazaLaBase(
                        """
                        INSERT INTO garantia.historial_estado_incumplimiento
                            (id, registro_id, estado_anterior, estado_nuevo, motivo, ejecutado_por, es_automatico, fecha_hora)
                        VALUES (gen_random_uuid(), ?, 'NOTIFICADO', 'ANULADO_POR_ERROR', 'solo', ?, false, now())
                        """,
                        c.expedienteId(),
                        primera.usuarioId()))
                .contains("R-GAR-32");
        assertThat(rechazaLaBase("UPDATE garantia.propuesta_de_anulacion SET motivo = 'otro' WHERE id = ?", propuesta))
                .isNotEmpty();

        assertThat(rechazar(c, propuesta, primera).propuesta()).as("la retira").isNull();
        assertThat(rechazar(c, propuesta, primera).propuesta()).isNull();
        rechazaCon(() -> confirmar(c, propuesta, operador()), "AP-CU25-26");
        assertThat(proponer(c, operador()).propuesta().propuestaId()).isNotEqualTo(propuesta);
        assertThat(anulaciones(c)).isZero();
    }

    @Test
    @DisplayName(
            "Dado un expediente terminado o por el que ya se movio dinero · Cuando se pide anularlo · Entonces se rechaza y no queda ninguna propuesta")
    void terminadoOConDinero() {
        Caso terminado = sinAviso();
        registrar(aviso(terminado, Tipo.DESCARGO_HABILITADO, ahora()));
        transaccion.execute(t -> expedienteSinAvisoCU.presentarDescargo(
                new EntradaDescargo(terminado.expedienteId(), "Pague", "[]"), terminado.suyo()));
        transaccion.execute(t -> expedienteSinAvisoCU.resolverDescargo(
                new EntradaResolucion(terminado.expedienteId(), true, "Asiste razon"), operador()));
        rechazaCon(() -> proponer(terminado, operador()), "AP-CU25-22");

        Caso conDinero = sinAviso();
        ContextoSesion primera = operador();
        UUID propuesta = proponer(conDinero, primera).propuesta().propuestaId();
        dslFixtura.execute(
                """
                INSERT INTO garantia.deuda_participante
                    (id, usuario_id, participante_id, grupo_id, registro_id, acreedor, capital_original,
                     recargos_acumulados, saldo_actual, moneda, estado, fecha_exigibilidad, fecha_prescripcion,
                     dias_vencida)
                SELECT gen_random_uuid(), r.usuario_id, r.participante_id, r.grupo_id, r.id, 'FONDO_GARANTIA', 100, 0,
                       100, 'BOB', 'VIGENTE', current_date, current_date + 365, 0
                  FROM garantia.registro_incumplimiento r WHERE r.id = ?
                """,
                conDinero.expedienteId());

        assertThat(consultar(conDinero, primera).impedimento()).isEqualTo(Impedimento.DINERO_YA_MOVIDO);
        rechazaCon(() -> confirmar(conDinero, propuesta, operador()), "AP-CU25-23");
        assertThat(anulaciones(conDinero)).isZero();
        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.propuesta_de_anulacion WHERE registro_id = ?",
                        terminado.expedienteId()))
                .isZero();
    }

    @Test
    @DisplayName(
            "Dadas dos confirmaciones de la misma anulacion a la vez · Cuando corren en paralelo · Entonces queda una sola anulacion con un solo aviso")
    void confirmacionesALaVez() throws Exception {
        Caso c = sinAviso();
        UUID propuesta = proponer(c, operador()).propuesta().propuestaId();
        ContextoSesion a = operador();
        ContextoSesion b = operador();

        var una = CompletableFuture.supplyAsync(() -> intento(c, propuesta, a));
        var otra = CompletableFuture.supplyAsync(() -> intento(c, propuesta, b));

        assertThat(java.util.List.of(una.get(30, TimeUnit.SECONDS), otra.get(30, TimeUnit.SECONDS)))
                .containsExactlyInAnyOrder("ANULADO", "AP-CU25-26");
        assertThat(anulaciones(c)).isEqualTo(1);
        assertThat(desestimados(c)).isEqualTo(1);
    }

    private String intento(Caso c, UUID propuesta, ContextoSesion quien) {
        try {
            confirmar(c, propuesta, quien);
            return "ANULADO";
        } catch (ErrorDeNegocio e) {
            return e.codigo().valor();
        }
    }

    @Test
    @DisplayName("Dado un expediente que no existe · Cuando se propone anularlo · Entonces responde como inexistente")
    void inexistente() {
        assertThatThrownBy(() -> transaccion.execute(t -> anulacion.proponer(UUID.randomUUID(), MOTIVO, operador())))
                .isInstanceOf(ConsultarExpediente.ExpedienteNoEncontrado.class);
    }
}
