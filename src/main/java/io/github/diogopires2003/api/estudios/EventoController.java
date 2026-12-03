package io.github.diogopires2003.api.estudios;

import io.github.diogopires2003.api.common.NotFoundException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/estudios/eventos")
public class EventoController {

    public record EventoRequest(
            String titulo,
            TipoEvento tipo,
            UUID asignaturaId,
            Instant inicio,
            Instant fin,
            boolean todoElDia,
            String notas) {
    }

    public record EstadoRequest(EstadoEvento estado) {
    }

    private final EventoRepository eventos;

    public EventoController(EventoRepository eventos) {
        this.eventos = eventos;
    }

    @GetMapping
    public List<Evento> list(@RequestParam Instant desde, @RequestParam Instant hasta) {
        return eventos.findInRange(desde, hasta);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Evento create(@RequestBody EventoRequest body) {
        Evento e = new Evento(UUID.randomUUID());
        apply(e, body);
        return eventos.saveAndFlush(e);
    }

    @PutMapping("/{id}")
    @Transactional
    public Evento update(@PathVariable UUID id, @RequestBody EventoRequest body) {
        Evento e = eventos.findById(id).orElseThrow(NotFoundException::new);
        apply(e, body);
        return eventos.saveAndFlush(e);
    }

    @PatchMapping("/{id}/estado")
    @Transactional
    public Evento estado(@PathVariable UUID id, @RequestBody EstadoRequest body) {
        Evento e = eventos.findById(id).orElseThrow(NotFoundException::new);
        e.setEstado(body.estado());
        return eventos.saveAndFlush(e);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void delete(@PathVariable UUID id) {
        Evento e = eventos.findById(id).orElseThrow(NotFoundException::new);
        eventos.delete(e);
    }

    private void apply(Evento e, EventoRequest body) {
        e.setTitulo(body.titulo());
        e.setTipo(body.tipo());
        e.setAsignaturaId(body.asignaturaId());
        e.setInicio(body.inicio());
        e.setFin(body.fin());
        e.setTodoElDia(body.todoElDia());
        e.setNotas(body.notas());
    }
}
