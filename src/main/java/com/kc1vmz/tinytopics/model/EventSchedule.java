package com.kc1vmz.tinytopics.model;

import java.time.Instant;
import java.util.List;

public record EventSchedule(String id, String name, String description, List<Facility> facilities) {
    public record Facility(String name, List<Item> items) {}
    public record Item(String id, String name, String presenter, Instant startTime, Instant endTime) {}
}
