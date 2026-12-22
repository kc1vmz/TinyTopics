package com.kc1vmz.tinytopics.generator;

import com.kc1vmz.tinytopics.accessor.*;
import com.kc1vmz.tinytopics.model.*;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class EventScheduleGenerator implements TinyTopicGenerator {
    private final EventAccessor events;
    private final Clock clock;
    @Autowired public EventScheduleGenerator(EventAccessor events) { this(events,Clock.systemUTC()); }
    EventScheduleGenerator(EventAccessor events,Clock clock) { this.events=events;this.clock=clock; }
    public String name() { return "event-schedule"; }
    public ContentSource contentSource() { return ContentSource.Local; }
    public List<String> parameterNames() { return List.of("facility","time","mode"); }
    @Override public List<Attribution> attributions(Map<String,String> settings) {
        var event=events.get(required(settings.get("eventId"),"Saved setting eventId"));
        if(settings.containsKey("facility") && !settings.get("facility").isBlank()) EventAccessor.requireFacility(event,settings.get("facility").trim());
        return List.of();
    }
    public String generate(int length,DataFormat format,Map<String,String> parameters,Map<String,String> settings) {
        var event=events.get(required(settings.get("eventId"),"Saved setting eventId"));
        var facility=EventAccessor.requireFacility(event,required(value("facility",parameters,settings),"facility"));
        String rawTime=value("time",parameters,settings);
        Instant time=rawTime==null?clock.instant():EventAccessor.utc(rawTime);
        String mode=value("mode",parameters,settings); if(mode==null) mode="current";
        if(!Set.of("current","next").contains(mode)) throw TopicAccessor.error(HttpStatus.BAD_REQUEST,"mode must be current or next");
        final String selection=mode;
        var match=facility.items().stream().filter(i->selection.equals("current")
            ? !time.isBefore(i.startTime()) && time.isBefore(i.endTime()) : i.startTime().isAfter(time))
            .min(Comparator.comparing(EventSchedule.Item::startTime));
        if(match.isEmpty()) return null;
        var item=match.get(); String base=facility.name()+"/"+item.name();
        if(!fits(base,length,format)) throw TopicAccessor.error(HttpStatus.UNPROCESSABLE_ENTITY,"Facility and presentation name cannot fit the requested length and format");
        String withPresenter=base+" - "+item.presenter();
        return !item.presenter().isBlank() && fits(withPresenter,length,format)?withPresenter:base;
    }
    private static boolean fits(String text,int length,DataFormat format) {
        return text.codePointCount(0,text.length())<=length && (format!=DataFormat.APRS || text.codePoints().allMatch(c->c>=32 && c<=126 && c!='{'));
    }
    private static String value(String key,Map<String,String> parameters,Map<String,String> settings) {
        String value=parameters.get(key); if(value==null || value.isBlank()) value=settings.get(key);
        return value==null || value.isBlank()?null:value.trim();
    }
    private static String required(String value,String field) {
        if(value==null || value.isBlank()) throw TopicAccessor.error(HttpStatus.BAD_REQUEST,field+" is required");return value.trim();
    }
}
