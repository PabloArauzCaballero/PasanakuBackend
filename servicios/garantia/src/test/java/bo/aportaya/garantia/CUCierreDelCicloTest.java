package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.aplicacion.CierreDelCicloDelFondo;
import bo.aportaya.garantia.aplicacion.CierreDelCicloDelFondo.Resultado;
import bo.aportaya.garantia.aplicacion.CoberturaAutomatica;
import bo.aportaya.garantia.aplicacion.CoberturaAutomatica.CuotaImpaga;
import bo.aportaya.garantia.aplicacion.RecuperacionDeLaDeudaConElFondo;
import bo.aportaya.garantia.aplicacion.RepartoDeRecargosSobrantes;
import bo.aportaya.garantia.dominio.puertos.CriterioDeResiduo;
import bo.aportaya.garantia.dominio.puertos.CriterioDeResiduo.Criterio;
import bo.aportaya.garantia.dominio.puertos.SaldoDelFondoEnElMayor;
import bo.aportaya.garantia.infraestructura.CoberturaRepositorio;
import bo.aportaya.garantia.infraestructura.DeudaRepositorio;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * F3.S3.M6 · cierre del ciclo contra PostgreSQL real. El mayor y el criterio del residuo (reputacion/grupos) son DOBLES
 * declarados (regla 65); el desembolso de cada devolucion lo hace {@code entregas}: aca se verifica el evento que lo pide.
 */
class CUCierreDelCicloTest extends BaseDeGarantia {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private record Caso(
            UUID grupo,
            UUID fondo,
            UUID registro,
            UUID participante,
            List<UUID> aportantes,
            UUID usuario,
            UUID periodo,
            UUID obligacion) {}

    private static Dinero bob(String m) {
        return Dinero.de(m, Moneda.BOB);
    }

    /** Tres aportantes de 100.00; el fondo queda con 300.00 menos lo que se cubra. */
    private Caso caso(String cubierto) {
        UUID usuario = fixtura.usuario();
        var e = fixtura.escenario(usuario);
        UUID fondo = fixtura.fondo(e.grupoId(), "300.00");
        UUID b = fixtura.otroParticipante(e.grupoId());
        UUID c = fixtura.otroParticipante(e.grupoId());
        for (UUID p : List.of(e.participanteId(), b, c)) {
            fixtura.aportarAlFondo(fondo, p, "100.00", "300.00");
        }
        var registro = transaccion.execute(t -> expedienteCU.declarar(
                new EntradaDeclaracion(
                        "EXP-" + UUID.randomUUID().toString().substring(0, 8),
                        usuario,
                        e.participanteId(),
                        e.grupoId(),
                        e.periodoId(),
                        e.cupoId(),
                        e.obligacionId(),
                        "APORTE_IMPAGO",
                        "GRAVE",
                        "AUTOMATICO_VENCIMIENTO",
                        bob("500.00"),
                        30,
                        true,
                        "LOG_SISTEMA",
                        "Vencido y sin pago",
                        null,
                        null),
                ComoElServicio.operador(contextoDe(fixtura.usuario()))));
        var caso = new Caso(
                e.grupoId(),
                fondo,
                registro.expedienteId(),
                e.participanteId(),
                List.of(e.participanteId(), b, c),
                usuario,
                e.periodoId(),
                e.obligacionId());
        if (cubierto != null) {
            var cobertura = new CoberturaAutomatica(
                    new Datos(dsl),
                    new FondoRepositorio(),
                    new CoberturaRepositorio(),
                    new Outbox("garantia"),
                    Reloj.delSistema(),
                    30,
                    5);
            transaccion.execute(t -> cobertura.cubrir(new CuotaImpaga(
                    caso.grupo(),
                    caso.registro(),
                    caso.obligacion(),
                    caso.periodo(),
                    caso.participante(),
                    caso.usuario(),
                    bob(cubierto),
                    Reloj.delSistema().hoy().minusDays(1),
                    UUID.randomUUID())));
        }
        return caso;
    }

