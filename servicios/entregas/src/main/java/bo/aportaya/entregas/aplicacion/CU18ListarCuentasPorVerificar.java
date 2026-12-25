package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.dominio.CuentaEnEspera;
import bo.aportaya.entregas.infraestructura.CuentasPorVerificarRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-18 · que cuentas destino esperan que un operador las verifique. Hasta esta lectura, quien verifica tenia que conseguir
 * el identificador por fuera, y una cuenta sin verificar no recibe un desembolso.
 *
 * <p>Muestra tambien las que ESTA persona no puede decidir (es su cuenta, o ella la rechazo) y dice por que: esconderlas
 * dejaria una cola que nadie sabe que existe. La regla la vuelve a aplicar {@link CU18VerificarPorOperador}. La lectura deja
 * su rastro, una fila por titular mostrado, en la misma transaccion (regla 90.2.7).
 */
@Service
public class CU18ListarCuentasPorVerificar {

    private final Datos datos;
    private final CuentasPorVerificarRepositorio cola;
    private final Reloj reloj;

    public CU18ListarCuentasPorVerificar(Datos datos, CuentasPorVerificarRepositorio cola, Reloj reloj) {
        this.datos = datos;
        this.cola = cola;
        this.reloj = reloj;
    }

    /** {@code limite}: de 1 a 100, 25 por omision; lo valida el contrato en el borde. */
    @Transactional
    public Pagina pagina(int limite, OffsetDateTime despuesDeFecha, UUID despuesDeId, String ip, ContextoSesion ctx) {
        ActoDeOperador.exigir(ctx, CodigoError.de(18, 11)); // antes de la base
        if (despuesDeFecha != null && despuesDeId == null) {
            throw new ErrorDeNegocio(CodigoError.de(18, 17), "Falta la segunda mitad del cursor: despuesDeId.");
        }
        return datos.conContexto(ctx, dsl -> {
            // Una de mas: si vino, hay otra pagina.
            List<CuentaEnEspera> leidas = cola.pagina(dsl, ctx.usuarioId(), despuesDeFecha, despuesDeId, limite + 1);
            List<CuentaEnEspera> filas = leidas.size() > limite ? leidas.subList(0, limite) : leidas;
            if (!filas.isEmpty()) {
                cola.registrarLectura(
                        dsl,
                        ctx.usuarioId(),
                        filas.stream().map(CuentaEnEspera::titularId).distinct().toList(),
                        ip,
                        reloj.ahora().atOffset(ZoneOffset.UTC));
            }
            CuentaEnEspera ultima = leidas.size() > limite ? filas.getLast() : null;
            return new Pagina(
                    List.copyOf(filas),
                    ultima == null ? null : ultima.enEsperaDesde(),
                    ultima == null ? null : ultima.cuentaId());
        });
    }

    /** {@code proximoId} nulo: no hay mas. {@code proximoFecha} puede ser nula con {@code proximoId} presente. */
    public record Pagina(List<CuentaEnEspera> filas, OffsetDateTime proximoFecha, UUID proximoId) {}
}
