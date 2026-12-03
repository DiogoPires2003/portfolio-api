package io.github.diogopires2003.api.estudios;

import io.github.diogopires2003.api.common.NotFoundException;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/estudios/asignaturas")
public class AsignaturaController {

    public record AsignaturaRequest(String nombre, String color, String curso) {
    }

    private final AsignaturaRepository asignaturas;

    public AsignaturaController(AsignaturaRepository asignaturas) {
        this.asignaturas = asignaturas;
    }

    @GetMapping
    public List<Asignatura> list() {
        return asignaturas.findAllByOrderByNombreAsc();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Asignatura create(@RequestBody AsignaturaRequest body) {
        Asignatura a = new Asignatura(UUID.randomUUID());
        apply(a, body);
        return asignaturas.saveAndFlush(a);
    }

    @PutMapping("/{id}")
    @Transactional
    public Asignatura update(@PathVariable UUID id, @RequestBody AsignaturaRequest body) {
        Asignatura a = asignaturas.findById(id).orElseThrow(NotFoundException::new);
        apply(a, body);
        return asignaturas.saveAndFlush(a);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void delete(@PathVariable UUID id) {
        Asignatura a = asignaturas.findById(id).orElseThrow(NotFoundException::new);
        asignaturas.delete(a);
    }

    private void apply(Asignatura a, AsignaturaRequest body) {
        a.setNombre(body.nombre());
        a.setColor(body.color());
        a.setCurso(body.curso());
    }
}
