package com.kc1vmz.tinytopics.accessor;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kc1vmz.tinytopics.model.EventSchedule;
import com.kc1vmz.tinytopics.model.EventSchedule.*;
import com.kc1vmz.tinytopics.persistence.*;
import java.io.*;
import java.nio.charset.*;
import java.time.*;
import java.util.*;
import org.apache.commons.csv.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class EventAccessor {
    private final EventRepository repository;
    private final ObjectMapper mapper;
    public EventAccessor(EventRepository repository,ObjectMapper mapper) { this.repository=repository; this.mapper=mapper; }
    @Transactional(readOnly=true) public List<EventSchedule> list() {
        return repository.findAll().stream().map(this::decode).sorted(Comparator.comparing(EventSchedule::id)).toList();
    }
    @Transactional(readOnly=true) public EventSchedule get(String id) {
        return decode(repository.findById(id).orElseThrow(()->TopicAccessor.error(HttpStatus.NOT_FOUND,"Event not found")));
    }
    private EventSchedule locked(String id) {
        return decode(repository.lock(id).orElseThrow(()->TopicAccessor.error(HttpStatus.NOT_FOUND,"Event not found")));
    }
    public EventSchedule create(EventSchedule event) {
        var valid=validate(event);
        if(repository.existsById(valid.id())) throw TopicAccessor.error(HttpStatus.CONFLICT,"Event ID already exists");
        return persist(valid);
    }
    public EventSchedule replace(String id,EventSchedule event) {
        locked(id);
        if(event==null || !id.equals(event.id())) throw bad("Event IDs cannot be renamed");
        return persist(event);
    }
    public void delete(String id) { locked(id); repository.deleteById(id); }
    public EventSchedule metadata(String id,String name,String description) {
        var event=locked(id); return persist(new EventSchedule(id,name,description,event.facilities()));
    }
    public EventSchedule addFacility(String id,String name) {
        var event=locked(id); var facilities=new ArrayList<>(event.facilities());
        facilities.add(new Facility(name,List.of())); return persist(new EventSchedule(id,event.name(),event.description(),facilities));
    }
    public EventSchedule deleteFacility(String id,String name) {
        var event=locked(id); requireFacility(event,name);
        return persist(new EventSchedule(id,event.name(),event.description(),event.facilities().stream().filter(f->!f.name().equals(name)).toList()));
    }
    public EventSchedule renameFacility(String id,String oldName,String name) {
        var event=locked(id);var facility=requireFacility(event,oldName);
        var facilities=event.facilities().stream().map(f->f.name().equals(oldName)?new Facility(name,facility.items()):f).toList();
        return persist(new EventSchedule(id,event.name(),event.description(),facilities));
    }
    public EventSchedule saveItem(String id,String facilityName,Item item,boolean create) {
        var event=locked(id); var facility=requireFacility(event,facilityName);
        var items=new ArrayList<>(facility.items());
        if(create) items.add(new Item(UUID.randomUUID().toString(),item.name(),item.presenter(),item.startTime(),item.endTime()));
        else {
            if(items.stream().noneMatch(i->i.id().equals(item.id()))) throw TopicAccessor.error(HttpStatus.NOT_FOUND,"Presentation not found");
            items.removeIf(i->i.id().equals(item.id())); items.add(item);
        }
        return persist(withFacility(event,new Facility(facilityName,items)));
    }
    public EventSchedule deleteItem(String id,String facilityName,String itemId) {
        var event=locked(id); var facility=requireFacility(event,facilityName);
        if(facility.items().stream().noneMatch(i->i.id().equals(itemId))) throw TopicAccessor.error(HttpStatus.NOT_FOUND,"Presentation not found");
        return persist(withFacility(event,new Facility(facilityName,facility.items().stream().filter(i->!i.id().equals(itemId)).toList())));
    }
    private EventSchedule withFacility(EventSchedule event,Facility facility) {
        return new EventSchedule(event.id(),event.name(),event.description(),event.facilities().stream().map(f->f.name().equals(facility.name())?facility:f).toList());
    }
    public static Facility requireFacility(EventSchedule event,String name) {
        return event.facilities().stream().filter(f->f.name().equals(name)).findFirst()
            .orElseThrow(()->TopicAccessor.error(HttpStatus.NOT_FOUND,"Facility not found"));
    }
    public EventSchedule importCsv(String id,byte[] bytes) {
        if(bytes.length>2*1024*1024) throw bad("CSV must be at most 2 MB");
        var event=locked(id);
        var facilities=new LinkedHashMap<String,List<Item>>();
        event.facilities().forEach(f->facilities.put(f.name(),new ArrayList<>()));
        var decoder=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT);
        try(var reader=new PushbackReader(new InputStreamReader(new ByteArrayInputStream(bytes),decoder),1)) {
            int first=reader.read(); if(first!=-1 && first!=0xFEFF) reader.unread(first);
            var format=CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).get();
            try(var parser=format.parse(reader)) {
                var expected=Set.of("facility","presentation","presenter","startTime","endTime");
                if(parser.getHeaderNames().size()!=5 || !new HashSet<>(parser.getHeaderNames()).equals(expected))
                    throw bad("CSV headers must be facility,presentation,presenter,startTime,endTime");
                for(var row:parser) {
                    try {
                        if(!row.isConsistent()) throw bad("Expected five columns");
                        String facility=required(row.get("facility"),"Facility");
                        facilities.computeIfAbsent(facility,k->new ArrayList<>()).add(new Item(UUID.randomUUID().toString(),
                            required(row.get("presentation"),"Presentation"),row.get("presenter").trim(),utc(row.get("startTime")),utc(row.get("endTime"))));
                    } catch(ResponseStatusException ex) { throw bad("CSV record "+row.getRecordNumber()+": "+ex.getReason()); }
                }
            }
        } catch(IOException|UncheckedIOException|IllegalArgumentException ex) { throw bad("Invalid UTF-8 CSV: "+ex.getMessage()); }
        // Validation and persistence happen only after the complete file has been parsed.
        return persist(new EventSchedule(id,event.name(),event.description(),facilities.entrySet().stream().map(e->new Facility(e.getKey(),e.getValue())).toList()));
    }
    public static Instant utc(String value) {
        try {
            var time=OffsetDateTime.parse(value.trim());
            if(!time.getOffset().equals(ZoneOffset.UTC)) throw new DateTimeException("Non-UTC offset");
            return time.toInstant();
        } catch(Exception ex) { throw bad("Times must be full ISO 8601 UTC timestamps, for example 2027-06-26T15:00:00Z"); }
    }
    private EventSchedule validate(EventSchedule event) {
        if(event==null || event.id()==null || !event.id().matches("[a-z0-9-]{1,40}")) throw bad("Event ID must contain 1–40 lowercase letters, digits, or dashes");
        String name=required(event.name(),"Event name");
        var facilities=new ArrayList<Facility>(); var names=new HashSet<String>(); var ids=new HashSet<String>();
        for(var facility:event.facilities()==null?List.<Facility>of():event.facilities()) {
            if(facility==null) throw bad("Facility is required");
            String facilityName=required(facility.name(),"Facility");
            if(!names.add(facilityName)) throw bad("Duplicate facility: "+facilityName);
            var items=new ArrayList<Item>();
            for(var item:facility.items()==null?List.<Item>of():facility.items()) {
                if(item==null || item.startTime()==null || item.endTime()==null || !item.endTime().isAfter(item.startTime())) throw bad("Presentation end must be after start in "+facilityName);
                String itemId=item.id()==null || item.id().isBlank()?UUID.randomUUID().toString():item.id();
                if(!ids.add(itemId)) throw bad("Duplicate presentation ID");
                items.add(new Item(itemId,required(item.name(),"Presentation"),item.presenter()==null?"":item.presenter().trim(),item.startTime(),item.endTime()));
            }
            items.sort(Comparator.comparing(Item::startTime));
            for(int i=1;i<items.size();i++) if(items.get(i).startTime().isBefore(items.get(i-1).endTime()))
                throw bad("Overlapping presentations in "+facilityName+": "+items.get(i-1).name()+" and "+items.get(i).name());
            facilities.add(new Facility(facilityName,List.copyOf(items)));
        }
        return new EventSchedule(event.id(),name,event.description()==null?"":event.description(),List.copyOf(facilities));
    }
    private static String required(String value,String field) {
        if(value==null || value.isBlank()) throw bad(field+" is required"); return value.trim();
    }
    private EventSchedule persist(EventSchedule event) {
        var valid=validate(event);
        try { repository.saveAndFlush(new EventEntity(valid.id(),mapper.writeValueAsString(valid))); return valid; }
        catch(JsonProcessingException ex) { throw new IllegalStateException(ex); }
    }
    private EventSchedule decode(EventEntity event) {
        try { return mapper.readValue(event.scheduleJson,EventSchedule.class); }
        catch(JsonProcessingException ex) { throw new IllegalStateException("Cannot read saved event",ex); }
    }
    private static ResponseStatusException bad(String reason) { return TopicAccessor.error(HttpStatus.BAD_REQUEST,reason); }
}
