package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.dominio.ConteoDeAvisos.Situacion;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Cuando el incidente queda notificado, cuando no y cuando deja de estarlo (R-SEG-21), con lo que impide la base. */
class CierreDelAvisoRepositorioTest extends BaseDeAfectados {

    private static final String NOTIFICAR =
            "UPDATE cumplimiento.incidente_seguridad SET notificado_a_titulares_en = now() WHERE id = ?";
    private static final String MOTIVO = "No responde por ningun medio";

    @Test
    @DisplayName("limite · con otra lista sin confirmar no se cierra ni solo ni a mano; al descartarla, se cierra solo")
    void conUnaListaSinConfirmar() {
        UUID incidente = incidente(true, 1);
        List<UUID> primera = personas(1);
        resolver(incidente, cargar(incidente, primera), true, quienConfirma);
        UUID segunda = cargar(incidente, personas(3));

        constancia(UUID.randomUUID(), incidente, primera.get(0));

        var estado = estado(incidente, quienConfirma);
        assertThat(estado.situacion()).isEqualTo(Situacion.POR_CONFIRMAR);
        assertThat(estado.notificadoEn()).isEmpty();
        assertThat(estado.sePuedePedirElCierre()).isFalse();
        assertThat(eventos(incidente, "seguridad.titulares_notificados")).isZero();
        rechaza("AP-CU55-08", () -> cerrar(incidente));
        rechaza("AP-CU55-08", () -> pedirCierre(incidente, MOTIVO, quienCarga));
        assertThat(rechazaLaBase(NOTIFICAR, incidente)).contains("R-SEG-21");

        resolver(incidente, segunda, false, quienCarga);
        assertThat(situacion(incidente)).isEqualTo(Situacion.AVISADO);
        assertThat(eventos(incidente, "seguridad.titulares_notificados")).isEqualTo(1);
    }

    @Test
    @DisplayName("limite · con un fallido y una lista sin confirmar tampoco se cierra a mano")
    void conFallidosYUnaLista() {
        UUID incidente = incidente(true, 2);
        List<UUID> personas = personas(2);
        resolver(incidente, cargar(incidente, personas), true, quienConfirma);
        constancia(UUID.randomUUID(), incidente, personas.get(0));
        hora = hora.plus(Duration.ofHours(25));
        UUID pedido = pedirCierre(incidente, MOTIVO, quienCarga);
        cargar(incidente, personas(3));

        rechaza("AP-CU55-10", () -> resolverCierre(incidente, pedido, true, quienConfirma));
        assertThat(incidentes.notificadoEn(incidente)).isEmpty();
    }

    @Test
    @DisplayName("limite · ya notificado, confirmar mas afectados lo reabre; al llegarles a ellos se vuelve a cerrar")
    void seReabre() {
        UUID incidente = incidente(true, 3);
        List<UUID> primera = personas(1);
        resolver(incidente, cargar(incidente, primera), true, quienConfirma);
        constancia(UUID.randomUUID(), incidente, primera.get(0));
        resolverCierre(incidente, pedirCierre(incidente, MOTIVO, quienCarga), true, quienConfirma);
        assertThat(incidentes.notificadoEn(incidente)).isPresent();

        List<UUID> nuevos = personas(2);
        UUID lista = cargar(incidente, nuevos);
        assertThat(situacion(incidente)).as("cargada, todavia sin avisar").isEqualTo(Situacion.POR_CONFIRMAR);
        resolver(incidente, lista, true, quienConfirma);

        assertThat(incidentes.notificadoEn(incidente)).as("reabierto").isEmpty();
        assertThat(situacion(incidente)).isEqualTo(Situacion.AVISANDO);
        assertThat(estado(incidente, quienCarga).cierre())
                .as("el de antes ya no vale")
                .isEmpty();
        assertThat(rechazaLaBase(NOTIFICAR, incidente)).contains("R-SEG-21");

        nuevos.forEach(p -> constancia(UUID.randomUUID(), incidente, p));
        assertThat(incidentes.notificadoEn(incidente)).isPresent();
        assertThat(situacion(incidente)).isEqualTo(Situacion.AVISADO);
        assertThat(eventos(incidente, "seguridad.titulares_notificados")).isEqualTo(2);
        assertThat(rechazaLaBase(
                        "UPDATE cumplimiento.incidente_seguridad SET notificado_a_titulares_en = NULL WHERE id = ?",
                        incidente))
                .as("no se reabre sin nadie por avisar")
                .contains("R-SEG-21");
    }

