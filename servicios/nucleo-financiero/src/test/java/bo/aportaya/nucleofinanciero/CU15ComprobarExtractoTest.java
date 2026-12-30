package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.CU15DescargarExtracto.Formato;
import bo.aportaya.nucleofinanciero.aplicacion.CU15DescargarExtracto.Motivo;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-15 · Quien puede bajar un extracto, y como lo comprueba quien lo recibe. */
class CU15ComprobarExtractoTest extends BaseDeExtracto {

    private static final ContextoSesion PUBLICO = ContextoSesion.deSistema(
            UUID.fromString("00000000-0000-0000-0000-0000000000f6"),
            new Traza(UUID.randomUUID().toString()));

    private static Persona conSaldo() {
        var p = persona();
        entra(p.cuenta(), "123.45", enLaPaz("2026-11-05T10:00:00"));
        return p;
    }

    @Test
    @DisplayName(
            "Dado un extracto descargado · Cuando un tercero comprueba su código sin tener cuenta · Entonces sabe que es auténtico, cuándo se emitió y de qué período · Y no sabe de quién es ni cuánto dice")
    void autentico() {
        var csv = bajar(conSaldo(), "2026-11-01", "2026-11-30", Formato.CSV);

        var visto = descarga.comprobar(
                codigoDe(csv).toLowerCase(java.util.Locale.ROOT).replace("-", " "), PUBLICO);

        assertThat(visto).hasValueSatisfying(c -> {
            assertThat(c.desde()).isEqualTo(LocalDate.parse("2026-11-01"));
            assertThat(c.hasta()).isEqualTo(LocalDate.parse("2026-11-30"));
            assertThat(c.emitidoEn()).isNotNull();
            assertThat(c.toString()).doesNotContain("123.45").doesNotContain(TITULAR);
        });
    }

    @Test
    @DisplayName("rechaza un codigo inventado, incompleto o con otros signos, sin distinguirlos")
    void inventado() {
        for (String codigo : new String[] {"00000-00000-00000-00000", "ABC", "", "' OR 1=1 --", "💸".repeat(20)}) {
            assertThat(descarga.comprobar(codigo, PUBLICO)).as(codigo).isEmpty();
        }
    }

    @Test
    @DisplayName("rechaza bajar el extracto ajeno sin el permiso, igual que el de una cuenta que no existe")
    void ajeno() {
        var dueña = conSaldo();
        var otra = persona();
        for (UUID cuenta : new UUID[] {dueña.cuenta(), UUID.randomUUID()}) {
            assertThatThrownBy(() -> descarga.descargar(
                            pedido(cuenta, "2026-11-01", "2026-11-30", Formato.CSV, Optional.of(Motivo.RECLAMO), false),
                            otra.ctx()))
                    .hasMessage("No hay permiso para emitir el extracto de esa cuenta.");
        }
        assertThat(emisiones(dueña)).isZero();
    }

