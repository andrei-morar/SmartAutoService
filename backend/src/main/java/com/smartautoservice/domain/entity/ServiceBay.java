package com.smartautoservice.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "service_bays", uniqueConstraints = @UniqueConstraint(columnNames = "bay_code"))
@Getter
@Setter
@NoArgsConstructor
public class ServiceBay {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "bay_code", nullable = false, length = 30)
    private String bayCode;

    @Column(length = 100)
    private String specialization;

    @Column(name = "is_occupied", nullable = false)
    private boolean occupied;
}