    @Test
    @DisplayName("limite · si los numeros cambian entre el pedido y la confirmacion hay que pedirlo de nuevo")
    void cambianLosNumeros() {
        UUID incidente = incidente(true, 9);
        List<UUID> personas = personas(3);
        resolver(incidente, cargar(incidente, personas), true, quienConfirma);
        constancia(UUID.randomUUID(), incidente, personas.get(0));
        hora = hora.plus(Duration.ofHours(25));
        UUID pedido = pedirCierre(incidente, MOTIVO, quienCarga);
        rechaza("AP-CU55-10", () -> pedirCierre(incidente, MOTIVO, quienConfirma)); // hay uno esperando

        constancia(UUID.randomUUID(), incidente, personas.get(1));
        rechaza("AP-CU55-10", () -> resolverCierre(incidente, pedido, true, quienConfirma));
        resolverCierre(incidente, pedido, false, quienCarga);
        rechaza("AP-CU55-10", () -> resolverCierre(incidente, pedido, true, quienConfirma));

        resolverCierre(incidente, pedirCierre(incidente, MOTIVO, quienCarga), true, quienConfirma);
        assertThat(incidentes.notificadoEn(incidente)).isPresent();
        rechaza("AP-CU55-08", () -> pedirCierre(incidente, MOTIVO, quienCarga)); // ya notificado
    }

    @Test
    @DisplayName("limite · si se completa solo mientras un pedido espera, el pedido queda sin efecto")
    void seCompletaSolo() {
        UUID incidente = incidente(true, 2);
        List<UUID> personas = personas(2);
        resolver(incidente, cargar(incidente, personas), true, quienConfirma);
        constancia(UUID.randomUUID(), incidente, personas.get(0));
        hora = hora.plus(Duration.ofHours(25));
        UUID pedido = pedirCierre(incidente, MOTIVO, quienCarga);

        constancia(UUID.randomUUID(), incidente, personas.get(1));

        assertThat(situacion(incidente)).isEqualTo(Situacion.AVISADO);
        assertThat(texto("SELECT estado FROM cumplimiento.cierre_aviso_incidente WHERE id = ?", pedido))
                .isEqualTo("SIN_EFECTO");
        rechaza("AP-CU55-10", () -> resolverCierre(incidente, pedido, true, quienConfirma));
    }

    @Test
    @DisplayName("invalido · un motivo en blanco o corto, un incidente ajeno o sin nadie avisado")
    void pedidosInvalidos() {
        UUID incidente = incidente(true, 5);
        rechaza("AP-CU55-08", () -> pedirCierre(incidente, MOTIVO, quienCarga));
        List<UUID> personas = personas(1);
        resolver(incidente, cargar(incidente, personas), true, quienConfirma);
        rechaza("AP-CU55-08", () -> pedirCierre(incidente, MOTIVO, quienCarga)); // en camino
        constancia(UUID.randomUUID(), incidente, personas.get(0));
        rechaza("AP-CU55-10", () -> pedirCierre(incidente, "   corto        ", quienCarga));
        UUID pedido = pedirCierre(incidente, MOTIVO, quienCarga);
        rechaza("AP-CU55-10", () -> resolverCierre(incidente(true), pedido, true, quienConfirma));
        rechaza("AP-CU55-03", () -> pedirCierre(incidente(false), MOTIVO, quienCarga));
    }

