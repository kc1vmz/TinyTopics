package com.kc1vmz.tinytopics.persistence;

import jakarta.persistence.*;

@Entity
@Table(name="event_schedule")
public class EventEntity {
    @Id @Column(length=40) public String id;
    @Lob @Column(nullable=false) public String scheduleJson;
    protected EventEntity() {}
    public EventEntity(String id, String json) { this.id=id; this.scheduleJson=json; }
}