    private BigDecimal saldoDelFondo(Caso c) {
        return (BigDecimal) dslFixtura
                .fetchOne("SELECT saldo_disponible FROM garantia.fondo_garantia WHERE id = ?", c.fondo())
                .get(0);
    }

    private CierreDelCicloDelFondo servicio(Caso c, SaldoDelFondoEnElMayor mayor, CriterioDeResiduo criterio) {
        return new CierreDelCicloDelFondo(
                new Datos(dsl),
                transaccion,
                new FondoRepositorio(),
                new DeudaRepositorio(),
                mayor,
                criterio,
                new Outbox("garantia"),
                Reloj.delSistema(),
                new RepartoDeRecargosSobrantes(false, (g, m) -> Optional.empty()));
    }

    /** DOBLE del mayor: devuelve lo que se le configura. */
    private static SaldoDelFondoEnElMayor mayor(String saldo) {
        return (g, m) -> Optional.of(Dinero.de(saldo, m));
    }

    /** DOBLE del criterio: el primero de la lista es el de mayor nivel; el orden de sorteo es el de la lista. */
    private static CriterioDeResiduo criterio() {
        return (g, ps) -> {
            Map<UUID, Criterio> m = new HashMap<>();
            int i = 0;
            for (UUID p : ps) {
                m.put(p, new Criterio(10 - i, i));
                i++;
            }
            return Optional.of(m);
        };
    }

    @Test
    @DisplayName(
            "Dado un fondo con recargos sobrantes y el reparto encendido · Cuando se cierra el ciclo sin las firmas y despues con ellas · Entonces primero queda esperando sin tocar el fondo y despues cuadra y cada uno recibe su parte")
    void cierreConRecargos() {
        var c = caso(null);
        dslFixtura.execute("UPDATE garantia.fondo_garantia SET saldo_disponible = 330 WHERE id = ?", c.fondo());
        dslFixtura.execute(
                """
                INSERT INTO garantia.movimiento_fondo
                    (id, fondo_id, tipo, monto, saldo_resultante, referencia_tipo, referencia_id,
                     descripcion, fecha, clave_idempotencia)
                VALUES (gen_random_uuid(), ?, 'RECARGO_MORA', 30, 330, 'TRANSACCION_BILLETERA', gen_random_uuid(),
                        'Sintetico', now(), 'fixtura-' || gen_random_uuid())
                """,
                c.fondo());
        var recargos = new RepartoDeRecargosSobrantes(
                true, (g, m) -> Optional.of(Map.of(c.aportantes().get(0), new BigDecimal("100.00"))));
        var servicio = new CierreDelCicloDelFondo(
                new Datos(dsl),
                transaccion,
                new FondoRepositorio(),
                new DeudaRepositorio(),
                mayor("330.00"),
                criterio(),
                new Outbox("garantia"),
                Reloj.delSistema(),
                recargos);

        var espera = servicio.cerrar(c.grupo(), Moneda.BOB, true, UUID.randomUUID());
        assertThat(espera.resultado()).isEqualTo(Resultado.ESPERA_FIRMAS);
        assertThat(saldoDelFondo(c)).isEqualByComparingTo("330.00");

        dslFixtura.execute(
                """
                UPDATE garantia.reparto_de_recargos
                   SET preparado_por = ?, preparado_en = now(), autorizado_por = ?, autorizado_en = now()
                 WHERE fondo_id = ?""",
                fixtura.usuario(),
                fixtura.usuario(),
                c.fondo());
        var salida = servicio.cerrar(c.grupo(), Moneda.BOB, true, UUID.randomUUID());

        assertThat(salida.resultado()).isEqualTo(Resultado.CERRADO);
        assertThat(saldoDelFondo(c)).isEqualByComparingTo("0.00");
        assertThat((BigDecimal) dslFixtura
                        .fetchOne(
                                "SELECT sum(monto_a_devolver) FROM garantia.devolucion_fondo WHERE fondo_id = ?",
                                c.fondo())
                        .get(0))
                .isEqualByComparingTo("330.00");
    }

