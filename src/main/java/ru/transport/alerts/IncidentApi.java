package ru.transport.alerts;

import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartHttpServletRequest;
import java.time.LocalDateTime;
import java.util.List;
import java.net.URI;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api")
public class IncidentApi {
    private final IncidentService service;
    public IncidentApi(IncidentService service){this.service=service;}

    public record Signal(Long busId, Bus bus, String type, LocalDateTime timestamp,
                         String location, String description, String source) {}
    public record Assignment(Long userId, Long id) {}
    public record Change(String status, String resolution) {}

    @PostMapping("/incidents")
    public ResponseEntity<Alert> create(@RequestBody Signal signal) {
        Long busId=signal.busId()!=null ? signal.busId() : (signal.bus()==null ? null : signal.bus().id());
        var a=service.create(busId,signal.type(),signal.source(),signal.timestamp(),signal.location(),signal.description());
        return ResponseEntity.created(URI.create("/api/incidents/"+a.id())).body(a);
    }
    @GetMapping("/incidents")
    public List<Alert> list(@RequestParam(required=false) String status) { return service.list(status); }
    @GetMapping("/incidents/{id}")
    public Alert get(@PathVariable long id) { return service.get(id); }
    @PutMapping("/incidents/{id}/assign")
    public Alert assign(@PathVariable long id, @RequestBody(required=false) Assignment body,
                        @RequestParam(required=false) Long userId) {
        return service.assign(id,body==null ? userId : body.userId()!=null ? body.userId() : body.id());
    }
    @PutMapping("/incidents/{id}/status_change")
    public Alert change(@PathVariable long id, @RequestBody(required=false) Change body,
                        @RequestParam(required=false) String status) {
        return service.change(id,body==null ? status : body.status(),body==null ? null : body.resolution());
    }
    @PostMapping(value="/incidents/{id}/photos",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    public Alert upload(@PathVariable long id, MultipartHttpServletRequest request) {
        return service.upload(id,request.getMultiFileMap().values().stream().flatMap(List::stream).toList());
    }
    @GetMapping("/incidents/{id}/media/{fileId}")
    public ResponseEntity<org.springframework.core.io.Resource> media(@PathVariable long id,@PathVariable long fileId) {
        var file=service.media(id,fileId);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(file.type()))
            .header("X-Content-Type-Options","nosniff")
            .header("Content-Disposition",ContentDisposition.inline().filename(file.name(),StandardCharsets.UTF_8).build().toString())
            .body(new org.springframework.core.io.ByteArrayResource(file.content()));
    }
    @GetMapping("/incidents/{id}/report.pdf")
    public ResponseEntity<byte[]> report(@PathVariable long id,@RequestParam(defaultValue="false") boolean download) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
            .header("Content-Disposition",(download?"attachment":"inline")+"; filename=\"Akt-"+id+".pdf\"")
            .body(service.report(id));
    }
    @GetMapping("/buses") public List<Bus> buses(){return service.buses();}
    @GetMapping("/users") public List<User> users(){return service.operators();}
    @GetMapping("/changes") public IncidentService.Revision changes(){return service.revision();}
}
