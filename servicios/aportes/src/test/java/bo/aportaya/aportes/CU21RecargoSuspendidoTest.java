package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.AnularRecargosDeLaSuspension;
import bo.aportaya.aportes.aplicacion.RegistrarAccesoParaRecargo;
import bo.aportaya.aportes.dominio.CambioDeAcceso;
import bo.aportaya.aportes.dominio.CambioDeAcceso.Acceso;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-GRP-26 · una cuota que vence con la cuenta suspendida no suma recargo; la cuota vence igual. */
class CU21RecargoSuspendidoTest extends BaseDeAportes {

    private final RegistrarAccesoParaRecargo accesos = new RegistrarAccesoParaRecargo(
            new Datos(dsl),
            Reloj.delSistema(),
            new AnularRecargosDeLaSuspension(
                    new ObligacionRepositorio(),
                    new AuditoriaRepositorio(),
                    new Outbox("aportes"),
                    Reloj.delSistema()));

    private boolean anotar(CambioDeAcceso cambio) {
        return transaccion.execute(t -> accesos.registrar(cambio));
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    /** Una cuota de 500 vencida hace diez dias, con politica de 3 %. */
    private UUID cuotaVencida(UUID usuario) {
        var obligacion = fixtura.obligacion(usuario, "500.00", -10);
        fixtura.politicaDeMora(obligacion.grupoId(), 0, "PORCENTUAL", "3.00", "100.00");
        dslFixtura.execute(
                "UPDATE aportes.obligacion_aporte SET titular_usuario_id = ? WHERE id = ?", usuario, obligacion.id());
        return obligacion.id();
    }

    private CambioDeAcceso cambio(UUID usuario, Acceso acceso, int haceDias) {
        return new CambioDeAcceso(
                UUID.randomUUID(),
                UUID.randomUUID(),
                usuario,
                acceso,
                OffsetDateTime.now(ZoneOffset.UTC).minusDays(haceDias));
    }

    private int recargosDe(UUID obligacion) {
        transaccion.execute(t -> cobroCU.generarRecargos(contextoDe(fixtura.usuario())));
        return contar("SELECT count(*)::int FROM aportes.obligacion_aporte WHERE obligacion_origen_id = ?", obligacion);
    }

    @Test
    @DisplayName(
            "Dada una cuenta suspendida o bloqueada · Cuando corre el recargo · Entonces la cuota vence sin recargo")
    void suspendidaNoSumaRecargo() {
        for (Acceso acceso : new Acceso[] {Acceso.RESTRINGIDO, Acceso.NINGUNO}) {
            UUID usuario = fixtura.usuario();
            UUID obligacion = cuotaVencida(usuario);
            anotar(cambio(usuario, acceso, 20));

            assertThat(recargosDe(obligacion)).as(acceso.name()).isZero();
        }
    }

    @Test
    @DisplayName(
            "Dada una cuenta suspendida antes del vencimiento y devuelta hoy · Cuando corre el recargo · Entonces ningún día de atraso cuenta todavía")
    void vuelveHoy() {
        UUID usuario = fixtura.usuario();
        UUID obligacion = cuotaVencida(usuario);
        anotar(cambio(usuario, Acceso.RESTRINGIDO, 20));
        anotar(cambio(usuario, Acceso.COMPLETO, 0));

        assertThat(recargosDe(obligacion)).isZero();
    }

    @Test
    @DisplayName(
            "Dada una cuenta que volvió hace unos días · Cuando corre el recargo dos veces · Entonces suma solo el atraso posterior, una sola vez")
    void trasVolverSuma() {
        UUID usuario = fixtura.usuario();
        UUID obligacion = cuotaVencida(usuario);
        anotar(cambio(usuario, Acceso.RESTRINGIDO, 20));
        anotar(cambio(usuario, Acceso.COMPLETO, 4));

        assertThat(recargosDe(obligacion)).isEqualTo(1);
        assertThat(recargosDe(obligacion)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un aviso de acceso ya anotado · Cuando llega repetido o llega tarde uno más viejo · Entonces se anota una vez y no pisa al más nuevo")
    void repetidoYDesordenado() {
        UUID usuario = fixtura.usuario();
        UUID obligacion = cuotaVencida(usuario);
        var volvio = cambio(usuario, Acceso.COMPLETO, 8);

        assertThat(anotar(volvio)).isTrue();
        assertThat(anotar(volvio)).isFalse();
        anotar(cambio(usuario, Acceso.RESTRINGIDO, 20));

        assertThat(recargosDe(obligacion)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un recargo ya sumado · Cuando llega tarde el aviso de que la cuenta estaba suspendida, y se repite · Entonces el recargo sin pagar se anula una sola vez y no vuelve mientras siga suspendida")
    void avisoTarde() {
        UUID usuario = fixtura.usuario();
        UUID obligacion = cuotaVencida(usuario);
        assertThat(recargosDe(obligacion)).isEqualTo(1);
        var tarde = cambio(usuario, Acceso.RESTRINGIDO, 20);

        assertThat(anotar(tarde)).isTrue();
        assertThat(anotar(tarde)).isFalse();

        assertThat(recargosDe(obligacion)).isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM aportes.obligacion_aporte
                         WHERE obligacion_origen_id = ? AND estado = 'ANULADO'""",
                        obligacion))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un recargo sumado después de volver · Cuando los avisos de la suspensión y de la vuelta llegan en orden o al revés · Entonces el recargo legítimo se conserva")
    void despuesDeVolverEsLegitimo() {
        for (boolean alReves : new boolean[] {false, true}) {
            UUID usuario = fixtura.usuario();
            UUID obligacion = cuotaVencida(usuario);
            var suspendida = cambio(usuario, Acceso.RESTRINGIDO, 30);
            var volvio = cambio(usuario, Acceso.COMPLETO, 20);
            assertThat(recargosDe(obligacion)).isEqualTo(1);

            anotar(alReves ? volvio : suspendida);
            anotar(alReves ? suspendida : volvio);
            anotar(alReves ? volvio : suspendida);

            assertThat(vivos(obligacion)).as("al reves=" + alReves).isEqualTo(1);
            assertThat(anulados(obligacion)).as("al reves=" + alReves).isZero();
        }
    }

    @Test
    @DisplayName(
            "Dadas dos suspensiones · Cuando llega tarde el aviso de la primera, ya cerrada, y después el de la segunda · Entonces solo la segunda anula el recargo de su tramo")
    void dosSuspensiones() {
        UUID usuario = fixtura.usuario();
        UUID obligacion = cuotaVencida(usuario);
        assertThat(recargosDe(obligacion)).isEqualTo(1);

        anotar(cambio(usuario, Acceso.COMPLETO, 20));
        anotar(cambio(usuario, Acceso.RESTRINGIDO, 30));
        assertThat(anulados(obligacion)).isZero();

        anotar(cambio(usuario, Acceso.RESTRINGIDO, 5));
        assertThat(anulados(obligacion)).isEqualTo(1);
        assertThat(vivos(obligacion)).isZero();
    }

    @Test
    @DisplayName(
            "Dados la suspensión y la vuelta que llegan atrasadas, en ese orden · Cuando se anota la vuelta · Entonces el recargo sumado después de volver se repone")
    void atrasadosEnOrdenReponenLoLegitimo() {
        UUID usuario = fixtura.usuario();
        UUID obligacion = cuotaVencida(usuario);
        assertThat(recargosDe(obligacion)).isEqualTo(1);

        anotar(cambio(usuario, Acceso.RESTRINGIDO, 30));
        assertThat(vivos(obligacion)).isZero();
        anotar(cambio(usuario, Acceso.COMPLETO, 20));

        assertThat(vivos(obligacion)).isEqualTo(1);
        assertThat(anulados(obligacion)).isZero();
        anotar(cambio(usuario, Acceso.NINGUNO, 2));
        assertThat(anulados(obligacion)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un recargo anulado que se repone · Cuando la vuelta llega atrasada y se repite · Entonces sale un solo aviso de reposición")
    void reponerAvisaUnaSolaVez() {
        UUID usuario = fixtura.usuario();
        UUID obligacion = cuotaVencida(usuario);
        recargosDe(obligacion);
        anotar(cambio(usuario, Acceso.RESTRINGIDO, 30));
        var volvio = cambio(usuario, Acceso.COMPLETO, 20);

        anotar(volvio);
        anotar(volvio);
        anotar(cambio(usuario, Acceso.COMPLETO, 19));

        assertThat(repuestos(obligacion)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un recargo anulado cuya cuota ya no lo sostiene o cuyo atraso se desestimó · Cuando llega la vuelta atrasada · Entonces no se repone")
    void sinSostenNoSeRepone() {
        String anulada = "UPDATE aportes.obligacion_aporte SET estado = 'ANULADO' WHERE id = ?";
        String desestimada =
                """
                INSERT INTO aportes.evento_consumido (id_evento, consumidor)
                VALUES (?, 'aportes.recargo-improcedente')""";
        for (String cambioEnLaCuota : new String[] {anulada, desestimada}) {
            UUID usuario = fixtura.usuario();
            UUID obligacion = cuotaVencida(usuario);
            recargosDe(obligacion);
            anotar(cambio(usuario, Acceso.RESTRINGIDO, 30));
            dslFixtura.execute(cambioEnLaCuota, obligacion);

            anotar(cambio(usuario, Acceso.COMPLETO, 20));

            assertThat(vivos(obligacion)).as(cambioEnLaCuota).isZero();
            assertThat(repuestos(obligacion)).isZero();
        }
    }

    @Test
    @DisplayName(
            "Dado un recargo anulado antes de que existiera la reposición · Cuando llega la vuelta atrasada · Entonces queda como estaba")
    void losAnuladosDeAntesNoSeTocan() {
        UUID usuario = fixtura.usuario();
        UUID obligacion = cuotaVencida(usuario);
        recargosDe(obligacion);
        anotar(cambio(usuario, Acceso.RESTRINGIDO, 30));
        dslFixtura.execute(
                "DELETE FROM aportes.evento_consumido WHERE consumidor = 'aportes.recargo-suspension.reponible'");

        anotar(cambio(usuario, Acceso.COMPLETO, 20));

        assertThat(anulados(obligacion)).isEqualTo(1);
        assertThat(repuestos(obligacion)).isZero();
    }

    @Test
    @DisplayName(
            "Dado un recargo repuesto · Cuando otra suspensión lo vuelve a quitar · Entonces sale otro aviso, marcado como posterior a la reposición")
    void anularReponerAnular() {
        UUID usuario = fixtura.usuario();
        UUID obligacion = cuotaVencida(usuario);
        recargosDe(obligacion);
        anotar(cambio(usuario, Acceso.RESTRINGIDO, 30));
        anotar(cambio(usuario, Acceso.COMPLETO, 20));
        var otra = cambio(usuario, Acceso.NINGUNO, 2);

        anotar(otra);
        anotar(otra);

        assertThat(dslFixtura
                        .fetch(
                                """
                                SELECT (e.payload->>'porSuspension') || '/' || (e.payload->>'despuesDeReponer')
                                  FROM aportes.evento_dominio e
                                  JOIN aportes.obligacion_aporte r ON r.id = e.agregado_id
                                 WHERE r.obligacion_origen_id = ? AND e.tipo = 'aportes.recargo_anulado'
                                 ORDER BY 1""",
                                obligacion)
                        .getValues(0, String.class))
                .containsExactly("true/false", "true/true");
    }

    private int repuestos(UUID obligacion) {
        return contar(
                """
                SELECT count(*)::int FROM aportes.evento_dominio e
                  JOIN aportes.obligacion_aporte r ON r.id = e.agregado_id
                 WHERE r.obligacion_origen_id = ? AND e.tipo = 'aportes.recargo_repuesto'""",
                obligacion);
    }

    private int vivos(UUID obligacion) {
        return recargosEn(obligacion, false);
    }

    private int anulados(UUID obligacion) {
        return recargosEn(obligacion, true);
    }

    private int recargosEn(UUID obligacion, boolean anulados) {
        return contar(
                "SELECT count(*)::int FROM aportes.obligacion_aporte WHERE obligacion_origen_id = ? AND (estado = 'ANULADO') = ?",
                obligacion,
                anulados);
    }
}
