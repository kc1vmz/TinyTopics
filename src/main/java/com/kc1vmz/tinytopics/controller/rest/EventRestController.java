package com.kc1vmz.tinytopics.controller.rest;

import com.kc1vmz.tinytopics.accessor.EventAccessor;
import com.kc1vmz.tinytopics.model.EventSchedule;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.util.List;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/events")
@Tag(name="Event schedules",description="Event/facility/presentation management. All timestamps are UTC. Writes require the administration port.")
public class EventRestController {
    private final EventAccessor events;
    public EventRestController(EventAccessor events) { this.events=events; }
    @Operation(summary="List events and their schedules")
    @GetMapping public List<EventSchedule> list() { return events.list(); }
    @Operation(summary="Get an event and its facilities")
    @GetMapping("/{id}") public EventSchedule get(@PathVariable String id) { return events.get(id); }
    @Operation(summary="Create an event",description="Facilities/items may start empty. Missing presentation IDs are assigned automatically. Overlaps within a facility are rejected.")
    @PostMapping @ResponseStatus(HttpStatus.CREATED) public EventSchedule create(@RequestBody EventSchedule event) { return events.create(event); }
    @Operation(summary="Replace an event",description="Replaces the full event, including its facilities and presentations. The ID must match the path.")
    @PutMapping("/{id}") public EventSchedule replace(@PathVariable String id,@RequestBody EventSchedule event) { return events.replace(id,event); }
    @Operation(summary="Delete an event",description="Topics referencing this event must be reconfigured separately.")
    @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void delete(@PathVariable String id) { events.delete(id); }
    @Operation(summary="Replace an event's schedule using CSV",description="UTF-8 CSV with headers facility,presentation,presenter,startTime,endTime. All rows validate before any change. Overlaps or invalid rows leave the old schedule intact. Existing facilities are retained, new ones are added, and all presentations are replaced. Header-only CSV clears the schedule. Maximum 2 MB.")
    @PostMapping(value="/{id}/import",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    public EventSchedule importCsv(@PathVariable String id,@RequestPart("file") MultipartFile file) throws IOException { return events.importCsv(id,file.getBytes()); }
}
