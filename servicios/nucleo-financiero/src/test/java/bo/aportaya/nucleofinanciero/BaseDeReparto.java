package bo.aportaya.nucleofinanciero;

import bo.aportaya.nucleofinanciero.aplicacion.CU215RepartirAlCierre;
import bo.aportaya.nucleofinanciero.aplicacion.CU215RepartirAlCierre.GrupoTerminado;
import bo.aportaya.nucleofinanciero.aplicacion.CU215RepartirAlCierre.Retirado;
import bo.aportaya.nucleofinanciero.aplicacion.CU215RepartirAlCierre.TurnoCobrado;
import bo.aportaya.nucleofinanciero.aplicacion.CU24RegistrarAsiento;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarRepartos;
import bo.aportaya.nucleofinanciero.aplicacion.PagarReparto;
import bo.aportaya.nucleofinanciero.dominio.puertos.CuentasLogicas;
import bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentasDeSistemaRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.DestinoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeAsientosRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.RepartoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;

/** El reparto del cierre armado sobre la entrega y el aporte reales. {@code grupos} es un doble de contrato (su aviso). */
abstract class BaseDeReparto extends BaseDeEntregas {

    protected static CU215RepartirAlCierre anotar;
    protected static PagarReparto pagar;
    protected static ConsultarRepartos consultas;

    @BeforeAll
    static void armarReparto() {
        CuentasLogicas logicas = (l, m) -> Optional.ofNullable(MAPEO.get(l + "." + m.name()));
        var repartos = new RepartoRepositorio();
        pagar = new PagarReparto(
                repartos,
                new DestinoRepositorio(),
                new CuentasDeSistemaRepositorio(),
                new CuentaBilleteraRepositorio(),
                libroReal,
                new CU24RegistrarAsiento(
                        new CuentaContableRepositorio(),
                        new AsientoRepositorio(),
                        new Outbox("nucleo_financiero"),
                        Reloj.delSistema()),
                logicas,
                new Outbox("nucleo_financiero"),
                Reloj.delSistema());
        anotar = new CU215RepartirAlCierre(new Datos(dsl), repartos, pagar);
        consultas =
                new ConsultarRepartos(new Datos(dsl), repartos, new LibroDeAsientosRepositorio(), Reloj.delSistema());
    }

    /** Otra persona del mismo grupo, con su cuota y su billetera. */
    protected Aporte companero(Aporte a) {
        return companeroCon(a, "1000.00");
    }

    protected Aporte companeroCon(Aporte a, String saldo) {
        UUID usuario = fixtura.usuario();
        return new Aporte(
                usuario,
                obligaciones.obligacionDeAporte(usuario),
                a.grupo(),
                fixtura.billetera(usuario, "ESTANDAR", new java.math.BigDecimal(saldo)),
                a.billeteraDelGrupo());
    }

    /** Tres personas, cuotas de Bs 100: {@code c} paga una y se va; {@code a} cobro 300 y {@code b} 200. Quedan 200. */
    protected record Ciclo(Aporte a, Aporte b, Aporte c, UUID entregaA, UUID entregaB, UUID solicitud) {}

    protected Ciclo cicloConRetiro() {
        var a = aporte("1000.00");
        var ciclo = new Ciclo(a, companero(a), companero(a), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        for (Aporte p : List.of(ciclo.a(), ciclo.b(), ciclo.c())) {
            procesar(cobrado(p, "100.00"));
        }
        entregar(entrega(ciclo.entregaA(), a.grupo(), "300.00", "0.00"));
        for (int periodo = 2; periodo <= 3; periodo++) {
            procesar(cobrado(ciclo.a(), "100.00"));
            procesar(cobrado(ciclo.b(), "100.00"));
            if (periodo == 2) {
                entregar(entrega(ciclo.entregaB(), a.grupo(), "200.00", "0.00"));
            }
        }
        return ciclo;
    }

    protected GrupoTerminado aviso(Ciclo c, String maximo) {
        return new GrupoTerminado(
                UUID.randomUUID(),
                UUID.randomUUID(),
                c.a().grupo(),
                bs("300.00"),
                List.of(
                        new TurnoCobrado(1, c.entregaA(), c.a().participante(), c.a().usuario()),
                        new TurnoCobrado(2, c.entregaB(), c.b().participante(), c.b().usuario())),
                List.of(new Retirado(
                        c.solicitud(), c.c().participante(), c.c().usuario(), bs(maximo), Optional.empty())),
                List.of());
    }

    /** El mismo aviso con otro identificador de evento. */
    protected static GrupoTerminado conOtroId(GrupoTerminado g) {
        return new GrupoTerminado(
                UUID.randomUUID(),
                g.correlationId(),
                g.grupoId(),
                g.bolsa(),
                g.turnos(),
                g.retirados(),
                g.sinNuevaEntrega());
    }

    protected static Dinero bs(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    protected static CU215RepartirAlCierre.Salida repartir(GrupoTerminado g) {
        return conRolReal(() -> anotar.procesar(g));
    }

    protected static int reintentar(UUID grupo) {
        return conRolReal(
                        () -> anotar.revisar(grupo, new Traza(UUID.randomUUID().toString())))
                .pagados();
    }

    protected static String estadoDe(UUID referencia) {
        return dslFixtura
                .fetchValue(
                        "SELECT estado || coalesce(':' || motivo_espera, '') FROM nucleo_financiero.reparto_del_cierre WHERE referencia_id = ?",
                        referencia)
                .toString();
    }
}
