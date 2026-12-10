package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.ConsultarAportadoDelGrupo;
import bo.aportaya.aportes.infraestructura.RecaudoDiarioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-67 (dec8, decision de Pablo 2026-12-10, D24) · lo APORTADO por participante, contra PostgreSQL real y con la
 * identidad {@code SERVICIO_GARANTIA}. «Aportado» = pagos ACREDITADOS de aportes periodicos, SIN recargos, SIN lo cubierto
 * por el fondo, SIN pagos reversados. Datos sinteticos. Correcto (suma por participante y total); limite (grupo sin pagos
 * es lista vacia, un pago reversado por historial no suma, otro grupo no se mezcla); invalido (otra identidad de servicio).
 */
class CU67AportadoDelGrupoTest extends BaseDeAportes {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private static ConsultarAportadoDelGrupo consulta() {
        return new ConsultarAportadoDelGrupo(new Datos(dsl), new RecaudoDiarioRepositorio());
    }

    private static ContextoSesion como(String rol) {
        return ContextoSesion.de(
                UUID.randomUUID(), rol, new Traza(UUID.randomUUID().toString()));
    }

    private void pago(UUID obligacion, String monto, String canal, String estado) {
        UUID pago = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO aportes.pago
                    (id, obligacion_id, monto, moneda, monto_comision_proveedor, monto_neto_acreditado,
                     canal, estado, fecha_hora_pago, fecha_hora_acreditacion, referencia_proveedor,
                     clave_idempotencia)
                VALUES (?, ?, ?, 'BOB', 0, ?, ?, ?, now(), now(), ?, ?)
                """,
                pago,
                obligacion,
                new BigDecimal(monto),
                new BigDecimal(monto),
                canal,
                estado,
                "REF-" + pago,
                "ap-" + pago);
    }

    /** Una obligacion mas del mismo cupo, de otro tipo (recargo, reposicion...). */
    private UUID obligacionDeOtroTipo(UUID base, String tipo) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO aportes.obligacion_aporte
                    (id, grupo_id, periodo_id, cupo_id, participante_id, tipo, monto_esperado, moneda,
                     monto_pagado, monto_recargo, monto_condonado,
                     estado, fecha_vencimiento, fecha_fin_gracia, dias_mora, version)
                SELECT ?, grupo_id, periodo_id, cupo_id, participante_id, ?, 50.00, moneda,
                       0, 0, 0, 'PENDIENTE', fecha_vencimiento, fecha_fin_gracia, 0, 0
                  FROM aportes.obligacion_aporte WHERE id = ?
                """,
                id,
                tipo,
                base);
        return id;
    }

    private java.util.List<ConsultarAportadoDelGrupo.EnUnaMoneda> aportado(UUID grupo) {
        return transaccion.execute(t -> consulta().de(grupo, como("SERVICIO_GARANTIA")));
    }

    @Test
    @DisplayName("correcto: suma los pagos acreditados de cada participante y el total del grupo, en BOB")
    void sumaPorParticipante() {
        var o = fixtura.obligacion(fixtura.usuario(), "1000.00", 5);
        pago(o.id(), "600.00", "QR_INTEROPERABLE", "ACREDITADO");
        pago(o.id(), "400.00", "TRANSFERENCIA_BANCARIA", "ACREDITADO");

        var salida = aportado(o.grupoId());

        assertThat(salida).hasSize(1);
        assertThat(salida.get(0).moneda()).isEqualTo("BOB");
        assertThat(salida.get(0).total()).isEqualByComparingTo("1000.00");
        assertThat(salida.get(0).porParticipante()).hasSize(1);
        assertThat(salida.get(0).porParticipante().get(0).participanteId()).isEqualTo(o.participanteId());
        assertThat(salida.get(0).porParticipante().get(0).aportado()).isEqualByComparingTo("1000.00");
    }

    @Test
    @DisplayName("limite: recargos, reposiciones, aportes al fondo, pagos no acreditados y reversados NO suman (D24)")
    void exclusiones() {
        var o = fixtura.obligacion(fixtura.usuario(), "1000.00", 5);
        pago(o.id(), "1000.00", "QR_INTEROPERABLE", "ACREDITADO");
        // recargo de mora pagado: no es aporte
        pago(obligacionDeOtroTipo(o.id(), "RECARGO_MORA"), "50.00", "QR_INTEROPERABLE", "ACREDITADO");
        // reposicion de cobertura y aporte al fondo: tampoco
        pago(obligacionDeOtroTipo(o.id(), "REPOSICION_COBERTURA"), "70.00", "QR_INTEROPERABLE", "ACREDITADO");
        pago(obligacionDeOtroTipo(o.id(), "APORTE_FONDO_GARANTIA"), "30.00", "QR_INTEROPERABLE", "ACREDITADO");
        // un pago que todavia no se acredito
        pago(o.id(), "300.00", "QR_INTEROPERABLE", "EN_PROCESO");
        // un pago acreditado y despues reversado (el estado vigente sale del historial)
        pago(o.id(), "123.00", "QR_INTEROPERABLE", "ACREDITADO");
        dslFixtura.execute(
                """
                INSERT INTO aportes.historial_estado_pago (id, pago_id, estado_anterior, estado_nuevo, motivo, fecha_hora)
                SELECT gen_random_uuid(), id, 'ACREDITADO', 'REVERSADO', 'reversa de prueba', now()
                  FROM aportes.pago WHERE monto = 123.00 AND obligacion_id = ?
                """,
                o.id());

        var salida = aportado(o.grupoId());

        assertThat(salida).hasSize(1);
        assertThat(salida.get(0).total())
                .as(
                        "solo el aporte periodico acreditado, sin recargo, reposicion, aporte al fondo, reversa ni pendiente")
                .isEqualByComparingTo("1000.00");
    }

    @Test
    @DisplayName("invalido: el canal FONDO_GARANTIA ya no existe (H2.S1.M9): la base rechaza un pago por ese canal")
    void elCanalDelFondoViejoYaNoExiste() {
        var o = fixtura.obligacion(fixtura.usuario(), "1000.00", 5);

        assertThatThrownBy(() -> pago(o.id(), "200.00", "FONDO_GARANTIA", "ACREDITADO"))
                .hasMessageContaining("ck_pago_canal");
    }

    @Test
    @DisplayName("limite: un grupo sin pagos es lista vacia (no error) y las cifras de otro grupo no se mezclan")
    void vacioYOtroGrupo() {
        var propio = fixtura.obligacion(fixtura.usuario(), "100.00", 5);
        var ajeno = fixtura.obligacion(fixtura.usuario(), "100.00", 5);
        pago(ajeno.id(), "100.00", "QR_INTEROPERABLE", "ACREDITADO");

        assertThat(aportado(propio.grupoId())).isEmpty();
        assertThat(aportado(ajeno.grupoId()).get(0).total()).isEqualByComparingTo("100.00");
        assertThat(aportado(UUID.randomUUID())).isEmpty();
    }

    @Test
    @DisplayName("invalido: cualquier identidad que no sea SERVICIO_GARANTIA se rechaza sin leer")
    void otraIdentidad() {
        var o = fixtura.obligacion(fixtura.usuario(), "100.00", 5);
        for (String rol :
                new String[] {"SERVICIO_ENTREGAS", "SERVICIO_TRANSPARENCIA", "PARTICIPANTE", "CONTABILIDAD"}) {
            assertThatThrownBy(() -> transaccion.execute(t -> consulta().de(o.grupoId(), como(rol))))
                    .isInstanceOf(ErrorDeNegocio.class)
                    .hasMessageContaining("SERVICIO_GARANTIA");
        }
    }
}
