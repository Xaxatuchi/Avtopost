package ru.transport.alerts;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import java.util.List;

@Controller
public class DeskController {
    private final IncidentService service;
    public DeskController(IncidentService service){this.service=service;}

    @GetMapping("/")
    public String home(@RequestParam(required=false) Long id, Model model) {
        var revision=service.revision();
        var rows=service.summaries();
        if(id==null && !rows.isEmpty()) id=rows.stream().filter(r->r.status()!=StatusType.RESOLVED)
            .findFirst().orElse(rows.get(0)).id();
        model.addAttribute("selected",id==null?null:service.get(id));
        model.addAttribute("alerts",rows);
        model.addAttribute("buses",service.buses());
        model.addAttribute("operators",service.operators());
        model.addAttribute("revision",revision);
        return "desk";
    }

    /** Обычная multipart-форма Thymeleaf работает и без JavaScript. */
    @PostMapping("/incidents/{id}/photos")
    public String attach(@PathVariable long id,@RequestParam("file") List<MultipartFile> files,
                         RedirectAttributes messages) {
        try {
            service.upload(id,files);
            messages.addFlashAttribute("notice","Материалы прикреплены к инциденту № "+id+".");
        } catch(ApiError ex) { messages.addFlashAttribute("notice",ex.getMessage()); }
        return "redirect:/?id="+id+"#materials";
    }
}
