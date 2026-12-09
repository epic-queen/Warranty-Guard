package com.warrantyguard.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name = "customers") @Getter @Setter
public class Customer extends BaseEntity {
    @Column(nullable = false) private String name;
    private String email;
    private String phone;
    private String address;
    private String city;
    private String region;
    private String postalCode;
}
