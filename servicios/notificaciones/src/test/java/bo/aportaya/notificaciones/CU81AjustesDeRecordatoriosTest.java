package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.aplicacion.RecordatoriosDeAportes;
import bo.aportaya.notificaciones.aplicacion.RecordatoriosDeAportes.Resumen;
import bo.aportaya.notificaciones.dominio.puertos.AportesParaAvisos.Obligacion;
import bo.aportaya.notificaciones.dominio.puertos.GruposParaAvisos.Grupo;
import bo.aportaya.notificaciones.dominio.puertos.GruposParaAvisos.Integrante;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.notificaciones.infraestructura.ProgramacionRepositorio;
import bo.aportaya.notificaciones.infraestructura.push.ProveedorDePushSimulado;
import bo.aportaya.plataforma.datos.Datos;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-81 · lo que hace falta antes de encender los recordatorios. Sin transaccion envolvente: cada cuota tiene la suya,
 * como en produccion. Escalera y datos SINTETICOS.
 */
class CU81AjustesDeRecordatoriosTest extends BaseDeAvisosConsultados {

    private static final LocalDate HOY = LocalDate.parse("2026-12-10");

    private record Fila(int desfase, String tipo, String hora, Integer repetirCada, int veces, String condicion) {
        static Fila de(int desfase) {
            return new Fila(desfase, desfase > 0 ? "APORTE_VENCIDO" : "APORTE_POR_VENCER", "09:00", null, 1, "SIEMPRE");
        }
    }

    private void escalon(UUID grupo, Fila f) {
        dslFixtura.execute(
                """
                INSERT INTO notificaciones.programacion_recordatorio
                    (id, grupo_id, evento_id, desfase_dias, hora_envio, repetir_cada, max_repeticiones, condicion, activa)
                VALUES (gen_random_uuid(), ?::uuid,
                        (SELECT id FROM notificaciones.evento_notificable WHERE tipo = ?), ?, ?::time, ?::smallint, ?, ?, true)
                """,
                grupo,
                f.tipo(),
                (short) f.desfase(),
                f.hora(),
                f.repetirCada(),
                (short) f.veces(),
                f.condicion());
    }

    private Obligacion cuota(UUID usuario, LocalDate vence, boolean cancelado) {
        UUID grupo = UUID.randomUUID();
        UUID participante = UUID.randomUUID();
        grupos.grupos.put(
                grupo,
                new Grupo(
                        grupo,
                        "Pasanaku sintetico",
                        2,
                        null,
                        List.of(new Integrante(participante, usuario, null, null)),
                        cancelado));
        var o = new Obligacion(UUID.randomUUID(), grupo, participante, new BigDecimal("500.00"), "BOB", vence);
        aportes.obligaciones.add(o);
        return o;
    }

    private Resumen correr(LocalDateTime ahora) {
        return recordatorios.ejecutar(ahora, sistema());
    }

    private int avisosDe(Obligacion o) {
        return contar(
                """
                SELECT count(*)::int FROM notificaciones.envio_notificacion
                 WHERE canal = 'IN_APP' AND clave_idempotencia LIKE ?
                """,
                "%:" + o.obligacionId() + ":%");
    }

    @Test
    @DisplayName(
            "Dado tres cuotas de hoy, una de un grupo que no contesta, otra cuyo aviso no se puede preparar y otra sana · Cuando corre el trabajo · Entonces la sana recibe su aviso y las otras dos quedan contadas")
    void unDatoMaloNoFrenaALosDemas() {
        escalon(null, Fila.de(0));
        var sinGrupo = cuota(fixtura.usuario(), HOY, false);
        // Un titular que no existe en la base: preparar su aviso falla al escribir.
        var queFalla = cuota(UUID.randomUUID(), HOY, false);
        var sana = cuota(fixtura.usuario(), HOY, false);
        grupos.sinRespuesta.add(sinGrupo.grupoId());

        Resumen r = correr(HOY.atTime(10, 15));

        assertThat(r.conAviso()).isEqualTo(1);
        assertThat(r.conGruposCaido()).isEqualTo(1);
        assertThat(r.fallos()).isEqualTo(1);
        assertThat(r.limpia()).isFalse();
        assertThat(avisosDe(sana)).isEqualTo(1);
        assertThat(avisosDe(queFalla)).isZero();
    }

    @Test
    @DisplayName(
            "Dado una escalera con recordatorios a menos tres y menos un días · Cuando corre el trabajo en cada uno de esos días · Entonces salen los dos avisos")
    void todosLosEscalones() {
        escalon(null, Fila.de(-3));
        escalon(null, Fila.de(-1));
        var o = cuota(fixtura.usuario(), HOY.plusDays(3), false);

        assertThat(correr(HOY.atTime(10, 15)).conAviso()).isEqualTo(1);
        assertThat(correr(HOY.plusDays(2).atTime(10, 15)).conAviso()).isEqualTo(1);

        assertThat(avisosDe(o)).isEqualTo(2);
    }

