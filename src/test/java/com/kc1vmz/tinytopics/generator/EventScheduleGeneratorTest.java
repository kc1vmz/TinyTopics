package com.kc1vmz.tinytopics.generator;

import com.kc1vmz.tinytopics.accessor.EventAccessor;
import com.kc1vmz.tinytopics.model.*;
import com.kc1vmz.tinytopics.model.EventSchedule.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EventScheduleGeneratorTest {
    private final Instant start=Instant.parse("2027-06-26T15:00:00Z");
    private final Map<String,String> settings=Map.of("eventId","field-day","facility","Tent 1");
    private EventScheduleGenerator generator(Instant now) {
        var accessor=mock(EventAccessor.class);
        when(accessor.get("field-day")).thenReturn(new EventSchedule("field-day","Field Day","",List.of(
            new Facility("Tent 1",List.of(new Item("one","Antennas","Jane Smith",start,start.plusSeconds(3600)),
                new Item("two","Radios","",start.plusSeconds(3600),start.plusSeconds(7200)),
                new Item("three","Tomorrow","John",start.plusSeconds(86400),start.plusSeconds(90000)))),
            new Facility("Tent 2",List.of(new Item("four","Other talk","Other",start,start.plusSeconds(3600)))),
            new Facility("Empty",List.of()))));
        return new EventScheduleGenerator(accessor,Clock.fixed(now,ZoneOffset.UTC));
    }
    @Test void currentBoundariesAndDefaults() {
        assertEquals("Tent 1/Antennas - Jane Smith",generator(start).generate(63,DataFormat.APRS,Map.of(),settings));
        assertEquals("Tent 1/Radios",generator(start.plusSeconds(3600)).generate(63,DataFormat.APRS,Map.of(),settings));
        assertNull(generator(start.minusSeconds(1)).generate(63,DataFormat.APRS,Map.of(),settings));
        assertNull(generator(start.plusSeconds(7200)).generate(63,DataFormat.APRS,Map.of(),settings));
    }
    @Test void nextIsStrictlyAfterTimeIncludingGapsAndMultipleDays() {
        assertEquals("Tent 1/Antennas - Jane Smith",generator(start.minusSeconds(1)).generate(63,DataFormat.APRS,Map.of("mode","next"),settings));
        assertEquals("Tent 1/Radios",generator(start).generate(63,DataFormat.APRS,Map.of("mode","next"),settings));
        assertEquals("Tent 1/Tomorrow - John",generator(start.plusSeconds(7200)).generate(63,DataFormat.APRS,Map.of("mode","next"),settings));
        assertNull(generator(start.plusSeconds(86400)).generate(63,DataFormat.APRS,Map.of("mode","next"),settings));
    }
    @Test void overridesFacilityAndUtcTime() {
        assertEquals("Tent 2/Other talk - Other",generator(start.plusSeconds(90000)).generate(63,DataFormat.APRS,
            Map.of("facility","Tent 2","time",start.toString()),settings));
        assertNull(generator(start).generate(63,DataFormat.UNICODE,Map.of("facility","Empty"),settings));
    }
    @Test void lengthsChooseFullPresenterOrBaseWithoutAdditionalLongForm() {
        var generator=generator(start);String base="Tent 1/Antennas",full=base+" - Jane Smith";
        assertEquals(full,generator.generate(full.length(),DataFormat.APRS,Map.of(),settings));
        assertEquals(base,generator.generate(base.length(),DataFormat.APRS,Map.of(),settings));
        assertEquals(full,generator.generate(4096,DataFormat.UNICODE,Map.of(),settings));
        assertEquals(422,assertThrows(ResponseStatusException.class,()->generator.generate(base.length()-1,DataFormat.APRS,Map.of(),settings)).getStatusCode().value());
    }
    @Test void validatesModeTimeAndFacility() {
        var generator=generator(start);
        assertThrows(ResponseStatusException.class,()->generator.generate(63,DataFormat.APRS,Map.of("mode","previous"),settings));
        assertThrows(ResponseStatusException.class,()->generator.generate(63,DataFormat.APRS,Map.of("time","2027-06-26T15:00:00"),settings));
        assertThrows(ResponseStatusException.class,()->generator.generate(63,DataFormat.APRS,Map.of("time","2027-06-26T15:00:00-04:00"),settings));
        assertThrows(ResponseStatusException.class,()->generator.generate(63,DataFormat.APRS,Map.of("facility","Missing"),settings));
        assertThrows(ResponseStatusException.class,()->generator.attributions(Map.of()));
        assertEquals(ContentSource.Local,generator.contentSource());
        assertEquals(List.of("facility","time","mode"),generator.parameterNames());
    }
}
