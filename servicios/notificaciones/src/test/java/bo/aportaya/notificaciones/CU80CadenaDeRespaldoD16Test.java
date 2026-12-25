package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.aplicacion.AvisosConsultados.GrupoIniciado;
import bo.aportaya.notificaciones.aplicacion.AvisosConsultados.Resultado;
import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote.EntradaLote;
import bo.aportaya.notificaciones.dominio.puertos.AportesParaAvisos.Obligacion;
import bo.aportaya.notificaciones.dominio.puertos.GruposParaAvisos.Grupo;
import bo.aportaya.notificaciones.dominio.puertos.GruposParaAvisos.Integrante;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H14 / R12-22 (REV-12 final): los avisos de D-16 ({@code AvisosConsultados}, {@code RecordatoriosDeAportes}) respetan
 * la {@code cadena_respaldo} del catálogo ({@code PUSH>CORREO}, semilla real) como ya lo hace {@code AvisosDelCiclo}:
 * el hecho sale por IN_APP (bandeja, D-15) y por el PRIMER canal externo viable; el siguiente es respaldo y solo sale si
 * el anterior no está disponible o va a la cola muerta. Base de la prueba temporal de la revisora (m4). PostgreSQL real,
 * catálogo real, rol {@code svc_notificaciones}, dueños con dobles. Datos sintéticos.
 */
class CU80CadenaDeRespaldoD16Test extends BaseDeAvisosConsultados {

    private static final LocalDate HOY = LocalDate.parse("2026-12-10");

    @BeforeEach
    void limpiarAdaptador() {
        adaptador.reiniciar();
    }

    private void correoVerificado(UUID u) {
        fixtura.canalVerificado(u, "CORREO", "sintetico-" + u.toString().substring(0, 6) + "@ejemplo.invalid");
    }

    private void pushVerificado(UUID u) {
        fixtura.canalVerificado(
                u, "PUSH", "token-push-sintetico-" + u.toString().substring(0, 6));
    }

    private void proveedoresActivos() {
        fixtura.proveedor("D16_PUSH", "PUSH", 1, BigDecimal.ZERO, 100, true);
        fixtura.proveedor("D16_CORREO", "CORREO", 1, new BigDecimal("0.0200"), 100, true);
    }

    /** Canales con envío (no IN_APP) del usuario, en orden. */
    private List<String> externos(UUID u) {
        return dslFixtura
                .fetch(
                        """
                        SELECT e.canal FROM notificaciones.envio_notificacion e
                          JOIN notificaciones.notificacion n ON n.id = e.notificacion_id
                         WHERE n.usuario_id = ? AND e.canal <> 'IN_APP' ORDER BY e.canal
                        """,
                        u)
                .getValues(0, String.class);
    }

    private int filasDeBandeja(UUID u) {
        return contar("SELECT count(*)::int FROM notificaciones.bandeja_entrada WHERE usuario_id = ?", u);
    }

    /** El canal de la notificación a la que apunta la (única) fila de bandeja. */
    private String canalDeLaBandeja(UUID u) {
        return String.valueOf(dslFixtura.fetchValue(
                """
                SELECT e.canal FROM notificaciones.bandeja_entrada b
                  JOIN notificaciones.envio_notificacion e ON e.notificacion_id = b.notificacion_id
                 WHERE b.usuario_id = ?
                """,
                u));
    }

    private String estadoDe(String clave) {
        return String.valueOf(dslFixtura.fetchValue(
                "SELECT estado FROM notificaciones.notificacion WHERE clave_deduplicacion = ?", clave));
    }

    private UUID grupoDeUno(UUID usuario, UUID participante) {
        UUID g = UUID.randomUUID();
        grupos.grupos.put(
                g,
                new Grupo(
                        g,
                        "Pasanaku sintetico",
                        1,
                        LocalDate.parse("2026-12-10"),
                        List.of(new Integrante(participante, usuario, null, null))));
        return g;
    }

    private Resultado iniciar(UUID evento, UUID grupo, UUID participante) {
        return comoRolReal(
                () -> avisos.alIniciarGrupo(new GrupoIniciado(evento, grupo, 1, List.of(participante)), sistema()));
    }

    @Test
    @DisplayName(
            "Dado un integrante con PUSH y CORREO verificados y proveedores activos · Cuando llega GRUPO_COMPLETO, otra vez el mismo evento y una re-publicación del hecho · Entonces sale UN externo (PUSH, primero de la cadena), el CORREO queda de respaldo en CREADA y hay UNA fila de bandeja, la del IN_APP")
    void grupoCompletoSaleSoloPorElPrimeroDeLaCadena() {
        UUID u = fixtura.usuario();
        UUID p = UUID.randomUUID();
        correoVerificado(u);
        pushVerificado(u);
        proveedoresActivos();
        UUID g = grupoDeUno(u, p);
        UUID evento = UUID.randomUUID();

        assertThat(iniciar(evento, g, p)).isEqualTo(Resultado.AVISADO);
        assertThat(iniciar(evento, g, p)).isEqualTo(Resultado.YA_PROCESADO);
        assertThat(iniciar(UUID.randomUUID(), g, p)).isEqualTo(Resultado.AVISADO);

        assertThat(externos(u)).containsExactly("PUSH");
        String hecho = "GRUPO_COMPLETO:" + g + ":" + u + ":";
        assertThat(estadoDe(hecho + "CORREO")).isEqualTo("CREADA");
        assertThat(filasDeBandeja(u)).isEqualTo(1);
        assertThat(canalDeLaBandeja(u)).isEqualTo("IN_APP");
    }

