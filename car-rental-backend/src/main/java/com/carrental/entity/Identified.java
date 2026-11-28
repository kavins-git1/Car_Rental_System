package com.carrental.entity;

import jakarta.persistence.*;

@MappedSuperclass
public abstract class Identified {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
}
