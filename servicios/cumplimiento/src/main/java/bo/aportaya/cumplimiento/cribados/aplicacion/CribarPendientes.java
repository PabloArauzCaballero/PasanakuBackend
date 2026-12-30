package bo.aportaya.cumplimiento.cribados.aplicacion;

import bo.aportaya.cumplimiento.cribados.dominio.Cotejo;
import bo.aportaya.cumplimiento.cribados.dominio.CriteriosDeCotejo;
import bo.aportaya.cumplimiento.cribados.dominio.CriteriosDelCribado;
import bo.aportaya.cumplimiento.cribados.dominio.FuenteDeListas;
import bo.aportaya.cumplimiento.cribados.dominio.NombreNormalizado;
import bo.aportaya.cumplimiento.cribados.infraestructura.CribadosRepositorio;
import bo.aportaya.cumplimiento.cribados.infraestructura.CribadosRepositorio.Beneficiario;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.DocumentoNormalizado;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.nio.charset.StandardCharsets;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Condicion 125 · criba a quien todavia no se comparo con las listas vigentes: lo recien declarado y, cuando cambia una
 * version, a todos otra vez. Va de a tandas y retoma donde quedo, porque lo pendiente se calcula y no se anota.
 *
 * <p>Repetir no duplica: hay un cribado por referencia y version ({@code clave_idempotencia}). Con las listas caidas no
 * registra nada ({@link FuenteDeListas.ListasNoDisponibles}) y la corrida siguiente vuelve a intentar.
 */
@Service
public class CribarPendientes {

    static final String SOLICITANTE = "SISTEMA_CUMPLIMIENTO";
    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-000000000125");

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final CribadosRepositorio cribados;
    private final FuenteDeListas listas;
    private final Reloj reloj;
    private final CriteriosDelCribado criterios;
    private final int porTanda;
    private final int tandasPorCorrida;

    public CribarPendientes(
            Datos datos,
            TransactionTemplate transaccion,
            CribadosRepositorio cribados,
            FuenteDeListas listas,
            Reloj reloj,
            CriteriosDelCribado criterios,
            @Value("${cumplimiento.cribado.recorrido.por-tanda}") int porTanda,
            @Value("${cumplimiento.cribado.recorrido.tandas-por-corrida}") int tandasPorCorrida) {
        this.datos = datos;
        this.transaccion = transaccion;
        this.cribados = cribados;
        this.listas = listas;
        this.reloj = reloj;
        this.criterios = criterios;
        this.porTanda = porTanda;
        this.tandasPorCorrida = tandasPorCorrida;
    }

    /** @return cuantos cribo */
    public int beneficiarios() {
        CriteriosDeCotejo cotejo = criterios.exigir();
        Cotejo.Instantanea vigentes = listas.vigentes();
        ContextoSesion ctx =
                ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
        int hechos = 0;
        for (int tanda = 0; tanda < tandasPorCorrida; tanda++) {
            int leidos = transaccion.execute(t -> datos.conContexto(ctx, dsl -> {
                List<Beneficiario> sinCribar = cribados.beneficiariosSinCribar(dsl, vigentes.versiones(), porTanda);
                sinCribar.forEach(b -> cribados.insertar(dsl, cribado(b, vigentes, cotejo)));
                return sinCribar.size();
            }));
            hechos += leidos;
            if (leidos < porTanda) {
                break;
            }
        }
        return hechos;
    }

    private CribadosRepositorio.Nuevo cribado(Beneficiario b, Cotejo.Instantanea vigentes, CriteriosDeCotejo cotejo) {
        var veredicto = Cotejo.cotejar(
                NombreNormalizado.de(b.nombre()), DocumentoNormalizado.de(b.documento()), null, vigentes, cotejo);
        return new CribadosRepositorio.Nuevo(
                "BENEFICIARIO_FINAL",
                b.id(),
                b.declaradoPor(),
                veredicto.resultado().name(),
                veredicto.coincidencias(),
                veredicto.fuerzaGuardada(),
                null,
                vigentes.versiones(),
                vigentes.simuladas(),
                SOLICITANTE,
                clave(b.id(), vigentes.versiones()),
                reloj.ahora().atOffset(ZoneOffset.UTC));
    }

    private static String clave(UUID referencia, String versiones) {
        return "LISTA:" + referencia + ":" + UUID.nameUUIDFromBytes(versiones.getBytes(StandardCharsets.UTF_8));
    }
}