    @Test
    @DisplayName(
            "R-SEG-21 · la base: ni alta ya avisada, ni sacar a alguien de la cuenta, ni mover la fila, ni reescribir")
    void loQueImpideLaBase() {
        UUID incidente = incidente(true, 1);
        List<UUID> personas = personas(2);
        UUID lista = cargar(incidente, List.of(personas.get(0)));
        String yaAvisado =
                """
                INSERT INTO cumplimiento.titular_afectado
                    (lista_afectados_incidente_id, incidente_seguridad_id, usuario_id, descartado, avisado_en)
                VALUES (?, ?, ?, false, now())""";
        String alta =
                """
                INSERT INTO cumplimiento.titular_afectado
                    (lista_afectados_incidente_id, incidente_seguridad_id, usuario_id, descartado) VALUES (?, ?, ?, false)""";
        assertThat(rechazaLaBase(yaAvisado, lista, incidente, personas.get(1))).contains("R-SEG-21");
        assertThat(rechazaLaBase(alta, lista, incidente(true), personas.get(1)))
                .as("de otro incidente")
                .contains("R-SEG-21");

        resolver(incidente, lista, true, quienConfirma);
        for (String cambio : List.of(
                "UPDATE cumplimiento.titular_afectado SET descartado = true WHERE lista_afectados_incidente_id = ?",
                "UPDATE cumplimiento.titular_afectado SET usuario_id = gen_random_uuid() WHERE lista_afectados_incidente_id = ?",
                "UPDATE cumplimiento.titular_afectado SET incidente_seguridad_id = gen_random_uuid() WHERE lista_afectados_incidente_id = ?",
                "UPDATE cumplimiento.lista_afectados_incidente SET estado = 'DESCARTADA' WHERE id = ?",
                "UPDATE cumplimiento.lista_afectados_incidente SET cantidad = 9 WHERE id = ?")) {
            assertThat(rechazaLaBase(cambio, lista)).as(cambio).contains("R-SEG-21");
        }
        assertThat(rechazaLaBase(alta, lista, incidente, personas.get(1)))
                .as("ya confirmada")
                .contains("R-SEG-21");
    }

    @Test
    @DisplayName(
            "R-SEG-21 · la base: con numeros distintos no se marca notificado sin un cierre confirmado por otra persona")
    void laBaseExigeElCierre() {
        UUID incidente = incidente(true, 500);
        List<UUID> personas = personas(1);
        resolver(incidente, cargar(incidente, personas), true, quienConfirma);
        constancia(UUID.randomUUID(), incidente, personas.get(0));
        assertThat(rechazaLaBase(NOTIFICAR, incidente)).contains("no se marca notificado");

        UUID pedido = pedirCierre(incidente, MOTIVO, quienCarga);
        assertThat(rechazaLaBase(NOTIFICAR, incidente))
                .as("pedido no es confirmado")
                .contains("no se marca notificado");
        assertThat(rechazaLaBase(
                        "UPDATE cumplimiento.cierre_aviso_incidente SET estado = 'CONFIRMADO', resuelto_por = pedido_por, resuelto_en = now() WHERE id = ?",
                        pedido))
                .contains("ck_cierre_aviso_segunda_persona");
        assertThat(rechazaLaBase("UPDATE cumplimiento.cierre_aviso_incidente SET declarados = 1 WHERE id = ?", pedido))
                .contains("R-SEG-21");
    }

    @Test
    @DisplayName(
            "limite · subir la cantidad vale en el momento: puede cerrar solo un incidente, y reabre uno ya notificado")
    void subirLaCantidad() {
        UUID incidente = incidente(true, 1);
        List<UUID> personas = personas(2);
        resolver(incidente, cargar(incidente, personas), true, quienConfirma);
        personas.forEach(p -> constancia(UUID.randomUUID(), incidente, p));
        assertThat(situacion(incidente)).isEqualTo(Situacion.NUMEROS_DISTINTOS);

        estimar(incidente, 2, quienCarga);
        assertThat(incidentes.notificadoEn(incidente)).as("ahora coinciden").isPresent();

        estimar(incidente, 9, quienCarga);
        assertThat(incidentes.notificadoEn(incidente)).as("faltan siete").isEmpty();
        assertThat(situacion(incidente)).isEqualTo(Situacion.NUMEROS_DISTINTOS);
        assertThat(texto(
                        "SELECT valor_anterior ->> 'notificadoEn' FROM comun.bitacora_evento WHERE entidad_id = ? AND valor_nuevo ->> 'aviso' = 'REABIERTO'",
                        incidente))
                .as("la fecha que tenia no se pierde")
                .isNotBlank();
    }

