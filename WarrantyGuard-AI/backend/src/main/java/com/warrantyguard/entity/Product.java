package com.warrantyguard.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name = "products") @Getter @Setter
public class Product extends BaseEntity {
    @Column(nullable = false) private String name;
    @Column(nullable = false) private String category;
    private String brand;
    private String model;
}
