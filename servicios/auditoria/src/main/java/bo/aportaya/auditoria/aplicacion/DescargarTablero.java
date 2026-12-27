package bo.aportaya.auditoria.aplicacion;

import bo.aportaya.auditoria.dominio.Publico;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;

/** CU-98 · el tablero del periodo como archivo, con lo mismo que la pantalla muestra a quien lo pide. */
@Service
public class DescargarTablero {

    private final CU98PublicarTablero tablero;
    private final EscribirArchivo escribir;

    public DescargarTablero(CU98PublicarTablero tablero, EscribirArchivo escribir) {
        this.tablero = tablero;
        this.escribir = escribir;
    }

    public byte[] ejecutar(
            String periodo, EscribirArchivo.Formato formato, ContextoSesion ctx, Set<String> duenos, Publico publico) {
        var salida = tablero.ejecutar(
                new CU98PublicarTablero.EntradaTablero(periodo, "GLOBAL", Optional.empty(), 1), ctx, duenos, publico);
        return escribir.en(
                formato,
                DocumentoDelTablero.de(salida),
                DocumentoDelTablero.filas(salida),
                ctx.usuarioId(),
                CodigoError.de(98, 7),
                CodigoError.de(98, 6));
    }
}
