package com.kc1vmz.tinytopics;

import com.kc1vmz.tinytopics.accessor.*;
import com.kc1vmz.tinytopics.model.*;
import com.kc1vmz.tinytopics.model.EventSchedule.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.*;
import org.springframework.boot.test.context.*;
import org.springframework.context.annotation.*;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:event-tests;DB_CLOSE_DELAY=-1","spring.jpa.hibernate.ddl-auto=create-drop"})
@AutoConfigureMockMvc
@Import(EventScheduleIntegrationTest.Requests.class)
class EventScheduleIntegrationTest {
    @Autowired EventAccessor events;
    @Autowired MockMvc mvc;
    private static final String HEADER="facility,presentation,presenter,startTime,endTime\r\n";
    private static final String ROW="Tent 1,Antennas,Jane,2027-06-26T15:00:00Z,2027-06-26T16:00:00Z\r\n";
    private byte[] csv(String value) { return value.getBytes(StandardCharsets.UTF_8); }
    private void create(String id) { events.create(new EventSchedule(id,"Field Day","Description",List.of(new Facility("Tent 1",List.of()),new Facility("Tent 2",List.of())))); }
    @Test void csvReplacementIsAtomicAndRejectsOverlaps() {
        create("import-atomic");
        var imported=events.importCsv("import-atomic",csv(HEADER+ROW));
        assertEquals(1,imported.facilities().getFirst().items().size());
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->events.importCsv("import-atomic",csv(HEADER+ROW+ROW)));
        assertEquals(imported,events.get("import-atomic"));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->events.importCsv("import-atomic",csv(HEADER+ROW+"Tent 2,Invalid,,bad-date,also-bad\n")));
        assertEquals(imported,events.get("import-atomic"));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->events.importCsv("import-atomic",csv("wrong,headers\n")));
        assertEquals(imported,events.get("import-atomic"));
        assertEquals("Description",events.get("import-atomic").description());
    }
    @Test void quotedCsvAdjacentItemsNewFacilitiesAndEmptySchedule() {
        create("quoted");
        var imported=events.importCsv("quoted",csv("\uFEFF"+HEADER+"\"Tent, 3\",\"Antennas, part 1\",\"Jane, John\",2027-06-26T15:00:00Z,2027-06-26T16:00:00Z\n"
            +"\"Tent, 3\",Part 2,,2027-06-26T16:00:00Z,2027-06-27T01:00:00Z\n"));
        var facility=EventAccessor.requireFacility(imported,"Tent, 3");
        assertEquals(2,facility.items().size());assertEquals("Jane, John",facility.items().getFirst().presenter());
        assertEquals("Antennas, part 1",facility.items().getFirst().name());
        assertEquals(3,events.importCsv("quoted",csv(HEADER)).facilities().size());
        assertTrue(events.get("quoted").facilities().stream().allMatch(f->f.items().isEmpty()));
    }
    @Test void manualUiAndTopicResultUseSharedSchedule() throws Exception {
        mvc.perform(post("/events").param("id","manual").param("name","Manual event")).andExpect(status().is3xxRedirection());
        mvc.perform(post("/events/manual/facilities").param("name","Conference Room X")).andExpect(status().is3xxRedirection());
        mvc.perform(post("/events/manual/items").param("facility","Conference Room X").param("name","Presentation").param("presenter","Jane")
            .param("startTime","2027-06-26T15:00:00Z").param("endTime","2027-06-26T16:00:00Z")).andExpect(status().is3xxRedirection());
        var item=events.get("manual").facilities().getFirst().items().getFirst();
        for(String path:List.of("/events","/events/manual")) mvc.perform(get(path)).andExpect(status().isOk());
        mvc.perform(get("/events/manual/items/new").param("facility","Conference Room X")).andExpect(status().isOk());
        mvc.perform(get("/events/manual/items/"+item.id()).param("facility","Conference Room X")).andExpect(status().isOk());
        mvc.perform(post("/api/v1/tinyTopicDefinition").contentType(MediaType.APPLICATION_JSON)
            .content("{\"id\":\"manual-topic\",\"type\":\"generated\",\"generatorName\":\"event-schedule\",\"generatorSettings\":{\"eventId\":\"manual\",\"facility\":\"Conference Room X\"}}"))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.contentSource").value("Local"));
        mvc.perform(get("/api/v1/tinyTopicResult/manual-topic").param("length","63").param("time","2027-06-26T15:30:00Z"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.text").value("Conference Room X/Presentation - Jane"));
        mvc.perform(post("/events/manual/items").param("facility","Conference Room X").param("itemId",item.id()).param("name","Updated")
            .param("startTime","2027-06-26T15:00:00Z").param("endTime","2027-06-26T16:00:00Z")).andExpect(status().is3xxRedirection());
        assertEquals("Updated",events.get("manual").facilities().getFirst().items().getFirst().name());
        mvc.perform(post("/events/manual/items/delete").param("facility","Conference Room X").param("itemId",item.id())).andExpect(status().is3xxRedirection());
        mvc.perform(post("/events/manual/facilities/rename").param("facility","Conference Room X").param("name","Room Y")).andExpect(status().is3xxRedirection());
        assertEquals("Room Y",events.get("manual").facilities().getFirst().name());
    }
    @Test void multipartImportAndRestCrud() throws Exception {
        mvc.perform(post("/api/v1/events").contentType(MediaType.APPLICATION_JSON).content("{\"id\":\"api-event\",\"name\":\"API event\"}"))
            .andExpect(status().isCreated());
        mvc.perform(multipart("/api/v1/events/api-event/import").file(new MockMultipartFile("file","schedule.csv","text/csv",csv(HEADER+ROW))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.facilities[0].items[0].name").value("Antennas"));
        mvc.perform(get("/api/v1/events/api-event")).andExpect(status().isOk());
        mvc.perform(put("/api/v1/events/api-event").contentType(MediaType.APPLICATION_JSON).content("{\"id\":\"api-event\",\"name\":\"Renamed\",\"facilities\":[]}"))
            .andExpect(status().isOk());
        mvc.perform(delete("/api/v1/events/api-event")).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/events/api-event")).andExpect(status().isNotFound());
    }
    @Test void invalidManualEditsLeaveExistingScheduleIntact() {
        create("manual-invalid");
        Instant time=Instant.parse("2027-06-26T15:00:00Z");
        events.saveItem("manual-invalid","Tent 1",new Item(null,"A","",time,time.plusSeconds(3600)),true);
        var original=events.get("manual-invalid");
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->events.saveItem("manual-invalid","Tent 1",new Item(null,"B","",time,time.plusSeconds(10)),true));
        assertEquals(original,events.get("manual-invalid"));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->events.addFacility("manual-invalid","Tent 1"));
    }
    @Test void addFacilityDialogRetainsInvalidInput() throws Exception {
        create("facility-dialog");
        mvc.perform(get("/events/facility-dialog")).andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("<button type=\"submit\">Update</button>")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("<dialog id=\"add-facility-dialog\"")));
        mvc.perform(post("/events/facility-dialog/facilities").param("name","Tent 1"))
            .andExpect(status().isOk()).andExpect(model().attribute("addFacilityOpen",true))
            .andExpect(model().attribute("facilityDraft","Tent 1")).andExpect(model().attributeExists("facilityError"));
        assertEquals(2,events.get("facility-dialog").facilities().size());
    }
    @Test void createEventValidationReopensDialogAndPreservesInput() throws Exception {
        mvc.perform(post("/events").param("id","INVALID ID").param("name","Draft event").param("description","Draft description"))
            .andExpect(status().isOk()).andExpect(model().attribute("createEventOpen",true))
            .andExpect(model().attributeExists("creationError"))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("data-open-on-load=\"true\"")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("value=\"Draft event\"")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Draft description")));
    }
    @TestConfiguration static class Requests {
        @Bean MockMvcBuilderCustomizer admin(@org.springframework.beans.factory.annotation.Value("${tt.admin-http-port}") int port) {
            return builder->builder.defaultRequest(get("/").with(request->{request.setLocalPort(port);return request;}));
        }
    }
}
