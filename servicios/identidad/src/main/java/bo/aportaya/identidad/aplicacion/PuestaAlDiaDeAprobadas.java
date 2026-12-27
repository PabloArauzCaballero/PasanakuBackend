package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.puertos.AprobadasEnKyc;
import bo.aportaya.identidad.infraestructura.CuentasPorActivarRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Activa las cuentas que quedaron en revision aunque {@code kyc} ya las aprobo: antes, una aprobada que llegaba primero
 * que su iniciada se daba por atendida y no quedaba mensaje que reprocesar (alarma ALR-41).
 *
 * <p>No repite el aviso viejo: le pregunta a kyc quien esta aprobado y vigente HOY, y activa solo a esas personas. Una
 * cuenta suspendida, bloqueada, de baja o con una medida en curso no se toca; una rechazada o vencida despues no vuelve en
 * la respuesta. Primero se corre sin aplicar, que solo cuenta.
 *
 * <p><b>Repetible:</b> cada cuenta va en su transaccion, con la precondicion en la escritura; la segunda corrida no
 * encuentra que activar. La llamada a kyc va fuera de toda transaccion; si kyc no responde, corta y lo ya activado queda.
 */
@Service
public class PuestaAlDiaDeAprobadas {

    private static final Logger BITACORA = LoggerFactory.getLogger(PuestaAlDiaDeAprobadas.class);
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000165");
    private static final UUID PRINCIPIO = new UUID(0L, 0L);
    private static final Set<String> NIVELES = Set.of("BASICO", "INTERMEDIO", "COMPLETO");

    /** Cuantas cuentas en revision se miraron, cuantas kyc confirma y cuantas se activaron (0 si solo se conto). */
    public record Resumen(int enRevision, int confirmadas, int activadas) {}

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final CuentasPorActivarRepositorio cuentas;
    private final AprobadasEnKyc kyc;
    private final Reloj reloj;

    public PuestaAlDiaDeAprobadas(
            Datos datos,
            TransactionTemplate transaccion,
            CuentasPorActivarRepositorio cuentas,
            AprobadasEnKyc kyc,
            Reloj reloj) {
        this.datos = datos;
        this.transaccion = transaccion;
        this.cuentas = cuentas;
        this.kyc = kyc;
        this.reloj = reloj;
    }

    public Resumen ejecutar(boolean aplicar) {
        UUID corrida = UUID.randomUUID();
        ContextoSesion ctx = ContextoSesion.deSistema(PROCESO, new Traza(corrida.toString()));
        int enRevision = 0;
        int confirmadas = 0;
        int activadas = 0;
        UUID ultima = PRINCIPIO;
        while (true) {
            List<UUID> pagina = pagina(ultima, ctx);
            if (pagina.isEmpty()) {
                return new Resumen(enRevision, confirmadas, activadas);
            }
            enRevision += pagina.size();
            ultima = pagina.get(pagina.size() - 1);
            var pedidas = new HashSet<>(pagina);
            for (var aprobada : kyc.aprobadasVigentes(pagina)) {
                // Solo lo que se pregunto y con un nivel del catalogo: una respuesta rara no activa a nadie.
                if (!pedidas.remove(aprobada.usuarioId()) || !NIVELES.contains(aprobada.nivelKyc())) {
                    BITACORA.warn("puesta al dia: kyc devolvio una fila fuera del contrato, se ignora");
                    continue;
                }
                confirmadas++;
                if (aplicar && activar(aprobada, corrida, ctx)) {
                    activadas++;
                }
            }
        }
    }

    private List<UUID> pagina(UUID despuesDe, ContextoSesion ctx) {
        return transaccion.execute(t -> datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> cuentas.enRevision(dsl, despuesDe, AprobadasEnKyc.POR_CONSULTA))));
    }

    private boolean activar(AprobadasEnKyc.Aprobada a, UUID corrida, ContextoSesion ctx) {
        return Boolean.TRUE.equals(transaccion.execute(t -> datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> {
                    if (!cuentas.activarSinMedida(dsl, a.usuarioId(), a.nivelKyc())) {
                        return false;
                    }
                    cuentas.hacerParticipante(dsl, a.usuarioId(), a.revisadaPor());
                    cuentas.anotarPuestaAlDia(
                            dsl,
                            a.usuarioId(),
                            a.verificacionId(),
                            a.nivelKyc(),
                            corrida,
                            reloj.ahora().atOffset(ZoneOffset.UTC));
                    return true;
                }))));
    }
}