    @Test
    @DisplayName(
            "Dado una escalera con una repetición, una condición, una hora o un evento que el trabajo no cumple · Cuando corre el trabajo · Entonces no sale ningún aviso y la cuota queda contada como fallo")
    void loQueNoSeRespetaSeRechaza() {
        var base = Fila.de(0);
        var malas = List.of(
                new Fila(0, base.tipo(), "09:00", 1, 1, "SIEMPRE"),
                new Fila(0, base.tipo(), "09:00", null, 3, "SIEMPRE"),
                new Fila(0, base.tipo(), "09:00", null, 1, "SOLO_SI_DEBE"),
                new Fila(0, base.tipo(), "23:00", null, 1, "SIEMPRE"),
                new Fila(0, "APORTE_VENCIDO", "09:00", null, 1, "SIEMPRE"));
        var o = cuota(fixtura.usuario(), HOY, false);
        for (Fila mala : malas) {
            dslFixtura.execute("DELETE FROM notificaciones.programacion_recordatorio");
            escalon(null, mala);

            Resumen r = correr(HOY.atTime(19, 15));

            assertThat(r.fallos()).as(mala.toString()).isEqualTo(1);
            assertThat(r.filasRechazadas()).as(mala.toString()).isEqualTo(1);
            assertThat(r.conAviso()).as(mala.toString()).isZero();
        }
        assertThat(avisosDe(o)).isZero();
    }

    @Test
    @DisplayName(
            "Dado un recordatorio pedido para las once · Cuando el trabajo corre antes y después de esa hora · Entonces sale recién después")
    void respetaLaHora() {
        escalon(null, new Fila(0, "APORTE_POR_VENCER", "11:00", null, 1, "SIEMPRE"));
        var o = cuota(fixtura.usuario(), HOY, false);

        assertThat(correr(HOY.atTime(10, 15)).conAviso()).isZero();
        assertThat(correr(HOY.atTime(11, 15)).conAviso()).isEqualTo(1);
        assertThat(avisosDe(o)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un push simulado y un correo verificado · Cuando vence la cuota y corre el trabajo · Entonces el aviso de vencido sale por correo y no queda como enviado al teléfono")
    void elPushSimuladoNoTapaElCorreo() {
        escalon(null, Fila.de(2));
        UUID usuario = fixtura.usuario();
        fixtura.canalVerificado(usuario, "CORREO", "sintetico@ejemplo.invalid");
        fixtura.canalVerificado(usuario, "PUSH", "token-push-sintetico");
        fixtura.proveedor("AJ_PUSH", "PUSH", 1, BigDecimal.ZERO, 100, true);
        fixtura.proveedor("AJ_CORREO", "CORREO", 1, BigDecimal.ZERO, 100, true);
        var o = cuota(usuario, HOY.minusDays(2), false);
        var conSimulado = new RecordatoriosDeAportes(
                new Datos(dsl),
                new NotificacionRepositorio(),
                new ProgramacionRepositorio(),
                despachoCU,
                aportes,
                grupos,
                transaccion.getTransactionManager(),
                new ProveedorDePushSimulado(),
                "0 15 8-19 * * *");

        conSimulado.ejecutar(HOY.atTime(10, 15), sistema());

        assertThat(canalesExternos(o)).containsExactly("CORREO");
    }

    @Test
    @DisplayName(
            "Dado un grupo cancelado con una cuota abierta · Cuando corre el trabajo · Entonces no sale ningún aviso")
    void grupoCancelado() {
        escalon(null, Fila.de(0));
        var o = cuota(fixtura.usuario(), HOY, true);

        Resumen r = correr(HOY.atTime(10, 15));

        assertThat(r.conAviso()).isZero();
        assertThat(r.limpia()).isTrue();
        assertThat(avisosDe(o)).isZero();
    }

    @Test
    @DisplayName(
            "Dado una fila general que no se puede cumplir · Cuando corre el trabajo un día que no es el suyo · Entonces los demás escalones avisan y la fila queda señalada")
    void laFilaMalaNoApagaLaEscalera() {
        escalon(null, new Fila(0, "APORTE_POR_VENCER", "09:00", null, 3, "SIEMPRE"));
        escalon(null, Fila.de(-1));
        var o = cuota(fixtura.usuario(), HOY.plusDays(1), false);

        Resumen r = correr(HOY.atTime(10, 15));

        assertThat(r.conAviso()).isEqualTo(1);
        assertThat(r.fallos()).isZero();
        assertThat(r.filasRechazadas()).isEqualTo(1);
        assertThat(r.limpia()).isFalse();
        assertThat(avisosDe(o)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado cuotas para las que grupos no da titular · Cuando son una de tres o la mitad · Entonces solo la segunda vuelta deja de contar como buena")
    void muchasSinTitularSeNotan() {
        escalon(null, Fila.de(0));
        cuota(fixtura.usuario(), HOY, false);
        cuota(fixtura.usuario(), HOY, false);
        var primera = cuota(fixtura.usuario(), HOY, false);
        sinTitular(primera);

        assertThat(correr(HOY.atTime(10, 15)).limpia()).isTrue();

        sinTitular(cuota(fixtura.usuario(), HOY, false));
        Resumen r = correr(HOY.atTime(11, 15));

        assertThat(r.sinTitular()).isEqualTo(2);
        assertThat(r.limpia()).isFalse();
    }

    private void sinTitular(Obligacion o) {
        grupos.grupos.put(o.grupoId(), new Grupo(o.grupoId(), "Pasanaku sintetico", 2, null, List.of(), false));
    }

    private List<String> canalesExternos(Obligacion o) {
        return dslFixtura
                .fetch(
                        """
                        SELECT canal FROM notificaciones.envio_notificacion
                         WHERE canal <> 'IN_APP' AND clave_idempotencia LIKE ?
                        """,
                        "%:" + o.obligacionId() + ":%")
                .getValues(0, String.class);
    }
}