    /** Por correo sale solo lo obligatorio (PrioridadDelCorreo): estas pruebas miran la cadena, no esa regla. */
    private void obligatorio() {
        dslFixtura.execute(
                "UPDATE notificaciones.evento_notificable SET es_obligatorio = true WHERE tipo = 'GRUPO_COMPLETO'");
    }

    @Test
    @DisplayName(
            "Dado un integrante sin push y con CORREO verificado · Cuando llega GRUPO_COMPLETO, que no es obligatorio · Entonces queda en la app y no gasta un correo")
    void loNoObligatorioNoVaPorCorreo() {
        UUID u = fixtura.usuario();
        UUID p = UUID.randomUUID();
        correoVerificado(u);
        proveedoresActivos();

        assertThat(iniciar(UUID.randomUUID(), grupoDeUno(u, p), p)).isEqualTo(Resultado.AVISADO);

        assertThat(externos(u)).isEmpty();
        assertThat(filasDeBandeja(u)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un integrante SIN push verificado y con CORREO verificado · Cuando llega GRUPO_COMPLETO · Entonces el hecho cae al siguiente de la cadena y sale por CORREO (un solo externo)")
    void sinPushCaeAlCorreo() {
        obligatorio();
        UUID u = fixtura.usuario();
        UUID p = UUID.randomUUID();
        correoVerificado(u);
        proveedoresActivos();

        assertThat(iniciar(UUID.randomUUID(), grupoDeUno(u, p), p)).isEqualTo(Resultado.AVISADO);

        assertThat(externos(u)).containsExactly("CORREO");
        assertThat(filasDeBandeja(u)).isEqualTo(1);
        assertThat(canalDeLaBandeja(u)).isEqualTo("IN_APP");
    }

    @Test
    @DisplayName(
            "Dado un GRUPO_COMPLETO que salió por PUSH con el CORREO de respaldo · Cuando el envío PUSH va a la cola muerta · Entonces sale el CORREO y la bandeja sigue con UNA fila")
    void elPushFallidoCaeAlCorreo() {
        obligatorio();
        UUID u = fixtura.usuario();
        UUID p = UUID.randomUUID();
        correoVerificado(u);
        pushVerificado(u);
        proveedoresActivos();
        UUID g = grupoDeUno(u, p);
        iniciar(UUID.randomUUID(), g, p);
        dslFixtura.execute("UPDATE notificaciones.envio_notificacion SET max_intentos = 1 WHERE canal = 'PUSH'");
        adaptador.proveedoresQueFallan = Set.of("D16_PUSH");
        // GRUPO_COMPLETO es categoria COMERCIAL: su particion de cola_envio (ParticionDeEnvio).
        loteCU.ejecutar(new EntradaLote("COMERCIAL", 10), contextoDe(fixtura.usuario()));

        assertThat(estadoDe("GRUPO_COMPLETO:" + g + ":" + u + ":CORREO")).isIn("EN_COLA", "ENVIADA", "ENTREGADA");
        assertThat(externos(u)).containsExactly("CORREO", "PUSH");
        assertThat(filasDeBandeja(u)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un integrante sin ningún canal externo verificado · Cuando llega GRUPO_COMPLETO · Entonces sale solo por la bandeja (IN_APP) y ningún externo")
    void sinExternosSoloBandeja() {
        UUID u = fixtura.usuario();
        UUID p = UUID.randomUUID();
        proveedoresActivos();

        assertThat(iniciar(UUID.randomUUID(), grupoDeUno(u, p), p)).isEqualTo(Resultado.AVISADO);

        assertThat(externos(u)).isEmpty();
        assertThat(filasDeBandeja(u)).isEqualTo(1);
        assertThat(canalDeLaBandeja(u)).isEqualTo("IN_APP");
    }

    @Test
    @DisplayName(
            "Dado un titular con PUSH y CORREO verificados y una obligación que vence hoy · Cuando el trabajo de recordatorios corre dos veces · Entonces sale UN externo (PUSH) y UNA fila de bandeja, la del IN_APP")
    void recordatorioSaleSoloPorElPrimeroDeLaCadena() {
        dslFixtura.execute(
                """
                INSERT INTO notificaciones.programacion_recordatorio
                    (id, grupo_id, evento_id, desfase_dias, hora_envio, max_repeticiones, condicion, activa)
                VALUES (gen_random_uuid(), NULL,
                        (SELECT id FROM notificaciones.evento_notificable WHERE tipo = 'APORTE_POR_VENCER'),
                        0, TIME '09:00', 1, 'SIEMPRE', true)
                """);
        UUID u = fixtura.usuario();
        UUID p = UUID.randomUUID();
        correoVerificado(u);
        pushVerificado(u);
        proveedoresActivos();
        UUID g = UUID.randomUUID();
        grupos.grupos.put(g, new Grupo(g, "Pasanaku sintetico", 2, null, List.of(new Integrante(p, u, null, null))));
        UUID obligacion = UUID.randomUUID();
        aportes.obligaciones.add(new Obligacion(obligacion, g, p, new BigDecimal("500.00"), "BOB", HOY));

        comoRolReal(() -> recordatorios.ejecutar(HOY, sistema()));
        comoRolReal(() -> recordatorios.ejecutar(HOY, sistema()));

        assertThat(externos(u)).containsExactly("PUSH");
        assertThat(estadoDe("APORTE_POR_VENCER:" + obligacion + ":VENCIMIENTO:CORREO"))
                .isEqualTo("CREADA");
        assertThat(filasDeBandeja(u)).isEqualTo(1);
        assertThat(canalDeLaBandeja(u)).isEqualTo("IN_APP");
    }
}
