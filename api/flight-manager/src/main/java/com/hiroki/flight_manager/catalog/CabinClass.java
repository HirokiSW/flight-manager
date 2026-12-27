package com.hiroki.flight_manager.catalog;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "cabin_class")
public class CabinClass {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "name", nullable = false, unique = true, length = 30)
    private String name;

    protected CabinClass() {
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }
}
