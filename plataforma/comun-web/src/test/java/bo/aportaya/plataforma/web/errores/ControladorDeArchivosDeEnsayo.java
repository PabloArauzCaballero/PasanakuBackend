package bo.aportaya.plataforma.web.errores;

import bo.aportaya.plataforma.web.seguridad.Publico;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.net.URI;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;

/** Existe solo para las pruebas: subir y bajar un archivo, y una direccion web con largo maximo. */
@RestController
public class ControladorDeArchivosDeEnsayo {

    public record ConDireccion(@Size(max = 30) URI direccion) {}

    @PostMapping("/ensayo/archivos")
    @Publico("Solo existe en las pruebas de comun-web")
    public String subir(@RequestPart("archivo") MultipartFile archivo) {
        return "recibido";
    }

    @PostMapping("/ensayo/archivos/enorme")
    @Publico("Solo existe en las pruebas de comun-web")
    public String enorme() {
        throw new MaxUploadSizeExceededException(1);
    }

    @GetMapping(value = "/ensayo/archivos", produces = "application/pdf")
    @Publico("Solo existe en las pruebas de comun-web")
    public byte[] bajar() {
        return new byte[] {1};
    }

    @PostMapping("/ensayo/direcciones")
    @Publico("Solo existe en las pruebas de comun-web")
    public String direccion(@Valid @RequestBody ConDireccion entrada) {
        return "recibido";
    }
}