    @Test
    @DisplayName("invalido · la misma cantidad, cero, dos bajas a la vez, o confirmar una baja sobre otra cantidad")
    void estimacionesInvalidas() {
        UUID incidente = incidente(true, 10);
        rechaza("AP-CU55-11", () -> estimar(incidente, 10, quienCarga));
        rechaza("AP-CU55-11", () -> estimar(incidente, 0, quienCarga));
        rechaza("AP-CU55-03", () -> estimar(incidente(false), 5, quienCarga));
        estimar(incidente, 5, quienCarga);
        rechaza("AP-CU55-11", () -> estimar(incidente, 4, quienConfirma));
        UUID pedida = estado(incidente, quienCarga).estimaciones().get(0).id();
        estimar(incidente, 30, quienCarga); // subir no espera a nadie

        rechaza(
                "AP-CU55-11",
                () -> transaccion.executeWithoutResult(e -> estimar.resolver(incidente, pedida, true, quienConfirma)));
        transaccion.executeWithoutResult(e -> estimar.resolver(incidente, pedida, false, quienCarga));
        rechaza(
                "AP-CU55-11",
                () -> transaccion.executeWithoutResult(e -> estimar.resolver(incidente, pedida, false, quienConfirma)));
        assertThat(estado(incidente, quienCarga).conteo().declarados()).isEqualTo(30);
        assertThat(rechazaLaBase(
                        """
                        INSERT INTO cumplimiento.estimacion_afectados_incidente
                            (incidente_seguridad_id, numero, anterior, cantidad, motivo, estado, pedida_por, pedida_en)
                        VALUES (?, 99, 30, 1, 'Bajarla a solas', 'APLICADA', ?, now())""",
                        incidente,
                        quienCarga.usuarioId()))
                .contains("ck_estimacion_afectados_segunda_persona");
        assertThat(rechazaLaBase(
                        "UPDATE cumplimiento.estimacion_afectados_incidente SET cantidad = 1 WHERE incidente_seguridad_id = ?",
                        incidente))
                .contains("R-SEG-21");
        assertThat(rechazaLaBase(
                        """
                        INSERT INTO cumplimiento.estimacion_afectados_incidente
                            (incidente_seguridad_id, numero, anterior, cantidad, motivo, estado, pedida_por, pedida_en,
                             resuelta_por, resuelta_en)
                        VALUES (?, 99, 30, 1, 'Bajarla a nombre de otra', 'APLICADA', ?, now(), ?, now())""",
                        incidente,
                        quienCarga.usuarioId(),
                        quienConfirma.usuarioId()))
                .contains("nace sin resolver");
        assertThat(rechazaLaBase(
                        "UPDATE cumplimiento.incidente_seguridad SET usuarios_afectados = 1 WHERE id = ?", incidente))
                .contains("cambia con una estimación");
    }

    @Test
    @DisplayName("limite · avisar por otro medio solo a quien ya figura «no le llego», y ni asi se cierra solo")
    void otroMedioSoloAlQueNoLeLlego() {
        UUID incidente = incidente(true, 2);
        List<UUID> personas = personas(2);
        resolver(incidente, cargar(incidente, personas), true, quienConfirma);
        rechaza("AP-CU55-09", () -> porOtroMedio(incidente, personas.get(0), hora)); // todavia en camino

        hora = hora.plus(Duration.ofHours(25));
        personas.forEach(p -> porOtroMedio(incidente, p, hora));
        assertThat(situacion(incidente)).isEqualTo(Situacion.AVISADO);
        assertThat(incidentes.notificadoEn(incidente)).isEmpty();
        assertThat(rechazaLaBase(NOTIFICAR, incidente)).contains("R-SEG-21");

        UUID pedido = pedirCierre(incidente, MOTIVO, quienConfirma); // el que llamo puede pedirlo
        assertThat(rechazaLaBase(
                        "UPDATE cumplimiento.cierre_aviso_incidente SET estado = 'CONFIRMADO', resuelto_en = now(), resuelto_por = ? WHERE id = ?",
                        quienConfirma.usuarioId(),
                        pedido))
                .contains("R-SEG-21", "otro medio");
        resolverCierre(incidente, pedido, true, otraPersona);
        assertThat(incidentes.notificadoEn(incidente)).isPresent();
    }
}
