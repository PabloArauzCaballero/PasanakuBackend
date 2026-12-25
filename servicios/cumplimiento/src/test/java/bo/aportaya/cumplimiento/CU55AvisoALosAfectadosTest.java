package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.aplicacion.AnotarAvisoAlAfectado.Resultado;
import bo.aportaya.cumplimiento.dominio.ConteoDeAvisos.Situacion;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-55 · «notificado» es que a cada afectado le llego (condicion 137, R-SEG-21). */
class CU55AvisoALosAfectadosTest extends BaseDeAfectados {

    @Test
    @DisplayName("Dada una lista de afectados que cargó Seguridad · Cuando la misma persona la quiere confirmar ·"
            + " Entonces se rechaza y nadie recibe un aviso")
    void criterio5() {
        UUID incidente = incidente(true);
        UUID lista = cargar(incidente, personas(2));

        rechaza("AP-CU55-07", () -> resolver(incidente, lista, true, quienCarga));

        assertThat(eventos(incidente, "seguridad.titular_afectado")).isZero();
        assertThat(situacion(incidente)).isEqualTo(Situacion.POR_CONFIRMAR);
        assertThat(estado(incidente, quienCarga).porConfirmar().orElseThrow().laPuedeConfirmar())
                .isFalse();
        assertThat(estado(incidente, quienConfirma).porConfirmar().orElseThrow().laPuedeConfirmar())
                .isTrue();
        // La base tambien lo impide, aunque el servicio se equivoque.
        assertThat(rechazaLaBase(
                        "UPDATE cumplimiento.lista_afectados_incidente SET estado = 'CONFIRMADA', resuelta_por = cargada_por, resuelta_en = now() WHERE id = ?",
                        lista))
                .contains("ck_lista_afectados_segunda_persona");
    }

    @Test
    @DisplayName("Dada una lista confirmada por otra persona · Cuando a cada afectado le queda guardado su aviso ·"
            + " Entonces el incidente queda notificado con ese conteo")
    void criterio6() {
        UUID incidente = incidente(true);
        List<UUID> personas = personas(2);
        resolver(incidente, cargar(incidente, personas), true, quienConfirma);

        assertThat(eventos(incidente, "seguridad.titular_afectado")).isEqualTo(2);
        // Lo que lee la persona es lo que confirmaron las dos: tipos y fecha, nunca un valor.
        assertThat(texto(
                        "SELECT DISTINCT (payload->>'datos') || ' ' || (payload->>'desde') FROM cumplimiento.evento_dominio WHERE agregado_id = ? AND tipo = 'seguridad.titular_afectado'",
                        incidente))
                .isEqualTo("CONTACTO,DOCUMENTO " + ALCANCE.desde().orElseThrow());
        assertThat(situacion(incidente)).isEqualTo(Situacion.AVISANDO);

        assertThat(constancia(UUID.randomUUID(), incidente, personas.get(0))).isEqualTo(Resultado.ANOTADO);
        assertThat(incidentes.notificadoEn(incidente)).isEmpty();
        assertThat(constancia(UUID.randomUUID(), incidente, personas.get(1))).isEqualTo(Resultado.ANOTADO);

        assertThat(incidentes.notificadoEn(incidente)).isPresent();
        assertThat(situacion(incidente)).isEqualTo(Situacion.AVISADO);
        assertThat(eventos(incidente, "seguridad.titulares_notificados")).isEqualTo(1);
        assertThat(texto(
                        "SELECT payload->>'avisados' FROM cumplimiento.evento_dominio WHERE agregado_id = ? AND tipo = 'seguridad.titulares_notificados'",
                        incidente))
                .isEqualTo("2");
    }

    @Test
    @DisplayName("Dado un incidente sin avisos entregados · Cuando alguien lo quiere marcar como notificado ·"
            + " Entonces se rechaza")
    void criterio7() {
        UUID incidente = incidente(true);
        rechaza("AP-CU55-08", () -> cerrar(incidente));
        resolver(incidente, cargar(incidente, personas(1)), true, quienConfirma);
        rechaza("AP-CU55-08", () -> cerrar(incidente));
        hora = hora.plus(Duration.ofHours(25));
        rechaza("AP-CU55-08", () -> cerrar(incidente)); // a nadie le llego
        assertThat(situacion(incidente)).isEqualTo(Situacion.CON_FALLIDOS);

        assertThat(incidentes.notificadoEn(incidente)).isEmpty();
        assertThat(rechazaLaBase(
                        "UPDATE cumplimiento.incidente_seguridad SET notificado_a_titulares_en = now() WHERE id = ?",
                        incidente))
                .contains("R-SEG-21");
    }

