package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.aplicacion.CU27RestringirDeudor.EntradaRestriccion;
import bo.aportaya.garantia.aplicacion.ConsultarRestriccion;
import bo.aportaya.garantia.aplicacion.ListarRestriccionesDeCobranza;
import bo.aportaya.garantia.infraestructura.DeudaDeLaPersona;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.GestionRepositorio;
import bo.aportaya.garantia.infraestructura.RestriccionesDeCobranza;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;

/** Lo comun de las pruebas de CU-27 sobre las restricciones de cobranza. */
abstract class BaseDeCobranza extends BaseDeGarantia {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    record Puesta(UUID usuario, UUID restriccionId, ContextoSesion gestor) {}

    Puesta restringido() {
        return restringido(true);
    }

    /** Un expediente firme de una persona, todavia sin restriccion. */
    record Deudor(UUID usuario, UUID expedienteId, ContextoSesion gestor) {}

    /** Con {@code cubierto} en falso no queda fila de deuda: el fondo no pago nada. */
    Puesta restringido(boolean cubierto) {
        Deudor d = deudor(cubierto);
        return new Puesta(d.usuario(), restringir(d.expedienteId(), d.gestor()), d.gestor());
    }

    UUID restringir(UUID expedienteId, ContextoSesion gestor) {
        var salida = transaccion.execute(t -> restriccionCU.restringir(
                new EntradaRestriccion(expedienteId, "LIMITADO", "Deuda sin regularizar", Optional.empty()),
                ComoElServicio.operador(gestor)));
        return salida.restriccionId();
    }

    Deudor deudor(boolean cubierto) {
        UUID usuario = fixtura.usuario();
        var escenario = fixtura.escenario(usuario);
        ContextoSesion gestor = contextoDe(fixtura.usuario());
        UUID fondo = fixtura.fondo(escenario.grupoId(), "50000.00");
        fixtura.aportarAlFondo(fondo, escenario.participanteId(), "50000.00", "50000.00");
        var expediente = transaccion.execute(t -> expedienteCU.declarar(
                new EntradaDeclaracion(
                        "EXP-" + UUID.randomUUID().toString().substring(0, 8),
                        usuario,
                        escenario.participanteId(),
                        escenario.grupoId(),
                        escenario.periodoId(),
                        escenario.cupoId(),
                        escenario.obligacionId(),
                        "APORTE_IMPAGO",
                        "GRAVE",
                        "AUTOMATICO_VENCIMIENTO",
                        Dinero.de("800.00", Moneda.BOB),
                        30,
                        true,
                        "LOG_SISTEMA",
                        "Vencido y sin pago",
                        null,
                        null),
                ComoElServicio.operador(gestor)));
        if (cubierto) {
            fixturaDeDeudor.cubiertoPorElFondo(expediente.expedienteId(), "800.00", gestor.usuarioId(), true);
        }
        return new Deudor(usuario, expediente.expedienteId(), gestor);
    }

    ListarRestriccionesDeCobranza.Pagina listar(ContextoSesion quien) {
        var listado = new ListarRestriccionesDeCobranza(
                new Datos(dsl),
                new RestriccionesDeCobranza(),
                new DeudaDeLaPersona(new ExpedienteRepositorio()),
                RELOJ);
        return transaccion.execute(t -> listado.ejecutar(1, 100, ComoElServicio.operador(quien), "127.0.0.1"));
    }

    ListarRestriccionesDeCobranza.Restringido enLaLista(Puesta p) {
        return listar(p.gestor()).items().stream()
                .filter(x -> x.restriccionId().equals(p.restriccionId()))
                .findFirst()
                .orElseThrow();
    }

    ConsultarRestriccion.Restriccion loQueVe(UUID usuario) {
        var consulta = new ConsultarRestriccion(
                new Datos(dsl),
                new GestionRepositorio(),
                new DeudaDeLaPersona(new ExpedienteRepositorio()),
                new RestriccionesDeCobranza(),
                RELOJ);
        return transaccion.execute(t -> consulta.ejecutar(usuario, contextoDe(usuario), "127.0.0.1"));
    }

    void estadoDeLaDeuda(UUID usuario, String estado) {
        dslFixtura.execute("UPDATE garantia.deuda_participante SET estado = ? WHERE usuario_id = ?", estado, usuario);
    }

    void comprobarDeuda(Puesta p, List<Dinero> viva, List<Dinero> castigada, boolean sinConfirmar) {
        var fila = enLaLista(p);
        assertThat(fila.deudaViva()).isEqualTo(viva);
        assertThat(fila.deudaCastigada()).isEqualTo(castigada);
        assertThat(fila.deudaSinConfirmar()).isEqualTo(sinConfirmar);
        var propia = loQueVe(p.usuario());
        assertThat(propia.porMoneda()).isEqualTo(viva);
        assertThat(propia.deudaCastigada()).isEqualTo(castigada);
        assertThat(propia.deudaSinConfirmar()).isEqualTo(sinConfirmar);
    }

    boolean levantar(UUID restriccionId, ContextoSesion quien) {
        return Boolean.TRUE.equals(transaccion.execute(
                t -> restriccionCU.levantar(restriccionId, "Pago verificado", ComoElServicio.operador(quien))));
    }

    int sinLevantar(UUID restriccionId) {
        return contar(
                "SELECT count(*)::int FROM garantia.lista_restriccion_interna WHERE id = ? AND retirado_en IS NULL",
                restriccionId);
    }

    /** Otro expediente de la misma persona, abierto y sin cobertura: no queda fila de deuda. */
    void otroExpedienteAbierto(Puesta p) {
        otroExpedienteAbierto(p, "APORTE_IMPAGO");
    }

    void otroExpedienteAbierto(Puesta p, String tipo) {
        var escenario = fixtura.escenario(p.usuario());
        transaccion.execute(t -> expedienteCU.declarar(
                new EntradaDeclaracion(
                        "EXP-" + UUID.randomUUID().toString().substring(0, 8),
                        p.usuario(),
                        escenario.participanteId(),
                        escenario.grupoId(),
                        escenario.periodoId(),
                        escenario.cupoId(),
                        escenario.obligacionId(),
                        tipo,
                        "GRAVE",
                        "AUTOMATICO_VENCIMIENTO",
                        Dinero.de("250.00", Moneda.BOB),
                        30,
                        true,
                        "LOG_SISTEMA",
                        "Vencido y sin pago",
                        null,
                        null),
                ComoElServicio.operador(p.gestor())));
    }
}