    @Test
    @DisplayName("rechaza a un operador sin motivo; con motivo lo baja enmascarado y deja rastro de exportacion")
    void operador() {
        var dueña = conSaldo();
        var operador = sesion(fixtura.usuario(), "BACKOFFICE");

        assertThatThrownBy(() -> descarga.descargar(
                        pedido(dueña.cuenta(), "2026-11-01", "2026-11-30", Formato.CSV, Optional.empty(), true),
                        operador))
                .extracting("codigo.valor")
                .isEqualTo("AP-CU15-06");
        assertThat(emisiones(dueña)).isZero();

        var csv = descarga.descargar(
                pedido(dueña.cuenta(), "2026-11-01", "2026-11-30", Formato.CSV, Optional.of(Motivo.RECLAMO), true),
                operador);

        String numero = (String) dueno.fetchValue(
                "SELECT numero_cuenta FROM nucleo_financiero.cuenta_billetera WHERE id = ?", dueña.cuenta());
        assertThat(String.join("\n", renglones(csv)))
                .contains("Cuenta;****" + numero.substring(numero.length() - 4))
                .doesNotContain(numero);
        var rastro = dueno.fetchOne(
                """
                SELECT operacion, justificacion, cantidad_registros, host(ip_origen) AS ip
                  FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ? AND usuario_afectado_id = ?
                """,
                operador.usuarioId(),
                dueña.id());
        assertThat(rastro.get("operacion")).isEqualTo("EXPORTACION");
        assertThat(rastro.get("justificacion", String.class)).endsWith("Motivo: RECLAMO");
        assertThat(rastro.get("cantidad_registros")).isEqualTo(1);
        assertThat(rastro.get("ip")).isEqualTo(IP);
        assertThat(rastro.toString()).doesNotContain("123.45");
        assertThat(emisiones(dueña)).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza emitir sin el nombre del titular: pide intentar mas tarde y no deja constancia ni rastro")
    void sinNombre() {
        var p = conSaldo();
        nombreEnIdentidad = Optional.empty();
        try {
            assertThatThrownBy(() -> bajar(p, "2026-11-01", "2026-11-30", Formato.PDF))
                    .isInstanceOf(ServicioNoDisponible.class)
                    .hasMessageContaining("más tarde")
                    .extracting("codigo.valor")
                    .isEqualTo("AP-CU15-08");
        } finally {
            nombreEnIdentidad = Optional.of(TITULAR);
        }
        assertThat(emisiones(p)).isZero();
        bajar(p, "2026-11-01", "2026-11-30", Formato.PDF);
        assertThat(emisiones(p)).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza emitir si el cierre sellado contradice al libro, y deja el aviso del descuadre")
    void descuadre() {
        var p = conSaldo();
        fixtura.cierreDelDia(p.cuenta(), LocalDate.parse("2026-11-30"), new BigDecimal("999.00"), 1);

        assertThatThrownBy(() -> bajar(p, "2026-11-01", "2026-11-30", Formato.PDF))
                .extracting("codigo.valor")
                .isEqualTo("AP-CU15-02");

        assertThat(emisiones(p)).isZero();
        assertThat(contar(
                        """
                        SELECT count(*) FROM nucleo_financiero.evento_dominio
                         WHERE tipo = 'nucleo_financiero.extracto_descuadrado' AND agregado_id = ?
                        """,
                        p.cuenta()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("cuadre: un cierre corrido tarde, con plata que entro despues de ese dia, no traba el extracto")
    void cierreTardio() {
        var p = conSaldo();
        entra(p.cuenta(), "10.00", enLaPaz("2026-12-01T09:00:00"));
        // El cierre del 30 corrio hoy y guardo el saldo de hoy.
        fixtura.cierreDelDia(p.cuenta(), LocalDate.parse("2026-11-30"), new BigDecimal("133.45"), 2);

        assertThat(renglones(bajar(p, "2026-11-01", "2026-11-30", Formato.CSV))).contains("Saldo final;123,45");
    }

    @Test
    @DisplayName("cuadre: dice que incluye dias sin cerrar mientras falte uno; con todos cerrados, no lo dice")
    void diasSinCerrar() {
        String leyenda = "Cierre;incluye días que Contabilidad todavía no cerró.";
        var p = conSaldo();
        dueno.execute(
                "UPDATE nucleo_financiero.cuenta_billetera SET fecha_apertura = '2026-10-01' WHERE id = ?", p.cuenta());
        fixtura.cierreDelDia(p.cuenta(), LocalDate.parse("2026-11-29"), new BigDecimal("123.45"), 1);
        assertThat(renglones(bajar(p, "2026-11-29", "2026-11-30", Formato.CSV))).contains(leyenda);

        fixtura.cierreDelDia(p.cuenta(), LocalDate.parse("2026-11-30"), new BigDecimal("123.45"), 1);
        assertThat(renglones(bajar(p, "2026-11-29", "2026-11-30", Formato.CSV))).doesNotContain(leyenda);
    }

    @Test
    @DisplayName(
            "cuadre: en una cuenta migrada, el día con movimientos anterior a la apertura también tiene que cerrarse")
    void diaSinCerrarAntesDeLaApertura() {
        String leyenda = "Cierre;incluye días que Contabilidad todavía no cerró.";
        var p = conSaldo();
        dueno.execute(
                "UPDATE nucleo_financiero.cuenta_billetera SET fecha_apertura = '2026-11-06T12:00:00-04:00' WHERE id = ?",
                p.cuenta());
        fixtura.cierreDelDia(p.cuenta(), LocalDate.parse("2026-11-06"), new BigDecimal("123.45"), 0);

        assertThat(renglones(bajar(p, "2026-11-05", "2026-11-06", Formato.CSV))).contains(leyenda);
    }

    @Test
    @DisplayName(
            "fuera de orden: el cierre vio el segundo pago y no el primero, que confirmo despues; no es un descuadre")
    void cierreEnElMedio() {
        var hoy = LocalDate.now(bo.aportaya.plataforma.dominio.Reloj.ZONA);
        var ahora = java.time.OffsetDateTime.now();
        for (String[] caso : new String[][] {{"143.45", "sale"}, {"138.45", "no sale"}}) {
            var p = conSaldo();
            entra(p.cuenta(), "10.00", ahora.minusSeconds(3));
            entra(p.cuenta(), "20.00", ahora.minusSeconds(2));
            fixtura.cierreDelDia(p.cuenta(), hoy, new BigDecimal(caso[0]), 2);
            if (caso[1].equals("sale")) {
                assertThat(renglones(bajar(p, "2026-11-01", hoy.toString(), Formato.CSV)))
                        .contains("Saldo final;153,45");
            } else {
                assertThatThrownBy(() -> bajar(p, "2026-11-01", hoy.toString(), Formato.CSV))
                        .extracting("codigo.valor")
                        .isEqualTo("AP-CU15-02");
            }
        }
    }

    @Test
    @DisplayName("rechaza editar la constancia de un extracto ya entregado")
    void constanciaInmutable() {
        var p = conSaldo();
        bajar(p, "2026-11-01", "2026-11-30", Formato.CSV);
        assertThatThrownBy(() -> dueno.execute(
                        """
                        UPDATE nucleo_financiero.estado_cuenta_billetera SET saldo_final = 1, saldo_inicial = 1
                         WHERE cuenta_billetera_id = ?
                        """,
                        p.cuenta()))
                .hasMessageContaining("append-only");
    }

    private static int emisiones(Persona p) {
        return contar(
                "SELECT count(*) FROM nucleo_financiero.estado_cuenta_billetera WHERE cuenta_billetera_id = ?",
                p.cuenta());
    }
}