    @Test
    @DisplayName("Dado un afectado sin constancia de aviso · Cuando una persona registra que le avisó por otro medio ·"
            + " Entonces queda quién, cuándo y cómo, y se cuenta aparte")
    void criterio8() {
        UUID incidente = incidente(true);
        List<UUID> personas = personas(2);
        resolver(incidente, cargar(incidente, personas), true, quienConfirma);
        constancia(UUID.randomUUID(), incidente, personas.get(0));
        hora = hora.plus(Duration.ofHours(25));

        porOtroMedio(incidente, personas.get(1), hora.minus(Duration.ofHours(1)));

        var estado = estado(incidente, quienCarga);
        assertThat(estado.conteo().avisados()).isEqualTo(1);
        assertThat(estado.conteo().porOtroMedio()).isEqualTo(1);
        assertThat(estado.conteo().sinEntregar()).isZero();
        assertThat(estado.situacion()).isEqualTo(Situacion.AVISADO);
        assertThat(estado.notificadoEn()).as("no cierra solo").isEmpty();
        assertThat(texto(
                        "SELECT b.valor_nuevo ->> 'medio' FROM comun.bitacora_evento b JOIN cumplimiento.titular_afectado t ON t.id = b.entidad_id WHERE t.usuario_id = ? AND b.entidad = 'titular_afectado'",
                        personas.get(1)))
                .isEqualTo("LLAMADA");
        UUID pedido = pedirCierre(incidente, "Se le aviso por telefono", quienCarga);
        rechaza("AP-CU55-07", () -> resolverCierre(incidente, pedido, true, quienConfirma)); // hizo la llamada
        resolverCierre(incidente, pedido, true, otraPersona);
        assertThat(incidentes.notificadoEn(incidente)).isPresent();
        assertThat(texto(
                        "SELECT avisado_a_mano_medio || ' ' || avisado_a_mano_por FROM cumplimiento.titular_afectado WHERE usuario_id = ?",
                        personas.get(1)))
                .isEqualTo("LLAMADA " + quienConfirma.usuarioId());
    }

    @Test
    @DisplayName("Dado un incidente cuyos declarados no son los de las listas · Cuando una persona pide el cierre con"
            + " motivo y otra lo confirma · Entonces queda notificado con los dos números y el motivo en la bitácora")
    void criterio9() {
        UUID incidente = incidente(true, 500);
        List<UUID> personas = personas(1);
        resolver(incidente, cargar(incidente, personas), true, quienConfirma);
        constancia(UUID.randomUUID(), incidente, personas.get(0));
        assertThat(situacion(incidente)).isEqualTo(Situacion.NUMEROS_DISTINTOS);
        assertThat(incidentes.notificadoEn(incidente)).as("no se cierra solo").isEmpty();

        UUID pedido = pedirCierre(incidente, "El alcance real fue de una persona", quienCarga);
        assertThat(incidentes.notificadoEn(incidente)).isEmpty();
        rechaza("AP-CU55-07", () -> resolverCierre(incidente, pedido, true, quienCarga));
        resolverCierre(incidente, pedido, true, quienConfirma);

        var estado = estado(incidente, quienCarga);
        assertThat(estado.notificadoEn()).isPresent();
        assertThat(estado.situacion()).as("la diferencia sigue a la vista").isEqualTo(Situacion.NUMEROS_DISTINTOS);
        assertThat(estado.cierre().orElseThrow().motivo()).isEqualTo("El alcance real fue de una persona");
        assertThat(texto(
                        "SELECT string_agg((valor_nuevo->>'aviso') || ' ' || (valor_nuevo->>'declarados') || '/' || (valor_nuevo->>'afectados') || ' ' || actor_usuario_id, ',' ORDER BY secuencia) FROM comun.bitacora_evento WHERE entidad_id = ? AND valor_nuevo->>'motivo' = 'El alcance real fue de una persona'",
                        incidente))
                .isEqualTo("CIERRE_PEDIDO 500/1 " + quienCarga.usuarioId() + ",CIERRE_CONFIRMADO 500/1 "
                        + quienConfirma.usuarioId());
    }

    @Test
    @DisplayName("Dado un incidente cuya cantidad de afectados cambia · Cuando una persona la quiere bajar ·"
            + " Entonces vale recién cuando otra lo confirma, y la anterior queda registrada")
    void criterio10() {
        UUID incidente = incidente(true, 500);
        estimar(incidente, 20, quienCarga);
        assertThat(estado(incidente, quienCarga).conteo().declarados()).isEqualTo(500);
        rechaza("AP-CU55-07", () -> resolverEstimacion(incidente, true, quienCarga));

        resolverEstimacion(incidente, true, quienConfirma);

        var estado = estado(incidente, quienCarga);
        assertThat(estado.conteo().declarados()).isEqualTo(20);
        assertThat(estado.estimaciones()).singleElement().satisfies(e -> {
            assertThat(e.anterior()).isEqualTo(500);
            assertThat(e.pedidaPor()).isEqualTo(quienCarga.usuarioId());
        });
        assertThat(texto(
                        "SELECT (valor_anterior ->> 'cantidad') || '>' || (valor_anterior ->> 'propuesta') FROM comun.bitacora_evento WHERE entidad_id = ? AND valor_nuevo ->> 'aviso' = 'BAJA_CONFIRMADA'",
                        incidente))
                .isEqualTo("500>20");
        // La primera cantidad no se pisa.
        assertThat(contar("SELECT usuarios_afectados FROM cumplimiento.incidente_seguridad WHERE id = ?", incidente))
                .isEqualTo(500);
    }
}