    @Test
    @DisplayName(
            "correcto + residuo · tres aportes de 100.00, el fondo cubrio 100.00 y no los recupero: el incobrable 100.00 se reparte 33.34/33.33/33.33, el fondo queda en cero, cuadra y cada devolucion sale como solicitud de desembolso con clave estable")
    void cierreConIncobrable() {
        var c = caso("100.00");
        assertThat(saldoDelFondo(c)).isEqualByComparingTo("200.00");

        var salida = servicio(c, mayor("200.00"), criterio()).cerrar(c.grupo(), Moneda.BOB, true, UUID.randomUUID());

        assertThat(salida.resultado()).isEqualTo(Resultado.CERRADO);
        // Cuadre: lo devuelto + el incobrable = lo aportado; lo devuelto = el saldo del mayor.
        assertThat(salida.cierre().totalDevuelto()).isEqualTo(bob("200.00"));
        assertThat(salida.cierre().totalDevuelto().mas(salida.cierre().incobrable()))
                .isEqualTo(salida.cierre().totalAportado());
        assertThat(saldoDelFondo(c)).isEqualByComparingTo("0.00");
        assertThat(contar(
                        "SELECT count(*) FROM garantia.fondo_garantia WHERE id = ? AND estado = 'CERRADO' AND total_castigado = 100.00",
                        c.fondo()))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*) FROM garantia.devolucion_fondo WHERE fondo_id = ? AND monto_consumido = 33.34",
                        c.fondo()))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*) FROM garantia.devolucion_fondo WHERE fondo_id = ? AND monto_consumido = 33.33",
                        c.fondo()))
                .isEqualTo(2);
        assertThat(contar(
                        "SELECT count(*) FROM garantia.evento_dominio WHERE tipo = 'garantia.devolucion_calculada' AND payload->>'fondoId' = ?",
                        c.fondo().toString()))
                .isEqualTo(3);
        assertThat(contar(
                        "SELECT count(*) FROM garantia.evento_dominio WHERE tipo = 'garantia.devolucion_calculada' AND payload->>'idempotenciaId' = ?",
                        "DEVOLUCION|" + c.fondo() + "|" + c.aportantes().get(0)))
                .isEqualTo(1);
        // El castigo no borra la deuda: queda CASTIGADA con su saldo.
        assertThat(contar(
                        "SELECT count(*) FROM garantia.deuda_participante WHERE registro_id = ? AND estado = 'CASTIGADA' AND saldo_actual = 100.00",
                        c.registro()))
                .isEqualTo(1);
        String cierre = (String) dslFixtura
                .fetchOne(
                        "SELECT payload::text FROM garantia.evento_dominio WHERE tipo = 'garantia.fondo_cerrado' AND agregado_id = ?",
                        c.fondo())
                .get(0);
        assertThat(cierre).contains("FONDO_DEL_GRUPO", "CUENTA_POR_COBRAR_AL_MOROSO", "CAJA_CUSTODIA_POR_LIQUIDAR");
        // F1.L5 (D24): `asiento` lleva SOLO el castigo (origen AJUSTE, id = el fondo); la devolucion la asienta CU-29.
        assertThat((String) dslFixtura
                        .fetchOne(
                                "SELECT payload->'asiento'->>'origenTipo' || '|' || (payload->'asiento'->>'origenId') || '|' || jsonb_array_length(payload->'asiento'->'partidas') FROM garantia.evento_dominio WHERE tipo = 'garantia.fondo_cerrado' AND agregado_id = ?",
                                c.fondo())
                        .get(0))
                .isEqualTo("AJUSTE|" + c.fondo() + "|2");
        // Reversa del castigo: la deuda sigue viva en los libros del fondo, por lo que el contra-asiento seria D cuenta
        // por cobrar / H fondo.
        // Segundo cierre: idempotente, no escribe nada.
        var otra = servicio(c, mayor("200.00"), criterio()).cerrar(c.grupo(), Moneda.BOB, true, UUID.randomUUID());
        assertThat(otra.resultado()).isEqualTo(Resultado.YA_CERRADO);
        assertThat(contar("SELECT count(*) FROM garantia.devolucion_fondo WHERE fondo_id = ?", c.fondo()))
                .isEqualTo(3);
        assertThat(contar(
                        "SELECT count(*) FROM garantia.evento_dominio WHERE tipo = 'garantia.devolucion_calculada' AND payload->>'fondoId' = ?",
                        c.fondo().toString()))
                .isEqualTo(3);
    }

    @Test
    @DisplayName(
            "limite · sin incobrable (el moroso pago todo) cada uno recupera lo que puso y el fondo queda en cero sin castigo")
    void cierreSinIncobrable() {
        var c = caso("100.00");
        var rec = new RecuperacionDeLaDeudaConElFondo(
                new Datos(dsl),
                new DeudaRepositorio(),
                new FondoRepositorio(),
                new Outbox("garantia"),
                Reloj.delSistema());
        UUID pago = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO aportes.pago (id, obligacion_id, clave_idempotencia, monto, moneda, canal, estado, fecha_hora_pago, referencia_proveedor)
                VALUES (?, ?, ?, 100.00, 'BOB', 'QR_INTEROPERABLE', 'ACREDITADO', now(), ?)
                """,
                pago,
                c.obligacion(),
                "fixtura-" + pago,
                "ref-" + pago);
        transaccion.execute(t -> rec.imputar(c.participante(), pago, bob("100.00"), UUID.randomUUID()));
        assertThat(saldoDelFondo(c)).isEqualByComparingTo("300.00");

        var salida = servicio(c, mayor("300.00"), criterio()).cerrar(c.grupo(), Moneda.BOB, true, UUID.randomUUID());

        assertThat(salida.cierre().incobrable().esCero()).isTrue();
        assertThat(salida.cierre().totalDevuelto()).isEqualTo(bob("300.00"));
        assertThat(saldoDelFondo(c)).isEqualByComparingTo("0.00");
        assertThat(contar(
                        "SELECT count(*) FROM garantia.movimiento_fondo WHERE fondo_id = ? AND tipo = 'CASTIGO_INCOBRABLE'",
                        c.fondo()))
                .isZero();
    }

    @Test
    @DisplayName(
            "invalido · grupo sin terminar, mayor caido, mayor que no cuadra con la caja, criterio caido: no se cierra y no se escribe nada")
    void invalido() {
        var c = caso("100.00");
        UUID cid = UUID.randomUUID();

        assertThatThrownBy(() -> servicio(c, mayor("200.00"), criterio()).cerrar(c.grupo(), Moneda.BOB, false, cid))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("todavia no termino");
        assertThatThrownBy(() ->
                        servicio(c, (g, m) -> Optional.empty(), criterio()).cerrar(c.grupo(), Moneda.BOB, true, cid))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("mayor no pudo");
        assertThatThrownBy(() -> servicio(c, mayor("199.99"), criterio()).cerrar(c.grupo(), Moneda.BOB, true, cid))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("no cuadra");
        assertThatThrownBy(() -> servicio(c, mayor("200.00"), (g, ps) -> Optional.empty())
                        .cerrar(c.grupo(), Moneda.BOB, true, cid))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("residuo");

        assertThat(saldoDelFondo(c)).isEqualByComparingTo("200.00");
        assertThat(contar("SELECT count(*) FROM garantia.devolucion_fondo WHERE fondo_id = ?", c.fondo()))
                .isZero();
        assertThat(contar("SELECT count(*) FROM garantia.fondo_garantia WHERE id = ? AND estado = 'ACTIVO'", c.fondo()))
                .isEqualTo(1);
    }
}
