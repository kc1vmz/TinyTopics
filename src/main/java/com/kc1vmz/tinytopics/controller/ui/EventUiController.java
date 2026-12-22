package com.kc1vmz.tinytopics.controller.ui;

import com.kc1vmz.tinytopics.accessor.*;
import com.kc1vmz.tinytopics.model.EventSchedule;
import com.kc1vmz.tinytopics.model.EventSchedule.Item;
import java.io.IOException;
import java.util.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Controller
@RequestMapping("/events")
public class EventUiController {
    private final EventAccessor events;
    public EventUiController(EventAccessor events) { this.events=events; }
    @GetMapping public String list(Model model) {
        model.addAttribute("events",events.list());
        if(!model.containsAttribute("eventDraft")) model.addAttribute("eventDraft",Map.of("id","","name","","description",""));
        return "events";
    }
    @PostMapping public String create(@RequestParam String id,@RequestParam String name,
            @RequestParam(defaultValue="") String description,Model model) {
        try { events.create(new EventSchedule(id,name,description,List.of())); return "redirect:/events/"+id; }
        catch(ResponseStatusException ex) {
            model.addAttribute("creationError",ex.getReason());model.addAttribute("createEventOpen",true);
            model.addAttribute("eventDraft",Map.of("id",id,"name",name,"description",description));return list(model);
        }
    }
    @GetMapping("/{id}") public String get(@PathVariable String id,Model model) {
        model.addAttribute("event",events.get(id)); return "event";
    }
    @PostMapping("/{id}") public String metadata(@PathVariable String id,@RequestParam String name,
            @RequestParam(defaultValue="") String description,Model model) {
        return change(id,model,()->events.metadata(id,name,description));
    }
    @PostMapping("/{id}/delete") public String delete(@PathVariable String id) { events.delete(id); return "redirect:/events"; }
    @PostMapping("/{id}/facilities") public String facility(@PathVariable String id,@RequestParam String name,Model model) {
        try { events.addFacility(id,name);return "redirect:/events/"+id; }
        catch(ResponseStatusException ex) {
            model.addAttribute("facilityError",ex.getReason());model.addAttribute("facilityDraft",name);
            model.addAttribute("addFacilityOpen",true);return get(id,model);
        }
    }
    @PostMapping("/{id}/facilities/delete") public String deleteFacility(@PathVariable String id,@RequestParam String facility,Model model) {
        return change(id,model,()->events.deleteFacility(id,facility));
    }
    @PostMapping("/{id}/facilities/rename") public String renameFacility(@PathVariable String id,@RequestParam String facility,@RequestParam String name,Model model) {
        return change(id,model,()->events.renameFacility(id,facility,name));
    }
    @GetMapping("/{id}/items/new") public String newItem(@PathVariable String id,@RequestParam String facility,Model model) {
        EventAccessor.requireFacility(events.get(id),facility);
        model.addAttribute("form",Map.of("name","","presenter","","startTime","","endTime",""));
        return itemEditor(id,facility,"",model);
    }
    @GetMapping("/{id}/items/{itemId}") public String editItem(@PathVariable String id,@PathVariable String itemId,@RequestParam String facility,Model model) {
        var item=EventAccessor.requireFacility(events.get(id),facility).items().stream().filter(i->i.id().equals(itemId)).findFirst()
            .orElseThrow(()->TopicAccessor.error(org.springframework.http.HttpStatus.NOT_FOUND,"Presentation not found"));
        model.addAttribute("form",Map.of("name",item.name(),"presenter",item.presenter(),"startTime",item.startTime().toString(),"endTime",item.endTime().toString()));
        return itemEditor(id,facility,itemId,model);
    }
    @PostMapping("/{id}/items") public String saveItem(@PathVariable String id,@RequestParam String facility,
            @RequestParam(defaultValue="") String itemId,@RequestParam Map<String,String> form,Model model) {
        try {
            events.saveItem(id,facility,new Item(itemId,form.get("name"),form.get("presenter"),EventAccessor.utc(form.get("startTime")),EventAccessor.utc(form.get("endTime"))),itemId.isBlank());
            return "redirect:/events/"+id;
        } catch(ResponseStatusException ex) {
            model.addAttribute("form",form);model.addAttribute("error",ex.getReason());return itemEditor(id,facility,itemId,model);
        }
    }
    private String itemEditor(String id,String facility,String itemId,Model model) {
        model.addAttribute("eventId",id);model.addAttribute("facility",facility);model.addAttribute("itemId",itemId);return "event-item";
    }
    @PostMapping("/{id}/items/delete") public String deleteItem(@PathVariable String id,@RequestParam String facility,@RequestParam String itemId,Model model) {
        return change(id,model,()->events.deleteItem(id,facility,itemId));
    }
    @PostMapping("/{id}/import") public String importCsv(@PathVariable String id,@RequestParam("file") MultipartFile file,Model model) throws IOException {
        byte[] bytes=file.getBytes();
        try { events.importCsv(id,bytes); model.addAttribute("notice","Schedule replaced successfully.");return get(id,model); }
        catch(ResponseStatusException ex) { model.addAttribute("error",ex.getReason());return get(id,model); }
    }
    private String change(String id,Model model,Runnable operation) {
        try { operation.run();return "redirect:/events/"+id; }
        catch(ResponseStatusException ex) { model.addAttribute("error",ex.getReason());return get(id,model); }
    }
}
